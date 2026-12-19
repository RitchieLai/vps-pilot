package com.vpspilot.feature.nettest

import com.vpspilot.core.model.uiText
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

/** 节点与站点的本次测速结果。 */
@Composable
fun NetTestScreen(
    modifier: Modifier = Modifier,
    matrixNodes: List<String> = emptyList(),
    matrixSites: List<String> = emptyList(),
    matrixData: Map<String, Map<String, Int?>> = emptyMap(),
    isTesting: Boolean = false,
    message: String,
    onStartTest: () -> Unit
) {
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
                text = uiText("网络测速", "Network test"),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Button(
                onClick = onStartTest
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.width(16.dp).height(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(uiText("取消", "Cancel"))
                } else {
                    Icon(
                        imageVector = Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.width(18.dp).height(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(uiText("开始测试", "Start test"))
                }
            }
        }

        Text(message, modifier = Modifier.padding(horizontal = Spacing.xl))
        Text(
            uiText("仅 VLESS · 每项最多两次，取成功请求最短耗时。测试使用独立节点连接。YouTube 仅测 robots.txt，无法验证系统 VPN 和视频播放。", "VLESS only. Best of up to two requests via a separate node connection. YouTube tests robots.txt only, not video playback or the system VPN."),
            modifier = Modifier.padding(horizontal = Spacing.xl, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall
        )
        val context = androidx.compose.ui.platform.LocalContext.current
        androidx.compose.material3.TextButton(onClick = {
            try {
                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://www.youtube.com/")))
            } catch (_: android.content.ActivityNotFoundException) {
                android.widget.Toast.makeText(context, uiText("未找到可打开链接的应用", "No app can open this link"), android.widget.Toast.LENGTH_SHORT).show()
            }
        }) { Text(uiText("用外部应用验证 YouTube（当前系统网络）", "Open YouTube on current network")) }
        MatrixTab(matrixNodes, matrixSites, matrixData)
    }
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
            title = uiText("矩阵对比", "Comparison"),
            description = uiText("添加节点与测速站点后，可在此对比不同节点访问各网站的延迟。", "Add nodes and sites to compare latency.")
        )
        return
    }

    val scroll = rememberScrollState()
    val cellWidth = 78.dp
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
                text = uiText("节点 / 站点", "Node / Site"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(nameWidth).padding(start = 8.dp)
            )
            Row(modifier = Modifier.horizontalScroll(scroll)) {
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

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                    Row(modifier = Modifier.horizontalScroll(scroll)) {
                        sites.forEach { site ->
                            val value = data[nodeName]?.get(site)
                            if (!data[nodeName].orEmpty().containsKey(site)) {
                                Text("—", Modifier.width(cellWidth), textAlign = TextAlign.Center)
                            } else if (value == null) {
                                Text(uiText("失败", "Failed"), Modifier.width(cellWidth), color = StatusBad, textAlign = TextAlign.Center)
                            } else LatencyCell(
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
            LegendItem(color = StatusNeutral, label = uiText("未测", "Untested"))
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
