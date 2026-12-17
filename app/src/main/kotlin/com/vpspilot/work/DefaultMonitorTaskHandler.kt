package com.vpspilot.work

import com.vpspilot.core.model.CollectResult
import com.vpspilot.core.model.ServerRepository
import com.vpspilot.data.db.dao.ServerDao
import com.vpspilot.data.db.entity.ServerMetricEntity
import com.vpspilot.data.db.work.MonitorTaskHandler
import com.vpspilot.data.ssh.collect.MetricsCollector
import kotlinx.coroutines.flow.firstOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 周期监控的实际执行逻辑。
 *
 * 放在 app 层 —— 因为需要同时依赖 data:ssh（MetricsCollector）
 * 与 data:db（ServerDao / MonitorTaskHandler），
 * 若放在 data:db 会造成 data:db → data:ssh 的依赖。
 *
 * 职责：
 * 1. 对当前服务器执行一次采集
 * 2. 把快照写入 server_metric 表
 *
 * ⚠️ 只读采集 + 本地入库，无破坏性操作。
 */
@Singleton
class DefaultMonitorTaskHandler @Inject constructor(
    private val collector: MetricsCollector,
    private val serverRepository: ServerRepository,
    private val serverDao: ServerDao,
    private val alertCoordinator: com.vpspilot.data.db.alert.AlertCoordinator
) : MonitorTaskHandler {

    override suspend fun runOnce() {
        val servers = serverRepository.observeServers().firstOrNull() ?: return
        val target = servers.firstOrNull() ?: return

        val result = collector.collect()
        if (result is CollectResult.Success) {
            val s = result.snapshot
            serverDao.insertMetric(
                ServerMetricEntity(
                    serverId = target.id,
                    timestamp = System.currentTimeMillis(),
                    cpuPercent = s.cpu?.totalPercent ?: 0f,
                    memUsedKb = (s.memory?.usedKb ?: 0L),
                    memTotalKb = (s.memory?.totalKb ?: 0L),
                    swapUsedKb = (s.memory?.swapUsedKb ?: 0L),
                    swapTotalKb = (s.memory?.swapTotalKb ?: 0L),
                    diskUsedKb = (s.disks.firstOrNull()?.usedKb ?: 0L),
                    diskTotalKb = (s.disks.firstOrNull()?.totalKb ?: 0L),
                    load1 = s.system?.load1 ?: 0f,
                    load5 = s.system?.load5 ?: 0f,
                    load15 = s.system?.load15 ?: 0f,
                    uptimeSec = s.system?.uptimeSeconds ?: 0L,
                    rxBytes = s.network?.rxBytes ?: 0L,
                    txBytes = s.network?.txBytes ?: 0L,
                    sshLatencyMs = 0
                )
            )

            // 告警判定：把快照交给串联器，命中规则会发通知
            runCatching {
                alertCoordinator.onSnapshot(
                    snapshot = s,
                    serverId = target.id,
                    nowMs = System.currentTimeMillis()
                )
            }
        }
    }
}
