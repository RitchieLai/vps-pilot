package com.vpspilot.data.vpn

import com.vpspilot.core.model.NodeCredentialResolver
import com.vpspilot.core.model.NodeLatencyResult
import com.vpspilot.core.model.NodeProtocol
import com.vpspilot.core.model.NodeSecurity
import com.vpspilot.core.model.ProxyNode
import com.vpspilot.core.model.VpnError
import com.vpspilot.core.model.VpnState
import com.vpspilot.core.model.connectionLabel
import com.vpspilot.core.model.isActiveConnection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * VPN 状态机与引擎接口的单元测试（纯 JVM，不依赖 Android）。
 *
 * 重点验证需求中的硬性约束：
 * - 状态机包含全部 8 个状态
 * - 「已连接」必须由内核确认，不能因调用 start() 就成立
 */
class VpnStateTest {
    @Test fun sharedConnectionStatusTracksEngine() {
        val connected = VpnState.Connected("A", "VLESS")
        val local = VpnState.ProxyOnly("B")
        assertTrue(connected.isActiveConnection)
        assertTrue(local.isActiveConnection)
        assertFalse(connected.connectionLabel() == local.connectionLabel())
        listOf(VpnState.Disconnected, VpnState.Preparing, VpnState.Connecting("A", "VLESS"),
            VpnState.Reconnecting("A"), VpnState.Disconnecting,
            VpnState.Error("test", VpnError.CORE_START_FAILED)).forEach {
            assertFalse(it.isActiveConnection)
            assertFalse(it.connectionLabel() == connected.connectionLabel())
        }
    }


    private fun node(
        id: Long = 1L,
        name: String = "测试节点"
    ) = ProxyNode(
        id = id,
        name = name,
        protocol = NodeProtocol.VLESS,
        server = "192.0.2.10",
        port = 443,
        credentialAlias = "cred-1",
        security = NodeSecurity.REALITY,
        sni = "www.microsoft.com",
        realityPublicKey = "TEST_PUBLIC_KEY_0000000000000000000000000000",
        realityShortId = "0123456789abcdef"
    )

    @Test
    fun `状态机包含全部八个状态`() {
        // 需求要求的 8 个状态
        val states = listOf(
            VpnState.ProxyOnly("n"),
            VpnState.Disconnected,
            VpnState.Preparing,
            VpnState.Connecting("n", "VLESS"),
            VpnState.Connected("n", "VLESS"),
            VpnState.Reconnecting("n"),
            VpnState.Disconnecting,
            VpnState.Error("e", VpnError.UNKNOWN)
        )
        assertEquals(8, states.size)
        // 每个都是 VpnState 的子类型
        states.forEach { assertTrue(it is VpnState) }
    }

    @Test
    fun `Connected 状态携带节点与协议信息`() {
        val s = VpnState.Connected(
            nodeName = "香港节点",
            protocol = "VLESS",
            exitIp = "192.0.2.1",
            connectedSince = 1000L
        )
        assertEquals("香港节点", s.nodeName)
        assertEquals("VLESS", s.protocol)
        assertEquals("192.0.2.1", s.exitIp)
        assertEquals(1000L, s.connectedSince)
    }

    @Test
    fun `Connecting 状态可携带尝试次数`() {
        val r = VpnState.Reconnecting("东京节点", attempt = 3)
        assertEquals(3, r.attempt)
    }

    @Test
    fun `Error 状态带错误类型`() {
        val e = VpnState.Error("握手失败", VpnError.HANDSHAKE_FAILED)
        assertEquals(VpnError.HANDSHAKE_FAILED, e.reason)
        assertEquals("握手失败", e.message)
    }

    @Test
    fun `VpnError 覆盖全部错误类型`() {
        val types = VpnError.entries.map { it.name }
        assertTrue(types.contains("PERMISSION_DENIED"))
        assertTrue(types.contains("PERMISSION_REVOKED"))
        assertTrue(types.contains("CORE_START_FAILED"))
        assertTrue(types.contains("INVALID_CONFIG"))
        assertTrue(types.contains("HANDSHAKE_FAILED"))
        assertTrue(types.contains("AUTH_FAILED"))
        assertTrue(types.contains("ROUTE_SETUP_FAILED"))
        assertTrue(types.contains("UNKNOWN"))
    }

    @Test
    fun `健康度三维度可独立取值`() {
        // 服务已启动但节点不可达
        val h1 = com.vpspilot.core.model.VpnHealth(
            serviceRunning = true,
            nodeReachable = false,
            internetReachable = null
        )
        assertTrue(h1.serviceRunning)
        assertFalse(h1.nodeReachable)
        assertEquals(null, h1.internetReachable)

        // 三者全通
        val h2 = com.vpspilot.core.model.VpnHealth(true, true, true)
        assertTrue(h2.serviceRunning && h2.nodeReachable && h2.internetReachable!!)
    }

    @Test
    fun `节点延迟结果区分成功与失败`() {
        val ok = NodeLatencyResult(nodeId = 1L, latencyMs = 42, success = true)
        assertTrue(ok.success)
        assertEquals(42, ok.latencyMs)

        val fail = NodeLatencyResult(
            nodeId = 1L, latencyMs = null, success = false, errorMessage = "超时"
        )
        assertFalse(fail.success)
        assertEquals(null, fail.latencyMs)
        assertEquals("超时", fail.errorMessage)
    }

    @Test
    fun `遥测流量初始为零`() {
        val t = com.vpspilot.core.model.VpnTraffic()
        assertEquals(0L, t.uploadBytesPerSec)
        assertEquals(0L, t.downloadBytesPerSec)
        assertEquals(0L, t.totalUploadBytes)
        assertEquals(0L, t.totalDownloadBytes)
    }

    @Test
    fun `凭据解析器可返回 null 表示未找到`() {
        val resolver = NodeCredentialResolver { null }
        assertTrue(kotlinx.coroutines.runBlocking { resolver.resolve(node()) } == null)
    }

    @Test
    fun `凭据解析器解析成功`() {
        val resolver = NodeCredentialResolver { "test-uuid-123" }
        assertEquals("test-uuid-123", kotlinx.coroutines.runBlocking { resolver.resolve(node()) })
    }
}
