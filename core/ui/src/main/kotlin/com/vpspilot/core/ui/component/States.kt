package com.vpspilot.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vpspilot.core.design.theme.StatusBad
import com.vpspilot.core.design.theme.StatusWarn

/**
 * 通用状态视图组件。
 *
 * 需求要求所有页面覆盖六种状态：
 * 正常 / 加载 / 空数据 / 网络异常 / 权限不足 / 连接失败。
 *
 * 本文件提供统一的呈现方式，避免每个页面各写一套。
 */

/**
 * 加载状态。
 *
 * @param message 可选提示文字
 */
@Composable
fun LoadingState(
    modifier: Modifier = Modifier,
    message: String = "加载中…"
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(32.dp),
            strokeWidth = 3.dp,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * 空数据状态。
 *
 * @param title 主标题
 * @param description 补充说明
 * @param actionText 可选操作按钮文字
 * @param onAction 可选操作回调
 */
@Composable
fun EmptyState(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            Button(onClick = onAction) {
                Text(actionText)
            }
        }
    }
}

/**
 * 错误状态基类（网络异常 / 连接失败 / 权限不足共用）。
 */
@Composable
private fun ErrorStateBase(
    title: String,
    description: String,
    icon: ImageVector?,
    iconColor: Color,
    modifier: Modifier,
    retryText: String?,
    onRetry: (() -> Unit)?
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(40.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (retryText != null && onRetry != null) {
            Spacer(Modifier.height(18.dp))
            Button(onClick = onRetry) {
                Text(retryText)
            }
        }
    }
}

/**
 * 网络异常状态。
 */
@Composable
fun NetworkErrorState(
    description: String,
    modifier: Modifier = Modifier,
    retryText: String = "重试",
    onRetry: (() -> Unit)? = null
) {
    ErrorStateBase(
        title = "网络连接失败",
        description = description,
        icon = androidx.compose.material.icons.Icons.Outlined.WifiOff,
        iconColor = StatusBad,
        modifier = modifier,
        retryText = retryText,
        onRetry = onRetry
    )
}

/**
 * 连接失败状态（SSH / 代理连接失败）。
 */
@Composable
fun ConnectionFailedState(
    description: String,
    modifier: Modifier = Modifier,
    retryText: String = "重新连接",
    onRetry: (() -> Unit)? = null
) {
    ErrorStateBase(
        title = "连接失败",
        description = description,
        icon = androidx.compose.material.icons.Icons.Outlined.ErrorOutline,
        iconColor = StatusBad,
        modifier = modifier,
        retryText = retryText,
        onRetry = onRetry
    )
}

/**
 * 权限不足状态。
 */
@Composable
fun PermissionDeniedState(
    description: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    ErrorStateBase(
        title = "权限不足",
        description = description,
        icon = androidx.compose.material.icons.Icons.Outlined.Lock,
        iconColor = StatusWarn,
        modifier = modifier,
        retryText = actionText,
        onRetry = onAction
    )
}

/**
 * 内联错误提示条（不占满屏，用于卡片内的轻量错误）。
 */
@Composable
fun InlineErrorBar(
    message: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = androidx.compose.material.icons.Icons.Outlined.WarningAmber,
            contentDescription = null,
            tint = StatusWarn,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = StatusWarn,
            modifier = Modifier.weight(1f)
        )
        if (actionText != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionText, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/**
 * 全屏居中容器（用于整页状态）。
 */
@Composable
fun FullScreenState(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
