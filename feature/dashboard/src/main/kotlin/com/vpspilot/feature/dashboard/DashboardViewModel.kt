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
    private val collector: MetricsCollector
) : ViewModel() {

    private val _state = MutableStateFlow(DashboardUiState())
    val state: StateFlow<DashboardUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    /** 处理 UI 事件 */
    fun onEvent(event: DashboardEvent) {
        when (event) {
            DashboardEvent.Refresh -> refresh()
            is DashboardEvent.SelectServer -> {
                _state.update { it.copy(isSwitchingServer = true) }
                collector.reset()
                refresh()
            }
            is DashboardEvent.ToggleServerMenu ->
                _state.update { it.copy(isServerMenuExpanded = event.expanded) }
            DashboardEvent.ToggleVpnConnection -> Unit   // 由 VPN 模块接管
            DashboardEvent.RetestSites -> Unit            // 由测速模块接管
            else -> Unit
        }
    }

    /** 执行一次采集 */
    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true, isSwitchingServer = false) }

            val result = collector.collect()

            when (result) {
                is CollectResult.Success -> {
                    val snapshot = result.snapshot
                    val data = mapToDashboard(snapshot)
                    _state.update {
                        it.copy(
                            dataState = UiState.Success(data),
                            isRefreshing = false
                        )
                    }
                }
                is CollectResult.Failure -> {
                    _state.update {
                        it.copy(
                            dataState = UiState.Error(
                                message = result.error.toString(),
                                isNetworkError = true
                            ),
                            isRefreshing = false
                        )
                    }
                }
            }
        }
    }

    /** 设置刷新频率 */
    fun setRefreshInterval(interval: RefreshInterval) {
        collector.reset()
    }

    /** 设置前后台状态 */
    fun setActivity(activity: CollectionActivity) = Unit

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
