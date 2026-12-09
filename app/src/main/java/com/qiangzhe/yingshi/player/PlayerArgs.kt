package com.qiangzhe.yingshi.player

import android.content.Context
import android.content.Intent
import com.qiangzhe.yingshi.model.VodItem

/** 播放器需要的全部参数；剧集列表整包带过去，方便在播放器里换集。 */
data class PlayerArgs(
    val siteKey: String,
    val vodId: String,
    val title: String,
    val pic: String,
    val remarks: String,
    val siteName: String,
    val flag: String,
    val episodeIndex: Int,
    val episodeNames: List<String>,
    val episodeUrls: List<String>,
    val startPositionMs: Long = 0L,
) {
    val episodeName: String get() = episodeNames.getOrNull(episodeIndex).orEmpty()
    val episodeUrl: String get() = episodeUrls.getOrNull(episodeIndex).orEmpty()

    fun withEpisode(index: Int) = copy(episodeIndex = index, startPositionMs = 0L)

    fun toIntent(context: Context): Intent = Intent(context, PlayerActivity::class.java).apply {
        putExtra(EXTRA_SITE_KEY, siteKey)
        putExtra(EXTRA_VOD_ID, vodId)
        putExtra(EXTRA_TITLE, title)
        putExtra(EXTRA_PIC, pic)
        putExtra(EXTRA_REMARKS, remarks)
        putExtra(EXTRA_SITE_NAME, siteName)
        putExtra(EXTRA_FLAG, flag)
        putExtra(EXTRA_EPISODE_INDEX, episodeIndex)
        putStringArrayListExtra(EXTRA_EPISODE_NAMES, ArrayList(episodeNames))
        putStringArrayListExtra(EXTRA_EPISODE_URLS, ArrayList(episodeUrls))
        putExtra(EXTRA_START_POSITION, startPositionMs)
    }

    companion object {
        private const val EXTRA_SITE_KEY = "siteKey"
        private const val EXTRA_VOD_ID = "vodId"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_PIC = "pic"
        private const val EXTRA_REMARKS = "remarks"
        private const val EXTRA_SITE_NAME = "siteName"
        private const val EXTRA_FLAG = "flag"
        private const val EXTRA_EPISODE_INDEX = "episodeIndex"
        private const val EXTRA_EPISODE_NAMES = "episodeNames"
        private const val EXTRA_EPISODE_URLS = "episodeUrls"
        private const val EXTRA_START_POSITION = "startPosition"

        fun from(intent: Intent): PlayerArgs = PlayerArgs(
            siteKey = intent.getStringExtra(EXTRA_SITE_KEY).orEmpty(),
            vodId = intent.getStringExtra(EXTRA_VOD_ID).orEmpty(),
            title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
            pic = intent.getStringExtra(EXTRA_PIC).orEmpty(),
            remarks = intent.getStringExtra(EXTRA_REMARKS).orEmpty(),
            siteName = intent.getStringExtra(EXTRA_SITE_NAME).orEmpty(),
            flag = intent.getStringExtra(EXTRA_FLAG).orEmpty(),
            episodeIndex = intent.getIntExtra(EXTRA_EPISODE_INDEX, 0),
            episodeNames = intent.getStringArrayListExtra(EXTRA_EPISODE_NAMES).orEmpty(),
            episodeUrls = intent.getStringArrayListExtra(EXTRA_EPISODE_URLS).orEmpty(),
            startPositionMs = intent.getLongExtra(EXTRA_START_POSITION, 0L),
        )

        fun of(vod: VodItem, sourceIndex: Int, episodeIndex: Int, startPositionMs: Long): PlayerArgs {
            val source = vod.sources.getOrNull(sourceIndex)
            return PlayerArgs(
                siteKey = vod.siteKey,
                vodId = vod.id,
                title = vod.name,
                pic = vod.pic,
                remarks = vod.remarks,
                siteName = vod.siteName,
                flag = source?.flag.orEmpty(),
                episodeIndex = episodeIndex,
                episodeNames = source?.episodes?.map { it.name }.orEmpty(),
                episodeUrls = source?.episodes?.map { it.url }.orEmpty(),
                startPositionMs = startPositionMs,
            )
        }
    }
}
