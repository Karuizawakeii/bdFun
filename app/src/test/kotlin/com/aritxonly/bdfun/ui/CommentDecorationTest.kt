package com.aritxonly.bdfun.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.comment.CommentDecoration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentDecorationTest {
    @Test
    fun avatarFrameFollowsPiliPlusGeometry() {
        // 有头像框时头像缩 6dp，挂件按 1.75 倍绘制并居中，超出 32dp 占位框。
        assertEquals(32.dp, CommentDecorationMetrics.AvatarSize)
        assertEquals(26.dp, CommentDecorationMetrics.PendantAvatarSize)
        assertEquals(6.dp, CommentDecorationMetrics.AvatarSize - CommentDecorationMetrics.PendantAvatarSize)
        assertEquals(1.75f, CommentDecorationMetrics.PendantScale, 0.0001f)
        assertEquals(45.5.dp, CommentDecorationMetrics.PendantSize)
    }

    @Test
    fun cardBackgroundKeepsSixToOneRatioAndReservedEndSpace() {
        // 站内评论背景卡素材统一为 972x162（6:1），高 38dp，右侧预留 80dp 给卡片。
        assertEquals(6f, CommentDecorationMetrics.CardAspect, 0.0001f)
        assertEquals(38.dp, CommentDecorationMetrics.CardHeight)
        assertEquals(228.dp, CommentDecorationMetrics.CardWidth)
        assertEquals(80.dp, CommentDecorationMetrics.CardEndReserve)
    }

    @Test
    fun numberLabelPlacesPrefixAboveNumber() {
        assertEquals("NO.\n001095", CommentDecoration(cardNumber = "001095", cardNumberPrefix = "NO.").cardLabel)
        assertEquals("001095", CommentDecoration(cardNumber = "001095").cardLabel)
        assertEquals("", CommentDecoration(cardImage = "https://example.com/c.png").cardLabel)
    }

    @Test
    fun numberColorParsesHexAndRejectsInvalid() {
        assertEquals(Color(0xFFB397FF), parseDecorationColor("#B397FF"))
        assertEquals(Color(0xFFC51010), parseDecorationColor("c51010"))
        assertNull(parseDecorationColor(""))
        assertNull(parseDecorationColor("#12345"))
        assertNull(parseDecorationColor("#GGGGGG"))
        assertNull(parseDecorationColor("#B397FFFF"))
    }

    @Test
    fun savedCardDecorationKeepsCommentRowGeometry() {        // 保存卡片以 32dp 头像占位为基准，按同样比例换算头像框、背景卡与编号。
        assertEquals(26f, commentCardPendantAvatarSize(32f), 0.001f)
        assertEquals(45.5f, commentCardPendantSize(32f), 0.001f)
        assertEquals(38f, commentCardHeight(32f), 0.001f)
        assertEquals(228f, commentCardWidth(32f), 0.001f)
        assertEquals(80f, commentCardEndReserve(32f), 0.001f)
        assertEquals(8f, commentCardLabelSize(32f), 0.001f)
        // 1080 画布里的头像占位是 128px，换算后应是同一组比例。
        assertEquals(182f, commentCardPendantSize(128f), 0.001f)
        assertEquals(152f, commentCardHeight(128f), 0.001f)
        assertEquals(912f, commentCardWidth(128f), 0.001f)
        assertEquals(320f, commentCardEndReserve(128f), 0.001f)
    }

    @Test
    fun labelUsesDigitalFontSizeAndFallbackColor() {
        // 编号字号对齐 PiliPlus 的 8sp，并用同款数字字体的天然行高；无接口色时回退官方灰蓝。
        assertEquals(8f, CommentDecorationMetrics.LabelFontSize.value, 0.001f)
        assertEquals(1.06f, CommentDecorationMetrics.LabelLineHeightScale, 0.0001f)
        assertEquals(0xFFBDC4CC.toInt(), DecorationLabelFallbackArgb)
        assertEquals(0xFFBDC4CC.toInt(), decorationLabelBaseColor(""))
        assertEquals(0xFFB397FF.toInt(), decorationLabelBaseColor("#B397FF"))
        assertEquals(0xFFC51010.toInt(), decorationLabelBaseColor("c51010"))
        assertEquals(0xFFBDC4CC.toInt(), decorationLabelBaseColor("#12345"))
    }

    @Test
    fun labelGradientBrightensTopAndDarkensBase() {
        val base = 0xFFBDC4CC.toInt()
        val gradient = decorationLabelGradient(base)
        assertEquals(2, gradient.size)
        val top = gradient[0]
        val bottom = gradient[1]
        // 顶部向白色提亮、底部向黑色压暗，色相基本保留。
        assertTrue((top ushr 24) == 0xFF && (bottom ushr 24) == 0xFF)
        assertTrue(channel(top, 16) > channel(base, 16))
        assertTrue(channel(top, 8) > channel(base, 8))
        assertTrue(channel(top, 0) > channel(base, 0))
        assertTrue(channel(bottom, 16) < channel(base, 16))
        assertTrue(channel(bottom, 8) < channel(base, 8))
        assertTrue(channel(bottom, 0) < channel(base, 0))
        // 渐变幅度克制：顶部与底部差异不超过 40 个色阶。
        assertTrue(channel(top, 8) - channel(bottom, 8) in 1..40)
    }

    private fun channel(argb: Int, shift: Int) = (argb ushr shift) and 0xFF

    @Test
    fun savedCardMedalAndBadgeFollowAvatarScale() {
        // 保存卡片按 32dp 头像等比换算：粉丝勋章 10sp、角标 13dp。
        assertEquals(10f, commentCardMedalFontSize(32f), 0.001f)
        assertEquals(13f, commentCardBadgeSize(32f), 0.001f)
        assertEquals(40f, commentCardMedalFontSize(128f), 0.001f)
        assertEquals(52f, commentCardBadgeSize(128f), 0.001f)
        assertEquals(13.dp, CommentDecorationMetrics.BadgeSize)
    }
}
