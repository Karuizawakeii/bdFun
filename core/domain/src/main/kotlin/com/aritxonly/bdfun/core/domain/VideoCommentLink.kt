package com.aritxonly.bdfun.core.domain

/**
 * 视频链接里的评论定位。
 *
 * 分享评论的网页链接形如
 * `https://www.bilibili.com/video/BV1XH21zmEMi?comment_on=1&comment_root_id=328616933920#reply328616933920`：
 * `comment_root_id` 是根评论 rpid，`comment_secondary_id` 是楼中楼里被回复的那条回复，
 * `#reply<rpid>` 是分享时所在的那条评论（根评论或楼中楼回复）。
 * 只带 `#reply<rpid>` 的老链接按它同时作为根评论尽量定位。
 */
data class VideoCommentLink(val rootRpid: Long, val targetRpid: Long)

private val commentRootParam = Regex("(?i)[?&]comment_root_id=(\\d+)")
private val commentSecondaryParam = Regex("(?i)[?&]comment_secondary_id=(\\d+)")
private val replyFragment = Regex("(?i)#reply(\\d+)")

/** 从视频/分享文本中提取评论定位参数；没有评论参数返回 null。 */
fun videoCommentLink(text: String): VideoCommentLink? {
    val root = commentRootParam.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }
    val secondary = commentSecondaryParam.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }
    val fragment = replyFragment.find(text)?.groupValues?.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }
    if (root == null && secondary == null && fragment == null) return null
    val resolvedRoot = root ?: secondary ?: fragment ?: return null
    val resolvedTarget = secondary ?: fragment ?: resolvedRoot
    return VideoCommentLink(resolvedRoot, resolvedTarget)
}

/**
 * 生成定位到某条评论的分享链接（与 B 站官方「复制评论链接」格式一致）：
 * - 主评论：`video/BV...#?comment_on=1&comment_root_id=<rpid>#reply<rpid>`
 * - 楼中楼回复：`comment_root_id=<根评论 rpid>&comment_secondary_id=<回复 rpid>#reply<回复 rpid>`
 *
 * [rootRpid] 传评论自身的 root 字段（主评论为 0 或自身 rpid 时按主评论处理）。
 */
fun videoCommentShareUrl(bvid: String, rpid: Long, rootRpid: Long = 0L): String {
    val root = rootRpid.takeIf { it > 0L && it != rpid } ?: rpid
    val secondary = if (root != rpid) "&comment_secondary_id=$rpid" else ""
    return "https://www.bilibili.com/video/$bvid?comment_on=1&comment_root_id=$root$secondary#reply$rpid"
}
