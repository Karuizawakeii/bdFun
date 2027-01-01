package com.aritxonly.bdfun

import com.aritxonly.bdfun.ui.releaseVideoBrightness

import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.compose.ui.graphics.toArgb
import com.aritxonly.bdfun.core.domain.AppearanceSettings
import com.aritxonly.bdfun.core.domain.resolveDarkTheme
import com.aritxonly.bdfun.ui.effectiveThemeModeNow

/** 维护卡片转场和返回手势。 */
abstract class OneTakeActivity : BdFunActivity(), com.aritxonly.bdfun.ui.OneTakeBackTarget {
    override fun previewBack(progress: Float) {
        if (AppGraph.settings.animationsEnabled && AppGraph.settings.predictiveBackEnabled) {
            transition203?.preview(progress) ?: activitySlide?.preview(progress)
        }
    }

    override fun stopPreview() { transition203?.restorePreview() ?: activitySlide?.cancelPreview() }


    private var transition203: XiaomiTransition? = null

    internal val returningToAnchor get() = transition203?.closing == true
    internal val oneTakeRunning get() = transition203?.running == true

    internal fun afterOneTake(action: () -> Unit) {
        transition203?.afterAnimation(action) ?: action()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.ensure(applicationContext)
        if (savedInstanceState == null) transition203 = XiaomiTransition.consume(this)
        syncOneTakeWindowBackground()
    }

    override fun onResume() {
        super.onResume()
        syncOneTakeWindowBackground()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        syncOneTakeWindowBackground()
    }

    internal open fun usesDarkPageTheme(): Boolean = resolveDarkTheme(
        effectiveThemeModeNow(AppGraph.settings),
        resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES,
        playbackPage = false,
    )

    internal fun oneTakeWindowBackgroundColor(): Int {
        val dark = usesDarkPageTheme()
        val primary = if (AppGraph.settings.colorStyle == AppearanceSettings.SYSTEM_DYNAMIC_COLOR) {
            systemPrimary(this)
        } else null
        val background = primary?.let {
            com.aritxonly.bdfun.design.SystemMaterialPalette(it).material(dark).background
        } ?: appPageBackground(dark)
        return background.toArgb()
    }

    internal fun syncOneTakeWindowBackground() {
        // 普通跨页转场已切为透明窗口，finish 时重设实色背景会盖住手势露出的来源页。
        if (activitySlide?.ownsWindowBackground == true) return
        // 转场边缘会露出窗口底色。
        val color = oneTakeWindowBackgroundColor()
        if ((window.decorView.background as? ColorDrawable)?.color != color) {
            window.setBackgroundDrawable(ColorDrawable(color))
        }
    }

    override fun finish() {
        if (this is VideoActivity || this is LiveRoomActivity) window.releaseVideoBrightness()
        syncOneTakeWindowBackground()
        if (transition203?.close { finishNow() } != true) super.finish()
    }

    override fun onDestroy() {
        transition203?.dispose()
        transition203 = null
        super.onDestroy()
    }

    internal fun finishWithoutOneTake() { finishNow() }

    private fun finishNow() {
        super.finish()
        if (transition203 != null) overridePendingTransition(0, 0)
    }
}
