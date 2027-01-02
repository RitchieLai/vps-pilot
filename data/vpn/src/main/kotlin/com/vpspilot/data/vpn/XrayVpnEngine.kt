package com.vpspilot.data.vpn

import com.vpspilot.core.model.uiText
import android.util.Log
import com.vpspilot.core.model.NodeLatencyResult
import com.vpspilot.core.model.NodeCredentialResolver
import com.vpspilot.core.model.ProxyNode
import com.vpspilot.core.model.RouteMode
import com.vpspilot.core.model.VpnEngine
import com.vpspilot.core.model.VpnError
import com.vpspilot.core.model.VpnHealth
import com.vpspilot.core.model.VpnState
import com.vpspilot.core.model.VpnTraffic
import com.vpspilot.data.vpn.config.XrayConfigBuilder
import kotlinx.coroutines.CancellationException
import com.vpspilot.data.vpn.service.VpsPilotVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import java.io.File

/**
 * 基于 Xray 内核（libv2ray.aar）的 VPN 引擎实现。
 *
 * 使用的真实 API（经 javap 核对 libv2ray.aar）：
 * - `Libv2ray.newCoreController(CoreCallbackHandler)`
 * - `CoreController.startLoop(configContent, tunFd)` / `stopLoop()`
 * - `Libv2ray.measureOutboundDelay(configContent, url)` —— 独立节点测速
 * - `CoreController.queryAllOutboundTrafficStats()`
 *
 * 状态机严格对应真实内核状态：
 *   Disconnected → Preparing → Connecting → Connected
 *   错误时 → Error(reason)
 * **绝不因用户点击就标为已连接**。
 */
class XrayVpnEngine(
    private val configDir: File,
    private val appContext: android.content.Context? = null,
    private val loadDomains: () -> List<String>
) : VpnEngine {

    companion object {
        private const val TAG = "XrayVpnEngine"

    }

    init {
        // 升级时清理旧版遗留的含凭据配置。仅处理本应用生成的文件名。
        configDir.listFiles()?.filter { it.isFile &&
            (it.name == "xray_active.json" || it.name.matches(Regex("xray_test_[0-9]+[.]json")))
        }?.forEach { it.delete() }
    }

    private val _state = MutableStateFlow<VpnState>(VpnState.Disconnected)
    override val state: StateFlow<VpnState> = _state.asStateFlow()

    private val _health = MutableStateFlow(VpnHealth())
    override val health: StateFlow<VpnHealth> = _health.asStateFlow()

    private val _traffic = MutableStateFlow(VpnTraffic())
    override val traffic: StateFlow<VpnTraffic> = _traffic.asStateFlow()

    @Volatile private var controller: CoreController? = null
    @Volatile private var stopped = kotlinx.coroutines.CompletableDeferred<Unit>()

    override suspend fun awaitTermination() {
        val signal = stopped
        while (isRunning()) {
            if (kotlinx.coroutines.withTimeoutOrNull(30_000L) { signal.await(); true } == true) return
        }
    }
    override fun isRunning(): Boolean = controller?.isRunning == true

    override suspend fun start(
        node: ProxyNode,
        credentials: NodeCredentialResolver,
        routeMode: RouteMode
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            _state.value = VpnState.Preparing

            // 1. 解析凭据（从 Keystore）
            val credential = credentials.resolve(node)
            if (credential.isNullOrBlank()) {
                _state.value = VpnState.Error(
                    uiText("无法取得节点凭据", "Cannot load node credentials"), VpnError.AUTH_FAILED
                )
                return@withContext false
            }

            // 2. 生成 Xray 配置文件
            val exitPort = java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1")).use { it.localPort }
            val rules = routeMode == RouteMode.Rules || routeMode == RouteMode.RulesProxyDns
            val cm = if (rules) appContext?.getSystemService(android.net.ConnectivityManager::class.java) else null
            // Never proxy the shared system download manager by UID.
            val playUids = if (cm == null) emptySet<Int>() else
                listOf("com.android.vending", "com.google.android.gms", "com.google.android.gsf")
                    .mapNotNull { pkg -> runCatching { appContext?.packageManager?.getPackageUid(pkg, 0) }.getOrNull() }
                    .filter { it >= 10000 }.toSet()
            val configJson = XrayConfigBuilder.buildForNode(
                exitQueryPort = exitPort,
                node = node,
                credential = credential,
                localSocksPort = 10808, systemTun = true,
                playUids = playUids,
                tcpCompat = appContext?.getSharedPreferences("vpn_route", 0)?.getBoolean("tcp_compat", false) == true,
                proxyDomains = if (rules) loadDomains() else null,
                splitDns = routeMode == RouteMode.Rules
            )

            _state.value = VpnState.Connecting(node.name, node.protocol.displayName)

            // 3. 启动内核（把 TUN fd 交给它）
            val signal = kotlinx.coroutines.CompletableDeferred<Unit>()
            stopped = signal
            val ctrl = Libv2ray.newCoreController(object : CoreCallbackHandler {
                override fun onEmitStatus(code: Long, message: String?): Long {
                    return 0
                }

                override fun shutdown(): Long {
                    signal.complete(Unit)
                    return 0
                }
                override fun startup(): Long = 0
            })

            // tunFd 由 VpsPilotVpnService 建立后通过参数注入；
            // 此处若无 TUN（例如仅做延迟测试），传 -1
            val tunFd = requireNotNull(VpsPilotVpnService.tunFd.value)
            if (cm != null && playUids.isNotEmpty()) {
                ctrl.registerProcessFinder(libv2ray.ProcessFinder { network, src, sport, dst, dport ->
                    try {
                        val protocol = when (network) {
                            "tcp" -> android.system.OsConstants.IPPROTO_TCP
                            "udp" -> android.system.OsConstants.IPPROTO_UDP
                            else -> return@ProcessFinder -1L
                        }
                        cm.getConnectionOwnerUid(protocol,
                            java.net.InetSocketAddress(android.net.InetAddresses.parseNumericAddress(src), sport.toInt()),
                            java.net.InetSocketAddress(android.net.InetAddresses.parseNumericAddress(dst), dport.toInt())
                        ).toLong()
                    } catch (_: Exception) { -1L }
                })
            }
            try {
                ctrl.startLoop(configJson, tunFd)
            } finally {
                if (!ctrl.isRunning) ctrl.registerProcessFinder(null)
            }
            controller = ctrl

            // 4. 只有内核报告运行中，才认为已连接
            if (ctrl.isRunning) {
                _traffic.value = VpnTraffic()
                _state.value = VpnState.Connected(
                    nodeName = node.name,
                    protocol = node.protocol.displayName,
                    connectedSince = System.currentTimeMillis(),
                    exitQueryPort = exitPort
                )
                _health.value = _health.value.copy(
                    serviceRunning = tunFd >= 0,
                    nodeReachable = false
                )
                true
            } else {
                _state.value = VpnState.Error(
                    uiText("内核启动后未进入运行状态", "Core did not start"), VpnError.CORE_START_FAILED
                )
                false
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            _state.value = VpnState.Error(
                uiText("内核启动失败，请核对节点配置", "Check the node configuration"), VpnError.CORE_START_FAILED
            )
            false
        }
    }

    override suspend fun stop() = withContext(Dispatchers.IO) {
        _state.value = VpnState.Disconnecting
        runCatching { controller?.stopLoop() }
        stopped.complete(Unit)
        controller?.registerProcessFinder(null)
        controller = null
        _health.value = VpnHealth()
        _state.value = VpnState.Disconnected
    }

    /**
     * 独立测试单个节点延迟。
     *
     * 使用 `Libv2ray.measureOutboundDelay(configContent, url)` —— 内核原生能力，
     * **不改变当前 VPN 状态**（需求要求）。
     */
    private val probeLock = kotlinx.coroutines.sync.Mutex()

    override suspend fun testNodeLatency(
        node: ProxyNode, credentials: NodeCredentialResolver, url: String
    ): NodeLatencyResult? {
        probeLock.lock()
        try { return measureNode(node, credentials, url) } finally { probeLock.unlock() }
    }

    private suspend fun measureNode(
        node: ProxyNode,
        credentials: NodeCredentialResolver,
        url: String
    ): NodeLatencyResult? = withContext(Dispatchers.IO) {
        val credential = credentials.resolve(node) ?: return@withContext NodeLatencyResult(
            nodeId = node.id,
            latencyMs = null,
            success = false,
            errorMessage = uiText("无法取得凭据", "Cannot load credentials")
        )

        try {
            // 为被测节点单独生成配置（不与当前 VPN 共用）
            val configJson = XrayConfigBuilder.buildForNode(
                node = node,
                credential = credential,
                localSocksPort = 10809   // 独立端口，避免与当前 VPN 冲突
            )
            val delayMs = Libv2ray.measureOutboundDelay(configJson, url)

            if (delayMs >= 0) {
                NodeLatencyResult(
                    nodeId = node.id,
                    latencyMs = delayMs.toInt(),
                    success = true
                )
            } else {
                NodeLatencyResult(
                    nodeId = node.id,
                    latencyMs = null,
                    success = false,
                    errorMessage = uiText("握手失败或超时", "Handshake failed or timed out")
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            NodeLatencyResult(
                nodeId = node.id,
                latencyMs = null,
                success = false,
                errorMessage = when {
                    e.message.orEmpty().contains("timeout", true) || e.message.orEmpty().contains("deadline", true) -> uiText("请求超时", "Request timed out")
                    e.message.orEmpty().contains("invalid status", true) -> uiText("网站响应状态异常", "Unexpected site response")
                    e.message.orEmpty().contains("config", true) || e is IllegalArgumentException -> uiText("节点配置不兼容", "Incompatible configuration")
                    else -> uiText("连接或握手失败，请核对传输方式与 Reality 参数", "Check transport and REALITY settings")
                }
            )
        }
    }

    override suspend fun startBatchTest(
        nodes: List<ProxyNode>,
        credentials: NodeCredentialResolver,
        onResult: (Long, NodeLatencyResult) -> Unit
    ) = withContext(Dispatchers.IO) {
        // 串行测试，避免瞬时大量连接
        nodes.forEach { node ->
            val r = testNodeLatency(node, credentials)
            if (r != null) onResult(node.id, r)
        }
    }

    // The native read consumes deltas, including any accumulated while off-screen.
    @Synchronized
    override fun readSessionTraffic(session: VpnState.Connected): VpnTraffic? {
        val ctrl = controller ?: return null
        if (_state.value !== session) return null
        val raw = runCatching { ctrl.queryAllOutboundTrafficStats() }.getOrNull() ?: return null
        val next = addProxyBytes(_traffic.value, raw)
        if (_state.value !== session || controller !== ctrl) return null
        _traffic.value = next
        return next
    }
}

internal fun addProxyBytes(previous: VpnTraffic, raw: String): VpnTraffic {
    var up = previous.totalUploadBytes
    var down = previous.totalDownloadBytes
    for (record in raw.split(';')) {
        val fields = record.split(',')
        if (fields.size != 3 || fields[0] != "proxy") continue
        val bytes = fields[2].toLongOrNull()?.takeIf { it > 0 } ?: continue
        when (fields[1]) {
            "uplink" -> up += bytes
            "downlink" -> down += bytes
        }
    }
    return previous.copy(totalUploadBytes = up, totalDownloadBytes = down)
}
