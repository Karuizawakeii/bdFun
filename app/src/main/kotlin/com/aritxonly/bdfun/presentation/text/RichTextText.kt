package com.aritxonly.bdfun.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.ui.text.TextStyle
import com.aritxonly.bdfun.core.application.*

@Composable
internal fun PlainEmoteText(text: String, style: EmoteTextStyle, modifier: Modifier,
    overflow: androidx.compose.ui.text.style.TextOverflow, onTextLayout: (androidx.compose.ui.text.TextLayoutResult) -> Unit) {
    val color = style.color
    val fontSize = style.fontSize
    val lineHeight = style.lineHeight
    val fontWeight = style.fontWeight
    val maxLines = style.maxLines
    Text(
        text = text,
        color = color,
        style = TextStyle(
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = fontWeight,
        ),
        maxLines = maxLines,
        overflow = overflow,
        onTextLayout = onTextLayout,
        modifier = modifier,
    )
}

@Composable
internal fun AnnotatedEmoteText(annotated: AnnotatedString, inline: Map<String, InlineTextContent>, style: EmoteTextStyle, modifier: Modifier,
    overflow: androidx.compose.ui.text.style.TextOverflow, onTextLayout: (androidx.compose.ui.text.TextLayoutResult) -> Unit) {
    val color = style.color
    val fontSize = style.fontSize
    val lineHeight = style.lineHeight
    val fontWeight = style.fontWeight
    val maxLines = style.maxLines
    Text(
        text = annotated,
        inlineContent = inline,
        color = color,
        style = TextStyle(
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = fontWeight,
            lineHeightStyle = style.emoteLineHeightStyle,
        ),
        maxLines = maxLines,
        overflow = overflow,
        onTextLayout = onTextLayout,
        modifier = modifier,
    )
}

/**
 * `Mode.PerLine` 会逐行按自然高度计算：内联表情比行高更高时，只撑高含表情的那一行，
 * 没有表情的行仍沿用原来的行高（Minimum/Fixed 只看第一行，后续行有表情仍会重叠裁切）。
 */
internal val EmoteTextStyle.emoteLineHeightStyle: androidx.compose.ui.text.style.LineHeightStyle?
    get() = if (emoteExpandsLineHeight) EmoteExpandingLineHeightStyle else null

private val EmoteExpandingLineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
    alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Proportional,
    trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.None,
    mode = androidx.compose.ui.text.style.LineHeightStyle.Mode.PerLine,
)
