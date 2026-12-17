package com.vpspilot.feature.vpn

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
    private val credentialStore: com.vpspilot.core.security.CredentialStore
) : ViewModel() {

    private val _nodes = MutableStateFlow<List<NodeListItem>>(emptyList())
    val nodes: StateFlow<List<NodeListItem>> = _nodes.asStateFlow()

    private val _vpnState = MutableStateFlow<VpnState>(VpnState.Disconnected)
    val vpnState: StateFlow<VpnState> = _vpnState.asStateFlow()

    private val _isTestingAll = MutableStateFlow(false)
    val isTestingAll: StateFlow<Boolean> = _isTestingAll.asStateFlow()

    private val _connectedNodeId = MutableStateFlow<Long?>(null)

    init {
        // 订阅引擎状态（真实状态，不自己编造）
        viewModelScope.launch {
            engine.state.collect { _vpnState.value = it }
        }
        viewModelScope.launch {
            nodeRepository.observeNodes().collect { _nodes.value = it }
        }
    }

    /**
     * 保存节点（新增或更新）。
     *
     * UUID / 密码走 CredentialStore 加密存储，
     * 数据库只存 credential_alias。
     */
    fun saveNode(form: NodeForm) {
        viewModelScope.launch {
            try {
                val alias = "node-${form.server}-${form.port}-${form.name}"
                credentialStore.put(alias, form.credential)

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
            } catch (e: Exception) {
            }
        }
    }

    fun selectNode(id: Long) {
        _connectedNodeId.value = id
    }

    /** 连接 / 断开 */
    fun toggleConnection() {
        viewModelScope.launch {
            if (engine.isRunning()) {
                engine.stop()
            } else {
                val node = nodeRepository.getNode(_connectedNodeId.value ?: return@launch)
                    ?: return@launch
                engine.start(node, nodeRepository.credentialResolver())
            }
        }
    }

    /** 批量测速 */
    fun testAll() {
        viewModelScope.launch {
            _isTestingAll.value = true
            val all = nodeRepository.allNodes()
            engine.startBatchTest(
                nodes = all,
                credentials = nodeRepository.credentialResolver()
            ) { nodeId, result ->
                updateNodeLatency(nodeId, result)
            }
            _isTestingAll.value = false
        }
    }

    private fun updateNodeLatency(nodeId: Long, result: NodeLatencyResult) {
        _nodes.update { list ->
            list.map {
                if (it.id == nodeId) it.copy(latencyMs = result.latencyMs, isOnline = result.success)
                else it
            }
        }
    }
}

