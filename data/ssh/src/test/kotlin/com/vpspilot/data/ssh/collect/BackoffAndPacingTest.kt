package com.vpspilot.data.ssh.collect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 退避策略与频率控制单元测试。
 */
class BackoffAndPacingTest {

    // ── 退避 ──

    @Test
    fun `退避序列按指数增长`() {
        val b = ReconnectBackoff(baseDelayMs = 2000, maxDelayMs = 60000, maxAttempts = 10)
        assertEquals(2000L, b.nextDelayMs())
        assertEquals(4000L, b.nextDelayMs())
        assertEquals(8000L, b.nextDelayMs())
        assertEquals(16000L, b.nextDelayMs())
        assertEquals(32000L, b.nextDelayMs())
    }

    @Test
    fun `退避有上限`() {
        val b = ReconnectBackoff(baseDelayMs = 2000, maxDelayMs = 60000, maxAttempts = 20)
        var last = 0L
        repeat(20) { last = b.nextDelayMs() ?: last }
        assertEquals(60000L, last)
    }

    @Test
    fun `达到最大次数返回 null`() {
        val b = ReconnectBackoff(maxAttempts = 3)
        assertEquals(2000L, b.nextDelayMs())
        assertEquals(4000L, b.nextDelayMs())
        assertEquals(8000L, b.nextDelayMs())
        assertNull(b.nextDelayMs())
        assertTrue(b.isExhausted())
    }

    @Test
    fun `重置后退避重新开始`() {
        val b = ReconnectBackoff()
        b.nextDelayMs()
        b.nextDelayMs()
        assertEquals(2, b.attempts())
        b.reset()
        assertEquals(0, b.attempts())
        assertEquals(2000L, b.nextDelayMs())
    }

    // ── 刷新频率 ──

    @Test
    fun `刷新频率预设为六个档位`() {
        assertEquals(6, RefreshInterval.entries.size)
        assertEquals(listOf(1, 3, 5, 10, 30, 60),
            RefreshInterval.entries.map { it.seconds })
    }

    @Test
    fun `默认频率为 3 秒`() {
        assertEquals(RefreshInterval.S3, RefreshInterval.DEFAULT)
        assertEquals(3000L, RefreshInterval.DEFAULT.millis)
    }

    @Test
    fun `未知秒数回退到最近档位`() {
        assertEquals(RefreshInterval.S3, RefreshInterval.fromSeconds(3))
        assertEquals(RefreshInterval.S5, RefreshInterval.fromSeconds(4))
        assertEquals(RefreshInterval.S60, RefreshInterval.fromSeconds(120))
    }

    // ── 活跃级别调度 ──

    @Test
    fun `前台按用户设定频率采集`() {
        val ms = CollectionPacing.effectiveIntervalMs(
            RefreshInterval.S3, CollectionActivity.FOREGROUND
        )
        assertEquals(3000L, ms)
    }

    @Test
    fun `后台至少 60 秒`() {
        // 用户设 3 秒，后台应降到 60 秒
        val ms = CollectionPacing.effectiveIntervalMs(
            RefreshInterval.S3, CollectionActivity.BACKGROUND
        )
        assertEquals(60_000L, ms)
    }

    @Test
    fun `后台若用户设定更大则保留`() {
        val ms = CollectionPacing.effectiveIntervalMs(
            RefreshInterval.S60, CollectionActivity.BACKGROUND
        )
        assertEquals(60_000L, ms)
    }

    @Test
    fun `空闲时不再采集`() {
        assertNull(
            CollectionPacing.effectiveIntervalMs(
                RefreshInterval.S3, CollectionActivity.IDLE
            )
        )
        assertFalse(CollectionPacing.shouldCollectInBackground(CollectionActivity.IDLE))
    }

    @Test
    fun `前台与后台都允许采集`() {
        assertTrue(CollectionPacing.shouldCollectInBackground(CollectionActivity.FOREGROUND))
        assertTrue(CollectionPacing.shouldCollectInBackground(CollectionActivity.BACKGROUND))
    }
}
