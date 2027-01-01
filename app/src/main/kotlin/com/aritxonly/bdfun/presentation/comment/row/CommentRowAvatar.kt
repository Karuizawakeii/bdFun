package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.navigateToSpace
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.comment.CommentItem

@Composable
internal fun CommentRowAvatar(item: CommentItem) {
    val context = LocalContext.current
    PendantAvatar(
        url = item.avatar,
        size = CommentDecorationMetrics.AvatarSize,
        pendantUrl = item.decoration.pendantImage,
        pendantName = item.decoration.pendantName,
        pendantOffset = CommentDecorationMetrics.AvatarSize - CommentDecorationMetrics.PendantAvatarSize,
        badgeSize = CommentDecorationMetrics.BadgeSize,
        vipStatus = if (item.isVip) 1 else 0,
        officialType = item.officialType,
        onClick = if (item.mid > 0L) {
            { navigateToSpace(context, item.mid) }
        } else null,
    )
}
