package com.aritxonly.bdfun.ui

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import com.aritxonly.teakui.theme.TeakUiStyle

/** 每张卡按 RGBA8888 估算最多 2 MiB。超大卡不额外保留纹理。 */
internal fun fitsHomeGridLayer(width: Float, height: Float): Boolean =
    width > 0f && height > 0f && width * height <= 512 * 1024

@Composable
internal fun rememberHomeGridLayer(): Modifier {
    val shared = LocalTeakThemeMode.current == ThemeMode.Hyper && TeakUiStyle.isHyperOs4 &&
        LocalTeakMaterialSpec.current.textureBlurEnabled
    return remember(shared) {
        if (!shared || Log.isLoggable("BdFunGlassRaw", Log.VERBOSE) ||
            Log.isLoggable("BdFunGlassBands", Log.VERBOSE) ||
            Log.isLoggable("BdFunGlassLegacy", Log.VERBOSE)
        ) return@remember Modifier

        // 列表仅移动已绘制的小卡时，正文和玻璃区域都能读到同一份像素。
        // 图片加载、菜单和撤销动画仍会使对应子树失效，不按视频 id 缓存快照。
        Modifier.graphicsLayer {
            compositingStrategy = if (fitsHomeGridLayer(size.width, size.height)) {
                CompositingStrategy.Offscreen
            } else CompositingStrategy.Auto
        }
    }
}
