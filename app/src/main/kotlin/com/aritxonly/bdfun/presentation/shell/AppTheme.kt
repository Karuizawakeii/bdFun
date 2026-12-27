package com.aritxonly.bdfun

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.aritxonly.bdfun.design.BdFunPalette
import com.aritxonly.bdfun.design.themedAccent
import com.aritxonly.teakui.theme.LocalTeakContentColors
import com.aritxonly.teakui.theme.TeakContentColors
import com.aritxonly.teakui.theme.LocalTeakUseProvidedPalette

internal fun appPageBackground(dark: Boolean): Color = BdFunPalette.pageBackground(dark)

/** 页面内容底色也走 App 深灰色板；AdaptiveTeakUI 默认的纯黑/纯白不再直接使用。 */
internal fun bdFunContentColors(dark: Boolean): TeakContentColors = if (dark) {
    TeakContentColors(BdFunPalette.DarkPage, Color(0xFF222222))
} else {
    TeakContentColors(Color.White, Color(0xFFF3F3F3))
}

@Composable
internal fun ProvideBdFunContentColors(dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTeakContentColors provides bdFunContentColors(dark), content = content)
}

/** 直接读取本容器的设置，Compose 观察同一个来源。 */
internal class AppThemePalette(private val currentStyle: () -> Int) {
    val brand: Color get() = BdFunPalette.brand(currentStyle())
    val brandDeep: Color get() = BdFunPalette.brandDeep(currentStyle())
}

internal val AppAccent: Color
    @Composable get() = themedAccent(AppGraph.themePalette?.brand ?: BdFunPalette.AcPink)

internal val AppAccentDeep: Color
    @Composable get() = if (LocalTeakUseProvidedPalette.current) {
        val colors = MaterialTheme.colorScheme
        lerp(colors.primary, colors.onPrimary, 0.1f)
    } else {
        AppGraph.themePalette?.brandDeep ?: BdFunPalette.AcPinkDeep
    }
