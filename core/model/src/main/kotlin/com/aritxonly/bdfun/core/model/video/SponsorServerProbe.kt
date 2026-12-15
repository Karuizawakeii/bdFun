package com.aritxonly.bdfun.core.model.video

/** 空降助手节点健康检查结果；[latencyMs] 只在 [online] 为 true 时有意义。 */
data class SponsorServerProbe(
    val url: String,
    val online: Boolean,
    val latencyMs: Long?,
)
