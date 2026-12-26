package com.vpspilot.feature.dashboard

import com.vpspilot.core.model.uiText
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vpspilot.core.design.theme.Spacing
import com.vpspilot.core.ui.component.ConnectionFailedState
import com.vpspilot.core.ui.component.EmptyState
import com.vpspilot.core.ui.component.LoadingState
import com.vpspilot.core.ui.component.NetworkErrorState
import com.vpspilot.core.ui.component.OnlineStatus
import com.vpspilot.core.model.DashboardData
import com.vpspilot.core.model.UiState
import com.vpspilot.core.model.VpnUiState

/**
 * 首页。
 *
 * 布局（自上而下）：
 * 1. 顶部：服务器名 + 下拉切换 + 在线状态 + 刷新
 * 2. VPN 连接卡片
 * 3. CPU / 内存 / 磁盘 三环
 * 4. 实时网络折线图
 * 5. 常用网站延迟
 * 6. 快捷操作
 */
@Composable
fun DashboardScreen(
    modifier: Modifier = Modifier,
    state: DashboardUiState = remember { DashboardUiState() },
    onEvent: (DashboardEvent) -> Unit = {}
) {
    Column(modifier = modifier.fillMaxSize()) {
        DashboardTopBar(
            state = state,
            onEvent = onEvent
        )

        DashboardContent(
            data = (state.dataState as? UiState.Success)?.data,
            state = state,
            onEvent = onEvent
        )
    }
}

/**
 * 顶部栏：服务器切换 + 状态 + 刷新。
 */
@Composable
private fun DashboardTopBar(
    state: DashboardUiState,
    onEvent: (DashboardEvent) -> Unit
) {
    val data = (state.dataState as? UiState.Success)?.data

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.xl, vertical = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 服务器名 + 下拉
        Box(modifier = Modifier.weight(1f)) {
            TextButton(
                onClick = {
                    onEvent(DashboardEvent.ToggleServerMenu(!state.isServerMenuExpanded))
                },
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = state.selectedServer?.name ?: data?.serverName ?: uiText("选择服务器", "Select server"),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = uiText("切换服务器", "Switch server"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OnlineStatus(online = data?.isOnline)
                        if (!data?.serverEndpoint.isNullOrEmpty()) {
                            Text(
                                text = data?.serverEndpoint ?: "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            DropdownMenu(
                expanded = state.isServerMenuExpanded,
                onDismissRequest = {
                    onEvent(DashboardEvent.ToggleServerMenu(false))
                }
            ) {
                state.availableServers.forEach { srv ->
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                com.vpspilot.core.ui.component.StatusDot(
                                    color = com.vpspilot.core.design.theme.statusColor(srv.isOnline),
                                    size = 7
                                )
                                Text(if (srv.id == state.selectedServer?.id) "✓  ${srv.name}" else srv.name)
                            }
                        },
                        onClick = {
                            onEvent(DashboardEvent.SelectServer(srv.id))
                            onEvent(DashboardEvent.ToggleServerMenu(false))
                        }
                    )
                }
            }
        }

        // 刷新按钮
        IconButton(
            onClick = { onEvent(DashboardEvent.Refresh) },
            enabled = !state.isRefreshing
        ) {
            if (state.isRefreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = uiText("刷新", "Refresh"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * 首页滚动内容区。
 */
@Composable
private fun DashboardContent(
    data: DashboardData?,
    state: DashboardUiState,
    onEvent: (DashboardEvent) -> Unit
) {
    val ipPanel = rememberIpPanel(state.liveVpn)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Spacing.xl,
            end = Spacing.xl,
            top = Spacing.sm,
            bottom = Spacing.large
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        // 1. VPN 连接卡片
        item {
            VpnConnectionCard(
                vpnState = state.liveVpn,
                onToggle = { onEvent(DashboardEvent.ToggleVpnConnection) }
            )
        }

        if (data == null) item {
            when (val ds = state.dataState) {
                is UiState.Empty -> androidx.compose.material3.TextButton(
                    onClick = { onEvent(DashboardEvent.OpenTerminal) }
                ) { Text(uiText("前往服务器页添加 VPS", "Add a VPS under Servers")) }
                is UiState.Loading -> Text(uiText("正在读取服务器状态…", "Loading server status…"))
                is UiState.Error -> {
                val key = state.pendingKey
                if (key != null) {
                    Column(Modifier.fillMaxWidth().padding(Spacing.xl)) {
                        Text(ds.message, style = MaterialTheme.typography.titleMedium)
                        Text("${key.host}:${key.port} · ${key.type}", modifier = Modifier.padding(vertical = 12.dp))
                        androidx.compose.foundation.text.selection.SelectionContainer {
                            Text(com.vpspilot.core.model.HostFingerprint.display(key.hex))
                        }
                        Text(uiText("请通过 VPS 控制台独立核对同类型主机指纹。如不一致，请勿信任。", "Verify the same key type in your VPS console. Reject mismatches."),
                            modifier = Modifier.padding(vertical = 16.dp))
                        androidx.compose.material3.Button(onClick = { onEvent(DashboardEvent.Trust(key)) }) {
                            Text(uiText("已核对并信任，开始监控", "Verified · Trust and monitor"))
                        }
                    }

                } else {
                    Column {
                        Text(ds.message, color = MaterialTheme.colorScheme.error)
                        androidx.compose.material3.TextButton(onClick = { onEvent(DashboardEvent.Refresh) }) {
                            Text(uiText("重新连接", "Retry"))
                        }
                    }
                }
                }
                is UiState.Success -> Unit
            }
        }

        // 2. CPU / 内存 / 磁盘 三环
        item {
            if (data != null) ResourceRingCard(data = data)
            else PendingMetrics(uiText("系统资源", "System resources"),
                listOf("CPU", uiText("内存", "Memory"), uiText("磁盘", "Disk")))
        }

        // 3. 实时网络折线图
        item {
            NetworkChartCard(state.liveVpn, state.traffic,
                { onEvent(DashboardEvent.OpenTerminal) }, { onEvent(DashboardEvent.OpenLogs) })
        }

        // 4. 常用网站延迟
        item {
            SiteLatencyCard(
                state = state,
                isTesting = state.isTestingSites,
                onRetest = { onEvent(DashboardEvent.RetestSites) },
                onSingle = { onEvent(DashboardEvent.RetestSite(it)) },
                onSites = { onEvent(DashboardEvent.Sites(it)) }
            )
        }

        item { ipPanel() }

        // 5. 快捷操作
        item {
            QuickActionsRow(
                onTerminal = { onEvent(DashboardEvent.OpenTerminal) },
                onFiles = { onEvent(DashboardEvent.OpenFiles) },
                onDiagnostics = { onEvent(DashboardEvent.OpenDiagnostics) },
                onLogs = { onEvent(DashboardEvent.OpenLogs) }
            )
        }
    }
}

@Composable
private fun PendingMetrics(title: String, labels: List<String>) {
    com.vpspilot.core.ui.component.VpsCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(Spacing.md))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                labels.forEach { label ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("—", style = MaterialTheme.typography.headlineSmall)
                        Text(label, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
