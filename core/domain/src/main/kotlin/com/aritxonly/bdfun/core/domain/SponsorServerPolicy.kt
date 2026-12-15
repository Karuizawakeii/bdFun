package com.aritxonly.bdfun.core.domain

import java.net.URI

/**
 * 空降助手官方节点兜底。
 *
 * 顺序参考 BilibiliSponsorBlock/plugin 的官方节点表
 * `https://nkbe.top/bilisponsorblock/servers.v4.json`：
 * 新主节点优先，旧 `bsb.prts.cc` 只作为兜底。
 */
val SponsorBlockServers = listOf(
    "https://bsb.mugendaimewtype.com",
    "https://bsb.nkbe.top",
    "https://bsb.nekoha149.dpdns.org",
    "https://bsb.958008.xyz",
    "https://bsb.prts.cc",
)

/** 自定义服务器优先，官方节点继续兜底，避免自定义节点失效后功能整体不可用。 */
fun sponsorServerCandidates(custom: String): List<String> {
    val normalized = custom.trim().trimEnd('/')
    return buildList {
        if (normalized.isNotEmpty()) add(normalized)
        addAll(SponsorBlockServers)
    }.distinct()
}

/**
 * 校验并规范化用户输入的服务器地址。
 *
 * 空串表示恢复官方节点；只接受 http/https、带 host、且不带 query/fragment 的地址。
 * 非法输入返回 null，调用方应提示用户而不是静默保存。
 */
fun normalizeSponsorServer(input: String): String? {
    val trimmed = input.trim().trimEnd('/')
    if (trimmed.isEmpty()) return ""
    if (trimmed.any { it.isWhitespace() }) return null
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme != "http" && scheme != "https") return null
    if (uri.host.isNullOrBlank()) return null
    if (uri.rawQuery != null || uri.rawFragment != null) return null
    return trimmed
}
