package com.vpspilot.feature.dashboard

import com.vpspilot.core.model.DashboardData
import com.vpspilot.core.model.UiState

/**
 * 首页 UI 状态。
 *
 * 明确区分「加载 / 成功 / 空 / 错误」，供不同状态的 UI 呈现。
 */
data class DashboardUiState(
    val traffic: NodeTraffic = NodeTraffic(),
    val liveVpn: com.vpspilot.core.model.VpnState = com.vpspilot.core.model.VpnState.Disconnected,
    val selectedServer: ServerOption? = null,
    val pendingKey: DashboardKey? = null,
    val dataState: UiState<DashboardData> = UiState.Loading,

    /** 是否正在手动刷新 */
    val isRefreshing: Boolean = false,

    /** 是否正在测试网站延迟 */
    val activeSite: String? = null,
    val isTestingSites: Boolean = false,
    val probeLabel: String = "",
    val results: Map<String, Int?> = emptyMap(),
    val targets: List<String> = emptyList(),

    /** 是否正在切换服务器 */
    val isSwitchingServer: Boolean = false,

    /** 可用服务器列表（供顶部下拉切换） */
    val availableServers: List<ServerOption> = emptyList(),

    /** 服务器切换下拉是否展开 */
    val isServerMenuExpanded: Boolean = false
)

/** 顶部下拉中的服务器选项 */
data class ServerOption(
    val id: Long,
    val name: String,
    val isOnline: Boolean?
)

/**
 * 首页用户事件。
 */
data class DashboardKey(val serverId: Long, val host: String, val port: Int, val type: String, val hex: String)

sealed interface DashboardEvent {
    data class Sites(val names: List<String>) : DashboardEvent
    data class Trust(val key: DashboardKey) : DashboardEvent
    /** 手动刷新 */
    data object Refresh : DashboardEvent

    /** 切换服务器 */
    data class SelectServer(val serverId: Long) : DashboardEvent

    /** 展开/收起服务器下拉 */
    data class ToggleServerMenu(val expanded: Boolean) : DashboardEvent

    /** VPN 连接 / 断开 */
    data object ToggleVpnConnection : DashboardEvent

    /** 重新测试网站延迟 */
    data class RetestSite(val name: String) : DashboardEvent
    data object RetestSites : DashboardEvent

    /** 快捷操作：打开 SSH 终端 */
    data object OpenTerminal : DashboardEvent

    /** 快捷操作：文件管理 */
    data object OpenFiles : DashboardEvent

    /** 快捷操作：网络诊断 */
    data object OpenDiagnostics : DashboardEvent

    /** 快捷操作：查看日志 */
    data object OpenLogs : DashboardEvent
}

data class TrafficSample(val at: Long, val up: Long?, val down: Long?)

data class NodeTraffic(
    val session: com.vpspilot.core.model.VpnState.Connected? = null,
    val samples: List<TrafficSample> = emptyList(),
    val sent: Long? = null,
    val received: Long? = null
)
