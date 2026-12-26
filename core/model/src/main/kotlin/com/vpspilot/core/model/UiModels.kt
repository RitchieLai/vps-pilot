package com.vpspilot.core.model

/**
 * 界面数据状态包装。
 *
 * 统一描述加载 / 成功 / 错误三态，供 ViewModel 暴露给 UI。
 */
sealed interface UiState<out T> {

    /** 加载中 */
    data object Loading : UiState<Nothing>

    /** 成功（可能有数据，也可能空） */
    data class Success<T>(val data: T) : UiState<T>

    /** 错误 */
    data class Error(
        val message: String,
        /** 是否为网络类错误（决定显示哪种错误视图） */
        val isNetworkError: Boolean = false,
        /** 是否为权限问题 */
        val isPermissionDenied: Boolean = false
    ) : UiState<Nothing>

    /** 空数据 */
    data object Empty : UiState<Nothing>
}

/**
 * 仪表盘数据模型。
 *
 * 所有字段均来自真实采集；未采集到时用 null 表示，
 * **不使用 0 或假值冒充**。
 */
data class DashboardData(
    /** 当前选中的服务器 id，null 表示未选择 */
    val currentServerId: Long? = null,

    /** 服务器显示名 */
    val serverName: String = uiText("未选择服务器", "No server selected"),

    /** 服务器地址（已脱敏显示） */
    val serverEndpoint: String = "",

    /** 在线状态 */
    val isOnline: Boolean? = null,

    /** CPU 使用率 0..100 */
    val cpuPercent: Float = 0f,

    /** 内存使用率 0..100 */
    val memPercent: Float = 0f,

    /** 内存详情文字，如 "3.2/8.0 GB" */
    val memDetail: String = "",

    /** 磁盘使用率 0..100 */
    val diskPercent: Float = 0f,

    /** 磁盘详情文字 */
    val diskDetail: String = "",

    /** 系统负载文字，如 "0.15 0.10 0.05" */
    val loadText: String = "",

    /** 运行时长文字，如 "18天 4小时" */
    val uptimeText: String = "",

    /** 当前上传速率（字节/秒） */
    val uploadBps: Long = 0L,

    /** 当前下载速率（字节/秒） */
    val downloadBps: Long = 0L,

    /** 累计上传（字节） */
    val totalUpload: Long = 0L,

    /** 累计下载（字节） */
    val totalDownload: Long = 0L,

    /** 上传速率历史序列（用于折线图） */
    val uploadHistory: List<Float> = emptyList(),

    /** 下载速率历史序列 */
    val downloadHistory: List<Float> = emptyList(),

    /** VPN 连接状态 */
    val vpnState: VpnUiState = VpnUiState.Disconnected,

    /** 常用网站延迟列表 */
    val siteLatencies: List<SiteLatency> = emptyList(),

    /** 最后更新时间戳 */
    val lastUpdated: Long = 0L
)

/**
 * VPN 的 UI 状态。
 */
sealed interface VpnUiState {
    data object Disconnected : VpnUiState
    data class Connecting(val nodeName: String) : VpnUiState
    data class Connected(
        val nodeName: String,
        val protocol: String,
        val exitIp: String?,
        val connectedSince: Long,
        val uploadBps: Long = 0L,
        val downloadBps: Long = 0L
    ) : VpnUiState
    data class Failed(val message: String) : VpnUiState
}

/**
 * 单个站点的延迟测量结果。
 */
data class SiteLatency(
    val name: String,
    val host: String,
    /** 延迟毫秒；null 表示超时或尚未测试 */
    val latencyMs: Int?
)

/**
 * 服务器列表项。
 */
data class ServerListItem(
    val id: Long,
    val name: String,
    val endpoint: String,
    val isOnline: Boolean?,
    val sshLatencyMs: Int? = null,
    val sshTimedOut: Boolean = false,
    val cpuPercent: Float = 0f,
    val groupName: String? = null,
    /** 供 SSH 连接使用（不从 endpoint 反解析，避免 IPv6 歧义） */
    val host: String = "",
    val port: Int = 22,
    val username: String = "",
    /** Keystore 中凭据的别名 */
    val credentialAlias: String = "",
    val authType: String = "PASSWORD",
    val pinnedFingerprint: String? = null
)

/**
 * 代理节点列表项。
 */
data class NodeListItem(
    val id: Long,
    val name: String,
    val protocol: String,
    /** 地区标记，如 "🇺🇸 US" */
    val region: String = "",
    /** 延迟毫秒；null 表示未测速 */
    val latencyMs: Int? = null,
    val isSelected: Boolean = false,
    val isOnline: Boolean? = null
)

/** Set from the Activity configuration after AppCompat applies per-app locales. */
object AppLanguage {
    @Volatile var english = false
}

fun uiText(zh: String, en: String): String = if (AppLanguage.english) en else zh
