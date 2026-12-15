package com.aritxonly.bdfun.feature.settings.application

import com.aritxonly.bdfun.core.model.video.SponsorServerProbe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SponsorServerStatus(
    val checking: Boolean = false,
    val results: List<SponsorServerProbe> = emptyList(),
)

/** 设置页的节点健康检查；并发探测各节点，切换/关闭页面时取消旧任务。 */
class SponsorServerStatusStateHolder(
    private val scope: CoroutineScope,
    private val probe: suspend (String) -> SponsorServerProbe?,
) {
    private val mutable = MutableStateFlow(SponsorServerStatus())
    val state = mutable.asStateFlow()
    private var job: Job? = null

    fun check(servers: List<String>) {
        val targets = servers.distinct()
        job?.cancel()
        job = scope.launch {
            mutable.value = SponsorServerStatus(checking = true)
            val results = coroutineScope {
                targets.map { base ->
                    async {
                        try {
                            probe(base) ?: SponsorServerProbe(base, online = false, latencyMs = null)
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (_: Exception) {
                            SponsorServerProbe(base, online = false, latencyMs = null)
                        }
                    }
                }.awaitAll()
            }
            mutable.value = SponsorServerStatus(checking = false, results = results)
        }
    }

    fun close() {
        job?.cancel()
        job = null
    }
}
