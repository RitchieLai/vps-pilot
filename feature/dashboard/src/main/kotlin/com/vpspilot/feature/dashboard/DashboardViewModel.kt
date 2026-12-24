package com.vpspilot.feature.dashboard

import com.vpspilot.core.model.uiText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vpspilot.core.model.CollectResult
import com.vpspilot.core.model.DashboardData
import com.vpspilot.core.model.UiState
import com.vpspilot.data.ssh.collect.CollectionActivity
import com.vpspilot.data.ssh.collect.MetricsCollector
import com.vpspilot.data.ssh.collect.RefreshInterval
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.vpspilot.data.ssh.sshConfig
import com.vpspilot.data.ssh.ConnectResult
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable

/**
 * 首页 ViewModel。
 *
 * 职责：
 * - 调 MetricsCollector 采集
 * - 把 CollectResult 映射成 DashboardData
 * - 处理刷新频率与前后台切换
 * - 响应 UI 事件（刷新 / 切换服务器 / 重测延迟）
 */
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val pins: com.vpspilot.data.ssh.security.HostKeyStore,
    private val saved: androidx.lifecycle.SavedStateHandle,
    private val ssh: com.vpspilot.data.ssh.SshClient,
    private val servers: com.vpspilot.core.model.ServerRepository,
    private val credentials: com.vpspilot.core.security.CredentialStore
) : ViewModel() {
    private val collector = MetricsCollector(ssh)
    private val _state = MutableStateFlow(DashboardUiState())
    val state = _state.asStateFlow()
    private val selected = saved.getStateFlow<Long?>("serverId", null)
    private val revision = MutableStateFlow(0L)
    private var interval = RefreshInterval.DEFAULT

    fun onEvent(event: DashboardEvent) {
        when (event) {
            DashboardEvent.Refresh -> revision.update { it + 1 }
            is DashboardEvent.SelectServer -> {
                val option = _state.value.availableServers.firstOrNull { it.id == event.serverId } ?: return
                _state.update { it.copy(selectedServer = option, pendingKey = null, dataState = UiState.Loading, isRefreshing = true) }
                if (selected.value == event.serverId) revision.update { it + 1 }
                else saved["serverId"] = event.serverId
            }
            is DashboardEvent.Trust -> {
                val key = event.key
                if (_state.value.pendingKey != key || _state.value.selectedServer?.id != key.serverId) return
                synchronized(pins) {
                    if (pins.get(key.host, key.port) == null) pins.put(key.host, key.port, key.hex)
                }
                _state.update { it.copy(pendingKey = null) }
                revision.update { it + 1 }
            }
            is DashboardEvent.ToggleServerMenu -> _state.update { it.copy(isServerMenuExpanded = event.expanded) }
            else -> Unit
        }
    }

    fun setRefreshInterval(value: RefreshInterval) { interval = value }

    // Local counters cover this UID, including SSH. Never merge them with VPS totals.
    suspend fun sampleLocal(): Unit = withContext(kotlinx.coroutines.Dispatchers.IO) {
        val uid = android.os.Process.myUid()
        var previous: Triple<Long, Long, Long>? = null
        var rounds = 0
        while (true) {
            val tx = android.net.TrafficStats.getUidTxBytes(uid)
            val rx = android.net.TrafficStats.getUidRxBytes(uid)
            val clock = android.os.SystemClock.elapsedRealtime()
            val now = System.currentTimeMillis()
            val old = previous
            val elapsed = clock - (old?.first ?: clock)
            fun speed(total: Long, before: Long?): Long? =
                if (before == null || before < 0 || total < before || elapsed !in 1L..15000L) null
                else (total - before) * 1000L / elapsed
            val sample = TrafficSample(now, speed(tx, old?.second), speed(rx, old?.third))
            previous = Triple(clock, tx, rx)
            val details = rounds++ % 3 == 0
            val sockets = if (details) connectedSockets() else _state.value.local.connections
            val memory = if (!details) _state.value.local.rss else runCatching {
                java.io.File("/proc/self/status").useLines { lines ->
                    lines.first { it.startsWith("VmRSS:") }.substringAfter(':').trim().substringBefore(' ').toLong() * 1024L
                }
            }.getOrNull()
            _state.update { current ->
                val points = current.local.samples.filter { it.at in (now - 600000L) until now }
                current.copy(local = LocalTraffic((points + sample).takeLast(121),
                    tx.takeIf { it >= 0 }, rx.takeIf { it >= 0 }, sockets, memory))
            }
            delay(5000L)
        }
    }

    private fun connectedSockets(): Int? {
        val files = java.io.File("/proc/self/fd").listFiles() ?: return null
        var readable = false
        val peers = mutableSetOf<String>()
        for (file in files) {
            val target = runCatching { android.system.Os.readlink(file.path) }.getOrNull() ?: continue
            readable = true
            if (!target.startsWith("socket:[")) continue
            runCatching {
                android.os.ParcelFileDescriptor.fromFd(file.name.toInt()).use {
                    if (android.system.Os.getpeername(it.fileDescriptor) is java.net.InetSocketAddress) peers.add(target)
                }
            }
        }
        return peers.size.takeIf { readable }
    }

    private val monitorLock = kotlinx.coroutines.sync.Mutex()
    suspend fun monitor() {
        monitorLock.lock()
        try { runMonitor() } finally { monitorLock.unlock() }
    }

    private suspend fun runMonitor() {
        combine(servers.observeServers(), selected, revision) { list, id, generation ->
            _state.update { state -> state.copy(availableServers = list.map { ServerOption(it.id, it.name, it.isOnline) }) }
            Triple(list.firstOrNull { it.id == id } ?: list.firstOrNull(), generation, id)
        }.distinctUntilChanged().collectLatest { (server, _, _) ->
            if (server == null) {
                _state.update { it.copy(selectedServer = null, pendingKey = null, dataState = UiState.Empty, isRefreshing = false) }
                return@collectLatest
            }
            if (selected.value != server.id) {
                saved["serverId"] = server.id
                return@collectLatest
            }
            collector.reset()
            var baseline = false
            _state.update { it.copy(samples = if (it.selectedServer?.id == server.id) it.samples else emptyList(), selectedServer = ServerOption(server.id, server.name, null),
                pendingKey = null, dataState = it.dataState.takeIf { previous -> previous is UiState.Success && previous.data.currentServerId == server.id } ?: UiState.Loading, isRefreshing = true) }
            try {
                val secret = withContext(kotlinx.coroutines.Dispatchers.IO) { credentials.get(server.credentialAlias) }
                if (secret.isNullOrBlank()) return@collectLatest fail(uiText("无法读取服务器凭据", "Cannot load credentials"))
                val config = try { server.sshConfig(secret) } catch (_: IllegalArgumentException) {
                    return@collectLatest fail(uiText("主机指纹格式错误。请核实服务器 SSH 主机指纹后重新添加配置。", "Invalid host fingerprint. Verify it and add the server again."))
                }
                when (val connection = ssh.connect(config)) {
                    is ConnectResult.HostKeyConfirmationRequired -> {
                        _state.update { it.copy(isRefreshing = false,
                            dataState = UiState.Error(uiText("首次连接，核对主机指纹后即可开始监控", "Verify the host key to start monitoring")),
                            pendingKey = DashboardKey(server.id, server.host, server.port, connection.keyType, connection.fingerprint)) }
                        return@collectLatest
                    }
                    is ConnectResult.Failure -> {
                        val error = connection.error
                        if (error is com.vpspilot.core.model.CollectError.HostKeyMismatch) {
                            val expected = error.expected?.let { com.vpspilot.core.model.HostFingerprint.display(it) }
                            val actual = com.vpspilot.core.model.HostFingerprint.display(error.actual)
                            return@collectLatest fail(uiText("服务器主机指纹不匹配，已阻止登录。请在 VPS 控制台核验。\n预期 $expected\n收到 $actual", "Host key mismatch. Login blocked. Verify in the VPS console.\nExpected $expected\nReceived $actual"))
                        }
                        return@collectLatest fail(uiText("SSH 连接失败 · ${error.javaClass.simpleName}", "SSH failed · ${error.javaClass.simpleName}"))
                    }
                    ConnectResult.Success -> Unit
                }
                while (true) {
                    when (val result = collector.collect()) {
                        is CollectResult.Failure -> return@collectLatest fail(uiText("采集失败 · ${result.error.javaClass.simpleName}", "Monitoring failed · ${result.error.javaClass.simpleName}"))
                        is CollectResult.Success -> {
                            val data = mapToDashboard(result.snapshot).copy(currentServerId = server.id, serverName = server.name)
                            val net = result.snapshot.network
                            val now = System.currentTimeMillis()
                            val sample = TrafficSample(now, net?.txBytesPerSec.takeIf { baseline },
                                net?.rxBytesPerSec.takeIf { baseline })
                            baseline = net != null
                            _state.update { old ->
                                val history = old.samples.filter { it.at in (now - 600_000L) until now }
                                old.copy(dataState = UiState.Success(data), isRefreshing = false,
                                    samples = (history + sample).takeLast(121))
                            }
                        }
                    }
                    delay(maxOf(interval.millis.toLong(), 5_000L))
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                fail(uiText("请检查服务器配置和认证方式", "Check server and authentication settings"))
            } finally {
                withContext(NonCancellable) { ssh.disconnect() }
            }
        }
    }

    private fun fail(message: String) {
        _state.update { it.copy(dataState = UiState.Error(message), isRefreshing = false) }
    }

    private fun mapToDashboard(s: com.vpspilot.core.model.SystemSnapshot): DashboardData {
        return DashboardData(
            serverName = s.system?.hostname ?: uiText("服务器", "Server"),
            serverEndpoint = "",
            isOnline = true,
            cpuPercent = s.cpu?.totalPercent ?: 0f,
            memPercent = s.memory?.usagePercent ?: 0f,
            memDetail = s.memory?.let { "${it.usedKb / 1024} / ${it.totalKb / 1024} MB" } ?: "",
            diskPercent = s.disks.firstOrNull()?.usagePercent ?: 0f,
            diskDetail = s.disks.firstOrNull()?.let {
                "${it.usedKb / 1024 / 1024} / ${it.totalKb / 1024 / 1024} GB"
            } ?: "",
            loadText = s.system?.let { "${it.load1} ${it.load5} ${it.load15}" } ?: "",
            uptimeText = s.system?.uptimeSeconds?.let { uiText("${it / 3600} 小时", "${it / 3600} h") } ?: "",
            uploadBps = s.network?.txBytesPerSec ?: 0L,
            downloadBps = s.network?.rxBytesPerSec ?: 0L,
            totalUpload = s.network?.txBytes ?: 0L,
            totalDownload = s.network?.rxBytes ?: 0L,
            lastUpdated = System.currentTimeMillis()
        )
    }
}
