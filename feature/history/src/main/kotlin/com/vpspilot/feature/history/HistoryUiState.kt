package com.vpspilot.feature.history

import com.vpspilot.data.db.retention.TimeRange

/**
 * 历史图表可选的指标。
 *
 * 需求列出的指标：CPU 使用率 / 内存使用率 / 磁盘使用率 /
 * 上传速度 / 下载速度 / 上传流量 / 下载流量 /
 * 节点延迟 / 网站访问延迟 / 网站可用率
 */
enum class HistoryMetric(
    val displayName: String,
    val unit: String
) {
    CPU("CPU 使用率", "%"),
    MEMORY("内存使用率", "%"),
    DISK("磁盘使用率", "%"),
    UPLOAD_SPEED("上传速度", "B/s"),
    DOWNLOAD_SPEED("下载速度", "B/s"),
    UPLOAD_TRAFFIC("上传流量", "B"),
    DOWNLOAD_TRAFFIC("下载流量", "B"),
    NODE_LATENCY("节点延迟", "ms"),
    SITE_LATENCY("网站延迟", "ms"),
    SITE_AVAILABILITY("网站可用率", "%")
}

/**
 * 历史图表 UI 状态。
 */
data class HistoryUiState(
    /** 当前选中的指标 */
    val metric: HistoryMetric = HistoryMetric.CPU,

    /** 当前时间范围 */
    val timeRange: TimeRange = TimeRange.HOUR_1,

    /** 曲线数据（null 表示该时段缺失） */
    val series: List<Pair<Long, Float?>> = emptyList(),

    /** 数据点数量 */
    val pointCount: Int = 0,

    /** 缺失比例 0..1（用于提示「数据不完整」） */
    val gapRatio: Double = 0.0,

    /** 是否正在加载 */
    val loading: Boolean = false,

    /** 错误信息 */
    val error: String? = null,

    /** 当前选中服务器 */
    val serverId: Long? = null,

    /** 是否无服务器 */
    val noServer: Boolean = false,

    /** 自定义时间范围起点（可选） */
    val customFrom: Long? = null,

    /** 自定义时间范围终点（可选） */
    val customTo: Long? = null
)

/**
 * 历史图表用户事件。
 */
sealed interface HistoryEvent {
    data class SelectMetric(val metric: HistoryMetric) : HistoryEvent
    data class SelectRange(val range: TimeRange) : HistoryEvent
    data class SelectServer(val serverId: Long) : HistoryEvent
    data object Refresh : HistoryEvent
    data class SetCustomRange(val from: Long, val to: Long) : HistoryEvent
}
