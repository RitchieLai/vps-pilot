package com.vpspilot.feature.servers

import com.vpspilot.core.model.uiText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vpspilot.core.model.ServerListItem
import com.vpspilot.core.model.ServerRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withPermit

/**
 * 服务器列表 ViewModel。
 */
@HiltViewModel
class ServersViewModel @Inject constructor(
    private val repository: ServerRepository,
    private val serverDao: com.vpspilot.data.db.dao.ServerDao,
    private val credentialStore: com.vpspilot.core.security.CredentialStore
) : ViewModel() {

    private val _servers = MutableStateFlow<List<ServerListItem>>(emptyList())
    val servers: StateFlow<List<ServerListItem>> = _servers.asStateFlow()

    private val _selectedId = MutableStateFlow<Long?>(null)
    val selectedId: StateFlow<Long?> = _selectedId.asStateFlow()

    /** 服务器保存错误信息（供 UI 提示） */
    private val _serverError = MutableStateFlow<String?>(null)
    val serverError: StateFlow<String?> = _serverError.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeServers().collect { list ->
                if (_servers.value.map { Triple(it.id, it.host, it.port) } != list.map { Triple(it.id, it.host, it.port) }) {
                    _servers.value = list
                    refresh()
                }
            }
        }
    }

    /**
     * 保存服务器（新增或更新）。
     *
     * 凭据走 CredentialStore（Android Keystore 加密），
     * 数据库只存 credential_alias —— **不存明文**。
     */
    fun saveServer(form: ServerForm, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            _serverError.value = null
            try {
                val alias = "server-${java.util.UUID.randomUUID()}"
                val secret = if (form.authType == AuthType.PASSWORD) {
                    form.password
                } else {
                    // 私钥 + 可选口令，用换行连接保存
                    ServerFormValidator.normalizeKey(form.privateKey) + (form.passphrase.takeIf { it.isNotEmpty() }?.let { "\n$it" } ?: "")
                }
                credentialStore.put(alias, secret)

                val entity = com.vpspilot.data.db.entity.ServerEntity(
                    alias = form.alias,
                    host = form.host,
                    port = form.port.toIntOrNull() ?: 22,
                    username = form.username,
                    authType = form.authType.name,
                    credentialAlias = alias,
                    hostKeyFingerprint = form.hostKeyFingerprint.ifBlank { null }
                )

                val existingId = form.editingId
                if (existingId != null) {
                    serverDao.update(entity.copy(id = existingId))
                } else {
                    serverDao.insert(entity)
                }
                _serverError.value = null
            } catch (e: Exception) {
                android.util.Log.e("ServersViewModel", uiText("保存服务器失败: ${e.javaClass.simpleName}: ${e.message}", "Save failed: ${e.javaClass.simpleName}: ${e.message}"), e)
                _serverError.value = uiText("保存失败：${e.message ?: e.javaClass.simpleName}", "Save failed: ${e.message ?: e.javaClass.simpleName}")
            }
            if (_serverError.value == null) onSaved()
        }
    }

    fun select(id: Long) {
        _selectedId.value = id
    }

    private var measuring: Job? = null
    private val slots = kotlinx.coroutines.sync.Semaphore(4)

    fun refresh() {
        measuring?.cancel()
        measuring = viewModelScope.launch {
            _isRefreshing.value = true
            try {
                coroutineScope {
                    _servers.value.forEach { server ->
                        launch {
                            val result = slots.withPermit {
                                withContext(Dispatchers.IO) { measureSshPort(server.host, server.port) }
                            }
                            ensureActive()
                            _servers.update { rows -> rows.map {
                                if (it.id != server.id) it else it.copy(
                                    isOnline = result.first != null,
                                    sshLatencyMs = result.first, sshTimedOut = result.second)
                            } }
                        }
                    }
                }
            } finally {
                if (isActive) _isRefreshing.value = false
            }
        }
    }
}

/** TCP connect time only. No SSH credentials or commands are sent. */
internal fun measureSshPort(host: String, port: Int): Pair<Int?, Boolean> = try {
    val address = java.net.InetSocketAddress(host, port)
    java.net.Socket().use { socket ->
        val start = System.nanoTime()
        socket.connect(address, 4000)
        (maxOf(1, ((System.nanoTime() - start) / 1_000_000).toInt()) to false)
    }
} catch (_: java.net.SocketTimeoutException) {
    null to true
} catch (_: Exception) {
    null to false
}
