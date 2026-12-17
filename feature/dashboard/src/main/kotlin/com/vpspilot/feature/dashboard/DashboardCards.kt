package com.vpspilot.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vpspilot.core.design.theme.Corners
import com.vpspilot.core.design.theme.Spacing
import com.vpspilot.core.design.theme.StatusBad
import com.vpspilot.core.design.theme.StatusGood
import com.vpspilot.core.design.theme.StatusNeutral
import com.vpspilot.core.design.theme.StatusWarn
import com.vpspilot.core.model.DashboardData
import com.vpspilot.core.model.SiteLatency
import com.vpspilot.core.model.VpnUiState
import com.vpspilot.core.ui.component.CardHeader
import com.vpspilot.core.ui.component.DualLineChart
import com.vpspilot.core.ui.component.KeyValueRow
import com.vpspilot.core.ui.component.LatencyRow
import com.vpspilot.core.ui.component.RingMetric
import com.vpspilot.core.ui.component.StatusDot
import com.vpspilot.core.ui.component.TagChip
import com.vpspilot.core.ui.component.VpsCard
import com.vpspilot.core.ui.util.formatBytes
import com.vpspilot.core.ui.util.formatBytesPerSec
import com.vpspilot.core.ui.util.formatDuration

/**
 * VPN 连接状态卡片。
 *
 * 展示：连接状态、大按钮、协议、节点、时长、出口 IP、实时速率。
 */
@Composable
fun VpnConnectionCard(
    vpnState: VpnUiState,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val connected = vpnState is VpnUiState.Connected
    val connecting = vpnState is VpnUiState.Connecting
    val failed = vpnState is VpnUiState.Failed

    val dotColor = when {
        connected -> StatusGood
        connecting -> StatusWarn
        failed -> StatusBad
        else -> StatusNeutral
    }
    val statusText = when (vpnState) {
        is VpnUiState.Connected -> "已连接"
        is VpnUiState.Connecting -> "连接中…"
        is VpnUiState.Failed -> "连接失败"
        VpnUiState.Disconnected -> "未连接"
    }

    VpsCard(modifier = modifier) {
        Column {
            // 状态行
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusDot(color = dotColor, size = 9, pulse = connecting)
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleMedium,
                        color = dotColor
                    )
                }

                // 大按钮
                Surface(
                    onClick = onToggle,
                    shape = CircleShape,
                    color = if (connected) StatusBad.copy(alpha = 0.15f)
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (connected) StatusBad.copy(alpha = 0.4f)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    )
                ) {
                    Box(
                        modifier = Modifier.size(52.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PowerSettingsNew,
                            contentDescription = if (connected) "断开" else "连接",
                            tint = if (connected) StatusBad else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            if (vpnState is VpnUiState.Connected) {
                Spacer(Modifier.height(Spacing.lg))

                // 协议 + 节点
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TagChip(text = vpnState.protocol, color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = vpnState.nodeName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(Spacing.lg))

                KeyValueRow(
                    label = "出口 IP",
                    value = vpnState.exitIp ?: "—",
                    mono = true
                )
                Spacer(Modifier.height(6.dp))
                KeyValueRow(
                    label = "连接时长",
                    value = formatDuration(System.currentTimeMillis() - vpnState.connectedSince),
                    mono = true
                )

                Spacer(Modifier.height(Spacing.md))
                // 实时速率
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.lg)
                ) {
                    SpeedPill(
                        label = "↑ 上传",
                        value = formatBytesPerSec(vpnState.uploadBps),
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                    SpeedPill(
                        label = "↓ 下载",
                        value = formatBytesPerSec(vpnState.downloadBps),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else if (connecting && vpnState is VpnUiState.Connecting) {
                Spacer(Modifier.height(Spacing.lg))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "正在连接 ${vpnState.nodeName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (failed && vpnState is VpnUiState.Failed) {
                Spacer(Modifier.height(Spacing.lg))
                Text(
                    text = vpnState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusBad
                )
            } else {
                Spacer(Modifier.height(Spacing.md))
                Text(
                    text = "点击电源按钮连接代理",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * 速率小药丸。
 */
@Composable
private fun SpeedPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(Corners.small))
            .background(color.copy(alpha = 0.08f))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold
            ),
            color = color,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

/**
 * 资源三环卡片：CPU / 内存 / 磁盘。
 */
@Composable
fun ResourceRingCard(
    data: DashboardData,
    modifier: Modifier = Modifier
) {
    VpsCard(modifier = modifier) {
        Column {
            CardHeader(
                title = "系统资源",
                subtitle = if (data.loadText.isNotEmpty()) {
                    "负载 ${data.loadText} · 已运行 ${data.uptimeText}"
                } else null
            )
            Spacer(Modifier.height(Spacing.lg))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                RingMetric(
                    percent = data.cpuPercent,
                    label = "CPU",
                    detail = "${data.cpuPercent.toInt()}%"
                )
                RingMetric(
                    percent = data.memPercent,
                    label = "内存",
                    detail = data.memDetail.ifEmpty { "${data.memPercent.toInt()}%" }
                )
                RingMetric(
                    percent = data.diskPercent,
                    label = "磁盘",
                    detail = data.diskDetail.ifEmpty { "${data.diskPercent.toInt()}%" }
                )
            }
        }
    }
}

/**
 * 实时网络折线图卡片。
 */
@Composable
fun NetworkChartCard(
    data: DashboardData,
    modifier: Modifier = Modifier
) {
    VpsCard(modifier = modifier) {
        Column {
            CardHeader(
                title = "实时网络",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LegendDot(color = MaterialTheme.colorScheme.primary, label = "下载")
                        LegendDot(color = MaterialTheme.colorScheme.tertiary, label = "上传")
                    }
                }
            )
            Spacer(Modifier.height(Spacing.md))

            DualLineChart(
                uploadSeries = data.uploadHistory,
                downloadSeries = data.downloadHistory,
                uploadColor = MaterialTheme.colorScheme.tertiary,
                downloadColor = MaterialTheme.colorScheme.primary,
                height = 120.dp
            )

            Spacer(Modifier.height(Spacing.md))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "↓ ${formatBytesPerSec(data.downloadBps)}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.Monospace
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "↑ ${formatBytesPerSec(data.uploadBps)}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.Monospace
                    ),
                    color = MaterialTheme.colorScheme.tertiary
                )
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "累计 ↓ ${formatBytes(data.totalDownload)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "累计 ↑ ${formatBytes(data.totalUpload)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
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

/**
 * 常用网站延迟卡片。
 */
@Composable
fun SiteLatencyCard(
    sites: List<SiteLatency>,
    isTesting: Boolean,
    onRetest: () -> Unit,
    modifier: Modifier = Modifier
) {
    VpsCard(modifier = modifier) {
        Column {
            CardHeader(
                title = "常用网站延迟",
                trailing = {
                    TextButton(
                        onClick = onRetest,
                        enabled = !isTesting
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("测试中…", style = MaterialTheme.typography.labelSmall)
                        } else {
                            Text("重新测试", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            )

            if (sites.isEmpty()) {
                Text(
                    text = "暂无测试数据",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                Spacer(Modifier.height(Spacing.sm))
                sites.forEach { site ->
                    LatencyRow(name = site.name, latency = site.latencyMs)
                }
            }
        }
    }
}

/**
 * 快捷操作行。
 */
@Composable
fun QuickActionsRow(
    onTerminal: () -> Unit,
    onFiles: () -> Unit,
    onDiagnostics: () -> Unit,
    onLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        QuickActionButton(
            icon = Icons.Outlined.Terminal,
            label = "SSH 终端",
            onClick = onTerminal,
            modifier = Modifier.weight(1f)
        )
        QuickActionButton(
            icon = Icons.Outlined.FolderOpen,
            label = "文件管理",
            onClick = onFiles,
            modifier = Modifier.weight(1f)
        )
        QuickActionButton(
            icon = Icons.Outlined.NetworkCheck,
            label = "网络诊断",
            onClick = onDiagnostics,
            modifier = Modifier.weight(1f)
        )
        QuickActionButton(
            icon = Icons.Outlined.Article,
            label = "查看日志",
            onClick = onLogs,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun QuickActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(Corners.medium),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}
