package com.aritxonly.bdfun.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.teakui.navigation.TeakMorphMenuState
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun CommentRowFooter(
    item: CommentItem, disliked: Boolean, liked: Boolean, like: Int,
    bounds: CardBoundsHolder, actions: CommentRowActions,
    menuState: TeakMorphMenuState,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // 时间与归属地移到了昵称下方，原位置改成「复制」评论正文。
        CommentRowCopy(item)
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        // 点赞：整体略上移
        CommentRowLike(liked, like, actions.onLike)
        Spacer(Modifier.width(10.dp))
        // 点踩：整体略下移
        CommentRowDislike(disliked, actions.onDislike)
        Spacer(Modifier.width(10.dp))
        // 省略号：和视频卡片同一套形变菜单，从图标位置展开。
        CommentRowMore(
            onMore = { actions.onMore(bounds.value, menuState) },
            morphState = menuState,
        )
    }
}

@Composable
private fun CommentRowCopy(item: CommentItem) {
    val context = LocalContext.current
    Text(
        text = "复制",
        color = MiuixTheme.colorScheme.onBackgroundVariant,
        fontSize = 11.sp,
        modifier = Modifier
            .clickable(interactionSource = null, indication = null) {
                context.copyToClipboard("评论", item.message)
                context.showToast("已复制")
            }
            .padding(vertical = 4.dp),
    )
}
