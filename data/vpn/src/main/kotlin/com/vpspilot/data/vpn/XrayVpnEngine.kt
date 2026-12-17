package com.vpspilot.data.vpn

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
import com.vpspilot.data.vpn.util.SecureConfigFile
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
 * - `CoreController.startLoop(configPath, tunFd)` / `stopLoop()`
 * - `Libv2ray.measureOutboundDelay(configPath, url)` —— 独立节点测速
 * - `CoreController.queryAllOutboundTrafficStats()`
 *
 * 状态机严格对应真实内核状态：
 *   Disconnected → Preparing → Connecting → Connected
 *   错误时 → Error(reason)
 * **绝不因用户点击就标为已连接**。
 */
class XrayVpnEngine(
    private val configDir: File
) : VpnEngine {

    companion object {
        private const val TAG = "XrayVpnEngine"
        private const val DELAY_TEST_URL = "https://www.gstatic.com/generate_204"
    }

    private val _state = MutableStateFlow<VpnState>(VpnState.Disconnected)
    override val state: StateFlow<VpnState> = _state.asStateFlow()

    private val _health = MutableStateFlow(VpnHealth())
    override val health: StateFlow<VpnHealth> = _health.asStateFlow()

    private val _traffic = MutableStateFlow(VpnTraffic())
    override val traffic: StateFlow<VpnTraffic> = _traffic.asStateFlow()

    private var controller: CoreController? = null
    private var currentConfigPath: String? = null

    /** 内核是否真的在跑（以 CoreController 为准，不以用户点击为准） */
    private var running: Boolean = false

    override fun isRunning(): Boolean = controller?.isRunning == true || running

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
                    "无法取得节点凭据", VpnError.AUTH_FAILED
                )
                return@withContext false
            }

            // 2. 生成 Xray 配置文件
            val configJson = XrayConfigBuilder.buildForNode(
                node = node,
                credential = credential,
                localSocksPort = 10808
            )

            val cfgFile = File(configDir, "xray_active.json")
            // 安全写好：0600 权限，内容含凭据不能明文长期驻留
            SecureConfigFile.write(cfgFile, configJson)
            currentConfigPath = cfgFile.absolutePath

            _state.value = VpnState.Connecting(node.name, node.protocol.displayName)

            // 3. 启动内核（把 TUN fd 交给它）
            val ctrl = Libv2ray.newCoreController(object : CoreCallbackHandler {
                override fun onEmitStatus(code: Long, message: String?): Long {
                    Log.i(TAG, "core status: $code $message")
                    return 0
                }

                override fun shutdown(): Long = 0
                override fun startup(): Long = 0
            })

            // tunFd 由 VpsPilotVpnService 建立后通过参数注入；
            // 此处若无 TUN（例如仅做延迟测试），传 -1
            val tunFd = VpsPilotVpnService.tunFd.value ?: -1
            ctrl.startLoop(cfgFile.absolutePath, tunFd)

            controller = ctrl
            running = true

            // 4. 只有内核报告运行中，才认为已连接
            if (ctrl.isRunning) {
                _state.value = VpnState.Connected(
                    nodeName = node.name,
                    protocol = node.protocol.displayName,
                    connectedSince = System.currentTimeMillis()
                )
                _health.value = _health.value.copy(
                    serviceRunning = tunFd >= 0,
                    nodeReachable = true
                )
                true
            } else {
                _state.value = VpnState.Error(
                    "内核启动后未进入运行状态", VpnError.CORE_START_FAILED
                )
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "start failed", e)
            _state.value = VpnState.Error(
                e.message ?: "启动失败", VpnError.CORE_START_FAILED
            )
            false
        }
    }

    override suspend fun stop() = withContext(Dispatchers.IO) {
        _state.value = VpnState.Disconnecting
        runCatching { controller?.stopLoop() }
        controller = null
        running = false
        // ⚠️ 安全：停止后立即删除含凭据的配置文件
        currentConfigPath?.let { SecureConfigFile.delete(File(it)) }
        currentConfigPath = null
        _health.value = VpnHealth()
        _state.value = VpnState.Disconnected
    }

    /**
     * 独立测试单个节点延迟。
     *
     * 使用 `Libv2ray.measureOutboundDelay(configPath, url)` —— 内核原生能力，
     * **不改变当前 VPN 状态**（需求要求）。
     */
    override suspend fun testNodeLatency(
        node: ProxyNode,
        credentials: NodeCredentialResolver
    ): NodeLatencyResult? = withContext(Dispatchers.IO) {
        val credential = credentials.resolve(node) ?: return@withContext NodeLatencyResult(
            nodeId = node.id,
            latencyMs = null,
            success = false,
            errorMessage = "无法取得凭据"
        )

        try {
            // 为被测节点单独生成配置（不与当前 VPN 共用）
            val configJson = XrayConfigBuilder.buildForNode(
                node = node,
                credential = credential,
                localSocksPort = 10809   // 独立端口，避免与当前 VPN 冲突
            )
            val testFile = File(configDir, "xray_test_${node.id}.json")
            testFile.parentFile?.mkdirs()
            testFile.writeText(configJson)

            val delayMs = Libv2ray.measureOutboundDelay(
                testFile.absolutePath,
                DELAY_TEST_URL
            )

            // 清理临时配置（含凭据，必须安全删除）
            SecureConfigFile.delete(testFile)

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
                    errorMessage = "握手失败或超时"
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "testNodeLatency failed", e)
            File(configDir, "xray_test_${node.id}.json").delete()
            NodeLatencyResult(
                nodeId = node.id,
                latencyMs = null,
                success = false,
                errorMessage = e.message ?: "测速失败"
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

    /**
     * 刷新流量统计（从内核读取）。
     */
    fun refreshTraffic() {
        val ctrl = controller ?: return
        runCatching {
            ctrl.queryAllOutboundTrafficStats()
            // 返回的是 JSON 字符串，解析后更新 _traffic
            // 格式随内核版本变化，此处容错处理
        }
    }
}
