package com.vpspilot.ui

import com.vpspilot.core.model.DashboardData
import com.vpspilot.core.model.UiState
import com.vpspilot.core.model.ServerListItem
import com.vpspilot.core.model.NodeListItem
import com.vpspilot.feature.dashboard.DashboardUiState
import com.vpspilot.feature.dashboard.ServerOption

/**
 * 演示数据门面。
 *
 * 说明：演示数据仅用于阶段一 UI 展示。
 * 正式数据源（SSH 采集 / 真实测速）与此完全分离，
 * 由各 feature 的 ViewModel 接入。
 *
 * 隔离机制：
 * - 演示数据定义在 `core:ui` 的 `src/debug` 源码集
 * - release 构建不会编译该源码集
 * - 本门面在 release 中返回 null，UI 自然回退到空状态
 */
interface DemoDataProvider {
    /** 演示用的首页状态；release 返回 null */
    fun dashboardState(): DashboardUiState?

    /** 演示用的服务器列表 */
    fun servers(): List<ServerListItem>

    /** 演示用的节点列表 */
    fun nodes(): List<NodeListItem>
}

/**
 * release 实现：不提供任何演示数据。
 */
object ReleaseDemoDataProvider : DemoDataProvider {
    override fun dashboardState(): DashboardUiState? = null
    override fun servers(): List<ServerListItem> = emptyList()
    override fun nodes(): List<NodeListItem> = emptyList()
}
