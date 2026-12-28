package com.vpspilot.feature.settings

import com.vpspilot.core.model.uiText
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForwardIos
import androidx.compose.material.icons.outlined.Brightness4
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vpspilot.core.design.theme.Spacing
import com.vpspilot.core.design.theme.ThemeMode
import com.vpspilot.core.ui.component.VpsCard

/**
 * 「我的」页面。
 *
 * 包含设置入口（主题、语言、安全、通知）与关于信息。
 */
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    themeMode: ThemeMode = ThemeMode.DARK,
    biometricEnabled: Boolean = false,
    notificationsEnabled: Boolean = true,
    cpuThreshold: Int = 90,
    memThreshold: Int = 90,
    diskThreshold: Int = 90,
    retentionDays: Int = 30,
    privacyMode: Boolean = false,
    onThemeChange: (ThemeMode) -> Unit = {},
    onBiometricToggle: (Boolean) -> Unit = {},
    onNotificationsToggle: (Boolean) -> Unit = {},
    onCpuThresholdChange: (Int) -> Unit = {},
    onMemThresholdChange: (Int) -> Unit = {},
    onDiskThresholdChange: (Int) -> Unit = {},
    onRetentionDaysChange: (Int) -> Unit = {},
    onPrivacyModeChange: (Boolean) -> Unit = {},
    onOpenLanguage: () -> Unit = {},
    onOpenSecurity: () -> Unit = {},
    onOpenAbout: () -> Unit = {}
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Spacing.xl, end = Spacing.xl, bottom = Spacing.large
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        item {
            Text(
                text = uiText("设置", "Settings"),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(vertical = Spacing.lg)
            )
        }

        // 外观
        item {
            VpsCard(contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.lg)) {
                Column {
                    SectionTitle(uiText("外观", "Appearance"))
                    ThemeOptions(selected = themeMode, onSelect = onThemeChange)
                }
            }
        }

        item {
            VpsCard(contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.lg)) {
                Column {
                    SectionTitle(uiText("VPN 网络", "VPN network"))
                    val prefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("vpn_route", 0)
                    val key = com.vpspilot.core.model.DirectAppPolicy.SPLIT_DNS
                    val split = androidx.compose.runtime.remember(prefs) {
                        androidx.compose.runtime.mutableStateOf(prefs.getBoolean(key, com.vpspilot.core.model.DirectAppPolicy.DEFAULT_SPLIT_DNS))
                    }
                    val tcp = androidx.compose.runtime.remember(prefs) {
                        androidx.compose.runtime.mutableStateOf(prefs.getBoolean("tcp_compat", false))
                    }
                    SettingSwitchRow(Icons.Outlined.Language, uiText("DNS 分流", "Split DNS"),
                        uiText("仅规则模式。部分国内服务在本机解析，下次连接生效。", "Rules mode only. Resolve selected domestic services locally on the next connection."),
                        split.value) { prefs.edit().putBoolean(key, it).apply(); split.value = it }
                    SettingSwitchRow(Icons.Outlined.Security, uiText("TCP 兼容（Google 服务）", "TCP compatibility (Google)"),
                        uiText("Google 服务加载异常时可尝试开启，下次连接生效。", "Try if Google services stall. Applies on the next connection."),
                        tcp.value) { prefs.edit().putBoolean("tcp_compat", it).apply(); tcp.value = it }
                }
            }
        }

        // 安全
        item {
            VpsCard(contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.lg)) {
                Column {
                    SectionTitle(uiText("安全", "Security"))
                    SettingSwitchRow(
                        icon = Icons.Outlined.Fingerprint,
                        title = uiText("生物识别保护", "Biometric protection"),
                        subtitle = uiText("启动、后台超过 30 秒及导出节点时验证。可用系统锁屏凭据。", "Verify at launch, after 30 seconds in the background and on export. Device credentials accepted."),
                        checked = biometricEnabled,
                        onCheckedChange = onBiometricToggle
                    )
                    SettingNavRow(
                        icon = Icons.Outlined.Security,
                        title = uiText("安全中心", "Security center"),
                        subtitle = uiText("查看和清除 SSH 主机指纹", "Review and remove trusted SSH host keys"),
                        onClick = onOpenSecurity
                    )
                }
            }
        }

        // 通知
        item {
            VpsCard(contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.lg)) {
                Column {
                    SectionTitle(uiText("通知", "Notifications"))
                    SettingSwitchRow(
                        icon = Icons.Outlined.NotificationsActive,
                        title = uiText("告警通知", "Alerts"),
                        subtitle = uiText("服务器离线、资源过高、延迟劣化时提醒", "Notify on outages, resource spikes and high latency"),
                        checked = notificationsEnabled,
                        onCheckedChange = onNotificationsToggle
                    )
                }
            }
        }

        // 告警阈值
        item {
            VpsCard(contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.lg)) {
                Column {
                    SectionTitle(uiText("告警阈值", "Alert thresholds"))
                    ThresholdSlider(
                        label = uiText("CPU 使用率", "CPU usage"),
                        value = cpuThreshold,
                        onValueChange = onCpuThresholdChange
                    )
                    ThresholdSlider(
                        label = uiText("内存使用率", "Memory usage"),
                        value = memThreshold,
                        onValueChange = onMemThresholdChange
                    )
                    ThresholdSlider(
                        label = uiText("磁盘使用率", "Disk usage"),
                        value = diskThreshold,
                        onValueChange = onDiskThresholdChange
                    )
                }
            }
        }

        // 数据
        item {
            VpsCard(contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.lg)) {
                Column {
                    SectionTitle(uiText("数据", "Data"))
                    ThresholdSlider(
                        label = uiText("历史数据保留（天）", "History retention (days)"),
                        value = retentionDays,
                        minValue = 7,
                        maxValue = 365,
                        unit = uiText("天", " days"),
                        onValueChange = onRetentionDaysChange
                    )
                    SettingSwitchRow(
                        icon = Icons.Outlined.Security,
                        title = uiText("隐私模式", "Privacy mode"),
                        subtitle = uiText("隐藏 IP 与节点地址的末段显示", "Mask the last part of IP and node addresses"),
                        checked = privacyMode,
                        onCheckedChange = onPrivacyModeChange
                    )
                }
            }
        }

        // 通用
        item {
            VpsCard(contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.lg)) {
                Column {
                    SectionTitle(uiText("通用", "General"))
                    SettingNavRow(
                        icon = Icons.Outlined.Language,
                        title = uiText("语言", "Language"),
                        subtitle = uiText("简体中文 / 英语", "Simplified Chinese / English"),
                        onClick = onOpenLanguage
                    )
                    SettingNavRow(
                        icon = Icons.Outlined.Info,
                        title = uiText("关于 VPS Pilot", "About VPS Pilot"),
                        subtitle = uiText("版本信息与开源许可", "Version and open-source licenses"),
                        onClick = onOpenAbout
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { heading() }.padding(start = 4.dp, bottom = Spacing.sm)
    )
}

/**
 * 主题选择（跟随系统 / 浅色 / 深色）。
 */
@Composable
private fun ThemeOptions(
    selected: ThemeMode,
    onSelect: (ThemeMode) -> Unit
) {
    val options = listOf(
        ThemeMode.SYSTEM to uiText("跟随系统", "System"),
        ThemeMode.LIGHT to uiText("浅色", "Light"),
        ThemeMode.DARK to uiText("深色", "Dark")
    )
    options.forEach { (mode, label) ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(selected = selected == mode, role = Role.RadioButton, onClick = { onSelect(mode) })
                .heightIn(min = 48.dp)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = selected == mode,
                onClick = null
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SettingNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(Spacing.lg))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.ArrowForwardIos,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = 52.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(Spacing.lg))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * 阈值滑块（CPU/内存/磁盘百分比、保留天数）。
 *
 * 用 Slider 让用户拖动调整，数值实时显示在右侧。
 */
@Composable
private fun ThresholdSlider(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
    minValue: Int = 50,
    maxValue: Int = 100,
    unit: String = "%"
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "$value$unit",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.toInt()) },
            valueRange = minValue.toFloat()..maxValue.toFloat(),
            steps = if (maxValue - minValue > 100) 0 else (maxValue - minValue - 1).coerceAtLeast(0)
        )
    }
}
