package com.vpspilot.feature.vpn

import com.vpspilot.core.model.uiText
import com.vpspilot.data.vpn.service.VpsPilotVpnService
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vpspilot.core.model.NodeCredentialResolver
import com.vpspilot.core.model.NodeLatencyResult
import com.vpspilot.core.model.NodeListItem
import com.vpspilot.core.model.NodeRepository
import com.vpspilot.core.model.ProxyNode
import com.vpspilot.core.model.VpnEngine
import com.vpspilot.core.model.VpnState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.vpspilot.data.vpn.imports.HyOptions

/**
 * VPN 节点页 ViewModel。
 */
@HiltViewModel
class VpnViewModel @Inject constructor(
    private val engine: VpnEngine,
    private val nodeRepository: NodeRepository,
    private val nodeDao: com.vpspilot.data.db.dao.NodeDao,
    private val credentialStore: com.vpspilot.core.security.CredentialStore,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context
) : ViewModel() {

    private val _nodes = MutableStateFlow<List<NodeListItem>>(emptyList())
    val nodes: StateFlow<List<NodeListItem>> = _nodes.asStateFlow()

    val vpnState: StateFlow<VpnState> = engine.state

    private val _isTestingAll = MutableStateFlow(false)
    val isTestingAll: StateFlow<Boolean> = _isTestingAll.asStateFlow()

    private val selection = context.getSharedPreferences("vpn_selection", 0)
    private val _connectedNodeId = MutableStateFlow<Long?>(selection.getLong("id", -1).takeIf { it > 0 })

    /** 节点保存/导入的错误信息（供 UI 提示，之前异常被静默吞掉） */
    private val _nodeError = MutableStateFlow<String?>(null)
    val nodeError: StateFlow<String?> = _nodeError.asStateFlow()

    private fun saveFailure(e: Exception): String {
        if (e is kotlinx.coroutines.CancellationException) throw e
        val stage = if (e is com.vpspilot.core.security.CredentialException) uiText("凭据保存", "Credential storage") else uiText("节点写入", "Saving node")
        val type = generateSequence<Throwable>(e) { it.cause }.take(6).last().javaClass.simpleName
        return uiText("$stage 失败（$type）", "$stage failed ($type)")
    }

    fun clearNodeError() { _nodeError.value = null }

    init {
        viewModelScope.launch {
            nodeRepository.observeNodes().collect { list ->
                _nodes.value = list
                _connectedNodeId.value = VpsPilotVpnService.activeId.value ?: _connectedNodeId.value?.takeIf { id -> list.any { it.id == id } } ?: list.firstOrNull()?.id
            }
        }
    }

    /**
     * 批量导入已解析的节点 URI。
     *
     * 把 ParsedNodeUri 转成 NodeEntity 后落库：
     * 凭据走 CredentialStore，DB 只存 credential_alias。
     */
    fun importNodes(nodes: List<com.vpspilot.data.vpn.imports.ParsedNodeUri>, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            _nodeError.value = null
            nodes.forEach { n ->
                try {
                    val hy = n.protocol == com.vpspilot.core.model.NodeProtocol.HYSTERIA2
                val alias = (if (hy) HyOptions.PREFIX else "node-") + java.util.UUID.randomUUID()
                val secret = if (hy) HyOptions.pack(n.credential, n.salamander, n.pin.replace(":", "")) else n.credential
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { credentialStore.put(alias, secret) }

                    val entity = com.vpspilot.data.db.entity.NodeEntity(
                        name = n.name,
                        protocol = n.protocol.name,
                        transport = n.transport.name,
                        security = if (hy) "TLS" else n.security.name,
                    portHopping = n.hyPorts,
                        server = n.server,
                        port = n.port,
                        credentialAlias = alias,
                        sni = n.sni.ifBlank { null },
                        realityPublicKey = n.realityPublicKey.ifBlank { null },
                        realityShortId = n.realityShortId.ifBlank { null },
                        realityFingerprint = n.realityFingerprint.ifBlank { "chrome" },
                        wsPath = n.wsPath.ifBlank { null },
                        wsHost = n.wsHost.ifBlank { null },
                        vlessFlow = n.flow, grpcServiceName = n.serviceName
                    )
                    nodeDao.insert(entity)
                } catch (e: Exception) {
                    // 不静默吞掉：记录并暴露给 UI
                    _nodeError.value = saveFailure(e)
                }
            }
            if (_nodeError.value == null) onSaved()
        }
    }

    suspend fun loadForm(id: Long): NodeForm = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val n = requireNotNull(nodeDao.getById(id))
        val secret = requireNotNull(credentialStore.get(n.credentialAlias))
        val (auth, obfs, pin) = if (n.protocol == "HYSTERIA2") HyOptions.unpack(n.credentialAlias, secret)
            else listOf(secret, "", "")
        NodeForm(editingId = id, originalEmptyShortId = n.security == "REALITY" && n.realityShortId.isNullOrEmpty(), name = n.name, server = n.server, port = n.port.toString(),
            protocol = NodeProtocolUi.valueOf(n.protocol), security = NodeSecurityUi.valueOf(n.security),
            transport = NodeTransportUi.valueOf(n.transport), credential = auth, salamander = obfs,
            pin = pin, hyPorts = n.portHopping.orEmpty(), sni = n.sni.orEmpty(),
            realityPublicKey = n.realityPublicKey.orEmpty(), realityShortId = n.realityShortId.orEmpty(),
            realityFingerprint = n.realityFingerprint, wsPath = n.wsPath ?: "/", wsHost = n.wsHost.orEmpty(),
            serviceName = n.grpcServiceName.orEmpty(), flow = n.vlessFlow)
    }

    private var saving = false
    fun saveNode(form: NodeForm, onSaved: () -> Unit = {}) {
        if (saving) return
        saving = true
        viewModelScope.launch {
            var pending: String? = null
            _nodeError.value = null
            try {
                require(NodeFormValidator.validate(form).isEmpty())
                val old = form.editingId?.let { requireNotNull(nodeDao.getById(it)) }
                val hy = form.protocol == NodeProtocolUi.HYSTERIA2
                val alias = (if (hy) HyOptions.PREFIX else "node-") + java.util.UUID.randomUUID()
                val secret = if (hy) HyOptions.pack(form.credential, form.salamander, form.pin.replace(":", "")) else form.credential.trim()
                pending = alias
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { credentialStore.put(alias, secret) }

                val entity = com.vpspilot.data.db.entity.NodeEntity(
                    name = form.name,
                    protocol = form.protocol.name,
                    transport = if (hy) "TCP" else form.transport.name,
                    security = if (hy) "TLS" else form.security.name,
                    portHopping = form.hyPorts.takeIf { hy && it.isNotBlank() },
                    server = form.server.trim(),
                    port = form.port.toIntOrNull() ?: 443,
                    credentialAlias = alias,
                    sni = form.sni.ifBlank { null },
                    realityPublicKey = form.realityPublicKey.ifBlank { null },
                    realityShortId = form.realityShortId.ifBlank { null },
                    realityFingerprint = form.realityFingerprint.ifBlank { "chrome" },
                    wsPath = form.wsPath.ifBlank { null },
                    wsHost = form.wsHost.ifBlank { null },
                    grpcServiceName = form.serviceName.ifBlank { null }, vlessFlow = form.flow
                )

                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + kotlinx.coroutines.Dispatchers.IO) {
                    if (old != null) {
                        check(nodeDao.update(entity.copy(id = old.id, groupId = old.groupId, sortOrder = old.sortOrder,
                            createdAt = old.createdAt, upMbps = old.upMbps, downMbps = old.downMbps,
                            allowInsecure = old.allowInsecure)) == 1)
                    } else nodeDao.insert(entity)
                    pending = null
                    if (old != null && nodeDao.getAll().none { it.credentialAlias == old.credentialAlias }) {
                        runCatching { credentialStore.remove(old.credentialAlias) }
                    }
                }
            } catch (e: Exception) {
                _nodeError.value = saveFailure(e)
            } finally {
                pending?.let { key ->
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { credentialStore.remove(key) }
                    }
                }
                saving = false
            }
            if (_nodeError.value == null && !kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]!!.isCancelled) onSaved()
        }
    }

    val selectedNodeId = _connectedNodeId.asStateFlow()

    suspend fun exportYaml(ids: List<Long>): String = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        require(ids.isNotEmpty() && ids.size <= 1000)
        val resolver = nodeRepository.credentialResolver()
        val profile = com.vpspilot.data.vpn.imports.MihomoYaml()
        ids.forEach { id ->
            val node = requireNotNull(nodeRepository.getNode(id))
            profile.add(node, requireNotNull(resolver.resolve(node)))
        }
        profile.profile()
    }

    suspend fun exportLinks(ids: List<Long>): String = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        require(ids.isNotEmpty() && ids.size <= 1000)
        val resolver = nodeRepository.credentialResolver()
        val result = StringBuilder()
        for (id in ids) {
            val node = requireNotNull(nodeRepository.getNode(id))
            val secret = requireNotNull(resolver.resolve(node))
            if (result.isNotEmpty()) result.append('\n')
            result.append(com.vpspilot.data.vpn.imports.NodeLinkCodec.link(node, secret))
            require(result.length <= com.vpspilot.data.vpn.imports.NodeLinkCodec.LIMIT)
        }
        result.toString()
    }

    suspend fun removeSelected(ids: Set<Long>) {
        if (ids.isEmpty()) return
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
            val rows = nodeDao.getAll().filter { it.id in ids }
            if (VpsPilotVpnService.activeId.value?.let { it in ids } == true) throw com.vpspilot.core.ui.component.ActiveNodeException()
            if (rows.isNotEmpty()) {
                nodeDao.removeSelected(rows)
                val kept = nodeDao.getAll().map { it.credentialAlias }.toSet()
                rows.map { it.credentialAlias }.distinct().filterNot { it in kept }.forEach { alias ->
                    runCatching { credentialStore.remove(alias) }
                }
            }
        }
        
    }

    fun selectNode(id: Long) {
        if (id == _connectedNodeId.value) return
        if (VpsPilotVpnService.activeId.value != null) {
            _nodeError.value = uiText("请先停止当前代理再切换节点", "Disconnect before switching nodes")
            return
        }
        _nodeError.value = null
        selection.edit().putLong("id", id).apply()
        _connectedNodeId.value = id
    }

    /** 连接 / 断开 */
    fun permissionDenied() { _nodeError.value = uiText("未获得系统 VPN 授权", "VPN permission denied") }

    fun toggleConnection() {
        _nodeError.value = null
        val intent = android.content.Intent(context, VpsPilotVpnService::class.java)
        try {
            if (VpsPilotVpnService.activeId.value != null) {
                context.startService(intent.setAction(VpsPilotVpnService.ACTION_DISCONNECT))
                return
            }
            val node = _nodes.value.firstOrNull { it.id == _connectedNodeId.value }
            if (node == null) _nodeError.value = uiText("请先选择节点", "Select a node first")
            else if (node.protocol !in setOf("VLESS", "HYSTERIA2")) _nodeError.value = uiText("仅支持 VLESS 和 HY2", "VLESS and HY2 only")
            else context.startForegroundService(intent.putExtra("nodeId", node.id))
        } catch (e: Exception) {
            _nodeError.value = uiText("系统未能启动 VPN（${e.javaClass.simpleName}）", "VPN start failed (${e.javaClass.simpleName})")
        }
    }

    fun testAll() {
        if (_isTestingAll.value) return
        viewModelScope.launch {
            _isTestingAll.value = true
            _nodeError.value = null
            try {
                engine.startBatchTest(nodeRepository.allNodes(), nodeRepository.credentialResolver()) { id, r ->
                    updateNodeLatency(id, r)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _nodeError.value = uiText("测速中断，请检查节点和凭据", "Test interrupted. Check node and credentials.")
            } finally {
                _isTestingAll.value = false
            }
        }
    }

    private fun updateNodeLatency(nodeId: Long, result: NodeLatencyResult) {
        if (!result.success) {
            val name = _nodes.value.firstOrNull { it.id == nodeId }?.name ?: "#$nodeId"
            _nodeError.value = "$name · ${result.errorMessage ?: uiText("测速未成功", "Test failed")}"
        }
        _nodes.update { list ->
            list.map {
                if (it.id == nodeId) it.copy(latencyMs = result.latencyMs, isOnline = result.success)
                else it
            }
        }
    }

    // ── 订阅管理 ──

    private val subscriptionFetcher = com.vpspilot.data.vpn.subscription.SubscriptionFetcher()

    private val _subscriptions = MutableStateFlow<List<com.vpspilot.data.db.entity.SubscriptionEntity>>(emptyList())
    val subscriptions: StateFlow<List<com.vpspilot.data.db.entity.SubscriptionEntity>> =
        _subscriptions.asStateFlow()

    private val _subscriptionUpdating = MutableStateFlow(false)
    val subscriptionUpdating: StateFlow<Boolean> = _subscriptionUpdating.asStateFlow()

    private val _subscriptionMessage = MutableStateFlow<String?>(null)
    val subscriptionMessage: StateFlow<String?> = _subscriptionMessage.asStateFlow()

    init {
        viewModelScope.launch {
            nodeDao.observeSubscriptions().collect { _subscriptions.value = it }
        }
    }

    /**
     * 添加订阅并立即拉取。
     */
    fun addSubscription(name: String, url: String) {
        viewModelScope.launch {
            val alias = "sub-${System.currentTimeMillis()}"
            credentialStore.put(alias, url)

            nodeDao.insertSubscription(
                com.vpspilot.data.db.entity.SubscriptionEntity(
                    name = name,
                    urlAlias = alias,
                    lastUpdated = 0L,
                    enabled = true
                )
            )
            _subscriptionMessage.value = uiText("已添加，正在拉取…", "Added. Updating…")
            updateSubscriptionByName(alias)
        }
    }

    /** 手动更新某个订阅 */
    fun updateSubscription(id: Long) {
        viewModelScope.launch {
            val sub = _subscriptions.value.firstOrNull { it.id == id } ?: return@launch
            _subscriptionUpdating.value = true
            try {
                val url = credentialStore.get(sub.urlAlias) ?: run {
                    _subscriptionMessage.value = uiText("无法取得订阅地址", "Subscription URL unavailable")
                    return@launch
                }
                when (val r = subscriptionFetcher.fetch(url)) {
                    is com.vpspilot.data.vpn.subscription.SubscriptionFetchResult.Success -> {
                        importNodes(r.nodes)
                        nodeDao.updateSubscriptionTime(id, System.currentTimeMillis())
                        _subscriptionMessage.value =
                            uiText("更新成功：${r.nodes.size} 个节点", "Updated ${r.nodes.size} nodes") +
                                if (r.failedLines.isNotEmpty()) uiText("（${r.failedLines.size} 条失败）", " (${r.failedLines.size} failed)") else ""
                    }
                    is com.vpspilot.data.vpn.subscription.SubscriptionFetchResult.Failure -> {
                        _subscriptionMessage.value = uiText("更新失败：${r.reason}", "Update failed: ${r.reason}")
                    }
                }
            } finally {
                _subscriptionUpdating.value = false
            }
        }
    }

    /** 删除订阅 */
    fun deleteSubscription(id: Long) {
        viewModelScope.launch {
            nodeDao.deleteSubscription(id)
            _subscriptionMessage.value = uiText("已删除", "Deleted")
        }
    }

    private suspend fun updateSubscriptionByName(alias: String) {
        _subscriptionUpdating.value = true
        try {
            val url = credentialStore.get(alias) ?: return
            when (val r = subscriptionFetcher.fetch(url)) {
                is com.vpspilot.data.vpn.subscription.SubscriptionFetchResult.Success -> {
                    importNodes(r.nodes)
                    _subscriptionMessage.value = uiText("拉取成功：${r.nodes.size} 个节点", "Fetched ${r.nodes.size} nodes")
                }
                is com.vpspilot.data.vpn.subscription.SubscriptionFetchResult.Failure -> {
                    _subscriptionMessage.value = uiText("拉取失败：${r.reason}", "Fetch failed: ${r.reason}")
                }
            }
        } finally {
            _subscriptionUpdating.value = false
        }
    }
}

