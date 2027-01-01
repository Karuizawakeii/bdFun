package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import coil.compose.AsyncImage
import com.aritxonly.bdfun.R
import com.aritxonly.bdfun.core.model.comment.CommentDecoration

/** 评论卡片编号字体：与 PiliPlus 相同的内置数字字体（仅含数字、`.`、`C`、`D`、`N`、`O`）。 */
internal val DecorationNumberFontFamily = FontFamily(Font(R.font.digital_id_num))

/**
 * 评论背景卡：靠评论头部右侧显示装扮图（972x162、透明底），
 * 两行粉丝编号（前缀 + 编号）叠在画布右侧并贴右对齐，与评论内容右边缘对齐；
 * 编号使用内置数字字体（与 PiliPlus/官方一致）、顶部提亮底部压暗的轻微纵向渐变，
 * 两行左对齐整组靠右。颜色取接口给的 fan.color，缺失时回退官方灰蓝。
 */
@Composable
internal fun CommentRowCard(decoration: CommentDecoration, modifier: Modifier = Modifier) {
    val label = decoration.cardLabel
    Box(
        modifier = modifier
            .height(CommentDecorationMetrics.CardHeight)
            .aspectRatio(CommentDecorationMetrics.CardAspect, matchHeightConstraintsFirst = true),
        contentAlignment = Alignment.CenterEnd,
    ) {
        AsyncImage(
            model = rememberImageRequest(decoration.cardImage),
            contentDescription = decoration.cardName.takeIf { it.isNotBlank() } ?: "评论背景",
            contentScale = ContentScale.Fit,
            modifier = Modifier.matchParentSize(),
        )
        if (label.isNotBlank()) {
            val gradient = decorationLabelGradient(decorationLabelBaseColor(decoration.cardNumberColor))
            val fontSize = CommentDecorationMetrics.LabelFontSize
            Text(
                text = label,
                style = TextStyle(
                    brush = Brush.verticalGradient(listOf(Color(gradient[0]), Color(gradient[1]))),
                    fontSize = fontSize,
                    lineHeight = fontSize * CommentDecorationMetrics.LabelLineHeightScale,
                    fontFamily = DecorationNumberFontFamily,
                    textAlign = TextAlign.Start,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
            )
        }
    }
}
