package com.aritxonly.bdfun

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.aritxonly.bdfun.core.domain.ThemeModePlaybackOnly
import com.aritxonly.bdfun.core.domain.resolveDarkTheme
import com.aritxonly.bdfun.ui.FullscreenCommentTheme
import com.aritxonly.bdfun.ui.SharePanel
import com.aritxonly.bdfun.ui.rememberSharePanel
import com.aritxonly.teakui.TeakUITheme
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.theme.LocalTeakContentColors
import java.util.concurrent.TimeUnit
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 使用离线分享文案，不打开系统选择器、不读取好友、不发送消息。 */
internal class ShareThemeRegression(private val test: Instrumentation) {
    fun run() {
        test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
        val settings = AppGraph.settings
        val previous = listOf(settings.darkMode, settings.fontScale, settings.blurEnabled)
        val failure = runCatching {
            try {
                test.runOnMainSync {
                    settings.darkMode = ThemeModePlaybackOnly
                    settings.fontScale = 1.15f
                    settings.blurEnabled = false
                }
                for (mode in listOf(ThemeMode.Hyper, ThemeMode.Color, ThemeMode.Origin)) {
                    verify(mode, playbackPage = true)
                    verify(mode, playbackPage = false)
                }
                // 全屏评论是局部深色覆盖，即使普通页面浅色，也不能被分享重新套回浅色。
                verify(ThemeMode.Hyper, playbackPage = false, fullscreenComment = true)
                // 首页/空间在根主题外创建的分享处理器仍应获得非播放页主题兜底。
                verify(ThemeMode.Hyper, playbackPage = false, rootExternalShare = true)
            } finally {
                test.runOnMainSync {
                    settings.darkMode = previous[0] as Int
                    settings.fontScale = previous[1] as Float
                    settings.blurEnabled = previous[2] as Boolean
                }
            }
        }.exceptionOrNull()
        test.finish(if (failure == null) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("stream", failure?.stackTraceToString() ?: "OK: share inherits page theme") })
    }

    private fun verify(
        mode: ThemeMode, playbackPage: Boolean, fullscreenComment: Boolean = false,
        rootExternalShare: Boolean = false,
    ) {
        val activity = test.startActivitySync(Intent(test.targetContext, SettingsActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as SettingsActivity
        val fixture = ShareThemeFixture()
        try {
            test.runOnMainSync { activity.setContent { fixture.Content(mode, playbackPage, fullscreenComment, rootExternalShare) } }
            await { fixture.panel != null }
            val background = fixture.background
            val foreground = fixture.foreground
            val material = fixture.material
            val windowColor = (activity.window.decorView.background as ColorDrawable).color
            val dark = playbackPage || fullscreenComment
            repeat(2) {
                test.runOnMainSync { checkNotNull(fixture.panel).open("离线评论：主题回归\nhttps://www.bilibili.com") }
                await { findNode("系统") != null }
                // 等入场结束后取两个图标之间的空白，避免把品牌图标或文字误当成背景。
                SystemClock.sleep(500)
                val label = checkNotNull(findNode("系统"))
                val bounds = android.graphics.Rect().also(label::getBoundsInScreen)
                val image = checkNotNull(test.uiAutomation.takeScreenshot())
                try {
                    val pixel = image.getPixel(image.width / 2, bounds.centerY().coerceIn(0, image.height - 1))
                    val brightness = (android.graphics.Color.red(pixel) + android.graphics.Color.green(pixel) +
                        android.graphics.Color.blue(pixel)) / 3
                    check(if (dark) brightness < 100 else brightness > 180) {
                        "$mode playback=$playbackPage fullscreen=$fullscreenComment 分享底色错误：$brightness"
                    }
                } finally { image.recycle() }
                check((activity.window.decorView.background as ColorDrawable).color == windowColor) {
                    "分享改写了宿主窗口底色"
                }
                // 主动重组父级，确保不是仅有未刷新的旧像素看似保持了深色。
                test.runOnMainSync { fixture.recompose.intValue++ }
                test.waitForIdleSync()
                check(fixture.background == background && fixture.foreground == foreground && fixture.material == material) {
                    "分享污染了评论父级色板"
                }
                check(test.uiAutomation.injectInputEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK), true))
                check(test.uiAutomation.injectInputEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK), true))
                await { findNode("系统") == null && fixture.panel?.content == null }
                check((activity.window.decorView.background as ColorDrawable).color == windowColor)
            }
        } finally { test.runOnMainSync { activity.finish() }; test.waitForIdleSync() }
    }

    private fun await(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + TimeUnit.SECONDS.toMillis(8)
        while (!condition() && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(40)
        check(condition()) { "等待分享主题回归界面超时" }
    }

    private fun findNode(text: String): AccessibilityNodeInfo? {
        fun find(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (node.text?.toString() == text) return node
            for (index in 0 until node.childCount) node.getChild(index)?.let { find(it)?.let { match -> return match } }
            return null
        }
        return test.uiAutomation.rootInActiveWindow?.let(::find)
    }
}

private class ShareThemeFixture {
    @Volatile var panel: SharePanel? = null
    val recompose = mutableIntStateOf(0)
    @Volatile var background = Color.Unspecified
    @Volatile var foreground = Color.Unspecified
    @Volatile var material = Color.Unspecified

    @Composable fun Content(mode: ThemeMode, playbackPage: Boolean, fullscreenComment: Boolean, rootExternalShare: Boolean) {
        val dark = resolveDarkTheme(AppGraph.settings.darkMode, systemDark = false, playbackPage = playbackPage)
        val light = remember { hyperLightColors() }
        val night = remember { hyperDarkColors() }
        TeakUITheme(mode = mode, dark = dark, lightColors = light, darkColors = night,
            materialColors = appMaterialColors(dark), blurEnabled = false, fontScale = 1.15f) {
            CompositionLocalProvider(LocalTeakContentColors provides bdFunContentColors(dark)) {
                if (fullscreenComment) FullscreenCommentTheme { CommentAndShare(rootExternalShare) }
                else CommentAndShare(rootExternalShare)
            }
        }
    }

    @Composable private fun CommentAndShare(rootExternalShare: Boolean) {
        val update = recompose.intValue
        val colors = MiuixTheme.colorScheme
        val materialColors = MaterialTheme.colorScheme
        val share = rememberSharePanel(inheritPageTheme = !rootExternalShare)
        Text("评论主题回归 $update", color = colors.onBackground)
        SideEffect {
            panel = share
            background = colors.background
            foreground = colors.onBackground
            material = materialColors.background
        }
    }
}
