package com.vpspilot.feature.vpn

import com.vpspilot.core.model.uiText
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vpspilot.core.design.theme.Corners
import com.vpspilot.core.design.theme.Spacing
import com.vpspilot.core.design.theme.PilotSuccess
import com.vpspilot.core.design.theme.PilotWarning
import com.vpspilot.core.design.theme.pilotLatency
import com.vpspilot.core.model.NodeListItem
import com.vpspilot.core.ui.component.EmptyState
import com.vpspilot.core.ui.component.StatusDot
import com.vpspilot.core.ui.component.TagChip
import com.vpspilot.core.ui.component.VpsCard

/**
 * VPN 节点页。
 *
 * 交互参考 v2rayNG / Clash Meta：
 * - 顶部连接状态卡（当前节点、连接开关）
 * - 节点列表（协议标签、地区、延迟、选中态）
 * - 一键批量测速
 * - 添加节点 FAB
 */
@Composable
fun VpnScreen(
    onRemove: suspend (Set<Long>) -> Unit,
    modifier: Modifier = Modifier,
    nodes: List<NodeListItem> = emptyList(),
    connectedNodeId: Long? = null,
    isConnected: Boolean = false,
    statusLabel: String = uiText("未连接", "Disconnected"),
    isTestingAll: Boolean = false,
    requireAuth: Boolean = true,
    exportYaml: suspend (List<Long>) -> String,
    exportLinks: suspend (List<Long>) -> String = { error("No exporter") },
    onSelectNode: (Long) -> Unit = {},
    onToggleConnection: () -> Unit = {},
    onTestAll: () -> Unit = {},
    onEditNode: (Long) -> Unit = {},
    onAddNode: () -> Unit = {},
    onImportNode: () -> Unit = {},
    onOpenSubscriptions: () -> Unit = {},
    routeLocked: Boolean = false,
    nodeError: String? = null
) {
    val sharing = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Long?>(null) }
    nodes.firstOrNull { it.id == sharing.value }?.let { selected ->
        ExportDialog(selected.id, selected.name, nodes.map { it.id }, requireAuth, exportLinks, exportYaml) { sharing.value = null }
    }
    val current = nodes.firstOrNull { it.id == connectedNodeId }

    val selection = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Set<Long>?>(null) }
    val all = nodes.map { it.id }.toSet()
    val chosen = selection.value?.intersect(all)
    androidx.activity.compose.BackHandler(enabled = chosen != null) { selection.value = null }
    fun toggle(id: Long) {
        val current = chosen.orEmpty()
        selection.value = if (id in current) current - id else current + id
    }
    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (chosen == null) FloatingActionButton(
                onClick = onAddNode,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = uiText("添加节点", "Add node"))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (chosen != null) {
                com.vpspilot.core.ui.component.SelectionBar(chosen, all, false, { selection.value = it }, onRemove)
            } else {
            // 顶部标题
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.xl, vertical = Spacing.lg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = uiText("VPN 节点", "VPN nodes"),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onOpenSubscriptions) {
                        Icon(
                            imageVector = Icons.Outlined.CloudDownload,
                            contentDescription = uiText("订阅管理", "Subscriptions"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onImportNode) {
                        Icon(
                            imageVector = Icons.Outlined.ContentPaste,
                            contentDescription = uiText("导入节点", "Import nodes"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onTestAll, enabled = !isTestingAll) {
                    if (isTestingAll) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Speed,
                            contentDescription = uiText("批量测速", "Test all"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                }
            }

            val prefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("vpn_route", 0)
            val rules = androidx.compose.runtime.remember(prefs) {
                androidx.compose.runtime.mutableStateOf(prefs.getBoolean("rules", true))
            }
            val locked = isConnected || routeLocked
            val splitKey = com.vpspilot.core.model.DirectAppPolicy.SPLIT_DNS
            val splitDns = androidx.compose.runtime.remember(prefs) {
                androidx.compose.runtime.mutableStateOf(prefs.getBoolean(splitKey, com.vpspilot.core.model.DirectAppPolicy.DEFAULT_SPLIT_DNS))
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.xl),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(true, false).forEach { useRules ->
                    androidx.compose.material3.FilterChip(
                        selected = rules.value == useRules,
                        enabled = !locked,
                        onClick = {
                            prefs.edit().putBoolean("rules", useRules).apply()
                            rules.value = useRules
                        },
                        label = { Text(if (useRules) uiText("规则代理", "Rules") else uiText("全局代理", "Global")) }
                    )
                }
                if (rules.value) DirectAppPicker(prefs, locked)
            }
            Text(
                (when {
                    !rules.value -> uiText("VPN 接管的流量全部走代理", "All VPN traffic goes through the proxy")
                    splitDns.value -> uiText("微信等常用国内服务在本机解析，其他 DNS 经节点转发。系统锁定模式下全部经节点解析。", "Local DNS for selected domestic services. Other DNS goes through the node. Lockdown disables local DNS.")
                    else -> uiText("按域名分流，VPN 的 DNS 统一经节点解析。", "Domain routing with all VPN DNS sent through the node.")
                }) +
                    (if (locked) uiText(" · 断开后可切换", " · Disconnect to switch") else ""),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = Spacing.xl).padding(bottom = 8.dp)
            )
            // 连接状态卡
            VpnStatusCard(
                node = current,
                statusLabel = statusLabel,
                isConnected = isConnected,
                onToggle = onToggleConnection,
                modifier = Modifier.padding(horizontal = Spacing.xl)
            )

            Spacer(Modifier.height(Spacing.lg))

            if (nodeError != null) {
                Text(
                    text = nodeError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = Spacing.xl)
                )
            }
            }
            if (nodes.isEmpty()) {
                Column {
                    EmptyState(
                        title = uiText("暂无节点", "No nodes"),
                        description = uiText("支持手动添加、URI 导入、剪贴板导入和二维码扫描。", "Add a node or import a link."),
                        actionText = uiText("添加节点", "Add node"),
                        onAction = onAddNode
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Spacing.xl, end = Spacing.xl, bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    items(nodes, key = { it.id }) { node ->
                        NodeRow(
                            marked = chosen?.contains(node.id),
                            onHold = { toggle(node.id) },
                            node = node,
                            isCurrent = chosen?.contains(node.id) ?: (node.id == connectedNodeId),
                            onEdit = { onEditNode(node.id) },
                            onShare = { sharing.value = node.id },
                            onClick = { if (chosen == null) onSelectNode(node.id) else toggle(node.id) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * 顶部连接状态卡。
 */
@Composable
private fun VpnStatusCard(
    node: NodeListItem?,
    isConnected: Boolean,
    statusLabel: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    VpsCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(
                        color = if (isConnected) PilotSuccess else PilotWarning,
                        size = 9
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isConnected) PilotSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = node?.name ?: uiText("未选择节点", "No node selected"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (node != null) {
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TagChip(text = node.protocol, color = MaterialTheme.colorScheme.primary)
                        if (node.region.isNotEmpty()) {
                            TagChip(
                                text = node.region,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }

            Surface(
                onClick = onToggle,
                shape = RoundedCornerShape(50),
                color = if (isConnected) PilotSuccess.copy(alpha = 0.15f)
                else MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                border = BorderStroke(
                    1.dp,
                    if (isConnected) PilotSuccess.copy(alpha = 0.4f)
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                )
            ) {
                Box(
                    modifier = Modifier.size(54.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PowerSettingsNew,
                        contentDescription = if (isConnected) uiText("断开", "Disconnect") else uiText("连接", "Connect"),
                        tint = if (isConnected) PilotSuccess else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

/**
 * 单个节点行。
 */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun NodeRow(
    marked: Boolean?,
    onHold: () -> Unit,
    node: NodeListItem,
    isCurrent: Boolean,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onHold),
        shape = RoundedCornerShape(Corners.medium),
        color = if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
        else MaterialTheme.colorScheme.surface,
        border = if (isCurrent) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (marked != null) androidx.compose.material3.Checkbox(checked = marked, onCheckedChange = null)
            // 地区徽标
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(Corners.small))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (node.region.isBlank()) {
                    Icon(Icons.Outlined.Dns, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
                } else Text(
                    text = node.region,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(Modifier.width(Spacing.lg))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = node.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isCurrent) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = uiText("当前选中", "Selected"),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                TagChip(
                    text = node.protocol,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            if (marked == null) IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, uiText("编辑节点", "Edit node"))
            }
            if (marked == null) IconButton(onClick = onShare) {
                Icon(Icons.Outlined.Share, uiText("分享配置", "Share configuration"))
            }
            // 延迟
            Column(horizontalAlignment = Alignment.End) {
                if (node.isOnline == false) {
                    Text(
                        text = uiText("测速失败", "Failed"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text(
                        text = node.latencyMs?.let { "$it" } ?: "—",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = pilotLatency(node.latencyMs)
                    )
                    Text(
                        text = "ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
