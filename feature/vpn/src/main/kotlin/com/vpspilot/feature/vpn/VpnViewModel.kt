package com.vpspilot.feature.vpn

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vpspilot.core.model.NodeCredentialResolver
import com.vpspilot.core.model.NodeLatencyResult
import com.vpspilot.core.model.NodeListItem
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
    private val nodeRepository: NodeRepository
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

/**
 * 节点仓库（供 ViewModel 使用）。
 */
interface NodeRepository {
    fun observeNodes(): kotlinx.coroutines.flow.Flow<List<NodeListItem>>
    suspend fun allNodes(): List<ProxyNode>
    suspend fun getNode(id: Long): ProxyNode?
    fun credentialResolver(): NodeCredentialResolver
}
