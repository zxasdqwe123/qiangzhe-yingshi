package com.qiangzhe.yingshi.data

import android.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * TVBox 加密配置解密。
 *
 * 市面上大多数流行接口都是加密的，格式如下（全部是 hex 字符串）：
 *
 *   "2423" + key + "2324" + 密文 + iv(26 hex)
 *
 * 其中 "2423" 是 hex 的 `$#`，"2324" 是 hex 的 `#$`。
 * 把整串按 hex 转成字节再按 UTF-8 解释，就能看到 `$#<key>#$-<...>-<iv>` 这样的明文骨架，
 * 从里面取出 key 和 iv，再对中间那段做 AES/CBC/PKCS5 解密即得 JSON。
 *
 * 另有少数接口用 `<8位字母数字>**<base64>` 的形式，也一并处理。
 */
object ConfigDecoder {

    private val BASE64_PREFIX = Regex("^[A-Za-z0-9]{8}\\*\\*")

    /**
     * 把服务器返回的原始文本还原成可解析的 JSON 文本。
     * @throws IllegalArgumentException 内容明显不是配置时抛出，附带可读原因。
     */
    fun decode(raw: String): String {
        var data = raw.trim().removePrefix("\uFEFF")
        if (data.isEmpty()) throw IllegalArgumentException("服务器返回了空内容")

        // 明显是网页：给出可读原因，而不是让它去报 JSON 语法错误
        val head = data.take(200).lowercase()
        if (head.startsWith("<!doctype") || head.startsWith("<html") || head.contains("<head>")) {
            throw IllegalArgumentException(
                "这个地址返回的是网页，不是配置。请确认它是接口 JSON 地址（通常以 .json 结尾），而不是站点首页或导航页。",
            )
        }

        // <8位随机串>**<base64>
        val m = BASE64_PREFIX.find(data)
        if (m != null && m.range.last + 1 < data.length) {
            runCatching {
                data = String(Base64.decode(data.substring(m.range.last + 1), Base64.DEFAULT), Charsets.UTF_8)
            }
        }

        // 2423 加密
        if (data.startsWith("2423")) {
            data = runCatching { cbc(data.replace(Regex("\\s+"), "")) }
                .getOrElse {
                    throw IllegalArgumentException("加密配置解密失败：${it.message ?: "格式不符"}")
                }
        }
        return data
    }

    private fun cbc(data: String): String {
        val decoded = String(hex2byte(data), Charsets.UTF_8).lowercase()

        val keyStart = decoded.indexOf("\$#")
        val keyEnd = decoded.indexOf("#$")
        require(keyStart >= 0 && keyEnd > keyStart) { "缺少 \$# / #\$ 标记" }
        val key = padEnd(decoded.substring(keyStart + 2, keyEnd))
        val iv = padEnd(decoded.takeLast(13))

        val cipherStart = data.indexOf("2324")
        require(cipherStart >= 0) { "缺少密文起点" }
        val cipherHex = data.substring(cipherStart + 4, data.length - 26)
        require(cipherHex.length % 32 == 0) { "密文长度不是 16 字节的整数倍" }

        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES"),
            IvParameterSpec(iv.toByteArray(Charsets.UTF_8)),
        )
        return String(cipher.doFinal(hex2byte(cipherHex)), Charsets.UTF_8)
    }

    private fun padEnd(key: String): String =
        if (key.length >= 16) key.substring(0, 16) else key + "0".repeat(16 - key.length)

    private fun hex2byte(s: String): ByteArray {
        val clean = s.filter { !it.isWhitespace() }
        val out = ByteArray(clean.length / 2)
        for (i in out.indices) {
            out[i] = clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }
}
