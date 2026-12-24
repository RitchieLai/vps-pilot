package com.vpspilot.ui

import com.vpspilot.core.model.uiText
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
    val message: String = uiText("测试所有 VLESS / HY2 节点，可能消耗移动数据。", "Tests all VLESS / HY2 nodes. Mobile data may be used."),
    val running: Boolean = false
)

@HiltViewModel
class ProbeViewModel @Inject constructor(
    private val repo: NodeRepository,
    @dagger.hilt.android.qualifiers.ApplicationContext context: android.content.Context,
    private val engine: VpnEngine
) : ViewModel() {
    private val defaults = linkedMapOf(
        "Google" to "https://www.google.com/generate_204",
        "GitHub" to "https://github.com/robots.txt",
        "ChatGPT" to "https://chatgpt.com/robots.txt",
        "Gemini" to "https://gemini.google.com/robots.txt",
        "YouTube" to "https://www.youtube.com/robots.txt"
    )
    private val prefs = context.getSharedPreferences("latency_sites", 0)
    private fun resolve(names: List<String>) = names.filter { it.isNotBlank() }.associateWith {
        defaults[it] ?: "https://$it/"
    }
    private val selection = androidx.compose.runtime.mutableStateOf(
        resolve(prefs.getString("names", null)?.split('|') ?: defaults.keys.toList()))
    val sites get() = selection.value
    fun saveSites(names: List<String>) {
        pauseDashboard()
        lastKey = null
        prefs.edit().putString("names", names.joinToString("|")).apply()
        selection.value = resolve(names)
        current.value = ProbeState(message = "")
    }
    private val current = MutableStateFlow(ProbeState())
    val state = current.asStateFlow()
    private var job: Job? = null

    private var lastKey: Pair<Long?, Long?>? = null
    private var completedAt = 0L
    private var generation = 0L
    private var runningKey: Pair<Long?, Long?>? = null

    fun pauseDashboard() {
        generation++
        job?.cancel()
        job = null
        current.value = current.value.copy(running = false)
    }

    fun dashboard(preferred: Long?, network: Long?, manual: Boolean = false) {
        if (sites.isEmpty()) {
            current.value = ProbeState(message = uiText("点 ＋ 添加网站", "Tap + to add a website"))
            return
        }
        val key = preferred to network
        if (job?.isActive == true && runningKey == key) return
        if (!manual && key == lastKey && android.os.SystemClock.elapsedRealtime() - completedAt < 120_000L) return
        job?.cancel()
        val token = ++generation
        runningKey = key
        lastKey = null
        job = viewModelScope.launch {
            current.value = ProbeState(running = true, message = uiText("读取节点…", "Loading nodes…"))
            try {
                val nodes = repo.allNodes().filter { it.protocol.isImplemented }
                ensureActive()
                val node = nodes.firstOrNull { it.id == preferred } ?: nodes.firstOrNull()
                if (node == null) {
                    current.value = ProbeState(message = uiText("请先添加 VLESS / HY2 节点", "Add a VLESS / HY2 node first"))
                    return@launch
                }
                val credentials = repo.credentialResolver()
                var values = emptyMap<String, Int?>()
                current.value = ProbeState(message = node.name, running = true)
                for ((name, url) in sites) {
                    ensureActive()
                    val ms = engine.testNodeLatency(node, credentials, url)?.takeIf { it.success }?.latencyMs
                    ensureActive()
                    values = values + (name to ms)
                    current.value = ProbeState(mapOf(node.name to values), node.name, true)
                }
                lastKey = key
                completedAt = android.os.SystemClock.elapsedRealtime()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (token == generation) current.value = current.value.copy(message = uiText("无法读取节点或凭据", "Cannot load nodes or credentials"))
            } finally {
                if (token == generation) current.value = current.value.copy(running = false)
            }
        }
    }

    fun toggle() {
        if (sites.isEmpty()) {
            current.value = ProbeState(message = uiText("请在看板添加网站", "Add websites on the dashboard"))
            return
        }
        if (current.value.running) {
            job?.cancel()
            return
        }
        job = viewModelScope.launch {
            current.value = ProbeState(running = true, message = uiText("读取节点…", "Loading nodes…"))
            try {
                val nodes = repo.allNodes().filter { it.protocol.isImplemented }
                if (nodes.isEmpty()) {
                    current.value = ProbeState(message = uiText("请先添加 VLESS / HY2 节点。", "Add a VLESS / HY2 node."))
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
                        current.value = ProbeState(rows, uiText("共 $done 项，失败 $failed 项", "$done tests · $failed failed"), true)
                    }
                }
            } catch (e: CancellationException) {
                current.value = current.value.copy(message = uiText("测试已取消", "Test cancelled"))
                throw e
            } catch (_: Exception) {
                current.value = current.value.copy(message = uiText("无法读取节点或凭据", "Cannot load nodes or credentials"))
            } finally {
                current.value = current.value.copy(running = false)
            }
        }
    }
}
