package com.aritxonly.bdfun.feature.settings.application

import com.aritxonly.bdfun.core.domain.SettingsPreferences
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** 空降助手自定义服务器：状态单元与持久化放在独立委托里，避免播放设置文件超过 400 行。 */
internal class SponsorServerSetting(
    private val prefs: SettingsPreferences,
    private val state: SettingsCell<String>,
) : ReadWriteProperty<Any?, String> {
    override fun getValue(thisRef: Any?, property: KProperty<*>): String = state.value
    override fun setValue(thisRef: Any?, property: KProperty<*>, value: String) {
        state.value = value.trim()
        prefs.edit().putString("sponsor_server", state.value).apply()
    }
}
