package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings
import com.aritxonly.teakui.navigation.TeakMorphMenuState

@Composable
internal fun CommentRowBody(
    item: CommentItem, disliked: Boolean, liked: Boolean, like: Int,
    bounds: CardBoundsHolder, actions: CommentRowActions,
    menuState: TeakMorphMenuState,
) {
    val showDecoration = LocalSettingsBindings.current.showDecoration
    val card = item.decoration.takeIf { showDecoration && it.hasCard }
    Row {
        CommentRowAvatar(item)
        Spacer(Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            // 头像右侧的头部：昵称、时间/IP；有评论背景卡时卡片靠右上角叠放，
            // 昵称与时间在右侧预留 80dp，正文仍在头部下方占满整列（与旧版一致）。
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = if (card != null) CommentDecorationMetrics.CardEndReserve else 0.dp),
                ) {
                    CommentRowAuthor(item)
                    // 时间与归属地放在昵称下方，正文仍和昵称同一列、从头像右侧开始。
                    Spacer(Modifier.height(2.dp))
                    CommentRowMetadata(item)
                }
                if (card != null) {
                    CommentRowCard(card, modifier = Modifier.align(Alignment.TopEnd))
                }
            }
            Spacer(Modifier.height(4.dp))
            CommentRowMessage(item, actions.onSeek)
            Spacer(Modifier.height(6.dp))
            CommentRowFooter(item, disliked, liked, like, bounds, actions, menuState)

            ReplyBlock(item, CommentPreviewActions(actions.onOpenReplies, actions.onReplyToReply,
                actions.onLongPressReply, actions.onPreviewLike, actions.onSeek,
                actions.repliesCollapsed))
        }
    }
}
