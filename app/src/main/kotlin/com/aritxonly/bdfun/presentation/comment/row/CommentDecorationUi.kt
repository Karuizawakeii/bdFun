package com.aritxonly.bdfun.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 评论区装扮尺寸，数值对齐 PiliPlus 的 PendantAvatar 与评论背景卡：
 * 头像框按头像的 1.75 倍居中绘制并让头像缩小 6dp；评论背景卡高度 38dp、原图 972x162（6:1）。
 */
internal object CommentDecorationMetrics {
    val AvatarSize = 32.dp
    val PendantAvatarSize = 26.dp
    /** 评论区头像右下角认证/大会员角标（PiliPlus 头像尺寸 34 时为 14dp）。 */
    val BadgeSize = 13.dp
    const val PendantScale = 1.75f
    val PendantSize: Dp get() = PendantAvatarSize * PendantScale
    const val CardAspect = 6f
    val CardHeight = 38.dp
    val CardWidth: Dp get() = CardHeight * CardAspect

    /** 有背景卡时为昵称/时间预留的右侧空间（PiliPlus 为 right: 80）。 */
    val CardEndReserve = 80.dp

    /** 编号字号：与 PiliPlus 一致为 8sp。 */
    val LabelFontSize = androidx.compose.ui.unit.TextUnit(8f, androidx.compose.ui.unit.TextUnitType.Sp)

    /** 编号行高：数字字体的天然行高（ascender 859 + descender 199）/ 1000。 */
    const val LabelLineHeightScale = 1.06f
}

/** 接口没有给出编号颜色时使用的默认灰蓝色，取自官方与 PiliPlus 的卡片编号配色。 */
internal const val DecorationLabelFallbackArgb: Int = 0xFFBDC4CC.toInt()

/**
 * 解析背景卡编号颜色。接口给的是 "#RRGGBB"（如 "#B397FF"）；
 * 格式不合法或为空时返回 null，由调用方回退到默认配色。
 */
internal fun parseDecorationColor(raw: String): Color? =
    parseDecorationColorArgb(raw)?.let { Color(it) }

internal fun parseDecorationColorArgb(raw: String): Int? {
    val hex = raw.trim().removePrefix("#")
    if (hex.length != 6) return null
    val rgb = hex.toLongOrNull(16) ?: return null
    return (0xFF000000L or rgb).toInt()
}

/** 编号的底色：接口色优先，缺失或非法时用官方同款灰蓝。 */
internal fun decorationLabelBaseColor(raw: String): Int =
    parseDecorationColorArgb(raw) ?: DecorationLabelFallbackArgb

/**
 * 编号的纵向渐变色（顶部、底部）。
 * 官方与 PiliPlus 编号都带轻微高光：顶部提亮、底部略压暗，再保留接口给的色相。
 */
internal fun decorationLabelGradient(baseArgb: Int): IntArray =
    intArrayOf(
        blendArgb(baseArgb, 0xFFFFFFFF.toInt(), 0.16f),
        blendArgb(baseArgb, 0xFF000000.toInt(), 0.10f),
    )

private fun blendArgb(base: Int, tint: Int, fraction: Float): Int {
    val inv = 1f - fraction
    val a = (base ushr 24) and 0xFF
    val r = (((base ushr 16) and 0xFF) * inv + ((tint ushr 16) and 0xFF) * fraction).toInt().coerceIn(0, 255)
    val g = (((base ushr 8) and 0xFF) * inv + ((tint ushr 8) and 0xFF) * fraction).toInt().coerceIn(0, 255)
    val b = ((base and 0xFF) * inv + (tint and 0xFF) * fraction).toInt().coerceIn(0, 255)
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}
