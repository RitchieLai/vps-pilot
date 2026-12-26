package com.vpspilot.data.db.repo

import com.vpspilot.core.model.NodeCredentialResolver
import com.vpspilot.core.model.NodeListItem
import com.vpspilot.core.model.NodeProtocol
import com.vpspilot.core.model.NodeRepository
import com.vpspilot.core.model.NodeSecurity
import com.vpspilot.core.model.NodeTransport
import com.vpspilot.core.model.ProxyNode
import com.vpspilot.core.model.ServerListItem
import com.vpspilot.core.model.ServerRepository
import com.vpspilot.data.db.dao.NodeDao
import com.vpspilot.data.db.dao.ServerDao
import com.vpspilot.data.db.entity.NodeEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 服务器仓库实现（读 Room）。
 */
@Singleton
class RoomServerRepository @Inject constructor(
    private val serverDao: ServerDao
) : ServerRepository {

    override fun observeServers(): Flow<List<ServerListItem>> =
        serverDao.observeAll().map { list ->
            list.map {
                ServerListItem(
                    id = it.id,
                    name = it.alias,
                    endpoint = "${it.host}:${it.port}",
                    isOnline = null,
                    sshLatencyMs = null,
                    cpuPercent = 0f,
                    host = it.host,
                    port = it.port,
                    username = it.username,
                    credentialAlias = it.credentialAlias,
                    authType = it.authType,
                    pinnedFingerprint = it.hostKeyFingerprint
                )
            }
        }

    override suspend fun refreshAll() {
        // 实际刷新由监控循环触发
    }
}

/**
 * 节点仓库实现（读 Room）。
 */
@Singleton
class RoomNodeRepository @Inject constructor(
    private val nodeDao: NodeDao,
    private val credentials: com.vpspilot.core.security.CredentialStore
) : NodeRepository {

    override fun observeNodes(): Flow<List<NodeListItem>> =
        nodeDao.observeAll().map { list ->
            list.map {
                NodeListItem(
                    id = it.id,
                    name = it.name,
                    protocol = it.protocol,
                    region = "",
                    latencyMs = null,
                    isSelected = false,
                    isOnline = null
                )
            }
        }

    override suspend fun allNodes(): List<ProxyNode> =
        nodeDao.getAll().map { it.toModel() }

    override suspend fun getNode(id: Long): ProxyNode? =
        nodeDao.getById(id)?.toModel()

    override fun credentialResolver(): NodeCredentialResolver =
        NodeCredentialResolver { node -> node.credentialAlias.takeIf { it.isNotBlank() }?.let(credentials::get) }
}

/**
 * Room 实体 → 领域模型。
 */
private fun NodeEntity.toModel(): ProxyNode = ProxyNode(
    id = id,
    name = name,
    protocol = runCatching { NodeProtocol.valueOf(protocol) }
        .getOrDefault(NodeProtocol.VLESS),
    server = server,
    port = port,
    credentialAlias = credentialAlias,
    security = runCatching { NodeSecurity.valueOf(security) }
        .getOrDefault(NodeSecurity.NONE),
    transport = runCatching { NodeTransport.valueOf(transport) }
        .getOrDefault(NodeTransport.TCP),
    sni = sni,
    realityPublicKey = realityPublicKey,
    realityShortId = realityShortId,
    realityFingerprint = realityFingerprint,
    wsPath = wsPath,
    wsHost = wsHost,
    grpcServiceName = grpcServiceName,
    vlessFlow = vlessFlow,
    allowInsecure = allowInsecure,
    portHopping = portHopping,
    upMbps = upMbps,
    downMbps = downMbps,
    groupId = groupId,
    createdAt = createdAt,
    updatedAt = updatedAt
)
