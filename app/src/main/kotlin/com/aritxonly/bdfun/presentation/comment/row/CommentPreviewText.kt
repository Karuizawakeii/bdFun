package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.navigateToSpace
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.comment.CommentItem
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val ReplyMentionPrefix = Regex("^回复\\s*@")

/** 少于这个长度不可能超过两行，直接跳过测量。 */
private const val PreviewMeasureThreshold = 48

private data class PreviewMessage(val text: String, val replyPrefix: Boolean)

/** B 站给楼中楼回复自动拼「 回复 @某人 :」，折叠预览里读成一句话「某某 回复 @某人：…」。 */
private fun previewMessage(raw: String): PreviewMessage {
    val trimmed = raw.trimStart()
    val replyPrefix = trimmed.startsWith("回复 @") || trimmed.startsWith("回复@")
    return PreviewMessage(
        text = if (replyPrefix) " " + trimmed.replaceFirst(ReplyMentionPrefix, "回复 @") else raw,
        replyPrefix = replyPrefix,
    )
}

@Composable
internal fun androidx.compose.foundation.layout.RowScope.CommentPreviewText(
    reply: CommentItem, liked: Boolean, likeCount: Int, actions: CommentPreviewActions,
) {
    val colors = MiuixTheme.colorScheme
    val preview = remember(reply.message) { previewMessage(reply.message) }
    val replyPrefix = preview.replyPrefix
    val style = TextStyle(
        fontSize = CommentTypography.previewBodySize,
        lineHeight = CommentTypography.previewLineHeight,
        fontWeight = FontWeight.Normal,
    )
    val trailingWidth = if (likeCount > 0) 56.sp else 26.sp
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // 正文最多两行：超出时按实际宽度量出能放下的字数，自己补省略号。
    // 不能只交给 maxLines，否则行内尾随的点赞会被省略号一起裁掉。
    BoxWithConstraints(Modifier.weight(1f)) {
        val widthPx = with(density) { maxWidth.roundToPx() }
        // 留白给点赞，再多留一个字宽：表情行内内容比文字宽度难精确量，宁可早一点截。
        val reservePx = with(density) { trailingWidth.toDp().roundToPx() + 14.sp.toPx().toInt() }
        val shownMessage = remember(preview.text, reply.uname, widthPx, reservePx) {
            previewTruncatedMessage(preview.text, reply.uname, measurer, style, widthPx, reservePx, density)
        }
        PreviewRichText(reply, shownMessage, replyPrefix, liked, likeCount, trailingWidth, colors, actions)
    }
}

@Composable
private fun PreviewRichText(
    reply: CommentItem, message: String, replyPrefix: Boolean, liked: Boolean, likeCount: Int,
    trailingWidth: TextUnit, colors: Colors, actions: CommentPreviewActions,
) {
    val context = LocalContext.current
    EmoteText(
        content = EmoteTextContent(
            text = message,
            prefix = reply.uname,
            extraEmotes = reply.emotes,
            mentions = remember(reply.mentions) { reply.mentions.associate { it.name to it.mid } },
            // 被 @ 的人是大会员时，引用目标用主题色（和大会员名字一致），不要灰/黑。
            vipMentions = remember(reply.mentions) { reply.mentions.filter { it.isVip }.map { it.name }.toSet() },
        ),
        style = EmoteTextStyle(
            color = colors.onBackground,
            maxLines = 2,
            // 折叠回复的用户名：大会员保持主题色，普通用户和主评论区用户名同一个灰色。
            prefixColor = if (reply.isVip) colors.primary else colors.onBackgroundVariant,
            fontSize = CommentTypography.previewBodySize,
            lineHeight = CommentTypography.previewLineHeight,
            prefixFontSize = CommentTypography.previewNameSize,
            fontWeight = FontWeight.Normal,
            // 评论区不再用「我的」页那支蓝：普通 @ 跟随用户名灰，大会员 @ 用主题色。
            mentionColor = colors.onBackgroundVariant,
            // 只有正文确实是「 回复 @某人 :」时，开头的 @ 才是引用目标；直接回复楼主的正文不算。
            replyTargetMentionColor = if (replyPrefix) colors.onBackgroundVariant else null,
            vipMentionColor = colors.primary,
            trailingWidth = trailingWidth,
        ),
        modifier = Modifier.fillMaxWidth(),
        decorations = EmoteTextDecorations(
            prefixColon = !replyPrefix,
            prefixBadge = if (reply.isUp) {
                { UpBadge() }
            } else {
                null
            },
            // 点赞仍然跟在最后一个字后面；上面的截断会保证它落在第二行里。
            trailingContent = {
                CommentPreviewLike(liked, likeCount) { actions.onPreviewLike(reply) }
            },
            // 折叠预览里作者名也是入口：点名字直接进主页，和主评论行一致。
            onPrefixClick = if (reply.mid > 0L) {
                { navigateToSpace(context, reply.mid) }
            } else {
                null
            },
        ),
        onMentionClick = { mid ->
            if (mid > 0L) {
                navigateToSpace(context, mid)
            }
        },
        onSeek = actions.onSeek,
    )
}

/**
 * 两行内能放下的正文：用和正文同一份字体度量二分出最多字数，末尾补「…」。
 * 点赞按钮仍由 [EmoteTextDecorations.trailingContent] 跟在省略号后面。
 */
private fun previewTruncatedMessage(
    message: String, prefix: String, measurer: TextMeasurer, style: TextStyle,
    widthPx: Int, reservePx: Int, density: androidx.compose.ui.unit.Density,
): String {
    if (message.length < PreviewMeasureThreshold) return message
    val available = (widthPx - reservePx).coerceAtLeast(1)
    fun fits(count: Int): Boolean {
        val text = AnnotatedString(prefix + "：" + message.take(count) + "…")
        val result = measurer.measure(
            text = text, style = style, maxLines = 2,
            constraints = Constraints(maxWidth = available), density = density,
        )
        return !result.hasVisualOverflow
    }
    if (fits(message.length)) return message
    var low = 0
    var high = message.length
    while (low < high) {
        val mid = (low + high + 1) / 2
        if (fits(mid)) low = mid else high = mid - 1
    }
    return message.take(low) + "…"
}
