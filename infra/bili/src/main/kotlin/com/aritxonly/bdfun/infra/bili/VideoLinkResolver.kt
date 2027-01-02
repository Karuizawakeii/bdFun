package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.VideoCommentLink
import com.aritxonly.bdfun.core.domain.directVideoAid
import com.aritxonly.bdfun.core.domain.directVideoBvid
import com.aritxonly.bdfun.core.domain.normalizedShortVideoUrl
import com.aritxonly.bdfun.core.domain.videoCommentLink
import java.net.HttpURLConnection
import java.net.URL

/** 外部链接解析结果：BV 号 + 链接里可选的评论定位参数。 */
data class ResolvedVideoLink(val bvid: String, val comment: VideoCommentLink? = null)

/**
 * 外部链接/剪贴板解析：BV、av 与短链（b23.tv / bili2233.cn）都走这里。
 * 短链最多跟 4 跳，超时 5 秒，失败静默返回 null（沿用原外部入口的边界）。
 * 评论定位参数（comment_root_id / comment_secondary_id / #reply）在直达链接与短链落地链接上都会提取。
 */
fun resolveVideoLinkDetails(
    text: String,
    open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
): ResolvedVideoLink? {
    directVideoBvid(text)?.let { return ResolvedVideoLink(it, videoCommentLink(text)) }
    directVideoAid(text)?.let { return ResolvedVideoLink(biliAidToBvid(it), videoCommentLink(text)) }
    val short = normalizedShortVideoUrl(text) ?: return null
    return runCatching {
        var url = URL(short)
        repeat(4) {
            val conn = open(url).apply {
                instanceFollowRedirects = false
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            conn.connect()
            val location = conn.getHeaderField("Location")
            conn.disconnect()
            if (location.isNullOrBlank()) return@repeat
            url = URL(url, location)
            val landed = url.toString()
            directVideoBvid(landed)?.let { return ResolvedVideoLink(it, videoCommentLink(landed)) }
            directVideoAid(landed)?.let { return ResolvedVideoLink(biliAidToBvid(it), videoCommentLink(landed)) }
        }
        null
    }.getOrNull()
}

fun resolveVideoLink(text: String, open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }): String? =
    resolveVideoLinkDetails(text, open)?.bvid
