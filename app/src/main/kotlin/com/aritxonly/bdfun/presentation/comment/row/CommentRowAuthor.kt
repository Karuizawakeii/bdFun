package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.navigateToSpace
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.comment.CommentFansMedal
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun CommentRowAuthor(item: CommentItem) {
    val colors = MiuixTheme.colorScheme
    val context = LocalContext.current
    val showFansMedal = LocalSettingsBindings.current.showFansMedal
    val medal = item.fansMedal?.takeIf { showFansMedal && !item.isUp && it.hasMedal }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = item.uname,
            color = if (item.isVip) colors.primary else colors.onBackgroundVariant,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            style = androidx.compose.ui.text.TextStyle(
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                    alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Top,
                    trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.FirstLineTop,
                ),
            ),
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f, fill = false)
                .clickable(
                    interactionSource = null,
                    indication = null,
                ) {
                    if (item.mid > 0L) {
                        navigateToSpace(context, item.mid)
                    }
                },
        )
        if (item.isUp) {
            Spacer(Modifier.width(4.dp))
            UpBadge()
        }
        if (item.contractDesc.isNotBlank() &&
            com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings.current.showContractBadge
        ) {
            Spacer(Modifier.width(4.dp))
            RoleBadge(item.contractDesc)
        }
        Spacer(Modifier.width(4.dp))
        Image(
            painter = androidx.compose.ui.res.painterResource(
                id = when (item.level.coerceIn(1, 6)) {
                    1 -> com.aritxonly.bdfun.R.drawable.bili_lv1
                    2 -> com.aritxonly.bdfun.R.drawable.bili_lv2
                    3 -> com.aritxonly.bdfun.R.drawable.bili_lv3
                    4 -> com.aritxonly.bdfun.R.drawable.bili_lv4
                    5 -> com.aritxonly.bdfun.R.drawable.bili_lv5
                    else -> com.aritxonly.bdfun.R.drawable.bili_lv6
                },
            ),
            contentDescription = null,
            modifier = Modifier.size(width = 22.dp, height = 10.dp),
        )
        if (medal != null) {
            Spacer(Modifier.width(4.dp))
            CommentFansMedalChip(medal)
        }
    }
}

/**
 * 评论区粉丝勋章：底色取 medal_color、文字取 medal_color_name，
 * 字号 10sp、左右 6dp / 上下 1.5dp 内边距、圆角贴合 PiliPlus 的 MedalWidget。
 */
@Composable
internal fun CommentFansMedalChip(medal: CommentFansMedal) {
    val colors = MiuixTheme.colorScheme
    val background = medal.color.takeIf { it != 0 }?.let(::Color) ?: colors.primary
    val foreground = medal.nameColor.takeIf { it != 0 }?.let(::Color) ?: Color.White
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .padding(horizontal = 6.dp, vertical = 1.5.dp),
    ) {
        Text(
            text = buildAnnotatedString {
                append(medal.name)
                append(" ")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(medal.level.toString()) }
            },
            color = foreground,
            fontSize = 10.sp,
            lineHeight = 10.sp,
            maxLines = 1,
        )
    }
}
