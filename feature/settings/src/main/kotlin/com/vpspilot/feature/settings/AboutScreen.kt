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
 * 关于页。
 *
 * 展示版本信息、开源许可、隐私说明。
 */
@Composable
fun AboutScreen(
    modifier: Modifier = Modifier,
    versionName: String = "0.1.8",
    versionCode: Int = 8,
    onBack: () -> Unit = {}
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.xl),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = uiText("关于", "About"),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            TextButton(onClick = onBack) { Text(uiText("返回", "Back")) }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                VpsCard {
                    Column {
                        Text(
                            text = "VPS Pilot",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = uiText("版本 $versionName ($versionCode)", "Version $versionName ($versionCode)"),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        Text(
                            text = uiText("个人 VPS 管理与网络质量监测工具", "VPS management and network monitoring"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }

            item {
                VpsCard {
                    Column {
                        Text(
                            text = uiText("开源许可", "Open-source licenses"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Xray Core (AndroidLibXrayLite) — LGPL-3.0\n" +
                                "OkHttp — Apache-2.0\n" +
                                "JSch (mwiede) — BSD\n" +
                                "Jetpack Compose / Hilt / Room — Apache-2.0\n" +
                                "kotlinx.coroutines — Apache-2.0\n\n" +
                                uiText("完整清单见项目仓库 THIRD_PARTY_LICENSES.md", "See THIRD_PARTY_LICENSES.md in the repository."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }

            item {
                VpsCard {
                    Column {
                        Text(
                            text = uiText("隐私说明", "Privacy"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = uiText("本应用不包含任何预置服务器信息，不收集、不上传用户数据。\n", "No preset servers. The app does not collect or upload personal data.\n") +
                                uiText("所有凭据经 Android Keystore 加密后存储在本地。\n", "Credentials are encrypted locally using Android Keystore.\n") +
                                uiText("无第三方统计 SDK、无广告。", "No analytics or ads."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }
        }
    }
}
