package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.sponsorServerCandidates
import com.aritxonly.bdfun.core.model.video.SponsorSegment
import com.aritxonly.bdfun.infra.bili.mapper.mapSponsorSegments
import java.net.URLEncoder

/**
 * 空降助手：依次尝试自定义/官方节点，返回第一个成功响应解析出的片段。
 *
 * 返回 null 表示所有节点都不可用，调用方不能把这个结果当成“该视频没有片段”缓存；
 * 服务端明确返回空数组时才返回空列表。
 */
internal suspend fun loadSponsorSegments(
    bvid: String,
    cid: Long,
    customServer: String = "",
    fetch: suspend (url: String) -> String?,
): List<SponsorSegment>? {
    for (base in sponsorServerCandidates(customServer)) {
        val text = fetch(buildSponsorSegmentsUrl(base, bvid, cid)) ?: continue
        // 单个节点返回坏 JSON 时继续试下一个，不让一个镜像拖垮整个功能。
        val segments = runCatching { mapSponsorSegments(text, cid) }.getOrNull() ?: continue
        return segments
    }
    return null
}

internal fun buildSponsorSegmentsUrl(base: String, bvid: String, cid: Long): String {
    val video = URLEncoder.encode(bvid, Charsets.UTF_8.name())
    return "${base.trimEnd('/')}/api/skipSegments?videoID=$video&cid=$cid&actionType=skip"
}
