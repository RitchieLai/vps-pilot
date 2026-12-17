package com.vpspilot.data.db.alert

import com.vpspilot.data.db.entity.AlertRuleEntity

/**
 * 告警规则类型。
 */
enum class AlertType(val displayName: String) {
    /** 服务器连续 N 次连接失败 */
    SERVER_OFFLINE("服务器离线"),

    /** CPU 持续超过阈值 */
    CPU_HIGH("CPU 使用率过高"),

    /** 内存超过阈值 */
    MEMORY_HIGH("内存使用率过高"),

    /** 磁盘超过阈值 */
    DISK_HIGH("磁盘使用率过高"),

    /** VPN 意外断开 */
    VPN_DISCONNECTED("VPN 意外断开"),

    /** 节点连续测试失败 */
    NODE_UNREACHABLE("节点不可用"),

    /** 网站延迟持续超过阈值 */
    LATENCY_HIGH("延迟过高")
}

/**
 * 默认告警规则（需求指定的初始配置）。
 */
object DefaultAlertRules {

    /**
     * 生成默认规则集合。
     *
     * 阈值来源：需求明确给定
     */
    fun create(): List<AlertRuleEntity> = listOf(
        AlertRuleEntity(
            type = AlertType.SERVER_OFFLINE.name,
            threshold = 0f,
            consecutiveCount = 3,     // 连续 3 次连接失败
            cooldownMin = 30
        ),
        AlertRuleEntity(
            type = AlertType.CPU_HIGH.name,
            threshold = 90f,          // CPU 超过 90%
            consecutiveCount = 5,     // 连续 5 次（配合采样间隔即 5 分钟）
            cooldownMin = 30
        ),
        AlertRuleEntity(
            type = AlertType.MEMORY_HIGH.name,
            threshold = 90f,
            consecutiveCount = 3,
            cooldownMin = 30
        ),
        AlertRuleEntity(
            type = AlertType.DISK_HIGH.name,
            threshold = 90f,
            consecutiveCount = 3,
            cooldownMin = 60
        ),
        AlertRuleEntity(
            type = AlertType.VPN_DISCONNECTED.name,
            threshold = 0f,
            consecutiveCount = 1,
            cooldownMin = 10
        ),
        AlertRuleEntity(
            type = AlertType.NODE_UNREACHABLE.name,
            threshold = 0f,
            consecutiveCount = 3,
            cooldownMin = 30
        ),
        AlertRuleEntity(
            type = AlertType.LATENCY_HIGH.name,
            threshold = 500f,         // 默认 500ms，用户可改
            consecutiveCount = 3,
            cooldownMin = 30
        )
    )
}

/**
 * 告警判定器。
 *
 * 纯函数，无 Android 依赖，可单元测试。
 *
 * 职责：
 * 1. 判断当前样本是否触发告警
 * 2. 处理连续计数（连续 N 次才告警）
 * 3. 处理冷却时间（同一规则避免重复告警）
 * 4. 判断恢复
 */
class AlertEvaluator @javax.inject.Inject constructor() {

    /**
     * 判定结果。
     */
    sealed interface Decision {
        /** 无动作 */
        data object None : Decision

        /** 应发出告警 */
        data class Fire(val type: AlertType, val message: String) : Decision

        /** 应发出恢复通知 */
        data class Recover(val type: AlertType, val message: String) : Decision

        /** 处于冷却中，抑制本次告警 */
        data class Suppressed(val type: AlertType) : Decision
    }

    /**
     * 判定一次样本。
     *
     * @param rule 告警规则
     * @param value 当前值（使用率百分比 / 延迟毫秒 / 失败次数）
     * @param nowMs 当前时间戳
     * @param lastFiredAtMs 上次告警时间（null 表示从未告警）
     * @param wasInAlarm 上次判定是否处于告警状态（用于识别恢复）
     */
    fun evaluate(
        rule: AlertRuleEntity,
        value: Float,
        nowMs: Long,
        lastFiredAtMs: Long? = null,
        wasInAlarm: Boolean = false
    ): Decision {
        if (!rule.enabled) return Decision.None

        val type = AlertType.entries.firstOrNull { it.name == rule.type } ?: return Decision.None
        val triggered = isTriggered(type, rule.threshold, value, rule.consecutiveCount)

        // 恢复：之前告警中，现在不再触发
        if (wasInAlarm && !triggered) {
            if (rule.notifyOnRecovery) {
                return Decision.Recover(
                    type,
                    "${type.displayName} 已恢复正常"
                )
            }
            return Decision.None
        }

        if (!triggered) return Decision.None

        // 冷却检查
        val cooldownMs = rule.cooldownMin * 60_000L
        if (lastFiredAtMs != null && nowMs - lastFiredAtMs < cooldownMs) {
            return Decision.Suppressed(type)
        }

        return Decision.Fire(type, buildMessage(type, rule.threshold, value))
    }

    /**
     * 判断是否达到触发条件。
     *
     * @param consecutiveCount 规则里的连续次数要求（用于离线类告警）
     */
    private fun isTriggered(
        type: AlertType,
        threshold: Float,
        value: Float,
        consecutiveCount: Int
    ): Boolean =
        when (type) {
            AlertType.SERVER_OFFLINE,
            AlertType.NODE_UNREACHABLE ->
                value >= consecutiveCount.toFloat()

            // VPN 断开属事件型告警：发生 1 次即触发，不要求连续
            AlertType.VPN_DISCONNECTED -> value >= 1f

            AlertType.CPU_HIGH,
            AlertType.MEMORY_HIGH,
            AlertType.DISK_HIGH -> value >= threshold

            AlertType.LATENCY_HIGH -> value >= threshold
        }

    private fun buildMessage(type: AlertType, threshold: Float, value: Float): String =
        when (type) {
            AlertType.SERVER_OFFLINE -> "服务器连续连接失败，已判定离线"
            AlertType.VPN_DISCONNECTED -> "VPN 连接已意外断开"
            AlertType.NODE_UNREACHABLE -> "节点连续测试失败，可能不可用"
            AlertType.CPU_HIGH -> "CPU 使用率 ${value.toInt()}% 超过阈值 ${threshold.toInt()}%"
            AlertType.MEMORY_HIGH -> "内存使用率 ${value.toInt()}% 超过阈值 ${threshold.toInt()}%"
            AlertType.DISK_HIGH -> "磁盘使用率 ${value.toInt()}% 超过阈值 ${threshold.toInt()}%"
            AlertType.LATENCY_HIGH -> "延迟 ${value.toInt()}ms 超过阈值 ${threshold.toInt()}ms"
        }
}

/**
 * 夜间免打扰时段判定。
 */
object QuietHoursChecker {

    /**
     * 判断给定小时是否处于免打扰时段。
     *
     * 支持跨午夜（如 23:00 → 07:00）。
     */
    fun isQuietHour(currentHour: Int, startHour: Int, endHour: Int, enabled: Boolean): Boolean {
        if (!enabled) return false
        if (startHour == endHour) return false

        return if (startHour < endHour) {
            // 同一日内，如 1:00 → 6:00
            currentHour in startHour until endHour
        } else {
            // 跨午夜，如 23:00 → 7:00
            currentHour >= startHour || currentHour < endHour
        }
    }
}
