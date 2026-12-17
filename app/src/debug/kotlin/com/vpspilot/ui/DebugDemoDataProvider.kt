package com.vpspilot.ui

import com.vpspilot.core.model.NodeListItem
import com.vpspilot.core.model.ServerListItem
import com.vpspilot.core.model.UiState
import com.vpspilot.core.ui.debug.DebugFixtures
import com.vpspilot.feature.dashboard.DashboardUiState
import com.vpspilot.feature.dashboard.ServerOption

/**
 * 【仅 Debug】演示数据实现。
 *
 * 位于 `src/debug` 源码集，release 构建不会编译此文件。
 * 数据全部来自 [DebugFixtures]（明显虚构的演示值）。
 */
object DebugDemoDataProvider : DemoDataProvider {

    override fun dashboardState(): DashboardUiState = DashboardUiState(
        dataState = UiState.Success(DebugFixtures.demoDashboard()),
        availableServers = DebugFixtures.demoServers().map {
            ServerOption(id = it.id, name = it.name, isOnline = it.isOnline)
        }
    )

    override fun servers(): List<ServerListItem> = DebugFixtures.demoServers()

    override fun nodes(): List<NodeListItem> = DebugFixtures.demoNodes()
}
