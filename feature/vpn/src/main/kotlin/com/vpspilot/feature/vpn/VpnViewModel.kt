package com.vpspilot.feature.vpn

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

    private val _vpnState = MutableStateFlow<VpnState>(VpnState.Disconnected)
    val vpnState: StateFlow<VpnState> = _vpnState.asStateFlow()

    private val _isTestingAll = MutableStateFlow(false)
    val isTestingAll: StateFlow<Boolean> = _isTestingAll.asStateFlow()

    private val _connectedNodeId = MutableStateFlow<Long?>(null)

    /** 节点保存/导入的错误信息（供 UI 提示，之前异常被静默吞掉） */
    private val _nodeError = MutableStateFlow<String?>(null)
    val nodeError: StateFlow<String?> = _nodeError.asStateFlow()

    private fun saveFailure(e: Exception): String {
        if (e is kotlinx.coroutines.CancellationException) throw e
        val stage = if (e is com.vpspilot.core.security.CredentialException) "凭据保存" else "节点写入"
        val type = generateSequence<Throwable>(e) { it.cause }.take(6).last().javaClass.simpleName
        return "$stage 失败（$type）"
    }

    fun clearNodeError() { _nodeError.value = null }

    init {
        // 订阅引擎状态（真实状态，不自己编造）
        viewModelScope.launch {
            engine.state.collect { _vpnState.value = it }
        }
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
                    val alias = "node-${java.util.UUID.randomUUID()}"
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { credentialStore.put(alias, n.credential) }

                    val entity = com.vpspilot.data.db.entity.NodeEntity(
                        name = n.name,
                        protocol = n.protocol.name,
                        transport = n.transport.name,
                        security = n.security.name,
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

    fun saveNode(form: NodeForm, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            _nodeError.value = null
            try {
                val alias = "node-${java.util.UUID.randomUUID()}"
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { credentialStore.put(alias, form.credential) }

                val entity = com.vpspilot.data.db.entity.NodeEntity(
                    name = form.name,
                    protocol = form.protocol.name,
                    transport = form.transport.name,
                    security = form.security.name,
                    server = form.server,
                    port = form.port.toIntOrNull() ?: 443,
                    credentialAlias = alias,
                    sni = form.sni.ifBlank { null },
                    realityPublicKey = form.realityPublicKey.ifBlank { null },
                    realityShortId = form.realityShortId.ifBlank { null },
                    realityFingerprint = form.realityFingerprint.ifBlank { "chrome" },
                    wsPath = form.wsPath.ifBlank { null },
                    wsHost = form.wsHost.ifBlank { null }
                )

                val existingId = form.editingId
                if (existingId != null) {
                    nodeDao.update(entity.copy(id = existingId))
                } else {
                    nodeDao.insert(entity)
                }
                _nodeError.value = null
            } catch (e: Exception) {
                _nodeError.value = saveFailure(e)
            }
            if (_nodeError.value == null) onSaved()
        }
    }

    val selectedNodeId = _connectedNodeId.asStateFlow()

    fun selectNode(id: Long) {
        if (id == _connectedNodeId.value) return
        if (VpsPilotVpnService.activeId.value != null) {
            _nodeError.value = "请先停止当前代理再切换节点"
            return
        }
        _nodeError.value = null
        _connectedNodeId.value = id
    }

    /** 连接 / 断开 */
    fun permissionDenied() { _nodeError.value = "未获得系统 VPN 授权" }

    fun toggleConnection() {
        _nodeError.value = null
        val intent = android.content.Intent(context, VpsPilotVpnService::class.java)
        try {
            if (VpsPilotVpnService.activeId.value != null) {
                context.startService(intent.setAction(VpsPilotVpnService.ACTION_DISCONNECT))
                return
            }
            val node = _nodes.value.firstOrNull { it.id == _connectedNodeId.value }
            if (node == null) _nodeError.value = "请先选择节点"
            else if (node.protocol != "VLESS") _nodeError.value = "当前仅支持 VLESS"
            else context.startForegroundService(intent.putExtra("nodeId", node.id))
        } catch (e: Exception) {
            _nodeError.value = "系统未能启动 VPN（${e.javaClass.simpleName}）"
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
                _nodeError.value = "测速中断，请检查节点和凭据"
            } finally {
                _isTestingAll.value = false
            }
        }
    }

    private fun updateNodeLatency(nodeId: Long, result: NodeLatencyResult) {
        if (!result.success) {
            val name = _nodes.value.firstOrNull { it.id == nodeId }?.name ?: "#$nodeId"
            _nodeError.value = "$name · ${result.errorMessage ?: "测速未成功"}"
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
            _subscriptionMessage.value = "已添加，正在拉取…"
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
                    _subscriptionMessage.value = "无法取得订阅地址"
                    return@launch
                }
                when (val r = subscriptionFetcher.fetch(url)) {
                    is com.vpspilot.data.vpn.subscription.SubscriptionFetchResult.Success -> {
                        importNodes(r.nodes)
                        nodeDao.updateSubscriptionTime(id, System.currentTimeMillis())
                        _subscriptionMessage.value =
                            "更新成功：${r.nodes.size} 个节点" +
                                if (r.failedLines.isNotEmpty()) "（${r.failedLines.size} 条失败）" else ""
                    }
                    is com.vpspilot.data.vpn.subscription.SubscriptionFetchResult.Failure -> {
                        _subscriptionMessage.value = "更新失败：${r.reason}"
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
            _subscriptionMessage.value = "已删除"
        }
    }

    private suspend fun updateSubscriptionByName(alias: String) {
        _subscriptionUpdating.value = true
        try {
            val url = credentialStore.get(alias) ?: return
            when (val r = subscriptionFetcher.fetch(url)) {
                is com.vpspilot.data.vpn.subscription.SubscriptionFetchResult.Success -> {
                    importNodes(r.nodes)
                    _subscriptionMessage.value = "拉取成功：${r.nodes.size} 个节点"
                }
                is com.vpspilot.data.vpn.subscription.SubscriptionFetchResult.Failure -> {
                    _subscriptionMessage.value = "拉取失败：${r.reason}"
                }
            }
        } finally {
            _subscriptionUpdating.value = false
        }
    }
}

