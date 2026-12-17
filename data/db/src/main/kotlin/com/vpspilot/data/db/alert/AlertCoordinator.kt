package com.vpspilot.data.db.alert

import com.vpspilot.core.model.SystemSnapshot
import com.vpspilot.data.db.dao.AlertEventDao
import com.vpspilot.data.db.dao.HistoryDao
import com.vpspilot.data.db.entity.AlertEventEntity
import com.vpspilot.data.db.entity.AlertRuleEntity
import java.util.concurrent.ConcurrentHashMap

/**
 * 告警串联器：把「采集数据」→「Evaluator 判定」→「Notifier 发送」串起来。
 *
 * 之前 AlertEvaluator 与 AlertNotifier 都写好了，但**没有任何调用方**。
 * 本类负责：
 * 1. 从采集到的快照提取各项指标值
 * 2. 逐个规则调 [AlertEvaluator.evaluate]
 * 3. Fire → 写事件 + 发通知；Recover → 发恢复通知 + 清通知
 * 4. 记住「上次告警时间」与「是否在告警中」（内存 + DB）
 */
class AlertCoordinator @javax.inject.Inject constructor(
    private val evaluator: AlertEvaluator,
    private val notifier: AlertNotifier,
    private val historyDao: HistoryDao,
    private val eventDao: AlertEventDao
) {

    /** 上次触发时间（规则 id → 时间戳） */
    private val lastFiredAt = ConcurrentHashMap<Long, Long>()

    /** 当前处于告警中的规则 */
    private val inAlarm = ConcurrentHashMap<Long, Boolean>()

    /**
     * 处理一次采集结果。
     *
     * @param snapshot 系统快照
     * @param serverId 服务器 id
     * @param nowMs 当前时间
     * @return 本次产生的通知条数
     */
    suspend fun onSnapshot(
        snapshot: SystemSnapshot,
        serverId: Long?,
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        val rules = historyDao.getEnabledAlertRules()
        if (rules.isEmpty()) return 0

        val currentHour = java.util.Calendar.getInstance().apply {
            timeInMillis = nowMs
        }.get(java.util.Calendar.HOUR_OF_DAY)

        // 夜间免打扰：从 DB 读设置（无记录则不开启）
        val quiet = historyDao.getQuietHours()
        val isQuiet = quiet != null && QuietHoursChecker.isQuietHour(
            currentHour = currentHour,
            startHour = quiet.startHour,
            endHour = quiet.endHour,
            enabled = quiet.enabled
        )

        var notified = 0

        for (rule in rules) {
            val value = extractValue(rule.type, snapshot) ?: continue

            val decision = evaluator.evaluate(
                rule = rule,
                value = value,
                nowMs = nowMs,
                lastFiredAtMs = lastFiredAt[rule.id],
                wasInAlarm = inAlarm[rule.id] == true
            )

            when (decision) {
                is AlertEvaluator.Decision.Fire -> {
                    lastFiredAt[rule.id] = nowMs
                    inAlarm[rule.id] = true
                    recordEvent(rule.type, serverId, "WARNING", decision.message, nowMs)

                    // 免打扰时段内不发通知（但事件仍然记录）
                    if (!isQuiet) {
                        notifier.notify(decision.type, decision.message)
                        notified++
                    }
                }

                is AlertEvaluator.Decision.Recover -> {
                    inAlarm[rule.id] = false
                    recordEvent(rule.type, serverId, "INFO", decision.message, nowMs)
                    if (!isQuiet) {
                        notifier.cancel(decision.type)
                        notified++
                    }
                }

                is AlertEvaluator.Decision.Suppressed -> Unit
                AlertEvaluator.Decision.None -> Unit
            }
        }
        return notified
    }

    /**
     * 从快照里提取规则需要的数值。
     *
     * 规则类型与取值的对应关系：
     * - CPU_HIGH / MEMORY_HIGH / DISK_HIGH → 对应使用率百分比
     * - LATENCY_HIGH → 暂不可得（需测速结果），返回 null 跳过
     * - 离线类 → 由连接结果驱动，不在快照里
     */
    private fun extractValue(ruleType: String, snapshot: SystemSnapshot): Float? {
        return when (ruleType) {
            AlertType.CPU_HIGH.name -> snapshot.cpu?.totalPercent
            AlertType.MEMORY_HIGH.name -> snapshot.memory?.usagePercent
            AlertType.DISK_HIGH.name -> snapshot.disks.firstOrNull()?.usagePercent
            else -> null
        }
    }

    private suspend fun recordEvent(
        type: String,
        targetId: Long?,
        severity: String,
        message: String,
        nowMs: Long
    ) {
        runCatching {
            eventDao?.insert(
                AlertEventEntity(
                    timestamp = nowMs,
                    type = type,
                    targetId = targetId,
                    severity = severity,
                    message = message,
                    notified = true
                )
            )
        }
    }

    /** 重置内存状态（换服务器 / 测试用） */
    fun reset() {
        lastFiredAt.clear()
        inAlarm.clear()
    }
}
