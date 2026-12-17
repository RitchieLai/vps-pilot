package com.vpspilot.core.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vpspilot.core.design.theme.Corners
import com.vpspilot.core.design.theme.Spacing
import com.vpspilot.core.design.theme.StatusBad
import com.vpspilot.core.design.theme.StatusGood
import com.vpspilot.core.design.theme.StatusNeutral
import com.vpspilot.core.design.theme.StatusWarn

/**
 * 统一卡片容器。
 *
 * 设计规范：
 * - 圆角 16dp
 * - 轻量边框（1dp outlineVariant）
 * - 无阴影、无渐变（避免过度装饰）
 * - 内边距 20dp
 */
@Composable
fun VpsCard(
    modifier: Modifier = Modifier,
    contentPadding: androidx.compose.foundation.layout.PaddingValues =
        androidx.compose.foundation.layout.PaddingValues(Spacing.xxl),
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(Corners.card),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 0.dp
    ) {
        Box(modifier = Modifier.padding(contentPadding)) {
            content()
        }
    }
}

/**
 * 卡片标题行：标题 + 可选右侧操作。
 */
@Composable
fun CardHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

/**
 * 状态圆点（带可选光晕）。
 *
 * @param color 状态色
 * @param size 直径
 * @param pulse 是否带呼吸光晕（用于"正在连接"等活跃状态）
 */
@Composable
fun StatusDot(
    color: Color,
    modifier: Modifier = Modifier,
    size: Int = 8,
    pulse: Boolean = false
) {
    Box(
        modifier = modifier.size((size + if (pulse) 6 else 0).dp),
        contentAlignment = Alignment.Center
    ) {
        if (pulse) {
            Box(
                modifier = Modifier
                    .size((size + 6).dp)
                    .clip(RoundedCornerShape(50))
                    .background(color.copy(alpha = 0.25f))
            )
        }
        Box(
            modifier = Modifier
                .size(size.dp)
                .clip(RoundedCornerShape(50))
                .background(color)
        )
    }
}

/**
 * 小标签（Chip / Tag）。
 *
 * 用于协议标签、状态标记、分组标识。
 */
@Composable
fun TagChip(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    filled: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = if (filled) color else color.copy(alpha = 0.14f),
        border = if (filled) null else BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (filled) Color.White else color,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

/**
 * 一行"标签 — 值"的键值对。
 *
 * 左标签右值，值可用等宽字体（用于 IP、端口、时长等）。
 */
@Composable
fun KeyValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    mono: Boolean = false
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = if (mono) MaterialTheme.typography.labelMedium
            else MaterialTheme.typography.bodyMedium,
            color = valueColor
        )
    }
}

/**
 * 在线状态指示器（圆点 + 文字）。
 */
@Composable
fun OnlineStatus(
    online: Boolean?,
    modifier: Modifier = Modifier,
    onlineText: String = stringResource(com.vpspilot.core.design.R.string.common_online),
    offlineText: String = stringResource(com.vpspilot.core.design.R.string.common_offline),
    unknownText: String = stringResource(com.vpspilot.core.design.R.string.common_unknown)
) {
    val (color, text) = when (online) {
        true -> StatusGood to onlineText
        false -> StatusBad to offlineText
        null -> StatusNeutral to unknownText
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        StatusDot(color = color, size = 7)
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Medium
        )
    }
}
