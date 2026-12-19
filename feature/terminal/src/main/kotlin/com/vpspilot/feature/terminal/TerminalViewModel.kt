package com.vpspilot.feature.terminal

import com.vpspilot.core.model.uiText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vpspilot.core.model.ServerRepository
import com.vpspilot.core.security.CredentialStore
import com.vpspilot.core.ui.terminal.TerminalBuffer
import com.vpspilot.core.ui.terminal.TerminalKey
import com.vpspilot.core.ui.terminal.TerminalKeyComposer
import com.vpspilot.data.ssh.CommandResult
import com.vpspilot.data.ssh.ConnectResult
import com.vpspilot.data.ssh.ShellSession
import com.vpspilot.data.ssh.SshAuthMethod
import com.vpspilot.data.ssh.SshClient
import com.vpspilot.data.ssh.sshConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * SSH 终端 ViewModel。
 *
 * 把 [SshClient] 的 PTY 会话接到 UI 上：
 * - 连接 → openShell → 收集字节流 → 喂给 TerminalBuffer
 * - 用户输入 → ShellSession.write
 * - 扩展键 → TerminalKeyComposer 组合修饰键
 */
@HiltViewModel
class TerminalViewModel @Inject constructor(
    private val pins: com.vpspilot.data.ssh.security.HostKeyStore,
    private val ssh: SshClient,
    private val serverRepository: ServerRepository,
    private val credentialStore: CredentialStore
) : ViewModel() {

    private val _state = MutableStateFlow(TerminalUiState())
    val state: StateFlow<TerminalUiState> = _state.asStateFlow()

    private var shell: ShellSession? = null
    private var readJob: Job? = null

    /**
     * 连接并打开 PTY 会话。
     *
     * @param serverId 目标服务器 id
     */
    private var lastId: Long? = null

    fun confirmKey(accept: Boolean) {
        val key = _state.value.pendingKey ?: return
        _state.update { it.copy(pendingKey = null, errorMessage = if (accept) null else uiText("已取消信任", "Trust cancelled")) }
        if (!accept) return
        synchronized(pins) {
            if (pins.get(key.host, key.port) == null) pins.put(key.host, key.port, key.fp)
        }
        lastId?.let { connect(it) }
    }

    fun connect(serverId: Long) {
        if (_state.value.connecting || _state.value.connected || _state.value.pendingKey != null) return
        lastId = serverId
        viewModelScope.launch {
            _state.update {
                it.copy(connecting = true, errorMessage = null, connectionStatus = uiText("正在连接…", "Connecting…"))
            }

            try {
                val server = serverRepository.observeServers().first()
                    .firstOrNull { it.id == serverId }
                    ?: run {
                        _state.update {
                            it.copy(connecting = false, errorMessage = uiText("找不到服务器", "Server not found"))
                        }
                        return@launch
                    }

                val secret = credentialStore.get(server.credentialAlias)
                if (secret.isNullOrBlank()) {
                    _state.update {
                        it.copy(connecting = false, errorMessage = uiText("无法取得凭据", "Cannot load credentials"))
                    }
                    return@launch
                }

                val config = try { server.sshConfig(secret) } catch (_: IllegalArgumentException) {
                    _state.update { it.copy(connecting = false, connectionStatus = uiText("配置错误", "Invalid configuration"),
                        errorMessage = uiText("服务器主机指纹格式错误。请使用 VPS 控制台核实的 SHA256 指纹重新添加。", "Invalid host key. Verify the SHA256 fingerprint in your VPS console.")) }
                    return@launch
                }
                val result = ssh.connect(config)
                if (result is ConnectResult.HostKeyConfirmationRequired) {
                    _state.update { it.copy(connecting = false, connectionStatus = uiText("等待确认", "Awaiting confirmation"),
                        pendingKey = PendingKey(server.host, server.port, result.keyType, result.fingerprint)) }
                    return@launch
                }
                if (result !is ConnectResult.Success) {
                    _state.update {
                        val mismatch = (result as? ConnectResult.Failure)?.error as? com.vpspilot.core.model.CollectError.HostKeyMismatch
                        val description = if (mismatch == null) uiText("连接失败：$result", "Connection failed: $result") else {
                            val expected = mismatch.expected?.let { pin -> com.vpspilot.core.model.HostFingerprint.display(pin) }
                            val actual = com.vpspilot.core.model.HostFingerprint.display(mismatch.actual)
                            uiText("服务器身份不符，已阻止登录。请在 VPS 控制台核验主机密钥。\n预期 $expected\n收到 $actual", "Host key mismatch. Login blocked. Verify in your VPS console.\nExpected $expected\nReceived $actual")
                        }
                        it.copy(connecting = false, connectionStatus = uiText("连接失败", "Connection failed"), errorMessage = description)
                    }
                    return@launch
                }

                _state.update {
                    it.copy(hostLabel = "${server.name} (${server.host})")
                }

                val session = ssh.openShell()
                shell = session

                _state.update {
                    it.copy(connecting = false, connected = true, connectionStatus = uiText("已连接", "Connected"))
                }

                // 开始读输出
                readJob = viewModelScope.launch {
                    session.output.collect { bytes ->
                        withContext(Dispatchers.Main) {
                            _state.value.buffer.feed(bytes)
                            // 强制刷新（buffer 是可变对象，靠 state 变更触发重组）
                            _state.update { it.copy(revision = it.revision + 1) }
                        }
                    }
                    if (shell === session) {
                        shell = null
                        ssh.disconnect()
                        _state.update { it.copy(connected = false, connectionStatus = uiText("会话已结束", "Session ended")) }
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                ssh.disconnect()
                _state.update {
                    it.copy(connecting = false, connectionStatus = uiText("连接失败", "Connection failed"), errorMessage = uiText("SSH 连接异常（${e.javaClass.simpleName}），请检查私钥格式与口令", "SSH error (${e.javaClass.simpleName}). Check private key and passphrase."))
                }
            }
        }
    }

    /** 处理 UI 事件 */
    fun onEvent(event: TerminalEvent) {
        when (event) {
            is TerminalEvent.Input -> sendText(event.text)
            is TerminalEvent.PressKey -> sendKey(event.key)
            TerminalEvent.ToggleCtrl -> _state.update { it.copy(ctrlActive = !it.ctrlActive) }
            TerminalEvent.ToggleAlt -> _state.update { it.copy(altActive = !it.altActive) }
            TerminalEvent.ToggleExtraKeys ->
                _state.update { it.copy(extraKeysVisible = !it.extraKeysVisible) }
            is TerminalEvent.Resize -> {
                viewModelScope.launch { runCatching { shell?.resize(event.cols, event.rows) } }
            }
            TerminalEvent.Disconnect -> disconnect()
            TerminalEvent.Reconnect -> lastId?.let { connect(it) }
        }
    }

    private val writes = kotlinx.coroutines.sync.Mutex()

    private fun sendText(text: String) {
        val ctrl = _state.value.ctrlActive
        val alt = _state.value.altActive
        viewModelScope.launch {
            writes.withLock {
                if (!ctrl && !alt) shell?.write(text.toByteArray())
                else text.forEach { ch -> shell?.write(TerminalKeyComposer.compose(ch, ctrl, alt)) }
            }
            // 修饰键用后即消
            if (ctrl || alt) _state.update { it.copy(ctrlActive = false, altActive = false) }
        }
    }

    private fun sendKey(key: TerminalKey) {
        val bytes = key.bytes ?: return
        viewModelScope.launch {
            writes.withLock { shell?.write(bytes) }
        }
    }

    fun disconnect() {
        readJob?.cancel()
        viewModelScope.launch {
            runCatching { shell?.close() }
            shell = null
            runCatching { ssh.disconnect() }
            _state.update {
                it.copy(connected = false, connectionStatus = uiText("未连接", "Disconnected"))
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        readJob?.cancel()
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            runCatching { shell?.close() }
            runCatching { ssh.disconnect() }
        }
    }
}
