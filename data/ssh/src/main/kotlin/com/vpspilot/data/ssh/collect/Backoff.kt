package com.vpspilot.data.ssh.collect

import kotlin.math.min
import kotlin.math.pow

/**
 * 重连退避策略。
 *
 * 需求要求：实现超时、断线重连和退避机制，
 * 避免因频繁 SSH 重连导致电量和资源消耗。
 *
 * 策略：指数退避 + 上限
 *   第 1 次失败 → 2s
 *   第 2 次      → 4s
 *   第 3 次      → 8s
 *   ...
 *   上限         → 60s
 */
class ReconnectBackoff(
    private val baseDelayMs: Long = 2_000L,
    private val maxDelayMs: Long = 60_000L,
    private val maxAttempts: Int = 10
) {
    private var attempt = 0

    /**
     * 下次重连的等待时间。
     *
     * @return 等待毫秒数；null 表示已达最大重试次数，应停止重连
     */
    fun nextDelayMs(): Long? {
        if (attempt >= maxAttempts) return null
        val delay = (baseDelayMs * 2.0.pow(attempt)).toLong()
        attempt++
        return min(delay, maxDelayMs)
    }

    /** 已尝试次数 */
    fun attempts(): Int = attempt

    /** 是否已耗尽重试次数 */
    fun isExhausted(): Boolean = attempt >= maxAttempts

    /** 重连成功后重置 */
    fun reset() {
        attempt = 0
    }
}

/**
 * 采集频率控制。
 *
 * 需求要求：
 * - 首页默认每 3 秒刷新
 * - 支持 1、3、5、10、30、60 秒
 * - 退出监控页面后降低采集频率
 * - 应用进入后台后遵守 Android 后台限制
 */
enum class RefreshInterval(val seconds: Int) {
    S1(1), S3(3), S5(5), S10(10), S30(30), S60(60);

    val millis: Long get() = seconds * 1000L

    companion object {
        /** 首页默认 */
        val DEFAULT = S3

        /**
         * 取最接近的档位。
         *
         * 距离相同时**向上取**（更长的间隔），
         * 避免实际采集频率高于用户预期。
         */
        fun fromSeconds(s: Int): RefreshInterval {
            entries.firstOrNull { it.seconds == s }?.let { return it }
            return entries.filter { it.seconds >= s }.minByOrNull { it.seconds }
                ?: entries.last()
        }
    }
}

/**
 * 当前采集所处的活跃级别。
 *
 * 三种状态，决定实际采集频率：
 * - FOREGROUND  监控页在前台 → 按用户设定频率
 * - BACKGROUND  应用在后台   → 大幅降频（最低 60s）
 * - IDLE        长时间无操作 → 停止轮询
 */
enum class CollectionActivity {
    FOREGROUND,
    BACKGROUND,
    IDLE
}

/**
 * 根据活跃级别决定实际采集间隔。
 */
object CollectionPacing {

    /**
     * 计算实际采集间隔（毫秒）。
     *
     * @param requested 用户设定的频率
     * @param activity 当前活跃级别
     * @return 实际间隔；null 表示应停止采集
     */
    fun effectiveIntervalMs(
        requested: RefreshInterval,
        activity: CollectionActivity
    ): Long? = when (activity) {
        CollectionActivity.FOREGROUND -> requested.millis
        // 后台至少 60 秒，且不低于用户设定
        CollectionActivity.BACKGROUND -> maxOf(requested.millis, 60_000L)
        CollectionActivity.IDLE -> null
    }

    /** 是否允许在后台继续采集 */
    fun shouldCollectInBackground(activity: CollectionActivity): Boolean =
        activity != CollectionActivity.IDLE
}
