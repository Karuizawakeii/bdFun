package com.aritxonly.bdfun.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentEmoteScaleTest {
    @Test
    fun commentEmoteScaleIsThreeTimesFontSize() {
        // 评论区与保存卡片共用同一倍率，并比默认内联表情和上一版保存卡片（1.4x）更大。
        assertTrue(CommentTypography.emoteScale > 1.25f * EmoteDisplayScale)
        assertTrue(CommentTypography.emoteScale > 1.4f)
        // 评论区统一为三倍字号。
        assertEquals(3f, CommentTypography.emoteScale, 0.0001f)
    }

    @Test
    fun emoteSizeFollowsFontSize() {
        assertEquals(40f * CommentTypography.emoteScale, CommentTypography.emoteSize(40f), 0.001f)
        assertEquals(CommentTypography.emoteSize(40f) / 40f, CommentTypography.emoteSize(20f) / 20f, 0.001f)
    }

    @Test
    fun commentTextExpandsLineHeightForEmotes() {
        // 评论正文开启「行高至少撑到表情高度」，逐行计算（PerLine）只撑高含表情的行。
        val comment = EmoteTextStyle(
            color = Color.Black,
            fontSize = 14.85.sp,
            lineHeight = 21.8.sp,
            emoteScale = CommentTypography.emoteScale,
            emoteExpandsLineHeight = true,
        )
        assertEquals(LineHeightStyle.Mode.PerLine, comment.emoteLineHeightStyle?.mode)
        // 其它场景保持原来的固定行高，不受影响。
        val plain = EmoteTextStyle(color = Color.Black, fontSize = 14.85.sp, lineHeight = 21.8.sp)
        assertNull(plain.emoteLineHeightStyle)
    }
}
