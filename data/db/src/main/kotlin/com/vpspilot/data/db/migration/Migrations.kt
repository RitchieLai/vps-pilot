package com.vpspilot.data.db.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 数据库迁移脚本。
 *
 * 约定：
 * - **严禁使用 fallbackToDestructiveMigration**（会丢用户数据）
 * - 每次 DB_VERSION 递增必须在此提供对应 Migration
 */
object Migrations {

    /**
     * v1 → v2：新增历史统计与自动监控相关表。
     *
     * 新增 7 张表：
     * - server_metric_agg  分层聚合数据
     * - network_traffic    网络流量明细
     * - test_target        测试目标网站
     * - test_session       测试会话
     * - test_result        测试结果明细
     * - alert_rule         告警规则
     * - alert_quiet_hours  免打扰时段
     *
     * 纯新增表，不改动已有表结构，风险低。
     */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `server_metric_agg` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `server_id` INTEGER NOT NULL,
                    `granularity` TEXT NOT NULL,
                    `bucket_start` INTEGER NOT NULL,
                    `sample_count` INTEGER NOT NULL,
                    `cpu_avg` REAL NOT NULL,
                    `cpu_max` REAL NOT NULL,
                    `mem_avg` REAL NOT NULL,
                    `mem_max` REAL NOT NULL,
                    `disk_avg` REAL NOT NULL,
                    `disk_max` REAL NOT NULL,
                    `rx_bps_avg` INTEGER NOT NULL,
                    `tx_bps_avg` INTEGER NOT NULL,
                    `rx_bytes_delta` INTEGER NOT NULL,
                    `tx_bytes_delta` INTEGER NOT NULL,
                    FOREIGN KEY(`server_id`) REFERENCES `server`(`id`) ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE UNIQUE INDEX IF NOT EXISTS `index_server_metric_agg_server_id_granularity_bucket_start`
                ON `server_metric_agg` (`server_id`, `granularity`, `bucket_start`)
                """.trimIndent()
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `network_traffic` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `server_id` INTEGER,
                    `scope` TEXT NOT NULL,
                    `timestamp` INTEGER NOT NULL,
                    `interface_name` TEXT,
                    `rx_bytes` INTEGER NOT NULL,
                    `tx_bytes` INTEGER NOT NULL,
                    `interval_ms` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_network_traffic_timestamp` ON `network_traffic` (`timestamp`)"
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `test_target` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `url` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `enabled` INTEGER NOT NULL,
                    `sort_order` INTEGER NOT NULL,
                    `builtin` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_test_target_url` ON `test_target` (`url`)"
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `test_session` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `started_at` INTEGER NOT NULL,
                    `finished_at` INTEGER,
                    `status` TEXT NOT NULL,
                    `total_count` INTEGER NOT NULL,
                    `completed_count` INTEGER NOT NULL,
                    `success_count` INTEGER NOT NULL,
                    `mode` TEXT NOT NULL,
                    `repeat_count` INTEGER NOT NULL,
                    `node_ids` TEXT,
                    `target_ids` TEXT
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_test_session_started_at` ON `test_session` (`started_at`)"
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `test_result` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `session_id` INTEGER,
                    `node_id` INTEGER,
                    `target_id` INTEGER,
                    `server_id` INTEGER,
                    `mode` TEXT NOT NULL,
                    `timestamp` INTEGER NOT NULL,
                    `dns_ms` INTEGER,
                    `connect_ms` INTEGER,
                    `tls_ms` INTEGER,
                    `proxy_negotiation_ms` INTEGER,
                    `ttfb_ms` INTEGER,
                    `total_ms` INTEGER NOT NULL,
                    `status_code` INTEGER,
                    `response_size` INTEGER,
                    `redirect_count` INTEGER,
                    `success` INTEGER NOT NULL,
                    `error_type` TEXT,
                    `network_type` TEXT,
                    `protocol` TEXT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_test_result_session_id` ON `test_result` (`session_id`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_test_result_node_id_timestamp` ON `test_result` (`node_id`, `timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_test_result_target_id_timestamp` ON `test_result` (`target_id`, `timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_test_result_timestamp` ON `test_result` (`timestamp`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `alert_rule` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `type` TEXT NOT NULL,
                    `enabled` INTEGER NOT NULL,
                    `threshold` REAL NOT NULL,
                    `consecutive_count` INTEGER NOT NULL,
                    `cooldown_min` INTEGER NOT NULL,
                    `notify_on_recovery` INTEGER NOT NULL,
                    `target_id` INTEGER
                )
                """.trimIndent()
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `alert_quiet_hours` (
                    `id` INTEGER NOT NULL,
                    `enabled` INTEGER NOT NULL,
                    `start_hour` INTEGER NOT NULL,
                    `end_hour` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
        }
    }

    /** 全部迁移（按版本顺序） */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE node ADD COLUMN vlessFlow TEXT")
        }
    }
    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
}
