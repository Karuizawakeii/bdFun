package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.domain.normalizeSponsorServer
import com.aritxonly.bdfun.core.domain.sponsorServerCandidates
import com.aritxonly.bdfun.core.model.settings.Setting
import com.aritxonly.bdfun.feature.settings.application.SponsorServerStatus
import com.aritxonly.bdfun.feature.settings.application.SponsorServerStatusStateHolder
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.teakui.modal.AlertDialog
import com.aritxonly.teakui.modal.TextButton
import com.aritxonly.teakui.settings.TeakSettingsActionRow
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SettingsSponsorServerRow(
    entry: Setting,
    settings: SettingsBindings,
    status: SponsorServerStatusStateHolder,
    notify: (String) -> Unit,
) {
    when (entry.prefName) {
        "sponsor_server_status" -> SponsorServerStatusRow(entry, settings, status)
        "sponsor_server_url" -> SponsorServerCustomRow(entry, settings, notify)
    }
}

@Composable
private fun SponsorServerStatusRow(
    entry: Setting,
    settings: SettingsBindings,
    status: SponsorServerStatusStateHolder,
) {
    val state by status.state.collectAsState()
    val candidates = remember(settings.sponsorServer) { sponsorServerCandidates(settings.sponsorServer) }
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(candidates) { status.check(candidates) }
    TeakSettingsActionRow(
        title = entry.title,
        trailing = sponsorStatusSummary(state),
        onClick = {
            expanded = true
            status.check(candidates)
        },
    )
    if (expanded) {
        SponsorServerStatusDialog(
            state = state,
            onDismiss = { expanded = false },
            onRetry = { status.check(candidates) },
        )
    }
}

@Composable
private fun SponsorServerStatusDialog(
    state: SponsorServerStatus,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    AlertDialog(
        show = true,
        onDismissRequest = onDismiss,
        miuixTitle = "服务器状态",
        miuixSummary = if (state.checking) "正在检测节点…" else "点击重新检测",
        renderTextContentInMiuix = true,
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                state.results.forEach { probe ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = probe.url.removePrefix("https://").removePrefix("http://").trimEnd('/'),
                            modifier = Modifier.weight(1f),
                            color = MiuixTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                        )
                        Text(
                            text = if (probe.online) "${probe.latencyMs ?: 0}ms" else "不可用",
                            color = if (probe.online) MiuixTheme.colorScheme.primary
                            else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onRetry) { Text("重新检测") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}

@Composable
private fun SponsorServerCustomRow(
    entry: Setting,
    settings: SettingsBindings,
    notify: (String) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    TeakSettingsActionRow(
        title = entry.title,
        trailing = settings.sponsorServer.removePrefix("https://").removePrefix("http://")
            .substringBefore('/').ifBlank { "官方节点" },
        onClick = {
            draft = settings.sponsorServer
            editing = true
        },
    )
    if (editing) {
        AlertDialog(
            show = true,
            onDismissRequest = { editing = false },
            miuixTitle = entry.title,
            miuixSummary = "留空使用官方节点；只支持 http(s) 地址",
            renderTextContentInMiuix = true,
            text = {
                SponsorServerField(value = draft, onValueChange = { draft = it })
            },
            confirmButton = {
                TextButton(onClick = {
                    val normalized = normalizeSponsorServer(draft)
                    if (normalized == null) {
                        notify("服务器地址无效")
                    } else {
                        settings.sponsorServer = normalized
                        editing = false
                        notify(if (normalized.isBlank()) "已恢复官方节点" else "已保存自定义服务器")
                    }
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { editing = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun SponsorServerField(value: String, onValueChange: (String) -> Unit) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MiuixTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        singleLine = true,
        textStyle = TextStyle(color = MiuixTheme.colorScheme.onSurface, fontSize = 14.sp),
        cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) {
                    Text(
                        text = "https://example.com",
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 14.sp,
                    )
                }
                inner()
            }
        },
    )
}

private fun sponsorStatusSummary(state: SponsorServerStatus): String {
    if (state.checking) return "检测中…"
    if (state.results.isEmpty()) return "点击检测"
    val online = state.results.filter { it.online }
    if (online.isEmpty()) return "全部不可用"
    val fastest = online.mapNotNull { it.latencyMs }.minOrNull()
    return if (fastest == null) "${online.size}/${state.results.size} 可用"
    else "${online.size}/${state.results.size} 可用 · ${fastest}ms"
}
