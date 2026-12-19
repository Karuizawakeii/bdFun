package com.aritxonly.bdfun.ui

import org.junit.Assert.*
import org.junit.Test

class PortraitClearScreenTest {
    @Test fun longPressTogglesClearScreenWithoutChangingPlaybackState() {
        val mode = PortraitMode(false) {}
        mode.active = true
        mode.manualPause = true
        assertFalse(mode.uiHidden)
        mode.toggleClearScreen()
        assertTrue(mode.uiHidden)
        assertTrue(mode.manualPause)
        assertNull(mode.detailTab)
        mode.toggleClearScreen()
        assertFalse(mode.uiHidden)
        assertTrue(mode.manualPause)
    }

    @Test fun hiddenStateOnlyAppliesWhilePortraitModeIsActive() {
        val mode = PortraitMode(false) {}
        mode.toggleClearScreen()
        assertFalse(mode.clearScreen)
        mode.active = true
        mode.toggleClearScreen()
        mode.active = false
        assertFalse(mode.uiHidden)
        mode.active = true
        assertTrue(mode.uiHidden)
    }

    @Test fun clearScreenIsScopedToThePortraitSession() {
        val first = PortraitMode(false) {}
        first.active = true
        first.toggleClearScreen()
        val second = PortraitMode(false) {}
        second.active = true
        assertFalse(second.uiHidden)
    }
}
