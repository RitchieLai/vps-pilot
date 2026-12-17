package com.vpspilot.data.db.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * 周期监控任务。
 *
 * 实际执行动作：
 * 1. 检查是否满足约束（WorkManager 已保证网络/充电条件）
 * 2. 触发一次指标采集（具体通过注入的回调执行，避免 db 层依赖 ssh 层）
 * 3. 写入聚合数据
 *
 * ⚠️ 设计：**db 模块不直接依赖 ssh 模块**（避免循环依赖），
 * 所以这里通过 [MonitorTaskHandler] 接口拿外部注入的采集回调。
 */
@HiltWorker
class MonitorWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val handler: MonitorTaskHandler
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            handler.runOnce()
            Result.success()
        } catch (e: Exception) {
            // 网络类失败重试，其他失败直接放弃
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}

/**
 * 周期监控的实际动作提供者。
 *
 * 由 app 层（或 domain 层）实现并注入，
 * db 模块只负责调度，不依赖 SSH。
 */
interface MonitorTaskHandler {
    /** 执行一次采集 + 入库 */
    suspend fun runOnce()
}
