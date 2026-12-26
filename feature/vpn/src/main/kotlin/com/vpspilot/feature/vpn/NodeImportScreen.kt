package com.vpspilot.feature.vpn

import com.vpspilot.core.model.uiText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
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
                text = uiText("导入节点", "Import nodes"),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            TextButton(onClick = onCancel) { Text(uiText("取消", "Cancel")) }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ImportActions { links ->
                input = links
                parsed = NodeUriParser.parseAll(links)
            }
            FormTextField(
                modifier = Modifier.heightIn(max = 165.dp),
                label = uiText("分享链接（可粘贴多行）", "Share links (one per line)"),
                value = input,
                onValueChange = {
                    input = it.take(com.vpspilot.data.vpn.imports.NodeLinkCodec.LIMIT)
                    parsed = null
                },
                singleLine = false,
                placeholder = "vless://...\nhysteria2://...",
                helper = uiText("每行一个链接。支持 vless:// 和 hysteria2://", "Supports vless:// and hysteria2://")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = {
                        parsed = runCatching { NodeUriParser.parseAll(com.vpspilot.data.vpn.imports.NodeLinkCodec.normalize(input)) }
                            .getOrElse { emptyList<com.vpspilot.data.vpn.imports.ParsedNodeUri>() to listOf(UriParseResult.Failure(uiText("格式无效或超出 1000 行", "Invalid format or over 1000 lines"), "")) }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = input.isNotBlank()
                ) { Text(uiText("解析", "Parse")) }
            }

            parsed?.let { (nodes, failures) ->
                if (nodes.isNotEmpty()) {
                    Text(
                        text = uiText("解析成功 ${nodes.size} 个", "Parsed ${nodes.size}"),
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
                        text = uiText("失败 ${failures.size} 条", "Failed ${failures.size}"),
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
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text(uiText("取消", "Cancel")) }
            Button(
                onClick = { parsed?.first?.let { onImport(it) } },
                modifier = Modifier.weight(1f),
                enabled = parsed?.first?.isNotEmpty() == true
            ) { Text(uiText("导入", "Import")) }
        }
    }
}
