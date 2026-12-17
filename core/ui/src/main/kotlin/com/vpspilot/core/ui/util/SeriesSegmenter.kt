package com.vpspilot.core.ui.util

/**
 * 把「数据点时间序列」切成连续段，遇到缺失值就断开。
 *
 * 需求要求：**手机未能采样的时间段必须显示数据缺失**，
 * 不得把缺失数据当成 0 连成一条线。
 *
 * 纯函数，可单元测试。
 */
object SeriesSegmenter {

    /**
     * 把带 null 的序列切成若干「连续非空段」。
     *
     * @param values 值序列（null = 缺失）
     * @return 每段的下标区间 [start, end]（含端点）
     */
    fun segments(values: List<Float?>): List<IntRange> {
        val result = mutableListOf<IntRange>()
        var start = -1

        for (i in values.indices) {
            val v = values[i]
            if (v != null) {
                if (start < 0) start = i
            } else {
                if (start >= 0) {
                    result.add(start until i)
                    start = -1
                }
            }
        }
        if (start >= 0) result.add(start until values.size)
        return result
    }

    /**
     * 统计缺失比例。
     *
     * @return 0.0..1.0；空序列返回 0
     */
    fun gapRatio(values: List<Float?>): Double {
        if (values.isEmpty()) return 0.0
        val gaps = values.count { it == null }
        return gaps.toDouble() / values.size
    }

    /**
     * 补全时间轴：确保每个 tick 位置都有点（没有则填 null）。
     *
     * 用于「原始采样稀疏、但图表需要等距时间轴」的场景。
     *
     * @param timestamps 实际有数据的时间戳（升序）
     * @param values 对应的值
     * @param tickCount 期望的时间轴点数
     */
    fun alignToTicks(
        timestamps: List<Long>,
        values: List<Float>,
        tickCount: Int
    ): List<Float?> {
        if (timestamps.isEmpty() || tickCount <= 0) return emptyList()
        if (tickCount == 1) return listOf(values.first())

        val tMin = timestamps.first()
        val tMax = timestamps.last()
        val span = (tMax - tMin).coerceAtLeast(1L)

        val result = arrayOfNulls<Float>(tickCount)
        val step = span.toDouble() / (tickCount - 1)

        for (i in timestamps.indices) {
            val ratio = (timestamps[i] - tMin).toDouble() / span
            val idx = (ratio * (tickCount - 1)).toLong().toInt().coerceIn(0, tickCount - 1)
            result[idx] = values[i]
        }
        return result.toList()
    }
}
