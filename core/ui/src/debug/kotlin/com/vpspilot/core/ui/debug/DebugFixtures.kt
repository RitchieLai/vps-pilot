package com.vpspilot.core.ui.debug

import com.vpspilot.core.model.DashboardData
import com.vpspilot.core.model.NodeListItem
import com.vpspilot.core.model.ServerListItem
import com.vpspilot.core.model.SiteLatency
import com.vpspilot.core.model.VpnUiState

/**
 * 【仅 Debug】界面演示数据。
 *
 * ⚠️ 隔离说明：
 * - 本文件位于 `src/debug/` 源码集，**不会进入 release 构建**
 * - 仅在 `BuildConfig.DEBUG` 为 true 时被 DI 注入
 * - 所有数值均为**明显虚构**的演示值，不代表任何真实服务器
 * - 正式数据源（SSH 采集 / 真实测速）与此严格分离
 *
 * 职责：让 UI 在没有真实服务器的情况下也能完整展示各状态。
 */
object DebugFixtures {

    /** 演示用服务器（RFC 5737 文档地址，非真实） */
    fun demoServers(): List<ServerListItem> = listOf(
        ServerListItem(
            id = 1L,
            name = "演示服务器 A",
            endpoint = "192.0.2.10:22",
            isOnline = true,
            sshLatencyMs = 42,
            cpuPercent = 23f,
            groupName = "生产"
        ),
        ServerListItem(
            id = 2L,
            name = "演示服务器 B",
            endpoint = "198.51.100.20:2222",
            isOnline = true,
            sshLatencyMs = 118,
            cpuPercent = 67f,
            groupName = "测试"
        ),
        ServerListItem(
            id = 3L,
            name = "演示服务器 C",
            endpoint = "203.0.113.30:22",
            isOnline = false,
            sshLatencyMs = null,
            cpuPercent = 0f,
            groupName = "测试"
        )
    )

    /** 演示用节点 */
    fun demoNodes(): List<NodeListItem> = listOf(
        NodeListItem(
            id = 1L, name = "演示节点 · 香港", protocol = "VLESS",
            region = "HK", latencyMs = 38, isSelected = true, isOnline = true
        ),
        NodeListItem(
            id = 2L, name = "演示节点 · 东京", protocol = "VLESS",
            region = "JP", latencyMs = 72, isOnline = true
        ),
        NodeListItem(
            id = 3L, name = "演示节点 · 新加坡", protocol = "Hysteria2",
            region = "SG", latencyMs = 155, isOnline = true
        ),
        NodeListItem(
            id = 4L, name = "演示节点 · 洛杉矶", protocol = "VLESS",
            region = "US", latencyMs = 210, isOnline = true
        ),
        NodeListItem(
            id = 5L, name = "演示节点 · 法兰克福", protocol = "Hysteria2",
            region = "DE", latencyMs = null, isOnline = false
        )
    )

    /** 常用网站延迟（演示值） */
    fun demoSiteLatencies(): List<SiteLatency> = listOf(
        SiteLatency("Google", "www.google.com", 46),
        SiteLatency("YouTube", "www.youtube.com", 128),
        SiteLatency("ChatGPT", "chatgpt.com", 312),
        SiteLatency("Gemini", "gemini.google.com", 189),
        SiteLatency("GitHub", "github.com", 95),
        SiteLatency("Cloudflare", "www.cloudflare.com", 22)
    )

    /**
     * 生成演示用仪表盘数据。
     *
     * 注意：曲线数据用确定性三角函数生成（非随机），
     * 这样每次预览结果一致，便于 UI 调试对比。
     */
    fun demoDashboard(): DashboardData {
        val uploadHistory = (0 until 60).map { i ->
            val base = 2_000_000f + 1_500_000f * kotlin.math.sin(i / 6.0).toFloat()
            (base + 300_000f * kotlin.math.sin(i / 2.0).toFloat()).coerceAtLeast(0f)
        }
        val downloadHistory = (0 until 60).map { i ->
            val base = 6_000_000f + 4_000_000f * kotlin.math.cos(i / 7.0).toFloat()
            (base + 800_000f * kotlin.math.cos(i / 3.0).toFloat()).coerceAtLeast(0f)
        }

        return DashboardData(
            currentServerId = 1L,
            serverName = "演示服务器 A",
            serverEndpoint = "192.0.2.10:22",
            isOnline = true,
            cpuPercent = 23f,
            memPercent = 41f,
            memDetail = "3.2 / 8.0 GB",
            diskPercent = 58f,
            diskDetail = "13 / 23 GB",
            loadText = "0.15  0.10  0.05",
            uptimeText = "18天 4小时",
            uploadBps = 2_300_000L,
            downloadBps = 7_100_000L,
            totalUpload = 16_200_000_000L,
            totalDownload = 15_700_000_000L,
            uploadHistory = uploadHistory,
            downloadHistory = downloadHistory,
            vpnState = VpnUiState.Connected(
                nodeName = "演示节点 · 香港",
                protocol = "VLESS + REALITY",
                exitIp = "203.0.113.1",
                connectedSince = System.currentTimeMillis() - 3_600_000L * 2,
                uploadBps = 1_100_000L,
                downloadBps = 3_400_000L
            ),
            siteLatencies = demoSiteLatencies(),
            lastUpdated = System.currentTimeMillis()
        )
    }

    /** 演示用 VPN 各状态（用于预览覆盖） */
    fun demoVpnConnecting(): VpnUiState = VpnUiState.Connecting("演示节点 · 东京")

    fun demoVpnFailed(): VpnUiState = VpnUiState.Failed("连接超时，请检查节点可用性")

    /** 演示服务器离线 */
    fun demoDashboardOffline(): DashboardData = demoDashboard().copy(
        serverName = "演示服务器 C",
        serverEndpoint = "203.0.113.30:22",
        isOnline = false,
        cpuPercent = 0f,
        memPercent = 0f,
        diskPercent = 0f,
        vpnState = VpnUiState.Disconnected,
        siteLatencies = demoSiteLatencies().map { it.copy(latencyMs = null) }
    )
}
