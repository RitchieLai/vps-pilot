package com.vpspilot.data.db.work

import com.vpspilot.core.model.CollectResult
import com.vpspilot.core.model.ServerRepository
import com.vpspilot.data.db.dao.ServerDao
import com.vpspilot.data.db.entity.ServerMetricEntity
import com.vpspilot.data.ssh.collect.MetricsCollector
import kotlinx.coroutines.flow.firstOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 周期监控的实际执行逻辑。
 *
 * 由 app 的 Hilt 容器注入给 [MonitorWorker]。
 *
 * 职责：
 * 1. 对当前选中的服务器执行一次采集
 * 2. 把快照写入 server_metric 表
 *
 * ⚠️ 这是「只读采集 + 本地入库」，不做任何破坏性操作。
 */
@Singleton
class DefaultMonitorTaskHandler @Inject constructor(
    private val collector: MetricsCollector,
    private val serverRepository: ServerRepository,
    private val serverDao: ServerDao
) : MonitorTaskHandler {

    override suspend fun runOnce() {
        val servers = serverRepository.observeServersOnce()
        if (servers.isEmpty()) return

        // 只采集第一台（当前选中），避免一次任务打多台服务器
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
        }
    }
}

/**
 * 一次性取服务器列表（供后台任务用，不走 Flow）。
 */
private suspend fun ServerRepository.observeServersOnce(): List<com.vpspilot.core.model.ServerListItem> =
    observeServers().firstOrNull() ?: emptyList()
