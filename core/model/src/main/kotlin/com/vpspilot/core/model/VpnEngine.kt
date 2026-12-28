package com.vpspilot.core.model

/**
 * VPN 状态机。
 *
 * 需求要求：**必须根据真实内核状态更新，不能因为用户点了连接按钮
 * 就把界面标成「已连接」**。
 */
sealed interface VpnState {
    /** 未连接 */
    data object Disconnected : VpnState

    /** 准备中（申请 VpnService 权限、初始化内核） */
    data object Preparing : VpnState

    /** 连接中（内核已启动，正在与节点握手） */
    data class Connecting(val nodeName: String, val protocol: String) : VpnState

    data class ProxyOnly(val nodeName: String) : VpnState

    /** 已连接 */
    data class Connected(
        val nodeName: String,
        val protocol: String,
        val exitIp: String? = null,
        val connectedSince: Long = 0L,
        val exitQueryPort: Int? = null
    ) : VpnState

    /** 重连中（网络切换等原因） */
    data class Reconnecting(val nodeName: String, val attempt: Int = 1) : VpnState

    /** 断开中 */
    data object Disconnecting : VpnState

    /** 错误 */
    data class Error(val message: String, val reason: VpnError) : VpnState
}

/**
 * VPN 错误类型。
 */
enum class VpnError(private val zh: String, private val en: String) {
    /** 用户未授予 VPN 权限 */
    PERMISSION_DENIED("未获得 VPN 权限", "VPN permission denied"),

    /** VPN 权限被系统撤销 */
    PERMISSION_REVOKED("VPN 权限被撤销", "VPN permission revoked"),

    /** 内核启动失败 */
    CORE_START_FAILED("内核启动失败", "Core failed to start"),

    /** 配置无效 */
    INVALID_CONFIG("节点配置无效", "Invalid node configuration"),

    /** 节点不可达 / 握手失败 */
    HANDSHAKE_FAILED("节点握手失败", "Node handshake failed"),

    /** 节点认证失败 */
    AUTH_FAILED("认证失败", "Authentication failed"),

    /** 路由设置失败（可能与现有 VPN 冲突） */
    ROUTE_SETUP_FAILED("路由设置失败", "Routing setup failed"),

    /** 未知错误 */
    UNKNOWN("未知错误", "Unknown error");
    val displayName get() = uiText(zh, en)
}

/**
 * 服务启动状态的三个独立维度。
 *
 * 需求明确要求区分这三者，不能混为一谈：
 * 1. VPN 服务已启动   —— VpnService 跑起来了
 * 2. 代理节点可用     —— 与节点握手成功
 * 3. 目标网站可访问   —— 实际访问测试通过
 */
data class VpnHealth(
    /** VPN 服务（VpnService / TUN）是否已启动 */
    val serviceRunning: Boolean = false,
    /** 代理节点是否已连通（握手成功） */
    val nodeReachable: Boolean = false,
    /** 目标网站是否可访问（可选，需主动探测） */
    val internetReachable: Boolean? = null
)

/**
 * 路由模式。
 */
sealed interface RouteMode {
    /** 全局代理：所有流量走 VPN */
    data object Global : RouteMode
    data object Rules : RouteMode
    data object RulesProxyDns : RouteMode

    /** 仅指定应用走代理 */
    data class OnlyApps(val packages: List<String>) : RouteMode

    /** 指定应用不走代理 */
    data class ExcludeApps(val packages: List<String>) : RouteMode
}

/**
 * 永远不走 VPN 的应用包名（如 SSH 管理连接所在应用）。
 *
 * 需求要求：正确处理 SSH 管理连接的路由选择。
 * 这些包名会被注入 VpnService.Builder.addDisallowedApplication()。
 */
object AlwaysBypassApps {
    val default: List<String> = listOf(
        "com.vpspilot",        // 本应用自身（SSH 管理）
        "com.termux"           // Termux
    )
}

/**
 * VPN 引擎接口。
 *
 * 需求要求：**定义独立的 VpnEngine 接口，将 UI、业务逻辑
 * 与具体代理内核解耦。后续允许替换内核或增加其他协议。**
 *
 * 实现者：XrayVpnEngine（基于 libv2ray.aar）
 */
interface VpnEngine {
    fun readSessionTraffic(session: VpnState.Connected): VpnTraffic? = null

    /** 当前状态（UI 订阅这个） */
    val state: kotlinx.coroutines.flow.StateFlow<VpnState>

    /** 健康度三维度 */
    val health: kotlinx.coroutines.flow.StateFlow<VpnHealth>

    /** 实时流量（字节/秒） */
    val traffic: kotlinx.coroutines.flow.StateFlow<VpnTraffic>

    /**
     * 启动 VPN。
     *
     * @param node 要连接的节点（含凭据别名）
     * @param credentials 凭据解析器（从 Keystore 取 UUID/密码）
     * @param routeMode 路由模式
     * @return 是否成功启动
     */
    suspend fun start(
        node: ProxyNode,
        credentials: NodeCredentialResolver,
        routeMode: RouteMode = RouteMode.Global
    ): Boolean

    /** 停止 VPN */
    suspend fun stop()

    /** 检查当前是否运行中 */
    fun isRunning(): Boolean

    /** Implementations may use native stop events to avoid frequent checks. */
    suspend fun awaitTermination() {
        while (isRunning()) kotlinx.coroutines.delay(30_000L)
    }

    /**
     * 独立测试某个节点的连通性。
     *
     * 需求要求：**测试节点 B 时不能影响当前正在使用的节点 A**。
     */
    suspend fun testNodeLatency(node: ProxyNode, credentials: NodeCredentialResolver, url: String = "https://www.gstatic.com/generate_204"): NodeLatencyResult?

    /**
     * 启动循环测速（不改变当前 VPN）。
     */
    suspend fun startBatchTest(
        nodes: List<ProxyNode>,
        credentials: NodeCredentialResolver,
        onResult: (Long, NodeLatencyResult) -> Unit
    )
}

/**
 * 凭据解析器。
 *
 * 凭据本体在 Android Keystore，模型里只存 alias。
 */
fun interface NodeCredentialResolver {
    /**
     * 取节点的凭据（UUID 或密码）。
     */
    suspend fun resolve(node: ProxyNode): String?
}

/**
 * 实时流量。
 */
data class VpnTraffic(
    val uploadBytesPerSec: Long = 0L,
    val downloadBytesPerSec: Long = 0L,
    val totalUploadBytes: Long = 0L,
    val totalDownloadBytes: Long = 0L
)

/**
 * 节点延迟测试结果。
 */
data class NodeLatencyResult(
    val nodeId: Long,
    val latencyMs: Int?,
    val success: Boolean,
    val errorMessage: String? = null,
    /** 测到的出口 IP（可选） */
    val exitIp: String? = null,
    val testedAt: Long = System.currentTimeMillis()
)

/** Shared by both screens. A service request alone does not mean connected. */
val VpnState.isActiveConnection: Boolean
    get() = this is VpnState.Connected || this is VpnState.ProxyOnly

fun VpnState.connectionLabel(): String = when (this) {
    VpnState.Disconnected -> uiText("未连接", "Disconnected")
    VpnState.Preparing -> uiText("准备中…", "Preparing…")
    is VpnState.Connecting -> uiText("连接中…", "Connecting…")
    is VpnState.Connected -> uiText("VPN 已启动", "VPN active")
    is VpnState.ProxyOnly -> uiText("仅本机代理 · 非系统 VPN", "Local proxy only")
    is VpnState.Reconnecting -> uiText("重连中…", "Reconnecting…")
    VpnState.Disconnecting -> uiText("断开中…", "Disconnecting…")
    is VpnState.Error -> uiText("连接失败", "Connection failed")
}

object DirectAppPolicy {
    const val SPLIT_DNS = "split_dns_domestic_v2"
    const val DEFAULT_SPLIT_DNS = false
    fun mode(rules: Boolean, lockdown: Boolean, splitDns: Boolean): RouteMode = when {
        !rules -> RouteMode.Global
        lockdown || !splitDns -> RouteMode.RulesProxyDns
        else -> RouteMode.Rules
    }
    const val KEY = "direct_packages"
    fun select(rules: Boolean, lockdown: Boolean, packages: Set<String>, own: String): Set<String> =
        if (!rules || lockdown) emptySet() else packages.filterTo(mutableSetOf()) {
            it != own && it.isNotBlank() && it != "android"
        }
}
