package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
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

    @Test fun autoDarkTimeParsingRejectsMalformedValues() {
        assertEquals(-1, parseAutoDarkTime(null))
        assertEquals(-1, parseAutoDarkTime(""))
        assertEquals(-1, parseAutoDarkTime("22"))
        assertEquals(-1, parseAutoDarkTime("22:0"))
        assertEquals(-1, parseAutoDarkTime("24:00"))
        assertEquals(-1, parseAutoDarkTime("22:60"))
        assertEquals(-1, parseAutoDarkTime("2400"))
        assertEquals(-1, parseAutoDarkTime("2260"))
        assertEquals(22 * 60, parseAutoDarkTime("22:00"))
        assertEquals(7 * 60 + 5, parseAutoDarkTime(" 07:05 "))
        assertEquals(0, parseAutoDarkTime("00:00"))
    }

    @Test fun autoDarkTimeParsingAcceptsCompactDigitsForNumberKeyboard() {
        // 数字键盘没有冒号键：3-4 位纯数字按 H/HH + mm 解析。
        assertEquals(18 * 60, parseAutoDarkTime("1800"))
        assertEquals(7 * 60, parseAutoDarkTime("0700"))
        assertEquals(7 * 60 + 30, parseAutoDarkTime("730"))
        assertEquals(0, parseAutoDarkTime("0000"))
        // 合法输入可规范化回 "HH:mm"。
        assertEquals("18:00", formatAutoDarkTime(parseAutoDarkTime("1800")))
        assertEquals("07:30", formatAutoDarkTime(parseAutoDarkTime("730")))
        assertEquals("22:00", formatAutoDarkTime(parseAutoDarkTime("22:00")))
        assertEquals(null, formatAutoDarkTime(-1))
        assertEquals(null, formatAutoDarkTime(1440))
    }

    @Test fun autoDarkWindowSupportsMidnightCrossing() {
        // 不跨午夜：22:00-23:00，段内含起点不含终点。
        assertTrue(inAutoDarkWindow(22 * 60, 22 * 60, 23 * 60))
        assertTrue(inAutoDarkWindow(22 * 60 + 59, 22 * 60, 23 * 60))
        assertFalse(inAutoDarkWindow(23 * 60, 22 * 60, 23 * 60))
        // 跨午夜：22:00-次日 07:00。
        assertTrue(inAutoDarkWindow(22 * 60, 22 * 60, 7 * 60))
        assertTrue(inAutoDarkWindow(23 * 60 + 59, 22 * 60, 7 * 60))
        assertTrue(inAutoDarkWindow(6 * 60 + 59, 22 * 60, 7 * 60))
        assertFalse(inAutoDarkWindow(7 * 60, 22 * 60, 7 * 60))
        assertFalse(inAutoDarkWindow(12 * 60, 22 * 60, 7 * 60))
        // 起止相同视为空段；非法分钟一律不深。
        assertFalse(inAutoDarkWindow(12 * 60, 7 * 60, 7 * 60))
        assertFalse(inAutoDarkWindow(12 * 60, -1, 7 * 60))
        assertFalse(inAutoDarkWindow(12 * 60, 7 * 60, 1440))
    }

    @Test fun autoModeResolvesByWindowAndScope() {
        val start = 22 * 60
        val end = 7 * 60
        // 段内：全局 → 全深；仅播放页 → 只有播放页深。
        assertEquals(ThemeModeDark, resolveAutoThemeMode(AutoDarkScopeGlobal, 23 * 60, start, end))
        assertEquals(ThemeModePlaybackOnly, resolveAutoThemeMode(AutoDarkScopePlayback, 23 * 60, start, end))
        // 段外：浅色，与范围无关。
        assertEquals(ThemeModeLight, resolveAutoThemeMode(AutoDarkScopeGlobal, 12 * 60, start, end))
        assertEquals(ThemeModeLight, resolveAutoThemeMode(AutoDarkScopePlayback, 12 * 60, start, end))
        // 时间非法时按空段处理：回退浅色。
        assertEquals(ThemeModeLight, resolveAutoThemeMode(AutoDarkScopeGlobal, 23 * 60, -1, end))
        // 生效模式仍要经过 resolveDarkTheme：仅播放页深色在非播放页是浅色。
        assertTrue(resolveDarkTheme(resolveAutoThemeMode(AutoDarkScopePlayback, 23 * 60, start, end), systemDark = false, playbackPage = true))
        assertFalse(resolveDarkTheme(resolveAutoThemeMode(AutoDarkScopePlayback, 23 * 60, start, end), systemDark = true, playbackPage = false))
    }
}
