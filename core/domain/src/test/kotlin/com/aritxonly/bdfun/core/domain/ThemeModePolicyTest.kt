package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModePolicyTest {
    @Test fun followSystemTracksTheSystemForEveryPage() {
        assertTrue(resolveDarkTheme(ThemeModeFollowSystem, systemDark = true, playbackPage = false))
        assertTrue(resolveDarkTheme(ThemeModeFollowSystem, systemDark = true, playbackPage = true))
        assertFalse(resolveDarkTheme(ThemeModeFollowSystem, systemDark = false, playbackPage = false))
        assertFalse(resolveDarkTheme(ThemeModeFollowSystem, systemDark = false, playbackPage = true))
    }

    @Test fun lightAndDarkOverrideTheSystem() {
        assertFalse(resolveDarkTheme(ThemeModeLight, systemDark = true, playbackPage = true))
        assertTrue(resolveDarkTheme(ThemeModeDark, systemDark = false, playbackPage = false))
    }

    @Test fun playbackOnlyKeepsOtherPagesLightEvenOnADarkSystem() {
        assertTrue(resolveDarkTheme(ThemeModePlaybackOnly, systemDark = true, playbackPage = true))
        assertTrue(resolveDarkTheme(ThemeModePlaybackOnly, systemDark = false, playbackPage = true))
        assertFalse(resolveDarkTheme(ThemeModePlaybackOnly, systemDark = true, playbackPage = false))
        assertFalse(resolveDarkTheme(ThemeModePlaybackOnly, systemDark = false, playbackPage = false))
    }

    @Test fun unknownValuesFallBackToTheSystemInsteadOfPinningAColor() {
        assertTrue(resolveDarkTheme(99, systemDark = true, playbackPage = false))
        assertFalse(resolveDarkTheme(-1, systemDark = false, playbackPage = true))
    }
}
