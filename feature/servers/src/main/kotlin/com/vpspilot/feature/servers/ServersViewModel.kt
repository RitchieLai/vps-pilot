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
                } else {
                    _servers.update { old -> list.mapIndexed { index, item ->
                        val previous = old.getOrNull(index)
                        item.copy(isOnline = previous?.isOnline, sshLatencyMs = previous?.sshLatencyMs)
                    } }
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
    suspend fun loadForm(id: Long): ServerForm {
        val row = requireNotNull(serverDao.getById(id))
        val auth = AuthType.valueOf(row.authType)
        return ServerForm(alias = row.alias, host = row.host, port = row.port.toString(),
            username = row.username, authType = auth, originalAuth = auth, originalHost = row.host,
            hostKeyFingerprint = row.hostKeyFingerprint.orEmpty(), editingId = id)
    }

    private var saving = false
    fun saveServer(form: ServerForm, onSaved: () -> Unit = {}) {
        if (saving) return
        saving = true
        viewModelScope.launch {
            _serverError.value = null
            try {
                require(ServerFormValidator.validate(form).isEmpty())
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
                    val old = form.editingId?.let { requireNotNull(serverDao.getById(it)) }
                    val alias = if (form.reuseCredential) {
                        require(old != null && old.host == form.host && old.authType == form.authType.name)
                        old.credentialAlias
                    } else "server-${java.util.UUID.randomUUID()}"
                    val entity = com.vpspilot.data.db.entity.ServerEntity(
                        alias = form.alias, host = form.host, port = form.port.toInt(), username = form.username,
                        authType = form.authType.name, credentialAlias = alias,
                        hostKeyFingerprint = form.hostKeyFingerprint.ifBlank { null })
                    try {
                        if (!form.reuseCredential) {
                            val secret = if (form.authType == AuthType.PASSWORD) form.password else
                                ServerFormValidator.normalizeKey(form.privateKey) + (form.passphrase.takeIf { it.isNotEmpty() }?.let { "\n$it" } ?: "")
                            credentialStore.put(alias, secret)
                        }
                        if (old == null) serverDao.insert(entity)
                        else check(serverDao.update(entity.copy(id = old.id, groupId = old.groupId,
                            sortOrder = old.sortOrder, createdAt = old.createdAt)) == 1)
                    } catch (e: Exception) {
                        if (!form.reuseCredential) runCatching { credentialStore.remove(alias) }
                        throw e
                    }
                    if (old != null && old.credentialAlias != alias) runCatching {
                        if (serverDao.getAll().none { it.credentialAlias == old.credentialAlias })
                            credentialStore.remove(old.credentialAlias)
                    }
                }
            } catch (e: Exception) {
                _serverError.value = uiText("保存服务器失败", "Could not save server")
            } finally { saving = false }
            if (_serverError.value == null) onSaved()
        }
    }

    suspend fun removeSelected(ids: Set<Long>) {
        if (ids.isEmpty()) return
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
            val rows = serverDao.getAll().filter { it.id in ids }
            
            if (rows.isNotEmpty()) {
                serverDao.removeSelected(rows)
                val kept = serverDao.getAll().map { it.credentialAlias }.toSet()
                rows.map { it.credentialAlias }.distinct().filterNot { it in kept }.forEach { alias ->
                    runCatching { credentialStore.remove(alias) }
                }
            }
        }
        if (_selectedId.value?.let { it in ids } == true) _selectedId.value = null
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
