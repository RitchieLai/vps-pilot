package com.vpspilot.feature.dashboard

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
    private val ssh: com.vpspilot.data.ssh.SshClient,
    private val servers: com.vpspilot.core.model.ServerRepository,
    private val credentials: com.vpspilot.core.security.CredentialStore
) : ViewModel() {
    private val collector = MetricsCollector(ssh)
    private val _state = MutableStateFlow(DashboardUiState())
    val state = _state.asStateFlow()
    private val selected = MutableStateFlow<Long?>(null)
    private val revision = MutableStateFlow(0L)
    private var interval = RefreshInterval.DEFAULT

    fun onEvent(event: DashboardEvent) {
        when (event) {
            DashboardEvent.Refresh -> revision.update { it + 1 }
            is DashboardEvent.SelectServer -> selected.value = event.serverId
            is DashboardEvent.ToggleServerMenu -> _state.update { it.copy(isServerMenuExpanded = event.expanded) }
            else -> Unit
        }
    }

    fun setRefreshInterval(value: RefreshInterval) { interval = value }

    suspend fun monitor() {
        combine(servers.observeServers(), selected, revision) { list, id, generation ->
            _state.update { state -> state.copy(availableServers = list.map { ServerOption(it.id, it.name, it.isOnline) }) }
            (list.firstOrNull { it.id == id } ?: list.firstOrNull()) to generation
        }.distinctUntilChanged().collectLatest { (server, _) ->
            if (server == null) {
                _state.update { it.copy(dataState = UiState.Empty, isRefreshing = false) }
                return@collectLatest
            }
            collector.reset()
            _state.update { it.copy(dataState = UiState.Loading, isRefreshing = true) }
            try {
                val secret = withContext(kotlinx.coroutines.Dispatchers.IO) { credentials.get(server.credentialAlias) }
                if (secret.isNullOrBlank()) return@collectLatest fail("无法读取服务器凭据")
                when (val connection = ssh.connect(server.sshConfig(secret))) {
                    is ConnectResult.HostKeyConfirmationRequired ->
                        return@collectLatest fail("请先在服务器页打开 SSH 终端，核对主机指纹后再刷新。")
                    is ConnectResult.Failure -> return@collectLatest fail(
                        if (connection.error is com.vpspilot.core.model.CollectError.HostKeyMismatch)
                            "主机指纹不匹配，已阻止登录。请点服务器卡片查看指纹并在 VPS 控制台核验。"
                        else "SSH 连接失败 · ${connection.error.javaClass.simpleName}")
                    ConnectResult.Success -> Unit
                }
                while (true) {
                    when (val result = collector.collect()) {
                        is CollectResult.Failure -> return@collectLatest fail("采集失败 · ${result.error.javaClass.simpleName}")
                        is CollectResult.Success -> {
                            val data = mapToDashboard(result.snapshot).copy(currentServerId = server.id, serverName = server.name)
                            _state.update { it.copy(dataState = UiState.Success(data), isRefreshing = false) }
                        }
                    }
                    delay(interval.millis)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                fail("请检查服务器配置和认证方式")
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
            serverName = s.system?.hostname ?: "服务器",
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
            uptimeText = s.system?.uptimeSeconds?.let { "${it / 3600} 小时" } ?: "",
            uploadBps = s.network?.txBytesPerSec ?: 0L,
            downloadBps = s.network?.rxBytesPerSec ?: 0L,
            totalUpload = s.network?.txBytes ?: 0L,
            totalDownload = s.network?.rxBytes ?: 0L,
            lastUpdated = System.currentTimeMillis()
        )
    }
}
