package com.vpspilot.data.vpn.imports

import com.vpspilot.core.model.NodeProtocol
import com.vpspilot.core.model.NodeSecurity
import com.vpspilot.core.model.NodeTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NodeUriParser 单元测试。
 */
class NodeUriParserTest {

    @Test
    fun `解析 VLESS REALITY 完整链接`() {
        val uri = "vless://11111111-2222-4333-8444-555555555555@192.0.2.10:443" +
            "?type=tcp&security=reality&sni=www.microsoft.com&pbk=TEST_PUBLIC_KEY&sid=0123456789abcdef&fp=chrome#香港节点"
        val r = NodeUriParser.parse(uri)
        assertTrue(r is UriParseResult.Success)
        val n = (r as UriParseResult.Success).node

        assertEquals(NodeProtocol.VLESS, n.protocol)
        assertEquals("192.0.2.10", n.server)
        assertEquals(443, n.port)
        assertEquals("11111111-2222-4333-8444-555555555555", n.credential)
        assertEquals(NodeSecurity.REALITY, n.security)
        assertEquals("www.microsoft.com", n.sni)
        assertEquals("TEST_PUBLIC_KEY", n.realityPublicKey)
        assertEquals("0123456789abcdef", n.realityShortId)
        assertEquals("chrome", n.realityFingerprint)
        assertEquals("香港节点", n.name)
    }

    @Test
    fun `解析 VLESS WS 链接`() {
        val uri = "vless://uuid-here@example.com:443?type=ws&security=tls&sni=example.com&path=/ws#WS节点"
        val n = (NodeUriParser.parse(uri) as UriParseResult.Success).node
        assertEquals(NodeTransport.WS, n.transport)
        assertEquals(NodeSecurity.TLS, n.security)
        assertEquals("/ws", n.wsPath)
    }

    @Test
    fun `解析 VLESS 无 TLS（纯 TCP）`() {
        val uri = "vless://uuid-here@example.com:80?type=tcp#Plain"
        val n = (NodeUriParser.parse(uri) as UriParseResult.Success).node
        assertEquals(NodeSecurity.NONE, n.security)
        assertEquals(NodeTransport.TCP, n.transport)
    }

    @Test
    fun `解析 VLESS gRPC 链接`() {
        val uri = "vless://uuid@example.com:443?type=grpc&security=tls&sni=example.com#gRPC"
        val n = (NodeUriParser.parse(uri) as UriParseResult.Success).node
        assertEquals(NodeTransport.GRPC, n.transport)
    }

    @Test
    fun `解析 Hysteria2 链接`() {
        val uri = "hysteria2://mypassword@192.0.2.10:443?sni=www.cisco.com#香港HY2"
        val n = (NodeUriParser.parse(uri) as UriParseResult.Success).node
        assertEquals(NodeProtocol.HYSTERIA2, n.protocol)
        assertEquals("mypassword", n.credential)
        assertEquals("www.cisco.com", n.sni)
        assertEquals(NodeSecurity.TLS, n.security)
        assertEquals("香港HY2", n.name)
    }

    @Test
    fun `hy2 别名等同 hysteria2`() {
        val uri = "hy2://pw@192.0.2.10:443?sni=x.com#HY2"
        val r = NodeUriParser.parse(uri)
        assertTrue(r is UriParseResult.Success)
        assertEquals(NodeProtocol.HYSTERIA2, (r as UriParseResult.Success).node.protocol)
    }

    @Test
    fun `IPv6 地址解析正确`() {
        // [::1]:443 形式
        val uri = "vless://uuid@[2001:db8::1]:443?type=tcp#V6"
        val n = (NodeUriParser.parse(uri) as UriParseResult.Success).node
        assertEquals("2001:db8::1", n.server)
        assertEquals(443, n.port)
    }

    @Test
    fun `缺少 UUID 的 VLESS 返回失败`() {
        val r = NodeUriParser.parse("vless://192.0.2.10:443")
        assertTrue(r is UriParseResult.Failure)
        assertTrue((r as UriParseResult.Failure).reason.contains("UUID"))
    }

    @Test
    fun `不支持的协议返回失败`() {
        val r = NodeUriParser.parse("trojan://pass@192.0.2.10:443")
        assertTrue(r is UriParseResult.Failure)
        assertTrue((r as UriParseResult.Failure).reason.contains("不支持的协议"))
    }

    @Test
    fun `空 URI 返回失败`() {
        assertTrue(NodeUriParser.parse("") is UriParseResult.Failure)
    }

    @Test
    fun `端口非法返回失败`() {
        assertTrue(NodeUriParser.parse("vless://uuid@example.com:99999?type=tcp") is UriParseResult.Failure)
        assertTrue(NodeUriParser.parse("vless://uuid@example.com:abc?type=tcp") is UriParseResult.Failure)
    }

    @Test
    fun `无名称时用 host colon port 作为名称`() {
        val uri = "vless://uuid@example.com:443?type=tcp"
        val n = (NodeUriParser.parse(uri) as UriParseResult.Success).node
        assertEquals("example.com:443", n.name)
    }

    @Test
    fun `批量解析多行文本`() {
        val text = """
            vless://uuid1@192.0.2.10:443?type=tcp#A
            vless://uuid2@192.0.2.11:443?type=ws&security=tls#B
            hysteria2://pw1@192.0.2.12:443?sni=x.com#C
            # 这是注释，应被跳过
            trojan://pw@192.0.2.13:443#不支持
        """.trimIndent()

        val (ok, failures) = NodeUriParser.parseAll(text)
        assertEquals(3, ok.size)
        assertEquals(1, failures.size)
        assertEquals("A", ok[0].name)
        assertEquals("B", ok[1].name)
        assertEquals("C", ok[2].name)
    }

    @Test
    fun `URL 编码的节点名正确解码`() {
        val uri = "vless://uuid@example.com:443?type=tcp#%E9%A6%99%E6%B8%AF"
        val n = (NodeUriParser.parse(uri) as UriParseResult.Success).node
        assertEquals("香港", n.name)
    }

    @Test
    fun `未知 query 参数不影响解析`() {
        val uri = "vless://uuid@example.com:443?type=tcp&unknownField=xyz&foo=bar#Test"
        val n = (NodeUriParser.parse(uri) as UriParseResult.Success).node
        assertEquals("example.com", n.server)
    }
}
