package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.aritxonly.bdfun.core.domain.AppearanceSettings
import com.aritxonly.bdfun.core.domain.ThemeModeAuto
import com.aritxonly.bdfun.core.domain.parseAutoDarkTime
import com.aritxonly.bdfun.core.domain.resolveAutoThemeMode
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import kotlinx.coroutines.delay
import java.util.Calendar

/** 当前时刻的分钟数（0..1439）。 */
internal fun currentMinuteOfDay(now: Calendar = Calendar.getInstance()): Int =
    now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)

/**
 * 非组合上下文（窗口背景、系统栏回调等）的生效主题模式：
 * 自动模式按当前时刻换成全局深色 / 仅播放页深色 / 浅色，其余模式原样返回。
 */
internal fun effectiveThemeModeNow(settings: AppearanceSettings): Int {
    val mode = settings.darkMode
    if (mode != ThemeModeAuto) return mode
    return resolveAutoThemeMode(
        settings.darkAutoScope,
        currentMinuteOfDay(),
        parseAutoDarkTime(settings.darkAutoStart),
        parseAutoDarkTime(settings.darkAutoEnd),
    )
}

/**
 * 组合内的生效主题模式。自动模式带一个分钟级时钟：跨过起止时刻时无需任何
 * 用户交互，主题会自行切换；其他模式直接返回，不引入多余重组。
 */
@Composable
internal fun rememberThemeMode(settings: SettingsBindings): Int {
    val mode = settings.darkMode
    if (mode != ThemeModeAuto) return mode
    var now by remember { mutableIntStateOf(currentMinuteOfDay()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = currentMinuteOfDay()
            // 对齐到下一分钟再刷新：整点切换误差不超过 1 秒，也不做高频轮询。
            delay(61_000 - System.currentTimeMillis() % 60_000)
        }
    }
    return resolveAutoThemeMode(
        settings.darkAutoScope,
        now,
        parseAutoDarkTime(settings.darkAutoStart),
        parseAutoDarkTime(settings.darkAutoEnd),
    )
}
