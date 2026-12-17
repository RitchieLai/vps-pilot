package com.vpspilot.ui

import com.vpspilot.core.model.DashboardData

/**
 * UI 演示数据门面。
 *
 * 【为什么需要这层】
 * 需求要求「第一阶段允许通过独立的 Debug 数据源展示 UI，
 * 但正式业务数据源必须与模拟数据源严格分离」。
 *
 * 实现方式：
 * - [debugDashboard] 仅在 `src/debug` 源码集中存在（见 DebugDataBridge）
 * - release 构建时，[DebugUiData] 返回空数据，不会编译进任何演示值
 * - 业务侧通过 ViewModel 读取真实数据，与此处完全无关
 */
interface UiDataProvider {
    /** 返回演示用的仪表盘数据；release 返回 null */
    fun debugDashboard(): DashboardData?
}

/**
 * release 实现：永远不提供演示数据。
 */
object EmptyUiDataProvider : UiDataProvider {
    override fun debugDashboard(): DashboardData? = null
}
