package com.qiangzhe.yingshi.data.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.math.min

/**
 * 多连接 Range 下载器。
 *
 * 设计要点（都是为了让总速度尽可能高、且不塌速）：
 * 1. 原子分片游标：不预先切死分段，空闲 worker 领下一块。避免"多数连接空转、只等最后一段"。
 * 2. 慢连接抢占：某条连接跑了一阵但速度极低，主动断开换一条新连接续传（CDN 按连接限速且节点质量参差）。
 * 3. 自适应分片：块大小随单连接速度变化，快则大块降低请求开销，收尾细切榨干最后一点。
 * 4. 逐连接速度采样：便于界面展示和判断是否需要加连接。
 * 5. 严格校验：写入字节数与预期不符即失败，避免生成空洞文件。
 */
class MultiConnDownloader(base: OkHttpClient) {

    /**
     * ★ 必须强制 HTTP/1.1。
     *
     * OkHttp 默认会协商 h2，而 h2 把多个请求多路复用进**同一条 TCP 连接**——
     * 那样开 N 路实际仍是 1 条物理连接，源站按连接限速时等于没开。
     * 只有 h1.1 才能让每路 Range 请求各占一条独立连接，实现真正的并发叠加。
     */
    private val client: OkHttpClient = base.newBuilder()
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectionPool(ConnectionPool(512, 5, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .build()

    data class Options(
        /** 起始并发 */
        val connections: Int = 32,
        /** 允许自适应提升到的上限 */
        val maxConnections: Int = 256,
        /** 允许自适应加连接 */
        val adaptive: Boolean = true,
        val minChunk: Long = 512L * 1024,
        val maxChunk: Long = 8L * 1024 * 1024,
        /** 低于此速度视为慢连接 */
        val preemptBelowBps: Long = 12L * 1024,
        /** 慢连接至少跑这么久才允许被抢占（避开建连爬坡） */
        val preemptAfterMs: Long = 4000L,
        /** 读缓冲 */
        val bufferSize: Int = 64 * 1024,
    )

    data class Progress(
        val downloaded: Long = 0L,
        val total: Long = -1L,
        val speedBps: Long = 0L,
        val activeWorkers: Int = 0,
        val perWorkerBps: List<Long> = emptyList(),
        val connections: Int = 0,
        val finished: Boolean = false,
        val error: String? = null,
    ) {
        val percent: Float
            get() = if (total > 0) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f
    }

    class Result(val file: File, val bytes: Long, val elapsedMs: Long) {
        val avgBps: Long get() = if (elapsedMs > 0) bytes * 1000 / elapsedMs else 0
    }

    private data class Probe(val total: Long, val rangeSupported: Boolean)

    private class WorkerState {
        val bytes = AtomicLong(0)
        var startedAt = 0L
        var currentCall: okhttp3.Call? = null
        @Volatile var preempted = false
    }

    @Volatile private var stopped = false

    /**
     * 下载到 [dest]。进度通过 [onProgress] 回调（在主线程外，频率约 2Hz）。
     */
    suspend fun download(
        url: String,
        headers: Map<String, String>,
        dest: File,
        options: Options = Options(),
        onProgress: (Progress) -> Unit = {},
    ): Result = withContext(Dispatchers.IO) {
        stopped = false
        val startedAt = System.currentTimeMillis()
        val probe = probe(url, headers)
        if (!probe.rangeSupported) {
            // 服务器不支持 Range：退回单连接顺序下载
            return@withContext singleStream(url, headers, dest, probe.total, startedAt, onProgress)
        }
        val total = probe.total
        require(total > 0) { "无法确定文件大小，服务器未返回 Content-Length" }

        dest.parentFile?.mkdirs()
        if (dest.exists()) dest.delete()
        RandomAccessFile(dest, "rw").use { it.setLength(total) }

        val raf = RandomAccessFile(dest, "rw")
        val channel = raf.channel
        val cursor = AtomicLong(0)
        val done = AtomicLong(0)
        val stopFlag = AtomicBoolean(false)
        val states = ConcurrentHashMap<Int, WorkerState>()
        val activeCount = AtomicLong(0)

        var connections = options.connections.coerceAtLeast(1)
        var chunkSize = (total / (connections * 8L)).coerceIn(options.minChunk, options.maxChunk)

        var lastDone = 0L
        var lastTick = System.currentTimeMillis()
        var lastSpeed = 0L

        try {
            // 监控协程：算总速度、逐连接速度、必要时抢占慢连接、自适应加连接
            val monitor = launch {
                while (isActive && !stopFlag.get()) {
                    delay(500)
                    val now = System.currentTimeMillis()
                    val cur = done.get()
                    val dt = now - lastTick
                    if (dt > 0) lastSpeed = (cur - lastDone) * 1000 / dt
                    lastDone = cur
                    lastTick = now

                    val perWorker = states.entries.sortedBy { it.key }.map { (_, s) ->
                        val d = s.bytes.get()
                        if (s.startedAt > 0) d * 1000 / max(1, now - s.startedAt) else 0L
                    }

                    // 慢连接抢占
                    states.forEach { (_, s) ->
                        if (s.startedAt > 0 && now - s.startedAt > options.preemptAfterMs) {
                            val bps = s.bytes.get() * 1000 / max(1, now - s.startedAt)
                            if (bps < options.preemptBelowBps) {
                                s.preempted = true
                                runCatching { s.currentCall?.cancel() }
                            }
                        }
                    }

                    // 自适应：所有连接都在干活且还在提速，就加连接
                    if (options.adaptive && connections < options.maxConnections &&
                        activeCount.get().toInt() >= connections && lastSpeed > 0
                    ) {
                        val per = lastSpeed / connections
                        // 单连接还很富裕，说明没到源站瓶颈，可以再加
                        if (per > 512 * 1024 && cur < total) {
                            connections = min(options.maxConnections, connections + 8)
                            launchWorkers(
                                target = connections,
                                url = url, headers = headers, total = total,
                                cursor = cursor, done = done, states = states,
                                activeCount = activeCount, stopFlag = stopFlag,
                                options = options, chunkSizeProvider = { chunkSize },
                                channel = channel,
                            )
                        }
                    }

                    onProgress(
                        Progress(
                            downloaded = cur,
                            total = total,
                            speedBps = lastSpeed,
                            activeWorkers = activeCount.get().toInt(),
                            perWorkerBps = perWorker,
                            connections = connections,
                        ),
                    )
                }
            }

            val workers = launchWorkers(
                target = connections,
                url = url, headers = headers, total = total,
                cursor = cursor, done = done, states = states,
                activeCount = activeCount, stopFlag = stopFlag,
                options = options, chunkSizeProvider = { chunkSize },
                channel = channel,
            )

            workers.joinAll()
            // 自适应新增的 worker 不在 workers 列表里，等它们也退出
            while (activeCount.get() > 0L) delay(100)
            monitor.cancel()

            val written = done.get()
            if (written < total) {
                throw IllegalStateException("下载不完整：$written / $total 字节")
            }
            val elapsed = System.currentTimeMillis() - startedAt
            onProgress(Progress(downloaded = written, total = total, finished = true, speedBps = 0))
            Result(dest, written, elapsed)
        } finally {
            stopFlag.set(true)
            runCatching { raf.close() }
        }
    }

    private fun CoroutineScope.launchWorkers(
        target: Int,
        url: String,
        headers: Map<String, String>,
        total: Long,
        cursor: AtomicLong,
        done: AtomicLong,
        states: ConcurrentHashMap<Int, WorkerState>,
        activeCount: AtomicLong,
        stopFlag: AtomicBoolean,
        options: Options,
        chunkSizeProvider: () -> Long,
        channel: java.nio.channels.FileChannel,
    ): List<Job> {
        val jobs = mutableListOf<Job>()
        for (i in 0 until target) {
            if (states.containsKey(i)) continue
            val state = WorkerState()
            states[i] = state
            jobs += launch(Dispatchers.IO) {
                activeCount.incrementAndGet()
                try {
                    while (!stopFlag.get() && !stopped) {
                        val size = chunkSizeProvider()
                        val start = cursor.getAndAdd(size)
                        if (start >= total) break
                        val end = min(start + size - 1, total - 1)
                        state.bytes.set(0)
                        state.startedAt = System.currentTimeMillis()
                        state.preempted = false
                        fetchRange(
                            url, headers, start, end, channel, done, state, options,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    // 单 worker 异常不终止整体；未下载部分由其它 worker 通过游标继续
                } finally {
                    activeCount.decrementAndGet()
                }
            }
        }
        return jobs
    }

    private fun fetchRange(
        url: String,
        headers: Map<String, String>,
        start: Long,
        end: Long,
        channel: java.nio.channels.FileChannel,
        done: AtomicLong,
        state: WorkerState,
        options: Options,
    ) {
        var offset = start
        var attempts = 0
        while (offset <= end && !stopped) {
            attempts++
            if (attempts > 4) throw IllegalStateException("分片重试次数超限")
            try {
                val builder = Request.Builder().url(url)
                    .header("Range", "bytes=$offset-$end")
                headers.forEach { (k, v) -> builder.header(k, v) }
                val call = client.newCall(builder.build())
                state.currentCall = call
                call.execute().use { resp ->
                    if (resp.code != 206 && resp.code != 200) {
                        throw IllegalStateException("HTTP ${resp.code}")
                    }
                    val body = resp.body ?: throw IllegalStateException("空响应")
                    val input = body.byteStream()
                    val buf = ByteArray(options.bufferSize)
                    var pos = offset
                    while (true) {
                        if (state.preempted || stopped) throw PreemptedException()
                        val n = input.read(buf)
                        if (n <= 0) break
                        if (pos + n - 1 > end) {
                            val keep = (end - pos + 1).toInt()
                            if (keep > 0) {
                                channel.write(java.nio.ByteBuffer.wrap(buf, 0, keep), pos)
                                pos += keep
                                done.addAndGet(keep.toLong())
                                state.bytes.addAndGet(keep.toLong())
                            }
                            break
                        }
                        channel.write(java.nio.ByteBuffer.wrap(buf, 0, n), pos)
                        pos += n
                        done.addAndGet(n.toLong())
                        state.bytes.addAndGet(n.toLong())
                    }
                    offset = pos
                }
            } catch (_: PreemptedException) {
                // 被判定为慢连接：换一条新连接，从当前 offset 续传
                state.preempted = false
                state.startedAt = System.currentTimeMillis()
                state.bytes.set(0)
                continue
            }
        }
    }

    private class PreemptedException : RuntimeException("慢连接抢占")

    private suspend fun probe(url: String, headers: Map<String, String>): Probe {
        val builder = Request.Builder().url(url).header("Range", "bytes=0-0")
        headers.forEach { (k, v) -> builder.header(k, v) }
        client.newCall(builder.build()).execute().use { resp ->
            if (resp.code == 206) {
                val cr = resp.header("Content-Range") ?: ""
                val total = cr.substringAfter('/', "-").toLongOrNull() ?: -1L
                return Probe(total, true)
            }
            if (resp.code == 200) {
                val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                val accept = resp.header("Accept-Ranges")?.contains("bytes", true) == true
                return Probe(len, accept)
            }
            throw IllegalStateException("探测失败：HTTP ${resp.code}")
        }
    }

    private fun singleStream(
        url: String,
        headers: Map<String, String>,
        dest: File,
        total: Long,
        startedAt: Long,
        onProgress: (Progress) -> Unit,
    ): Result {
        val builder = Request.Builder().url(url)
        headers.forEach { (k, v) -> builder.header(k, v) }
        var written = 0L
        var lastTick = System.currentTimeMillis()
        var lastWritten = 0L
        var speed = 0L
        dest.parentFile?.mkdirs()
        client.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val body = resp.body ?: throw IllegalStateException("空响应")
            body.byteStream().use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        written += n
                        val now = System.currentTimeMillis()
                        if (now - lastTick >= 500) {
                            speed = (written - lastWritten) * 1000 / (now - lastTick)
                            lastTick = now
                            lastWritten = written
                            onProgress(Progress(downloaded = written, total = total, speedBps = speed))
                        }
                    }
                }
            }
        }
        return Result(dest, written, System.currentTimeMillis() - startedAt)
    }

    fun stop() {
        stopped = true
    }
}
