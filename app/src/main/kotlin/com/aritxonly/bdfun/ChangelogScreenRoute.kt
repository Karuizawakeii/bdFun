package com.aritxonly.bdfun

import androidx.compose.runtime.*
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.update.AppVersion
import com.aritxonly.bdfun.core.domain.update.UpdateRepository
import com.aritxonly.bdfun.core.domain.update.UpdateRelease
import com.aritxonly.bdfun.feature.update.application.UpdateStateHolder
import com.aritxonly.bdfun.ui.ChangelogContent
import kotlinx.coroutines.launch

private class LocalOnlyChangelogRepository : UpdateRepository {
    override suspend fun releases(): Outcome<List<UpdateRelease>> = Outcome.Success(emptyList())
}

@Composable
internal fun ChangelogScreenRoute() {
    val controller = remember { UpdateStateHolder(LocalOnlyChangelogRepository(),
        AppVersion(BuildConfig.VERSION_NAME.removeSuffix("-debug"), BuildConfig.VERSION_CODE)) }
    val state by controller.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { controller.check() }
    ChangelogContent(state.releases, state.checking, state.error) { scope.launch { controller.check() } }
}
