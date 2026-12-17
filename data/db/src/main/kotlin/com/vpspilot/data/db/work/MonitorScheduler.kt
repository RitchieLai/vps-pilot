package com.vpspilot.data.db.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * 自动监控任务的调度入口。
 *
 * 需求要求：
 * - 遵循 Android WorkManager 和后台运行限制
 * - **不得承诺系统无法保证的精确定时**
 * - 支持「仅 Wi-Fi」「仅充电」约束
 * - 支持「每日最大测试流量」
 *
 * 实现说明：WorkManager 的周期任务最短间隔为 15 分钟，
 * 且会被 Doze 模式推迟 —— 界面文案必须如实说明这一点。
 */
object MonitorScheduler {

    const val WORK_NAME_PERIODIC = "vps_pilot_periodic_monitor"
    const val WORK_NAME_AGGREGATE = "vps_pilot_aggregate"

    /** 系统允许的最小周期（15 分钟） */
    const val MIN_PERIODIC_MINUTES = 15

    /**
     * 调度周期监控任务。
     *
     * @param intervalMinutes 间隔（分钟）；小于 15 会按 15 处理
     * @param wifiOnly 仅 Wi-Fi 时才执行
     * @param chargingOnly 仅充电时才执行
     */
    fun schedulePeriodic(
        context: Context,
        intervalMinutes: Long = 15,
        wifiOnly: Boolean = false,
        chargingOnly: Boolean = false
    ) {
        val interval = intervalMinutes.coerceAtLeast(MIN_PERIODIC_MINUTES.toLong())

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresCharging(chargingOnly)
            .build()

        val request = PeriodicWorkRequestBuilder<MonitorWorker>(
            interval, TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                1, TimeUnit.MINUTES
            )
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME_PERIODIC,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    /**
     * 调度数据聚合与清理任务（每天一次）。
     */
    fun scheduleAggregate(context: Context) {
        val request = PeriodicWorkRequestBuilder<AggregateWorker>(
            1, TimeUnit.DAYS
        )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME_AGGREGATE,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    /** 取消全部调度 */
    fun cancelAll(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME_PERIODIC)
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME_AGGREGATE)
    }

    /** 某个任务是否已入队 */
    fun isScheduled(context: Context, name: String = WORK_NAME_PERIODIC): Boolean {
        val infos = WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get()
        return infos.isNotEmpty()
    }
}
