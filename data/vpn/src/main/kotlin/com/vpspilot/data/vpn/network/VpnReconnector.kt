package com.vpspilot.data.vpn.network

import com.vpspilot.core.model.VpnEngine
import com.vpspilot.core.model.VpnState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 网络切换 → VPN 自动重连。
 *
 * 场景：Wi-Fi 切到蜂窝（或反之）时，原有 TCP 连接会失效，
 * 但 VpnEngine 的 state 可能还停留在 Connected。
 *
 * 本类监听 [NetworkMonitor.observe]，当**从 Connected 状态下检测到网络类型变化**时，
 * 触发一次断开+重连（走 VpnEngine 的 stop/start）。
 *
 * ⚠️ 只在「已连接」时重连——未连接时不会自作主张去连节点。
 */
class VpnReconnector(
    private val engine: VpnEngine,
    private val monitor: NetworkMonitor,
    private val scope: CoroutineScope
) {

    private var job: Job? = null
    private var lastType: NetworkType? = null
    /** 重连防抖：短时间内多次网络抖动只重连一次 */
    private var lastReconnectAt: Long = 0L

    companion object {
        /** 防抖窗口（毫秒） */
        const val DEBOUNCE_MS = 1500L
        /** 重连前等待，让底层网络先稳定 */
        const val SETTLE_DELAY_MS = 800L
    }

    /**
     * 开始监听。
     *
     * @param reconnect 重连动作（由调用方提供：拿当前节点调 engine.start）
     * @param onReconnecting 正在重连时回调（供 UI 显示）
     * @param onReconnected 重连完成回调
     */
    fun start(
        reconnect: suspend () -> Unit,
        onReconnecting: (String) -> Unit = {},
        onReconnected: () -> Unit = {}
    ) {
        if (job != null) return   // 已在监听

        lastType = monitor.currentState().type

        job = scope.launch {
            monitor.observe().collect { state ->
                val previous = lastType
                if (previous == state.type) return@collect
                lastType = state.type

                // 只在 Connected 时重连
                val current = engine.state.value
                if (current !is VpnState.Connected) return@collect

                val now = System.currentTimeMillis()
                if (now - lastReconnectAt < DEBOUNCE_MS) return@collect
                lastReconnectAt = now

                onReconnecting(
                    "网络从 ${previous?.name ?: "未知"} 切换到 ${state.type.name}，正在重连…"
                )

                // 等网络稳定一点再重连
                delay(SETTLE_DELAY_MS)

                runCatching {
                    engine.stop()
                    reconnect()   // 由调用方用「当前节点」重新 start
                }

                onReconnected()
            }
        }
    }

    /** 停止监听 */
    fun stop() {
        job?.cancel()
        job = null
    }
}
