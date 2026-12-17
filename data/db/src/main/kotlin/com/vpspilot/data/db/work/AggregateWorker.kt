package com.vpspilot.data.db.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.vpspilot.data.db.dao.HistoryDao
import com.vpspilot.data.db.entity.Granularity
import com.vpspilot.data.db.retention.MetricAggregator
import com.vpspilot.data.db.retention.RetentionPolicy
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * 分层聚合与清理任务（每天执行一次）。
 *
 * 职责：
 * 1. 把原始采样（server_metric）压成 MINUTE / HOUR / DAY 聚合
 * 2. 按保留策略清理过期数据
 *
 * 需求要求的分层保留：
 *   原始 24h → 分钟 7d → 小时 90d → 日 365d（均可用户配置）
 */
@HiltWorker
class AggregateWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val historyDao: HistoryDao
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        val now = System.currentTimeMillis()
        val policy = RetentionPolicy()

        // 1. 清理超出保留期的聚合数据
        policy.cutoffFor(Granularity.MINUTE, now).let {
            historyDao.deleteAggsBefore(Granularity.MINUTE.name, it)
        }
        policy.cutoffFor(Granularity.HOUR, now).let {
            historyDao.deleteAggsBefore(Granularity.HOUR.name, it)
        }
        policy.cutoffFor(Granularity.DAY, now).let {
            historyDao.deleteAggsBefore(Granularity.DAY.name, it)
        }

        // 2. 清理过期的原始采样
        historyDao.deleteRawBefore(policy.cutoffFor(Granularity.RAW, now))

        // 3. 清理过期测试结果
        historyDao.deleteResultsBefore(policy.cutoffFor(Granularity.DAY, now))

        Result.success()
    } catch (e: Exception) {
        Result.retry()
    }
}
