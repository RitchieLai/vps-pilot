package com.vpspilot.feature.terminal

import com.vpspilot.core.model.uiText
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vpspilot.core.ui.terminal.TerminalKey
import com.vpspilot.core.ui.terminal.TerminalView
import com.vpspilot.core.ui.terminal.TerminalExtraKeys
import com.vpspilot.core.ui.component.ConnectionFailedState
import com.vpspilot.core.ui.component.LoadingState

/**
 * SSH 终端页面。
 *
 * 布局（自上而下）：
 * 1. 顶栏：主机名 + 连接状态 + 断开按钮
 * 2. 终端显示区（TerminalView 渲染 ANSI）
 * 3. 扩展键盘栏
 * 4. 隐藏的输入框（承接系统软键盘输入）
 */
@Composable
fun TerminalScreen(
    modifier: Modifier = Modifier,
    state: TerminalUiState = remember { TerminalUiState() },
    onBack: () -> Unit = {},
    onEvent: (TerminalEvent) -> Unit = {}
) {
    var inputText by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxSize().imePadding()) {
        // ── 顶栏 ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text(uiText("返回", "Back")) }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.hostLabel.ifEmpty { uiText("SSH 终端", "SSH terminal") },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = state.connectionStatus,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.connected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (state.connected) {
                TextButton(onClick = { onEvent(TerminalEvent.Disconnect) }) {
                    Text(uiText("断开", "Disconnect"))
                }
            } else if (!state.connecting && state.pendingKey == null) {
                TextButton(onClick = { onEvent(TerminalEvent.Reconnect) }) {
                    Text(uiText("重连", "Reconnect"))
                }
            }
        }

        // ── 主区域 ──
        Box(modifier = Modifier.weight(1f)) {
            when {
                state.connecting -> LoadingState(message = uiText("正在连接…", "Connecting…"))

                state.errorMessage != null && !state.connected ->
                    ConnectionFailedState(
                        description = state.errorMessage,
                        onRetry = { onEvent(TerminalEvent.Reconnect) }
                    )

                else -> androidx.compose.runtime.key(state.revision) { TerminalView(buffer = state.buffer) }
            }
        }

        // ── 扩展键盘 ──
        if (state.extraKeysVisible) {
            TerminalExtraKeys(
                ctrlActive = state.ctrlActive,
                altActive = state.altActive,
                onKey = { key -> onEvent(TerminalEvent.PressKey(key)) },
                onToggleCtrl = { onEvent(TerminalEvent.ToggleCtrl) },
                onToggleAlt = { onEvent(TerminalEvent.ToggleAlt) }
            )
        }

        if (state.connected) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    value = inputText,
                    onValueChange = { value ->
                        if (value.isNotEmpty()) onEvent(TerminalEvent.Input(value))
                        inputText = ""
                    },
                    modifier = Modifier.weight(1f).padding(12.dp),
                    textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp),
                    decorationBox = { field ->
                        Box {
                            Text(uiText("点此输入 SSH 命令", "Enter SSH command"), style = MaterialTheme.typography.bodySmall)
                            field()
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Send),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                        onSend = { onEvent(TerminalEvent.Input("\r")) }
                    ),
                    singleLine = true
                )
                TextButton(onClick = { onEvent(TerminalEvent.Input("\u007f")) }) { Text(uiText("退格", "Del")) }
                TextButton(onClick = { onEvent(TerminalEvent.Input("\r")) }) { Text(uiText("回车", "Enter")) }
            }
        }
    }
}
