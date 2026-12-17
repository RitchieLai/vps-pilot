package com.vpspilot.core.ui.util

import kotlin.math.abs

/**
 * 字节数格式化工具。
 *
 * 统一全应用的流量、速率、容量显示，避免各处写法不一致。
 * 纯 Kotlin，无 Android 依赖，方便单元测试。
 */
private val UNITS = arrayOf("B", "KB", "MB", "GB", "TB")

/**
 * 格式化字节数，如 1536000 → "1.5 MB"。
 *
 * @param bytes 字节数
 * @param decimals 小数位数
 */
fun formatBytes(bytes: Long, decimals: Int = 1): String {
    if (bytes < 0) return "-" + formatBytes(-bytes, decimals)
    if (bytes < 1024) return "$bytes B"

    var value = bytes.toDouble()
    var unitIndex = 0
    while (value >= 1024 && unitIndex < UNITS.size - 1) {
        value /= 1024
        unitIndex++
    }

    return "%.${decimals}f %s".format(value, UNITS[unitIndex])
}

/**
 * 格式化速率，如 2300000 → "2.19 MB/s"。
 *
 * 与 [formatBytes] 的区别：单位后追加 "/s"。
 */
fun formatBytesPerSec(bytesPerSecond: Long, decimals: Int = 1): String =
    formatBytes(bytesPerSecond, decimals) + "/s"

/**
 * 格式化时长，如 7200000 → "2小时0分"。
 *
 * @param millis 毫秒
 */
fun formatDuration(millis: Long): String {
    if (millis <= 0) return "0秒"

    val totalSeconds = millis / 1000
    val days = totalSeconds / 86400
    val hours = (totalSeconds % 86400) / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60

    return when {
        days > 0 -> "${days}天${hours}小时"
        hours > 0 -> "${hours}小时${minutes}分"
        minutes > 0 -> "${minutes}分${seconds}秒"
        else -> "${seconds}秒"
    }
}

/**
 * 格式化百分比，如 23.456 → "23.5%"。
 */
fun formatPercent(percent: Float, decimals: Int = 1): String =
    "%.${decimals}f%%".format(percent)

/**
 * 格式化延迟，null 显示为 "—"。
 */
fun formatLatency(ms: Int?): String =
    if (ms == null) "—" else "${ms}ms"

/**
 * 格式化相对时间，如 "3 分钟前"。
 *
 * @param timestamp 时间戳（毫秒）
 * @param now 当前时间，便于测试注入
 */
fun formatRelativeTime(timestamp: Long, now: Long = System.currentTimeMillis()): String {
    val diff = abs(now - timestamp)
    return when {
        diff < 60_000L -> "刚刚"
        diff < 3_600_000L -> "${diff / 60_000L} 分钟前"
        diff < 86_400_000L -> "${diff / 3_600_000L} 小时前"
        else -> "${diff / 86_400_000L} 天前"
    }
}
