package com.vpspilot.feature.nettest

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vpspilot.core.design.theme.Corners
import com.vpspilot.core.design.theme.Spacing
import com.vpspilot.core.design.theme.StatusBad
import com.vpspilot.core.design.theme.StatusNeutral
import com.vpspilot.core.design.theme.latencyColor
import com.vpspilot.core.ui.component.LatencyCell
import com.vpspilot.core.ui.component.EmptyState

/**
 * 测速页面。
 *
 * 四个子视图（Tab 切换）：
 * 1. 节点测速（单节点 / 多节点对比）
 * 2. 网站测试（多网站）
 * 3. 矩阵视图（节点 × 网站 延迟热力表）
 * 4. 历史记录
 */
@Composable
fun NetTestScreen(
    modifier: Modifier = Modifier,
    matrixNodes: List<String> = emptyList(),
    matrixSites: List<String> = emptyList(),
    matrixData: Map<String, Map<String, Int?>> = emptyMap(),
    isTesting: Boolean = false,
    onStartTest: () -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("节点测速", "网站测试", "矩阵对比", "历史记录")

    Column(modifier = modifier.fillMaxSize()) {
        // 标题
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.xl, vertical = Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "网络测速",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Button(
                onClick = onStartTest,
                enabled = !isTesting
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.width(16.dp).height(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("测试中")
                } else {
                    Icon(
                        imageVector = Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.width(18.dp).height(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("开始测试")
                }
            }
        }

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                )
            }
        }

        when (selectedTab) {
            0 -> NodeSpeedTestTab()
            1 -> SiteTestTab()
            2 -> MatrixTab(
                nodes = matrixNodes,
                sites = matrixSites,
                data = matrixData
            )
            3 -> HistoryTab()
        }
    }
}

@Composable
private fun NodeSpeedTestTab() {
    EmptyState(
        title = "节点测速",
        description = "选择节点后点击右上角「开始测试」，将依次测量 DNS、建连、TLS 握手与首字节耗时。"
    )
}

@Composable
private fun SiteTestTab() {
    EmptyState(
        title = "网站测试",
        description = "可一次测试多个站点，结果为各站点分阶段耗时与可用性。"
    )
}

/**
 * 矩阵对比视图：行=节点，列=网站，单元格=延迟。
 *
 * 设计要点：
 * - 首列固定（节点名），可横向滚动查看更多网站
 * - 单元格按延迟着色（绿/黄/红），快速判断可用性与优劣
 */
@Composable
private fun MatrixTab(
    nodes: List<String>,
    sites: List<String>,
    data: Map<String, Map<String, Int?>>
) {
    if (nodes.isEmpty() || sites.isEmpty()) {
        EmptyState(
            title = "矩阵对比",
            description = "添加节点与测速站点后，可在此对比不同节点访问各网站的延迟。"
        )
        return
    }

    val cellWidth = 62.dp
    val nameWidth = 110.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(Spacing.xl)
    ) {
        // 表头
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Corners.small))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(vertical = 8.dp)
        ) {
            Text(
                text = "节点 / 站点",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(nameWidth).padding(start = 8.dp)
            )
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                sites.forEach { site ->
                    Text(
                        text = site,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(cellWidth)
                    )
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(nodes.size) { rowIndex ->
                val nodeName = nodes[rowIndex]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Corners.small))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = nodeName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(nameWidth).padding(start = 8.dp)
                    )
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        sites.forEach { site ->
                            val value = data[nodeName]?.get(site)
                            LatencyCell(
                                latency = value,
                                compact = true,
                                modifier = Modifier.width(cellWidth)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(Spacing.lg))
        // 图例
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendItem(color = latencyColor(80), label = "< 200ms")
            LegendItem(color = latencyColor(350), label = "200-500ms")
            LegendItem(color = latencyColor(700), label = "> 500ms")
            LegendItem(color = StatusNeutral, label = "未测")
        }
    }
}

@Composable
private fun LegendItem(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(10.dp).height(10.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun HistoryTab() {
    EmptyState(
        title = "历史记录",
        description = "历次测速结果会按时间保存，可查看延迟变化趋势。"
    )
}
