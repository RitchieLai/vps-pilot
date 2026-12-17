package com.vpspilot.core.ui.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SeriesSegmenter 单元测试。
 *
 * 重点验证「缺失断线」——需求明确要求缺失数据不能连成一条线。
 */
class SeriesSegmenterTest {

    @Test
    fun `连续非空序列只有一段`() {
        val segs = SeriesSegmenter.segments(listOf(1f, 2f, 3f, 4f))
        assertEquals(1, segs.size)
        assertEquals(0..3, segs[0])
    }

    @Test
    fun `中间有缺失会断成两段`() {
        val segs = SeriesSegmenter.segments(listOf(1f, 2f, null, 3f, 4f))
        assertEquals(2, segs.size)
        assertEquals(0 until 2, segs[0])   // 索引 0,1
        assertEquals(3 until 5, segs[1])   // 索引 3,4
    }

    @Test
    fun `开头和结尾缺失不影响分段`() {
        val segs = SeriesSegmenter.segments(listOf(null, 1f, 2f, null))
        assertEquals(1, segs.size)
        assertEquals(1 until 3, segs[0])
    }

    @Test
    fun `全部缺失时无分段`() {
        assertTrue(SeriesSegmenter.segments(listOf(null, null)).isEmpty())
    }

    @Test
    fun `空序列返回空`() {
        assertTrue(SeriesSegmenter.segments(emptyList()).isEmpty())
    }

    @Test
    fun `连续多个缺失只断一次`() {
        val segs = SeriesSegmenter.segments(listOf(1f, null, null, null, 2f))
        assertEquals(2, segs.size)
    }

    @Test
    fun `缺失比例计算`() {
        assertEquals(0.0, SeriesSegmenter.gapRatio(listOf(1f, 2f)), 0.001)
        assertEquals(0.5, SeriesSegmenter.gapRatio(listOf(1f, null)), 0.001)
        assertEquals(1.0, SeriesSegmenter.gapRatio(listOf(null, null)), 0.001)
        assertEquals(0.0, SeriesSegmenter.gapRatio(emptyList()), 0.001)
    }

    @Test
    fun `时间轴对齐保留已有数据点位`() {
        // 时间戳 0, 1000, 2000 → 3 个 tick 正好对齐
        val aligned = SeriesSegmenter.alignToTicks(
            timestamps = listOf(0L, 1000L, 2000L),
            values = listOf(10f, 20f, 30f),
            tickCount = 3
        )
        assertEquals(3, aligned.size)
        assertEquals(10f, aligned[0]!!)
        assertEquals(20f, aligned[1]!!)
        assertEquals(30f, aligned[2]!!)
    }

    @Test
    fun `稀疏数据对齐后中间留 null`() {
        // 只有首尾两个点，中间 tick 应为 null
        val aligned = SeriesSegmenter.alignToTicks(
            timestamps = listOf(0L, 2000L),
            values = listOf(10f, 30f),
            tickCount = 3
        )
        assertEquals(3, aligned.size)
        assertEquals(10f, aligned[0]!!)
        assertEquals(null, aligned[1])      // 缺失
        assertEquals(30f, aligned[2]!!)
    }

    @Test
    fun `空时间戳返回空列表`() {
        assertTrue(SeriesSegmenter.alignToTicks(emptyList(), emptyList(), 5).isEmpty())
    }
}
