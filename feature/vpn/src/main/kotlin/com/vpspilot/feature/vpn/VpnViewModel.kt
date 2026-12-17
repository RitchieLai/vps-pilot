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
     * 批量导入已解析的节点 URI。
     *
     * 把 ParsedNodeUri 转成 NodeEntity 后落库：
     * 凭据走 CredentialStore，DB 只存 credential_alias。
     */
    fun importNodes(nodes: List<com.vpspilot.data.vpn.imports.ParsedNodeUri>) {
        viewModelScope.launch {
            nodes.forEach { n ->
                try {
                    val alias = "node-${n.server}-${n.port}-${n.name}"
                    credentialStore.put(alias, n.credential)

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
                        wsHost = n.wsHost.ifBlank { null }
                    )
                    nodeDao.insert(entity)
                } catch (e: Exception) {
                    // 单条失败不阻断其余
                }
            }
        }
    }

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

