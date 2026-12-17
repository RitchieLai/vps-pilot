package com.vpspilot.core.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vpspilot.core.design.theme.StatusNeutral
import com.vpspilot.core.design.theme.usageColor

/**
 * 环形进度指示器。
 *
 * 用于 CPU / 内存 / 磁盘使用率。
 * 颜色随使用率自动变化：<70% 绿、70-90% 黄、>90% 红。
 *
 * @param percent 0..100
 * @param label 中心标签（如 "CPU"）
 * @param size 组件直径，默认 96dp
 * @param strokeWidth 环宽
 */
@Composable
fun RingProgress(
    percent: Float,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    strokeWidth: Dp = 8.dp,
    animate: Boolean = true
) {
    val clamped = percent.coerceIn(0f, 100f)
    val progress by animateFloatAsState(
        targetValue = clamped / 100f,
        animationSpec = tween(durationMillis = if (animate) 600 else 0),
        label = "ring-progress"
    )

    val arcColor = if (clamped > 0f) usageColor(clamped) else StatusNeutral
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )

            if (progress > 0f) {
                drawArc(
                    color = arcColor,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${clamped.toInt()}",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 22.sp
                ),
                color = arcColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * 带数值的环形指标（环形 + 下方说明文字）。
 *
 * 用于首页的 CPU / 内存 / 磁盘 三连卡片。
 */
@Composable
fun RingMetric(
    percent: Float,
    label: String,
    detail: String,
    modifier: Modifier = Modifier,
    ringSize: Dp = 84.dp
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        RingProgress(
            percent = percent,
            label = label,
            size = ringSize
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

/**
 * 水平进度条（用于磁盘、Swap 等次要指标）。
 */
@Composable
fun MetricBar(
    label: String,
    valueText: String,
    percent: Float,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp
) {
    val clamped = percent.coerceIn(0f, 100f)
    val barColor = usageColor(clamped)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = barColor
            )
        }
        Canvas(
            modifier = Modifier
                .padding(top = 6.dp)
                .fillMaxWidth()
                .height(height)
        ) {
            val radius = size.height / 2f
            drawRoundRect(
                color = trackColor,
                size = size,
                cornerRadius = CornerRadius(radius, radius)
            )
            val w = size.width * (clamped / 100f)
            if (w > 0f) {
                drawRoundRect(
                    color = barColor,
                    size = Size(w.coerceAtLeast(radius * 2), size.height),
                    cornerRadius = CornerRadius(radius, radius)
                )
            }
        }
    }
}

/**
 * 双线折线图（上传 / 下载速率）。
 *
 * 无外部图表库实现，纯 Canvas 绘制。
 *
 * @param uploadSeries 上传速率序列（字节/秒）
 * @param downloadSeries 下载速率序列（字节/秒）
 * @param uploadColor 上传线颜色
 * @param downloadColor 下载线颜色
 * @param height 图表高度
 * @param sampleCount 期望的采样点数量（用于 X 轴定位）
 */
@Composable
fun DualLineChart(
    uploadSeries: List<Float>,
    downloadSeries: List<Float>,
    modifier: Modifier = Modifier,
    uploadColor: Color = MaterialTheme.colorScheme.tertiary,
    downloadColor: Color = MaterialTheme.colorScheme.primary,
    height: Dp = 140.dp,
    sampleCount: Int = 60
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val emptyColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)

    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val w = size.width
        val h = size.height

        // 网格：4 条水平线
        val rows = 4
        repeat(rows + 1) { i ->
            val y = h * i / rows
            drawLine(
                color = gridColor,
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1f
            )
        }

        val allValues = uploadSeries + downloadSeries
        if (allValues.isEmpty() || allValues.maxOrNull() == 0f) {
            // 空数据占位
            drawCircle(
                color = emptyColor,
                radius = 3f,
                center = Offset(w / 2f, h / 2f)
            )
            return@Canvas
        }

        val maxValue = allValues.maxOrNull()!!.coerceAtLeast(1f)
        val count = sampleCount.coerceAtLeast(2)
        val padV = h * 0.08f

        fun drawSeries(series: List<Float>, color: Color) {
            if (series.size < 2) return

            val path = Path()
            val fillPath = Path()

            series.forEachIndexed { index, value ->
                val x = w * index / (count - 1)
                val normalized = (value / maxValue).coerceIn(0f, 1f)
                val y = h - padV - normalized * (h - padV * 2)

                if (index == 0) {
                    path.moveTo(x, y)
                    fillPath.moveTo(x, h)
                    fillPath.lineTo(x, y)
                } else {
                    path.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }

            // 面积填充（极低透明度）
            val lastX = w * (series.size - 1) / (count - 1)
            fillPath.lineTo(lastX, h)
            fillPath.close()
            drawPath(
                path = fillPath,
                color = color.copy(alpha = 0.08f)
            )

            drawPath(
                path = path,
                color = color,
                style = Stroke(width = 2.2f, cap = StrokeCap.Round)
            )

            // 末端强调点
            val lastVal = series.last()
            val lastY = h - padV - (lastVal / maxValue).coerceIn(0f, 1f) * (h - padV * 2)
            drawCircle(
                color = color,
                radius = 4f,
                center = Offset(lastX, lastY)
            )
        }

        drawSeries(uploadSeries, uploadColor)
        drawSeries(downloadSeries, downloadColor)
    }
}

/**
 * 延迟条形指示器。
 *
 * 用于"常用网站延迟"列表：左侧站点名，中间条，右侧毫秒数。
 *
 * @param name 站点名
 * @param latency 延迟毫秒，null 表示超时/未测
 * @param maxLatency 用于归一化条长的最大值
 */
@Composable
fun LatencyRow(
    name: String,
    latency: Int?,
    modifier: Modifier = Modifier,
    maxLatency: Int = 1000
) {
    val color = com.vpspilot.core.design.theme.latencyColor(latency)
    val ratio = latency?.let { (it.toFloat() / maxLatency).coerceIn(0f, 1f) } ?: 0f

    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.32f)
        )

        // 条
        val trackColor = MaterialTheme.colorScheme.surfaceVariant
        Canvas(
            modifier = Modifier.weight(0.5f).height(6.dp)
        ) {
            val r = size.height / 2f
            drawRoundRect(
                color = trackColor,
                size = size,
                cornerRadius = CornerRadius(r, r)
            )
            if (ratio > 0f) {
                drawRoundRect(
                    color = color,
                    size = Size(size.width * ratio, size.height),
                    cornerRadius = CornerRadius(r, r)
                )
            }
        }

        Text(
            text = latency?.let { "${it.toInt()} ms" } ?: "—",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace
            ),
            color = color,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.18f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End
        )
    }
}

/**
 * 延迟色块的紧凑版（用于矩阵表格单元格）。
 */
@Composable
fun LatencyCell(
    latency: Int?,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val color = com.vpspilot.core.design.theme.latencyColor(latency)
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = latency?.toString() ?: "—",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = if (compact) 10.sp else 12.sp
            ),
            color = color,
            fontWeight = FontWeight.SemiBold
        )
    }
}
