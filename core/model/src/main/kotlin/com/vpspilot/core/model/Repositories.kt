package com.vpspilot.core.model

import kotlinx.coroutines.flow.Flow

/**
 * 服务器仓库接口。
 *
 * 定义在 core:model（避免 data:db 依赖 feature 造成循环）。
 * 实现位于 data:db。
 */
interface ServerRepository {
    fun observeServers(): Flow<List<ServerListItem>>
    suspend fun refreshAll()
}

/**
 * 节点仓库接口。
 */
interface NodeRepository {
    fun observeNodes(): Flow<List<NodeListItem>>
    suspend fun allNodes(): List<ProxyNode>
    suspend fun getNode(id: Long): ProxyNode?
    fun credentialResolver(): NodeCredentialResolver
}
