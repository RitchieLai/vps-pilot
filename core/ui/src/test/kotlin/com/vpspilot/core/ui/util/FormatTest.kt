package com.vpspilot.core.ui.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Format 工具单元测试。
 *
 * 纯 JVM，可在开发机直接执行验证。
 */
class FormatTest {

    @Test
    fun `字节格式化_B`() {
        assertEquals("0 B", formatBytes(0))
        assertEquals("512 B", formatBytes(512))
        assertEquals("1023 B", formatBytes(1023))
    }

    @Test
    fun `字节格式化_KB_MB_GB`() {
        assertEquals("1.0 KB", formatBytes(1024))
        assertEquals("1.5 MB", formatBytes(1536 * 1024))
        assertTrue(formatBytes(13L * 1024 * 1024 * 1024).contains("GB"))
        assertTrue(formatBytes(1024L * 1024 * 1024 * 1024 * 1024).contains("TB"))
    }

    @Test
    fun `字节格式化_统一小数位`() {
        // 修复前：< 10 会多输出一位（1.00 KB），实际应为 1.0 KB
        assertEquals("1.0 KB", formatBytes(1024))
        assertEquals("2.5 KB", formatBytes(2560))
        assertEquals("15.0 KB", formatBytes(15360))
    }

    @Test
    fun `字节格式化_负数`() {
        assertEquals("-1.0 KB", formatBytes(-1024))
    }

    @Test
    fun `速率格式化`() {
        assertEquals("0 B/s", formatBytesPerSec(0))
        assertTrue(formatBytesPerSec(2_300_000).endsWith("/s"))
        assertTrue(formatBytesPerSec(2_300_000).contains("MB"))
    }

    @Test
    fun `时长格式化`() {
        assertEquals("0秒", formatDuration(0))
        assertEquals("30秒", formatDuration(30_000))
        assertEquals("2分30秒", formatDuration(150_000))
        assertEquals("1小时30分", formatDuration(5_400_000))
        assertEquals("18天4小时", formatDuration(18L * 86400_000 + 4 * 3600_000))
    }

    @Test
    fun `百分比格式化`() {
        assertEquals("23.5%", formatPercent(23.456f))
        assertEquals("100.0%", formatPercent(100f))
    }

    @Test
    fun `延迟格式化`() {
        assertEquals("—", formatLatency(null))
        assertEquals("42ms", formatLatency(42))
    }

    @Test
    fun `相对时间`() {
        val now = 1_000_000_000_000L
        assertEquals("刚刚", formatRelativeTime(now - 10_000, now))
        assertEquals("5 分钟前", formatRelativeTime(now - 5 * 60_000L, now))
        assertEquals("2 小时前", formatRelativeTime(now - 2 * 3_600_000L, now))
        assertEquals("3 天前", formatRelativeTime(now - 3 * 86_400_000L, now))
    }
}
