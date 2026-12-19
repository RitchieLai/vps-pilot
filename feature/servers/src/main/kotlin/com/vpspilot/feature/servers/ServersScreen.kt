package com.vpspilot.feature.servers

import com.vpspilot.core.model.uiText
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vpspilot.core.design.theme.Corners
import com.vpspilot.core.design.theme.Spacing
import com.vpspilot.core.design.theme.StatusBad
import com.vpspilot.core.design.theme.StatusGood
import com.vpspilot.core.design.theme.usageColor
import com.vpspilot.core.model.ServerListItem
import com.vpspilot.core.ui.component.EmptyState
import com.vpspilot.core.ui.component.MetricBar
import com.vpspilot.core.ui.component.StatusDot
import com.vpspilot.core.ui.component.VpsCard

/**
 * 服务器列表页。
 *
 * 交互参考 Termius 的主机列表：紧凑、信息密度高、
 * 每项展示关键状态（在线 / 延迟 / CPU / 分组）。
 */
@Composable
fun ServersScreen(
    modifier: Modifier = Modifier,
    servers: List<ServerListItem> = emptyList(),
    selectedId: Long? = null,
    isRefreshing: Boolean = false,
    privacyMode: Boolean = false,
    onTerminal: (Long) -> Unit,
    onSelect: (Long) -> Unit = {},
    onAdd: () -> Unit = {},
    onRefresh: () -> Unit = {},
    serverError: String? = null
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAdd,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = uiText("添加服务器", "Add server"))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // 顶部标题行
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.xl, vertical = Spacing.lg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = uiText("服务器", "Servers"),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (servers.isNotEmpty()) {
                        Text(
                            text = uiText("共 ${servers.size} 台 · 在线 ${servers.count { it.isOnline == true }} 台", "${servers.size} total · ${servers.count { it.isOnline == true }} online"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
                TextButton(onClick = onRefresh, enabled = !isRefreshing) {
                    Text(if (isRefreshing) uiText("刷新中…", "Refreshing…") else uiText("刷新", "Refresh"))
                }
            }

            if (servers.isEmpty()) {
                Column {
                    if (serverError != null) {
                        Text(
                            text = serverError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = Spacing.xl)
                        )
                    }
                    EmptyState(
                        title = uiText("暂无服务器", "No servers"),
                        description = uiText("添加 VPS 后，可通过 SSH 查看状态、打开终端、执行测速。", "Add a VPS to monitor it and connect via SSH."),
                        actionText = uiText("添加服务器", "Add server"),
                        onAction = onAdd
                    )
                }
            } else {
                // 按分组组织
                val grouped = servers.groupBy { it.groupName }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Spacing.xl, end = Spacing.xl, bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    grouped.forEach { (group, list) ->
                        if (!group.isNullOrEmpty()) {
                            item(key = "header-$group") {
                                Text(
                                    text = group,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = Spacing.md, bottom = 2.dp)
                                )
                            }
                        }
                        items(list, key = { it.id }) { server ->
                            ServerCard(
                                server = server,
                                selected = server.id == selectedId,
                                privacyMode = privacyMode,
                                onClick = { onSelect(server.id); onTerminal(server.id) }
                            )
                            TextButton(onClick = { onTerminal(server.id) }) { Text(uiText("连接 SSH 终端", "SSH terminal")) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 单个服务器卡片。
 */
@Composable
private fun ServerCard(
    server: ServerListItem,
    selected: Boolean,
    privacyMode: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(Corners.card),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(modifier = Modifier.padding(Spacing.xl)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 图标方块
                Surface(
                    shape = RoundedCornerShape(Corners.small),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Dns,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(9.dp)
                    )
                }

                Spacer(Modifier.width(Spacing.lg))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(
                            color = com.vpspilot.core.design.theme.statusColor(server.isOnline),
                            size = 8
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = server.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = com.vpspilot.core.ui.util.IpMasking.maskHostPort(
                            server.endpoint, privacyMode
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // 右侧：SSH 延迟
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = server.sshLatencyMs?.let { "$it ms" } ?: when {
                            server.isOnline == null -> uiText("测量中", "Testing")
                            server.sshTimedOut -> uiText("超时", "Timeout")
                            else -> uiText("连接失败", "Failed")
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = when (server.isOnline) { true -> StatusGood; false -> StatusBad; null -> MaterialTheme.colorScheme.onSurfaceVariant }
                    )
                    Text(
                        text = "SSH · TCP",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (server.isOnline == true && server.cpuPercent > 0f) {
                Spacer(Modifier.height(Spacing.md))
                MetricBar(
                    label = "CPU",
                    valueText = "${server.cpuPercent.toInt()}%",
                    percent = server.cpuPercent
                )
            }
        }
    }
}
