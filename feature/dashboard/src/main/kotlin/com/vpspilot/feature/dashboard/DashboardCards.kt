package com.vpspilot.feature.dashboard

import com.vpspilot.core.model.uiText
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.getValue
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
import com.vpspilot.core.design.theme.PilotSuccess
import com.vpspilot.core.design.theme.StatusNeutral
import com.vpspilot.core.design.theme.PilotWarning
import com.vpspilot.core.model.DashboardData
import com.vpspilot.core.model.SiteLatency
import com.vpspilot.core.model.VpnState
import com.vpspilot.core.model.connectionLabel
import com.vpspilot.core.model.isActiveConnection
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
    vpnState: VpnState,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val connected = vpnState.isActiveConnection
    val connecting = !connected && vpnState !is VpnState.Error && vpnState != VpnState.Disconnected
    val failed = vpnState is VpnState.Error

    val dotColor = when {
        connected -> PilotSuccess
        connecting -> PilotWarning
        failed -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusText = vpnState.connectionLabel()

    VpsCard(modifier = modifier) {
        Column {
            // 状态行
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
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
                    color = if (connected) MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (connected) MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    )
                ) {
                    Box(
                        modifier = Modifier.size(52.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PowerSettingsNew,
                            contentDescription = if (connected) uiText("断开", "Disconnect") else uiText("连接", "Connect"),
                            tint = if (connected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            if (vpnState is VpnState.Connected) {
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

                vpnState.exitIp?.let { ip ->
                    KeyValueRow(label = uiText("出口 IP", "Exit IP"), value = ip, mono = true)
                }
                if (vpnState.connectedSince > 0L) {
                    val elapsed by androidx.compose.runtime.produceState(
                        initialValue = System.currentTimeMillis() - vpnState.connectedSince,
                        key1 = vpnState.connectedSince
                    ) {
                        while (true) {
                            value = (System.currentTimeMillis() - vpnState.connectedSince).coerceAtLeast(0L)
                            kotlinx.coroutines.delay(if (value < 60_000L) 1000L else 5000L)
                        }
                    }
                    KeyValueRow(label = uiText("连接时长", "Duration"), value = formatDuration(elapsed), mono = true)
                }
            } else if (vpnState is VpnState.ProxyOnly) {
                Text(vpnState.nodeName)
            } else if (connecting) {
                val name = when (vpnState) {
                    is VpnState.Connecting -> vpnState.nodeName
                    is VpnState.Reconnecting -> vpnState.nodeName
                    else -> null
                }
                if (name != null) Text(name)
            } else if (failed && vpnState is VpnState.Error) {
                Spacer(Modifier.height(Spacing.lg))
                Text(
                    text = vpnState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                Spacer(Modifier.height(Spacing.md))
                Text(
                    text = uiText("点击电源按钮连接代理", "Tap power to connect"),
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
                title = uiText("系统资源", "System resources"),
                subtitle = if (data.loadText.isNotEmpty()) {
                    uiText("负载 ${data.loadText} · 已运行 ${data.uptimeText}", "Load ${data.loadText} · Uptime ${data.uptimeText}")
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
                    label = uiText("内存", "Memory"),
                    detail = data.memDetail.ifEmpty { "${data.memPercent.toInt()}%" }
                )
                RingMetric(
                    percent = data.diskPercent,
                    label = uiText("磁盘", "Disk"),
                    detail = data.diskDetail.ifEmpty { "${data.diskPercent.toInt()}%" }
                )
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
            label = uiText("SSH 终端", "SSH"),
            onClick = onTerminal,
            modifier = Modifier.weight(1f)
        )
        QuickActionButton(
            icon = Icons.Outlined.FolderOpen,
            label = uiText("文件管理", "Files"),
            onClick = onFiles,
            modifier = Modifier.weight(1f)
        )
        QuickActionButton(
            icon = Icons.Outlined.NetworkCheck,
            label = uiText("网络诊断", "Diagnostics"),
            onClick = onDiagnostics,
            modifier = Modifier.weight(1f)
        )
        QuickActionButton(
            icon = Icons.Outlined.Article,
            label = uiText("查看日志", "Logs"),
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
        border = null
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }
}
