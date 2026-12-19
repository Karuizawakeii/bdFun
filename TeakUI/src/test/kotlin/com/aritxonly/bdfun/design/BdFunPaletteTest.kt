package com.aritxonly.bdfun.design

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Test

class BdFunPaletteTest {
    @Test fun palettePreservesBrandAndSurfaceColors() {
        assertEquals(Color(0xFFFB7299), BdFunPalette.brand(0))
        assertEquals(Color(0xFFE45C82), BdFunPalette.brandDeep(0))
        assertEquals(Color(0xFF3482FF), BdFunPalette.brand(1))
        assertEquals(Color(0xFF1D63D8), BdFunPalette.brandDeep(1))
        assertEquals(BdFunPalette.brand(0), BdFunPalette.brand(9))
        val light = hyperLightColors(BdFunPalette.brand(1))
        val dark = hyperDarkColors(BdFunPalette.brand(1), BdFunPalette.brandDeep(1))
        assertEquals(Color(0xFFF3F3F3), light.background)
        assertEquals(Color.White, light.surfaceContainer)
        assertEquals(BdFunPalette.DarkPage, dark.background)
        assertEquals(BdFunPalette.DarkPage, BdFunPalette.pageBackground(true))
        assertEquals(Color(0xFF1D63D8), dark.primaryVariant)
        assertEquals(Color(0xFF242424), dark.surfaceContainer)
        assertEquals(light.surfaceContainer, appMaterialColors(false, BdFunPalette.brand(1), BdFunPalette.brandDeep(1)).surfaceContainer)
    }

    @Test fun separatelyCreatedPagePalettesDoNotShareMutableMiuixColors() {
        val brand = BdFunPalette.brand(0)
        val deep = BdFunPalette.brandDeep(0)
        val playback = hyperDarkColors(brand, deep)
        val otherPlayback = hyperDarkColors(brand, deep)
        val lightOverlay = hyperLightColors(brand)
        assertNotSame(playback, otherPlayback)
        assertNotSame(playback, lightOverlay)
        // Miuix 在组合内持有 Colors 副本，页面及覆盖层不能共用同一个可变实例。
        val overlayCopy = lightOverlay.copy(surfaceContainer = Color.Magenta)
        assertNotSame(lightOverlay, overlayCopy)
        assertEquals(Color.White, lightOverlay.surfaceContainer)
        assertEquals(BdFunPalette.DarkPage, playback.background)
        assertEquals(Color(0xFFF2F2F2), playback.onBackground)
        assertEquals(Color(0xFF242424), playback.surfaceContainer)
    }
}
