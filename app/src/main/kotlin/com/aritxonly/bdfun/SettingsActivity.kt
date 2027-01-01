package com.aritxonly.bdfun

import android.os.Bundle
import com.aritxonly.bdfun.input.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.isSystemInDarkTheme
import com.aritxonly.bdfun.core.domain.resolveDarkTheme
import com.aritxonly.bdfun.ui.rememberThemeMode
import com.aritxonly.bdfun.ui.syncSystemBarIcons

class SettingsActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppGraph.ensure(applicationContext)
        setContent {
            val dark = resolveDarkTheme(rememberThemeMode(AppGraph.settings), isSystemInDarkTheme(), playbackPage = false)
            LaunchedEffect(dark) { syncSystemBarIcons(dark) }
            SettingsScreenRoute(this)
        }
    }
}
