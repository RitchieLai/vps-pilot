package com.vpspilot.core.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 历史曲线的一个数据点。
 *
 * value 为 null 表示**该时段数据缺失**（需求要求：缺失必须显示出来，
 * 不能画成 0，也不能把曲线连过去）。
 */
data class SeriesPoint(
    val timestamp: Long,
    val value: Float?
)

/**
 * 时间轴折线图（历史图表用）。
 *
 * 与 [DualLineChart] 的区别：
 * - X 轴按**真实时间戳**定位，而非等距索引
 * - **缺失点（value = null）会断线**，而不是连成一条直线
 * - 支持填充面积
 *
 * 纯 Canvas 绘制，不依赖第三方图表库。
 */
@Composable
fun TimeSeriesChart(
    points: List<SeriesPoint>,
    modifier: Modifier = Modifier,
    lineColor: Color = MaterialTheme.colorScheme.primary,
    height: Dp = 160.dp,
    /** 是否填充线下方区域 */
    filled: Boolean = true,
    /** Y 轴最大值（null 则自动取数据最大值） */
    maxValue: Float? = null,
    /** 空数据时显示的提示文字是否由外部处理 */
    showGapMarkers: Boolean = true
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val gapColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)

    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val w = size.width
        val h = size.height

        // 网格：4 条水平线
        val rows = 4
        repeat(rows + 1) { i ->
            val y = h * i / rows
            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
        }

        // 过滤有效点
        val valid = points.filter { it.value != null }
        if (valid.isEmpty()) return@Canvas

        val tMin = points.minOf { it.timestamp }
        val tMax = points.maxOf { it.timestamp }
        val span = (tMax - tMin).coerceAtLeast(1L)

        val yMax = maxValue ?: (valid.maxOf { it.value!! } * 1.1f).coerceAtLeast(1f)

        fun xOf(t: Long): Float = w * (t - tMin).toFloat() / span
        fun yOf(v: Float): Float {
            val pad = h * 0.08f
            val usable = h - pad * 2
            return h - pad - (v / yMax).coerceIn(0f, 1f) * usable
        }

        // 按「连续的非空段」分段绘制；
        // 遇到 null 就断开 —— 这是需求要求的「缺失断线」
        val segments = mutableListOf<List<SeriesPoint>>()
        var current = mutableListOf<SeriesPoint>()
        for (p in points) {
            if (p.value == null) {
                if (current.isNotEmpty()) { segments.add(current); current = mutableListOf() }
            } else {
                current.add(p)
            }
        }
        if (current.isNotEmpty()) segments.add(current)

        segments.forEach { seg ->
            if (seg.size >= 2) {
                val linePath = Path()
                seg.forEachIndexed { i, p ->
                    val x = xOf(p.timestamp)
                    val y = yOf(p.value!!)
                    if (i == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
                }

                if (filled) {
                    val fillPath = Path().apply {
                        addPath(linePath)
                        lineTo(xOf(seg.last().timestamp), h)
                        lineTo(xOf(seg.first().timestamp), h)
                        close()
                    }
                    drawPath(fillPath, lineColor.copy(alpha = 0.12f))
                }

                drawPath(
                    linePath, lineColor,
                    style = Stroke(width = 2.2f, cap = StrokeCap.Round)
                )
            } else if (seg.size == 1) {
                // 单点：画个点
                val p = seg[0]
                drawCircle(lineColor, 3f, Offset(xOf(p.timestamp), yOf(p.value!!)))
            }
        }

        // 缺失区间标记（可选）
        if (showGapMarkers) {
            var gapStart: Long? = null
            for (i in points.indices) {
                val isGap = points[i].value == null
                if (isGap && gapStart == null) gapStart = points[i].timestamp
                if (!isGap && gapStart != null) {
                    val x1 = xOf(gapStart)
                    val x2 = xOf(points[i].timestamp)
                    if (x2 > x1) {
                        drawRoundRect(
                            gapColor,
                            topLeft = Offset(x1, 0f),
                            size = Size(x2 - x1, h),
                            cornerRadius = CornerRadius(2f, 2f)
                        )
                    }
                    gapStart = null
                }
            }
            // 结尾处的缺口
            gapStart?.let { gs ->
                val x1 = xOf(gs)
                drawRoundRect(
                    gapColor, Offset(x1, 0f),
                    Size((w - x1).coerceAtLeast(0f), h),
                    CornerRadius(2f, 2f)
                )
            }
        }
    }
}

/**
 * 多序列时间轴图（对比多条曲线，如不同节点延迟）。
 */
@Composable
fun MultiSeriesChart(
    series: List<Pair<String, List<SeriesPoint>>>,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val w = size.width
        val h = size.height

        repeat(5) { i ->
            val y = h * i / 4
            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
        }

        val allValid = series.flatMap { it.second }.filter { it.value != null }
        if (allValid.isEmpty()) return@Canvas

        val tMin = series.minOf { (_, pts) -> pts.minOfOrNull { it.timestamp } ?: 0L }
        val tMax = series.maxOf { (_, pts) -> pts.maxOfOrNull { it.timestamp } ?: 0L }
        val span = (tMax - tMin).coerceAtLeast(1L)
        val yMax = (allValid.maxOf { it.value!! } * 1.1f).coerceAtLeast(1f)

        fun xOf(t: Long) = w * (t - tMin).toFloat() / span
        fun yOf(v: Float) = h - h * 0.08f -
            (v / yMax).coerceIn(0f, 1f) * (h * 0.84f)

        series.forEachIndexed { idx, (_, pts) ->
            val color = colors.getOrElse(idx) { Color.White }
            val valid = pts.filter { it.value != null }
            if (valid.size < 2) return@forEachIndexed

            val path = Path()
            var started = false
            for (p in pts) {
                if (p.value == null) { started = false; continue }
                val x = xOf(p.timestamp)
                val y = yOf(p.value)
                if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
            }
            drawPath(path, color, style = Stroke(width = 2f, cap = StrokeCap.Round))
        }
    }
}
