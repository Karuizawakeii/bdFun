package com.aritxonly.bdfun.core.domain

/**
 * 深色模式取值。
 *
 * 0/1/2 是历史值，分别对应跟随系统、浅色、深色；3 是后加的「仅播放页深色」：
 * 播放页固定深色，其他页面固定浅色，不受系统深浅色影响；4 是「自动切换」：
 * 在自定义时间段内按 [darkAutoScope] 变成全局深色或仅播放页深色，段外浅色。
 */
const val ThemeModeFollowSystem = 0
const val ThemeModeLight = 1
const val ThemeModeDark = 2
const val ThemeModePlaybackOnly = 3
const val ThemeModeAuto = 4

/** 自动深色作用范围：0 = 全局，1 = 仅播放页。 */
const val AutoDarkScopeGlobal = 0
const val AutoDarkScopePlayback = 1

private val autoDarkTimePattern = Regex("(\\d{1,2}):(\\d{2})")

/** 数字键盘没有冒号键，额外接受紧凑写法："1800" → 18:00，"730" → 07:30。 */
private val autoDarkCompactPattern = Regex("(\\d{3,4})")

/** 解析 "HH:mm" 或纯数字 "HHmm"/"Hmm" 为当天分钟数；空、格式错或越界返回 -1。 */
fun parseAutoDarkTime(raw: String?): Int {
    val trimmed = raw?.trim() ?: return -1
    val match = autoDarkTimePattern.matchEntire(trimmed)
    if (match != null) {
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        if (hour !in 0..23 || minute !in 0..59) return -1
        return hour * 60 + minute
    }
    val compact = autoDarkCompactPattern.matchEntire(trimmed) ?: return -1
    val digits = compact.groupValues[1]
    val hour = digits.dropLast(2).toInt()
    val minute = digits.takeLast(2).toInt()
    if (hour !in 0..23 || minute !in 0..59) return -1
    return hour * 60 + minute
}

/** 分钟数规范化为 "HH:mm" 展示串；非法分钟返回 null。 */
fun formatAutoDarkTime(minutes: Int): String? {
    if (minutes !in 0..1439) return null
    return "%02d:%02d".format(minutes / 60, minutes % 60)
}

/** [nowMinutes] 是否落在 [startMinutes, endMinutes) 的深色时段；支持跨午夜，起止相同视为空段。 */
fun inAutoDarkWindow(nowMinutes: Int, startMinutes: Int, endMinutes: Int): Boolean {
    if (startMinutes !in 0..1439 || endMinutes !in 0..1439) return false
    if (startMinutes == endMinutes) return false
    return if (startMinutes < endMinutes) nowMinutes >= startMinutes && nowMinutes < endMinutes
    else nowMinutes >= startMinutes || nowMinutes < endMinutes
}

/**
 * 自动模式的生效主题模式：时间段外浅色；段内按范围给全局深色或仅播放页深色。
 * 时间非法时回退浅色，避免脏数据把界面钉死在深色。
 */
fun resolveAutoThemeMode(autoScope: Int, nowMinutes: Int, startMinutes: Int, endMinutes: Int): Int = when {
    !inAutoDarkWindow(nowMinutes, startMinutes, endMinutes) -> ThemeModeLight
    autoScope == AutoDarkScopePlayback -> ThemeModePlaybackOnly
    else -> ThemeModeDark
}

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
