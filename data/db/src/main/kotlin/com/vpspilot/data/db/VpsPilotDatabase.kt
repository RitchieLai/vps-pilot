package com.vpspilot.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.vpspilot.data.db.converter.Converters
import com.vpspilot.data.db.dao.AlertEventDao
import com.vpspilot.data.db.dao.HistoryDao
import com.vpspilot.data.db.dao.IpHistoryDao
import com.vpspilot.data.db.dao.NodeDao
import com.vpspilot.data.db.dao.ServerDao
import com.vpspilot.data.db.entity.AlertEventEntity
import com.vpspilot.data.db.entity.AlertRuleEntity
import com.vpspilot.data.db.entity.NetworkTrafficEntity
import com.vpspilot.data.db.entity.QuietHoursEntity
import com.vpspilot.data.db.entity.ServerMetricAggEntity
import com.vpspilot.data.db.entity.TestResultEntity
import com.vpspilot.data.db.entity.TestSessionEntity
import com.vpspilot.data.db.entity.TestTargetEntity
import com.vpspilot.data.db.entity.IpHistoryEntity
import com.vpspilot.data.db.entity.NodeEntity
import com.vpspilot.data.db.entity.NodeGroupEntity
import com.vpspilot.data.db.entity.NodeProbeEntity
import com.vpspilot.data.db.entity.ServerEntity
import com.vpspilot.data.db.entity.ServerGroupEntity
import com.vpspilot.data.db.entity.ServerMetricEntity
import com.vpspilot.data.db.entity.SubscriptionEntity

/**
 * VPS Pilot 主数据库。
 *
 * 版本策略：
 * - 每次修改 Entity 结构必须提升 [DB_VERSION] 并在 [Migrations] 中提供迁移
 * - 禁止使用 `fallbackToDestructiveMigration()`（会丢用户数据）
 */
@Database(
    entities = [
        ServerGroupEntity::class,
        ServerEntity::class,
        ServerMetricEntity::class,
        NodeGroupEntity::class,
        NodeEntity::class,
        NodeProbeEntity::class,
        IpHistoryEntity::class,
        AlertEventEntity::class,
        SubscriptionEntity::class,
        // 历史统计与自动监控（阶段：历史统计模块）
        ServerMetricAggEntity::class,
        NetworkTrafficEntity::class,
        TestTargetEntity::class,
        TestSessionEntity::class,
        TestResultEntity::class,
        AlertRuleEntity::class,
        QuietHoursEntity::class
    ],
    version = VpsPilotDatabase.DB_VERSION,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class VpsPilotDatabase : RoomDatabase() {

    abstract fun serverDao(): ServerDao
    abstract fun nodeDao(): NodeDao
    abstract fun ipHistoryDao(): IpHistoryDao
    abstract fun historyDao(): HistoryDao
    abstract fun alertEventDao(): AlertEventDao

    companion object {
        /** 数据库结构版本号；修改 Entity 后必须 +1 */
        const val DB_VERSION = 3

        const val DB_NAME = "vpspilot.db"
    }
}
