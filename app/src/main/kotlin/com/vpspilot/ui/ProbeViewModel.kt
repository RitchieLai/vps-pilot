package com.vpspilot.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vpspilot.core.model.NodeProtocol
import com.vpspilot.core.model.NodeRepository
import com.vpspilot.core.model.VpnEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ProbeState(
    val rows: Map<String, Map<String, Int?>> = emptyMap(),
    val message: String = "测试所有 VLESS 节点，可能消耗移动数据。HY2 暂不支持。",
    val running: Boolean = false
)

@HiltViewModel
class ProbeViewModel @Inject constructor(
    private val repo: NodeRepository,
    private val engine: VpnEngine
) : ViewModel() {
    val sites = linkedMapOf(
        "Google" to "https://www.google.com/generate_204",
        "GitHub" to "https://github.com/robots.txt",
        "ChatGPT" to "https://chatgpt.com/robots.txt",
        "Gemini" to "https://gemini.google.com/robots.txt",
        "YouTube" to "https://www.youtube.com/robots.txt"
    )
    private val current = MutableStateFlow(ProbeState())
    val state = current.asStateFlow()
    private var job: Job? = null

    fun toggle() {
        if (current.value.running) {
            job?.cancel()
            return
        }
        job = viewModelScope.launch {
            current.value = ProbeState(running = true, message = "读取节点…")
            try {
                val nodes = repo.allNodes().filter { it.protocol == NodeProtocol.VLESS }
                if (nodes.isEmpty()) {
                    current.value = ProbeState(message = "请先添加 VLESS 节点。当前内核不支持 HY2。")
                    return@launch
                }
                val keys = nodes.associateWith { "#${it.id} ${it.name}" }
                val credentials = repo.credentialResolver()
                var rows: Map<String, Map<String, Int?>> = keys.values.associateWith { emptyMap() }
                var done = 0
                var failed = 0
                for ((node, key) in keys) {
                    for ((name, url) in sites) {
                        ensureActive()
                        current.value = ProbeState(rows, "$done/${nodes.size * sites.size} · $key · $name", true)
                        val ms = try {
                            engine.testNodeLatency(node, credentials, url)?.takeIf { it.success }?.latencyMs
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            null
                        }
                        ensureActive()
                        if (ms == null) failed++
                        rows = rows + (key to (rows.getValue(key) + (name to ms)))
                        done++
                        current.value = ProbeState(rows, "共 $done 项，失败 $failed 项", true)
                    }
                }
            } catch (e: CancellationException) {
                current.value = current.value.copy(message = "测试已取消")
                throw e
            } catch (_: Exception) {
                current.value = current.value.copy(message = "无法读取节点或凭据")
            } finally {
                current.value = current.value.copy(running = false)
            }
        }
    }
}
