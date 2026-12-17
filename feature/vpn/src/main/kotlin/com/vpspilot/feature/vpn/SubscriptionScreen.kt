package com.vpspilot.feature.vpn

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.vpspilot.core.design.theme.Spacing
import com.vpspilot.core.ui.component.FormTextField
import com.vpspilot.core.ui.component.VpsCard

/**
 * 订阅里的一条记录（UI 展示用）。
 */
data class SubscriptionUiItem(
    val id: Long,
    val name: String,
    val lastUpdated: Long = 0L,
    val enabled: Boolean = true,
    val nodeCount: Int = 0
)

/**
 * 订阅管理页。
 *
 * 支持：
 * - 添加订阅（填名称 + URL）
 * - 手动更新（拉取并解析）
 * - 删除订阅
 *
 * ⚠️ URL 含订阅凭据，保存时写入 Keystore，DB 只存别名。
 */
@Composable
fun SubscriptionScreen(
    modifier: Modifier = Modifier,
    subscriptions: List<SubscriptionUiItem> = emptyList(),
    isUpdating: Boolean = false,
    lastMessage: String? = null,
    onAdd: (name: String, url: String) -> Unit = { _, _ -> },
    onUpdate: (Long) -> Unit = {},
    onDelete: (Long) -> Unit = {},
    onBack: () -> Unit = {}
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.xl),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "订阅管理",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            TextButton(onClick = onBack) { Text("返回") }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                VpsCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "添加订阅",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FormTextField(
                            label = "名称",
                            value = name,
                            onValueChange = { name = it },
                            placeholder = "我的订阅"
                        )
                        FormTextField(
                            label = "订阅地址",
                            value = url,
                            onValueChange = { url = it },
                            placeholder = "https://example.com/subscribe",
                            helper = "地址会加密存储，不落明文"
                        )
                        Button(
                            onClick = {
                                onAdd(name.ifBlank { "未命名订阅" }, url)
                                name = ""
                                url = ""
                            },
                            enabled = url.isNotBlank() && !isUpdating,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (isUpdating) "更新中…" else "添加并更新") }
                    }
                }
            }

            if (lastMessage != null) {
                item {
                    Text(
                        text = lastMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (subscriptions.isEmpty()) {
                item {
                    VpsCard {
                        Text(
                            text = "还没有订阅",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(subscriptions) { sub ->
                    VpsCard(contentPadding = PaddingValues(Spacing.lg)) {
                        Column {
                            Text(
                                text = sub.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "节点 ${sub.nodeCount} · 上次更新 ${formatTime(sub.lastUpdated)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onUpdate(sub.id) },
                                    enabled = !isUpdating
                                ) { Text("更新") }
                                TextButton(onClick = { onDelete(sub.id) }) { Text("删除") }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    if (ms <= 0) return "从未"
    return java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
        .format(java.util.Date(ms))
}
