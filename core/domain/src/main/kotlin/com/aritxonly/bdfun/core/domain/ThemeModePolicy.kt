package com.aritxonly.bdfun.core.domain

/**
 * 深色模式取值。
 *
 * 0/1/2 是历史值，分别对应跟随系统、浅色、深色；3 是后加的「仅播放页深色」：
 * 播放页固定深色，其他页面固定浅色，不受系统深浅色影响。
 */
const val ThemeModeFollowSystem = 0
const val ThemeModeLight = 1
const val ThemeModeDark = 2
const val ThemeModePlaybackOnly = 3

/**
 * 计算一个页面最终是否使用深色主题。
 *
 * [playbackPage] 只对 [ThemeModePlaybackOnly] 有意义：该模式下只有播放页深色。
 * 未知取值按跟随系统处理，避免旧版本写入的脏数据把页面钉死在某个颜色上。
 */
fun resolveDarkTheme(mode: Int, systemDark: Boolean, playbackPage: Boolean): Boolean = when (mode) {
    ThemeModeLight -> false
    ThemeModeDark -> true
    ThemeModePlaybackOnly -> playbackPage
    else -> systemDark
}
