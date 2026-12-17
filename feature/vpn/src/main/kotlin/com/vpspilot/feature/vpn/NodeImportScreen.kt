package com.vpspilot.feature.vpn

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.unit.dp
import com.vpspilot.core.design.theme.Spacing
import com.vpspilot.core.ui.component.FormTextField
import com.vpspilot.data.vpn.imports.NodeUriParser
import com.vpspilot.data.vpn.imports.UriParseResult

/**
 * 节点导入页。
 *
 * 支持：
 * - 粘贴分享链接（vless:// / hysteria2://）
 * - 批量粘贴多行
 * - 解析结果预览（成功 / 失败分别展示）
 */
@Composable
fun NodeImportScreen(
    modifier: Modifier = Modifier,
    onCancel: () -> Unit = {},
    onImport: (List<com.vpspilot.data.vpn.imports.ParsedNodeUri>) -> Unit = {}
) {
    var input by remember { mutableStateOf("") }
    var parsed by remember { mutableStateOf<Pair<List<com.vpspilot.data.vpn.imports.ParsedNodeUri>, List<UriParseResult.Failure>>?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.xl),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "导入节点",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            TextButton(onClick = onCancel) { Text("取消") }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FormTextField(
                label = "分享链接（可粘贴多行）",
                value = input,
                onValueChange = {
                    input = it
                    parsed = null
                },
                singleLine = false,
                placeholder = "vless://...\nhysteria2://...",
                helper = "每行一个链接。支持 vless:// 和 hysteria2://"
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { parsed = NodeUriParser.parseAll(input) },
                    modifier = Modifier.weight(1f),
                    enabled = input.isNotBlank()
                ) { Text("解析") }
            }

            parsed?.let { (nodes, failures) ->
                if (nodes.isNotEmpty()) {
                    Text(
                        text = "解析成功 ${nodes.size} 个",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    nodes.forEach { n ->
                        Text(
                            text = "• ${n.name} — ${n.protocol.displayName} ${n.server}:${n.port}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (failures.isNotEmpty()) {
                    Text(
                        text = "失败 ${failures.size} 条",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    failures.forEach { f ->
                        Text(
                            text = "✗ ${f.reason}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.xl),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("取消") }
            Button(
                onClick = { parsed?.first?.let { onImport(it) } },
                modifier = Modifier.weight(1f),
                enabled = parsed?.first?.isNotEmpty() == true
            ) { Text("导入") }
        }
    }
}
