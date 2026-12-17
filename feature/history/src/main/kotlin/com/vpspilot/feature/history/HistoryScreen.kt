package com.vpspilot.feature.history

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.vpspilot.core.design.theme.Spacing
import com.vpspilot.core.ui.component.EmptyState
import com.vpspilot.core.ui.component.InlineErrorBar
import com.vpspilot.core.ui.component.LoadingState
import com.vpspilot.core.ui.component.SeriesPoint
import com.vpspilot.core.ui.component.TimeSeriesChart
import com.vpspilot.core.ui.component.VpsCard
import com.vpspilot.data.db.retention.TimeRange

/**
 * 历史数据图表页。
 *
 * 布局：
 * 1. 指标选择（横向滚动的 chip）
 * 2. 时间范围选择（1h / 6h / 24h / 7d / 30d）
 * 3. 折线图
 * 4. 统计摘要（最小 / 最大 / 平均 / 缺失率）
 */
@Composable
fun HistoryScreen(
    modifier: Modifier = Modifier,
    state: HistoryUiState = HistoryUiState(),
    onEvent: (HistoryEvent) -> Unit = {}
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        item {
            Text(
                text = "历史数据",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // 指标选择
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HistoryMetric.entries.forEach { m ->
                    FilterChip(
                        selected = state.metric == m,
                        onClick = { onEvent(HistoryEvent.SelectMetric(m)) },
                        label = { Text(m.displayName) }
                    )
                }
            }
        }

        // 时间范围
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TimeRange.entries.forEach { r ->
                    FilterChip(
                        selected = state.timeRange == r,
                        onClick = { onEvent(HistoryEvent.SelectRange(r)) },
                        label = { Text(r.displayName) },
                        colors = FilterChipDefaults.filterChipColors()
                    )
                }
            }
        }

        // 图表主体
        item {
            when {
                state.noServer -> EmptyState(
                    title = "还没有服务器",
                    description = "先在「服务器」页添加一台 VPS，采集数据后这里会出现历史曲线。"
                )

                state.loading -> LoadingState(message = "加载历史数据…")

                state.error != null -> InlineErrorBar(
                    message = state.error,
                    actionText = "重试",
                    onAction = { onEvent(HistoryEvent.Refresh) }
                )

                state.series.isEmpty() -> EmptyState(
                    title = "暂无历史数据",
                    description = "该时间段内还没有采集到数据。"
                )

                else -> HistoryChartCard(state)
            }
        }
    }
}

/**
 * 图表卡片：折线 + 统计摘要。
 */
@Composable
private fun HistoryChartCard(state: HistoryUiState) {
    VpsCard {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = state.metric.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${state.timeRange.displayName} · ${state.pointCount} 个采样点",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (state.gapRatio > 0.01) {
                    Text(
                        text = "缺失 ${(state.gapRatio * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            Spacer(Modifier.height(Spacing.md))

            TimeSeriesChart(
                points = state.series.map { SeriesPoint(it.first, it.second) },
                height = 180.dp
            )

            Spacer(Modifier.height(Spacing.md))

            // 统计摘要
            val valid = state.series.mapNotNull { it.second }
            if (valid.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    StatItem("最小", "${valid.min().toInt()}${state.metric.unit}")
                    StatItem("最大", "${valid.max().toInt()}${state.metric.unit}")
                    StatItem("平均", "${valid.average().toInt()}${state.metric.unit}")
                }
            }
        }
    }
}

@Composable
private fun StatItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = FontFamily.Monospace
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
