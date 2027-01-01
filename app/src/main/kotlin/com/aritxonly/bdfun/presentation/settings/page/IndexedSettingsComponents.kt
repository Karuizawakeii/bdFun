package com.aritxonly.bdfun.ui

import android.graphics.RenderEffect
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.formatAutoDarkTime
import com.aritxonly.bdfun.core.domain.parseAutoDarkTime
import com.aritxonly.teakui.modal.AlertDialog
import com.aritxonly.teakui.modal.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import com.aritxonly.bdfun.core.model.settings.*
import com.aritxonly.bdfun.feature.settings.application.IndexedSettingsStateHolder
import com.aritxonly.bdfun.feature.settings.application.SettingUpdate
import com.aritxonly.bdfun.feature.settings.application.indexedOptionIndex
import com.aritxonly.teakui.settings.*
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

@Composable
internal fun IndexedSettingComponent(entry: Setting, value: SettingValue?, runtime: SettingsPageRuntime,
    controller: IndexedSettingsStateHolder) {
    when (entry.type) {
        "switch", "boolean" -> {
            val checked = (value as? SettingValue.Flag)?.value ?: return
            // 「竖屏模式屏蔽」开启后，视频详情的竖屏入口强制关闭并置灰，点了也不生效。
            val blocked = entry.prefName == "show_portrait_entry" && runtime.settings.portraitModeDisabled
            if (blocked) {
                androidx.compose.foundation.layout.Box(Modifier.alpha(0.45f)) {
                    TeakSettingsSwitchRow(entry.title, entry.subtitle.orEmpty(), false) {}
                }
            } else {
                TeakSettingsSwitchRow(entry.title, entry.subtitle.orEmpty(), checked xor entry.inverted) {
                    updateIndexedSetting(controller, runtime, entry.prefName, SettingValue.Flag(it xor entry.inverted))
                }
            }
        }
        "dropdown", "select" -> IndexedDropdown(entry, value ?: entry.default, runtime, controller)
        "string" -> IndexedTextSetting(entry, value ?: entry.default, runtime, controller)
        "cdn_dropdown" -> CdnIndexedDropdown(entry, runtime)
        "font_scale" -> GlobalFontScaleRow(runtime.settings.fontScale, { runtime.settings.fontScale = it }, entry.title)
        "extension" -> runtime.extensions[entry.prefName]?.invoke(entry)
        "app_identity" -> SettingsAboutAppHeader(entry.title) { runtime.navigation.onAbout(SettingsDestination.Update) }
        "mine_switch" -> MineIndexedSwitch(entry, runtime)
        else -> IndexedActionComponent(entry, runtime)
    }
}

@Composable
private fun IndexedDropdown(entry: Setting, value: SettingValue, runtime: SettingsPageRuntime,
    controller: IndexedSettingsStateHolder) {
    val description = if (entry.prefName == "decoder_mode") when ((value as? SettingValue.Number)?.value) {
        1 -> "优先硬件解码，失败时自动回退"
        2 -> "只使用软件解码，兼容性优先"
        3 -> "只使用硬件解码，失败时不回退"
        else -> "自动选择，优先硬件解码"
    } else entry.subtitle.orEmpty()
    val original = controller.index.settings.getValue(entry.prefName)
    val filtered = entry.options != original.options
    val selected = indexedOptionIndex(entry, value, fallback = if (filtered) -1 else 0)
    val closedValue = if (selected == -1) {
        original.options.getOrNull(indexedOptionIndex(original, value, fallback = -1))?.title
    } else null
    val options = entry.options.map { it.title }
    val select: (Int) -> Unit = { index ->
        updateIndexedSetting(controller, runtime, entry.prefName, entry.options[index].value)
    }
    if (entry.prefName in appearanceDropdownKeys &&
        com.aritxonly.teakui.LocalTeakThemeMode.current == com.aritxonly.teakui.ThemeMode.Hyper
    ) {
        AppearanceDropdown(entry.title, options, selected, select, closedValue)
    } else {
        TeakSettingsDropdownRow(title = entry.title, description = description, options = options,
            selected = selected, closedValue = closedValue, onSelected = select)
    }
}

@Composable
private fun CdnIndexedDropdown(entry: Setting, runtime: SettingsPageRuntime) {
    val scope = rememberCoroutineScope()
    TeakSettingsDropdownRow(title = entry.title, description = entry.subtitle.orEmpty(),
        options = runtime.cdnState.labels,
        closedValue = runtime.cdn.services[runtime.cdn.selectedIndex(runtime.settings.cdnService)].label,
        selected = runtime.cdn.selectedIndex(runtime.settings.cdnService), panelWidth = 300.dp,
        // 只有用户主动展开选择框时才测速：一次探测要下载多个节点的 1MB 样本。
        onOpen = { scope.launch { runtime.cdn.probe() } },
        onSelected = { runtime.settings.cdnService = runtime.cdn.services[it].id },
    )
}

@Composable
private fun MineIndexedSwitch(entry: Setting, runtime: SettingsPageRuntime) {
    val layout by runtime.mineLayout.state.collectAsState()
    val checked = when (entry.prefName) {
        "history" -> layout.history
        "favorites" -> layout.favorites
        "subscriptions" -> layout.subscriptions
        "following" -> layout.following
        "recent_likes" -> layout.recentLikes
        else -> layout.watchLater
    }
    TeakSettingsSwitchRow(entry.title, entry.subtitle.orEmpty(), checked) { value ->
        when (entry.prefName) {
            "history" -> runtime.mineLayout.setHistory(value)
            "favorites" -> runtime.mineLayout.setFavorites(value)
            "watch_later" -> runtime.mineLayout.setWatchLater(value)
            "subscriptions" -> runtime.mineLayout.setSubscriptions(value)
            "following" -> runtime.mineLayout.setFollowing(value)
            "recent_likes" -> runtime.mineLayout.setRecentLikes(value)
        }
    }
}

internal fun updateIndexedSetting(controller: IndexedSettingsStateHolder, runtime: SettingsPageRuntime,
    key: String, value: SettingValue) {
    val result = controller.update(key, value)
    if (result is SettingUpdate.Rejected) runtime.navigation.onNotify(result.reason)
    if (key == "interface_style") com.aritxonly.teakui.theme.TeakUiStyle.style = runtime.settings.interfaceStyle
}

/**
 * 字符串设置行：点击弹出滚轮选择对话框。
 * 目前只用于自动深色的起止时间（HH:mm），滚轮选择天然合法，无需文本校验。
 */
@Composable
private fun IndexedTextSetting(entry: Setting, value: SettingValue, runtime: SettingsPageRuntime,
    controller: IndexedSettingsStateHolder) {
    val text = (value as? SettingValue.Text)?.value ?: return
    var editing by remember(entry.prefName) { mutableStateOf(false) }
    TeakSettingsActionRow(
        title = entry.title,
        trailing = text,
        onClick = { editing = true },
    )
    if (editing) {
        val initial = parseAutoDarkTime(text).coerceAtLeast(0)
        var hour by remember(entry.prefName, text) { mutableIntStateOf(initial / 60) }
        var minute by remember(entry.prefName, text) { mutableIntStateOf(initial % 60) }
        AlertDialog(
            show = true,
            onDismissRequest = { editing = false },
            miuixTitle = entry.title,
            miuixSummary = "",
            renderTextContentInMiuix = true,
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TimeWheelColumn(items = 24, initial = hour, onSelect = { hour = it })
                    Text(":", color = MiuixTheme.colorScheme.onSurface, fontSize = 18.sp,
                        modifier = Modifier.padding(horizontal = 4.dp))
                    TimeWheelColumn(items = 60, initial = minute, onSelect = { minute = it })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val stored = formatAutoDarkTime(hour * 60 + minute) ?: text
                    updateIndexedSetting(controller, runtime, entry.prefName, SettingValue.Text(stored))
                    editing = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { editing = false }) { Text("取消") }
            },
        )
    }
}

/** 滚轮单行高度与可见行数；首尾各垫 [TIME_WHEEL_VISIBLE] / 2 个空行，让首行能停在视觉中心。 */
private val TIME_WHEEL_ITEM_HEIGHT = 38.dp
private const val TIME_WHEEL_VISIBLE = 5
private val TIME_WHEEL_PAD = TIME_WHEEL_VISIBLE / 2

/**
 * 垂直滚轮：snap 吸附对齐，选中行放大高亮，离中心越远的行越淡、越模糊，
 * 与应用玻璃材质风格一致（minSdk 33，RenderEffect 直接可用）。
 *
 * 列表首尾各垫 [TIME_WHEEL_PAD] 个空行：首项可见时 (index=initial) 视觉中心
 * （第 3 行）恰好落在 initial 上，滚动范围也刚好让最大值能停进中心。
 */
@Composable
private fun TimeWheelColumn(items: Int, initial: Int, onSelect: (Int) -> Unit) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initial.coerceIn(0, items - 1))
    val itemHeightPx = with(LocalDensity.current) { TIME_WHEEL_ITEM_HEIGHT.toPx() }
    LaunchedEffect(listState, itemHeightPx) {
        snapshotFlow {
            listState.firstVisibleItemIndex + listState.firstVisibleItemScrollOffset / itemHeightPx
        }.drop(1).collect { center ->
            val data = center.roundToInt()
            if (data in 0 until items) onSelect(data)
        }
    }
    LazyColumn(
        state = listState,
        flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
        modifier = Modifier
            .height(TIME_WHEEL_ITEM_HEIGHT * TIME_WHEEL_VISIBLE)
            .width(64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(items + TIME_WHEEL_PAD * 2) { position ->
            val data = position - TIME_WHEEL_PAD
            Box(
                modifier = Modifier.height(TIME_WHEEL_ITEM_HEIGHT),
                contentAlignment = Alignment.Center,
            ) {
                if (data in 0 until items) {
                    // 中心行的列表位置 = firstVisible + pad + 滚动偏移；与 position 的差即离中心行数。
                    val distance by remember {
                        derivedStateOf {
                            abs(position - (listState.firstVisibleItemIndex + TIME_WHEEL_PAD +
                                listState.firstVisibleItemScrollOffset / itemHeightPx))
                        }
                    }
                    val label = "%02d".format(data)
                    Text(
                        label,
                        fontSize = if (distance < 0.5f) 18.sp else 15.sp,
                        color = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.graphicsLayer {
                            alpha = (1f - distance * 0.24f).coerceIn(0.12f, 1f)
                            val radius = (distance * 2.2f).coerceIn(0f, 7f)
                            renderEffect = if (radius >= 0.5f) RenderEffect
                                .createBlurEffect(radius, radius, Shader.TileMode.CLAMP)
                                .asComposeRenderEffect()
                            else null
                        },
                    )
                }
            }
        }
    }
}
