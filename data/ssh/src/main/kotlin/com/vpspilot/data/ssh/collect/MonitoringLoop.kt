package com.vpspilot.data.ssh.collect

import com.vpspilot.core.model.CollectError
import com.vpspilot.core.model.CollectResult
import com.vpspilot.data.ssh.ConnectResult
import com.vpspilot.data.ssh.SshClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 监控采集循环。
 *
 * 职责：
 * - 按频率循环采集
 * - 断线自动重连（指数退避）
 * - 处理服务器重启（计数器归零）
 * - 前台/后台降频
 *
 * 不依赖 Android，仅用协程 → 可直接单元测试。
 */
class MonitoringLoop(
    private val ssh: SshClient,
    private val collector: MetricsCollector,
    private val backoff: ReconnectBackoff = ReconnectBackoff()
) {

    private val _snapshot = MutableStateFlow<CollectResult?>(null)
    val snapshot: StateFlow<CollectResult?> = _snapshot.asStateFlow()

    private val mutex = Mutex()
    private var running = false

    /** 当前活跃级别，由 UI 层更新 */
    @Volatile
    private var activity: CollectionActivity = CollectionActivity.FOREGROUND

    /** 用户设定的刷新频率 */
    @Volatile
    private var interval: RefreshInterval = RefreshInterval.DEFAULT

    fun setActivity(a: CollectionActivity) { activity = a }
    fun setInterval(i: RefreshInterval) { interval = i }

    /**
     * 启动采集循环。
     *
     * 这是循环体，应在协程作用域内调用；取消作用域即停止。
     */
    suspend fun run(connectConfigFactory: () -> com.vpspilot.data.ssh.SshConnectionConfig) {
        mutex.withLock {
            if (running) return
            running = true
        }

        try {
            while (running) {
                val effective = CollectionPacing.effectiveIntervalMs(interval, activity)
                if (effective == null) {
                    // IDLE：停止采集，等待被唤醒
                    delay(5_000)
                    continue
                }

                // 确保连接
                if (!ssh.isConnected()) {
                    val connected = tryConnect(connectConfigFactory)
                    if (!connected) {
                        // 重连失败：按退避等待
                        val wait = backoff.nextDelayMs()
                        if (wait == null) {
                            // 重试耗尽，停止循环
                            running = false
                            break
                        }
                        delay(wait)
                        continue
                    }
                    backoff.reset()
                }

                val result = collector.collect()
                _snapshot.value = result

                if (result is CollectResult.Failure) {
                    // 采集失败：可能是连接断了
                    if (result.error is CollectError.CommandTimeout ||
                        result.error is CollectError.SshConnectFailed) {
                        ssh.disconnect()
                    }
                }

                delay(effective)
            }
        } finally {
            running = false
        }
    }

    /** 停止循环 */
    fun stop() {
        running = false
    }

    private suspend fun tryConnect(
        factory: () -> com.vpspilot.data.ssh.SshConnectionConfig
    ): Boolean {
        return try {
            when (ssh.connect(factory())) {
                ConnectResult.Success -> true
                is ConnectResult.Failure -> false
                is ConnectResult.HostKeyConfirmationRequired -> false
            }
        } catch (e: Exception) {
            false
        }
    }

    /** 当前是否在运行 */
    fun isRunning(): Boolean = running
}
