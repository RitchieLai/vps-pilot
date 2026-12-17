package com.vpspilot.data.db.alert

import com.vpspilot.data.db.entity.AlertRuleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AlertEvaluator 单元测试。
 */
class AlertEvaluatorTest {

    private val evaluator = AlertEvaluator()

    private fun rule(
        type: AlertType,
        threshold: Float = 90f,
        enabled: Boolean = true,
        cooldownMin: Int = 30,
        notifyOnRecovery: Boolean = true
    ) = AlertRuleEntity(
        type = type.name,
        enabled = enabled,
        threshold = threshold,
        consecutiveCount = 3,
        cooldownMin = cooldownMin,
        notifyOnRecovery = notifyOnRecovery
    )

    // ── 触发判定 ──

    @Test
    fun `CPU 超阈值应触发告警`() {
        val r = rule(AlertType.CPU_HIGH, threshold = 90f)
        val d = evaluator.evaluate(r, value = 95f, nowMs = 1_000_000L)
        assertTrue(d is AlertEvaluator.Decision.Fire)
        val fire = d as AlertEvaluator.Decision.Fire
        assertEquals(AlertType.CPU_HIGH, fire.type)
        assertTrue("消息应含数值", fire.message.contains("95%"))
    }

    @Test
    fun `CPU 未超阈值不告警`() {
        val r = rule(AlertType.CPU_HIGH, threshold = 90f)
        val d = evaluator.evaluate(r, value = 50f, nowMs = 1_000_000L)
        assertEquals(AlertEvaluator.Decision.None, d)
    }

    @Test
    fun `恰好等于阈值应触发`() {
        val r = rule(AlertType.CPU_HIGH, threshold = 90f)
        val d = evaluator.evaluate(r, value = 90f, nowMs = 1_000_000L)
        assertTrue(d is AlertEvaluator.Decision.Fire)
    }

    @Test
    fun `禁用的规则不告警`() {
        val r = rule(AlertType.CPU_HIGH, enabled = false)
        val d = evaluator.evaluate(r, value = 99f, nowMs = 1_000_000L)
        assertEquals(AlertEvaluator.Decision.None, d)
    }

    // ── 冷却 ──

    @Test
    fun `冷却期内重复告警被抑制`() {
        val r = rule(AlertType.CPU_HIGH, cooldownMin = 30)
        val now = 10_000_000L
        val lastFired = now - 5 * 60_000L   // 5 分钟前告警过

        val d = evaluator.evaluate(r, value = 95f, nowMs = now, lastFiredAtMs = lastFired)
        assertTrue(d is AlertEvaluator.Decision.Suppressed)
    }

    @Test
    fun `冷却期过后应重新告警`() {
        val r = rule(AlertType.CPU_HIGH, cooldownMin = 30)
        val now = 10_000_000L
        val lastFired = now - 31 * 60_000L  // 31 分钟前

        val d = evaluator.evaluate(r, value = 95f, nowMs = now, lastFiredAtMs = lastFired)
        assertTrue(d is AlertEvaluator.Decision.Fire)
    }

    // ── 恢复 ──

    @Test
    fun `告警后恢复正常应发恢复通知`() {
        val r = rule(AlertType.CPU_HIGH, notifyOnRecovery = true)
        val d = evaluator.evaluate(r, value = 30f, nowMs = 2_000_000L, wasInAlarm = true)
        assertTrue(d is AlertEvaluator.Decision.Recover)
    }

    @Test
    fun `关闭恢复通知时不发`() {
        val r = rule(AlertType.CPU_HIGH, notifyOnRecovery = false)
        val d = evaluator.evaluate(r, value = 30f, nowMs = 2_000_000L, wasInAlarm = true)
        assertEquals(AlertEvaluator.Decision.None, d)
    }

    @Test
    fun `未处于告警状态且正常时无动作`() {
        val r = rule(AlertType.CPU_HIGH)
        val d = evaluator.evaluate(r, value = 30f, nowMs = 2_000_000L, wasInAlarm = false)
        assertEquals(AlertEvaluator.Decision.None, d)
    }

    // ── 离线性类型 ──

    @Test
    fun `服务器连续失败计数达标应告警`() {
        val r = rule(AlertType.SERVER_OFFLINE, threshold = 0f)
        // value = 连续失败次数
        val d1 = evaluator.evaluate(r, value = 2f, nowMs = 1_000_000L)
        assertEquals(AlertEvaluator.Decision.None, d1)

        val d2 = evaluator.evaluate(r, value = 3f, nowMs = 1_000_000L)
        assertTrue(d2 is AlertEvaluator.Decision.Fire)
    }

    @Test
    fun `VPN 断开应触发告警`() {
        val r = rule(AlertType.VPN_DISCONNECTED, threshold = 0f)
        val d = evaluator.evaluate(r, value = 1f, nowMs = 1_000_000L)
        assertTrue(d is AlertEvaluator.Decision.Fire)
    }

    @Test
    fun `延迟超过阈值应告警`() {
        val r = rule(AlertType.LATENCY_HIGH, threshold = 500f)
        val d = evaluator.evaluate(r, value = 800f, nowMs = 1_000_000L)
        assertTrue(d is AlertEvaluator.Decision.Fire)
        assertTrue((d as AlertEvaluator.Decision.Fire).message.contains("800ms"))
    }

    // ── 夜间免打扰 ──

    @Test
    fun `免打扰跨午夜时段判定正确`() {
        // 23:00 → 07:00
        assertTrue(QuietHoursChecker.isQuietHour(23, 23, 7, enabled = true))
        assertTrue(QuietHoursChecker.isQuietHour(0, 23, 7, enabled = true))
        assertTrue(QuietHoursChecker.isQuietHour(6, 23, 7, enabled = true))
        assertFalse(QuietHoursChecker.isQuietHour(7, 23, 7, enabled = true))
        assertFalse(QuietHoursChecker.isQuietHour(12, 23, 7, enabled = true))
        assertFalse(QuietHoursChecker.isQuietHour(22, 23, 7, enabled = true))
    }

    @Test
    fun `免打扰同日时段判定正确`() {
        // 1:00 → 6:00
        assertTrue(QuietHoursChecker.isQuietHour(1, 1, 6, enabled = true))
        assertTrue(QuietHoursChecker.isQuietHour(5, 1, 6, enabled = true))
        assertFalse(QuietHoursChecker.isQuietHour(6, 1, 6, enabled = true))
        assertFalse(QuietHoursChecker.isQuietHour(0, 1, 6, enabled = true))
    }

    @Test
    fun `免打扰关闭时不生效`() {
        assertFalse(QuietHoursChecker.isQuietHour(3, 23, 7, enabled = false))
    }

    @Test
    fun `起止相同时不生效`() {
        assertFalse(QuietHoursChecker.isQuietHour(3, 5, 5, enabled = true))
    }

    // ── 默认规则 ──

    @Test
    fun `默认规则集合符合需求`() {
        val rules = DefaultAlertRules.create()
        assertEquals(7, rules.size)   // 需求列了 7 条默认规则

        val cpu = rules.first { it.type == AlertType.CPU_HIGH.name }
        assertEquals(90f, cpu.threshold, 0.01f)

        val offline = rules.first { it.type == AlertType.SERVER_OFFLINE.name }
        assertEquals(3, offline.consecutiveCount)
    }
}
