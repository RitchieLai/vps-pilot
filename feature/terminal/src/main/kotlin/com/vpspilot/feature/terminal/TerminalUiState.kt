package com.vpspilot.feature.terminal

import com.vpspilot.core.ui.terminal.TerminalBuffer
import com.vpspilot.core.ui.terminal.TerminalKey

/**
 * 终端页的 UI 状态。
 */
data class PendingKey(val host: String, val port: Int, val type: String, val fp: String)

data class TerminalUiState(
    val revision: Long = 0,
    val pendingKey: PendingKey? = null,
    /** 终端缓冲区（持有渲染内容） */
    val buffer: TerminalBuffer = TerminalBuffer(),

    /** 连接状态文字 */
    val connectionStatus: String = com.vpspilot.core.model.uiText("未连接", "Disconnected"),

    /** 是否已连接 */
    val connected: Boolean = false,

    /** 是否正在连接 */
    val connecting: Boolean = false,

    /** 连接失败信息 */
    val errorMessage: String? = null,

    /** 主机名（标题显示） */
    val hostLabel: String = "",

    /** CTRL 修饰是否激活 */
    val ctrlActive: Boolean = false,

    /** ALT 修饰是否激活 */
    val altActive: Boolean = false,

    /** 是否显示扩展键盘 */
    val extraKeysVisible: Boolean = true
)

/**
 * 终端页用户事件。
 */
sealed interface TerminalEvent {
    /** 用户输入字符 */
    data class Input(val text: String) : TerminalEvent

    /** 点了扩展键 */
    data class PressKey(val key: TerminalKey) : TerminalEvent

    /** 切换 CTRL 修饰 */
    data object ToggleCtrl : TerminalEvent

    /** 切换 ALT 修饰 */
    data object ToggleAlt : TerminalEvent

    /** 切换扩展键盘显示 */
    data object ToggleExtraKeys : TerminalEvent

    /** 终端尺寸变化 */
    data class Resize(val cols: Int, val rows: Int) : TerminalEvent

    /** 重连 */
    data object Reconnect : TerminalEvent

    /** 断开 */
    data object Disconnect : TerminalEvent
}
