package com.vpspilot.feature.settings

import com.vpspilot.core.model.uiText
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.vpspilot.core.design.theme.Spacing
import com.vpspilot.core.ui.component.VpsCard

/**
 * 安全中心。
 *
 * 展示已固定的 Host Key 指纹，提供清除操作。
 *
 * 需求要求：Host Key 指纹确认与持久化、指纹变化时核验。
 */
@Composable
fun SecurityScreen(
    modifier: Modifier = Modifier,
    /** 已固定的指纹列表：host -> fingerprint */
    pinnedFingerprints: Map<String, String> = emptyMap(),
    onClearFingerprint: (String) -> Unit = {},
    onClearAll: () -> Unit = {},
    onBack: () -> Unit = {}
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.xl),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = uiText("安全中心", "Security center"),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            TextButton(onClick = onBack) { Text(uiText("返回", "Back")) }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                VpsCard {
                    Column {
                        Text(
                            text = uiText("已固定的 Host Key 指纹", "Pinned host keys"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = uiText("首次连接服务器时确认的指纹会保存在此。\n", "Fingerprints confirmed on first connection are stored here.\n") +
                                uiText("若指纹发生变化，连接会被阻止并要求核验。", "A changed key blocks login until verified."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }

            if (pinnedFingerprints.isEmpty()) {
                item {
                    VpsCard {
                        Text(
                            text = uiText("暂无已固定指纹", "No pinned keys"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(pinnedFingerprints.entries.toList()) { (host, fp) ->
                    VpsCard(contentPadding = PaddingValues(Spacing.lg)) {
                        Column {
                            Text(
                                text = host,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = fp,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                            TextButton(onClick = { onClearFingerprint(host) }) {
                                Text(uiText("清除", "Clear"))
                            }
                        }
                    }
                }
            }
        }
    }
}
