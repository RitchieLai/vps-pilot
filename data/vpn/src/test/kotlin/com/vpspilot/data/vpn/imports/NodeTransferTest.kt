package com.vpspilot.data.vpn.imports

import com.vpspilot.core.model.*
import org.junit.Test
import org.junit.Assert.*

class NodeTransferTest {
    private val node = ProxyNode(name = "测试 + #1", protocol = NodeProtocol.VLESS,
        server = "2001:db8::1", port = 443, credentialAlias = "fixture",
        security = NodeSecurity.REALITY, sni = "example.org", realityPublicKey = "mock",
        realityShortId = "0123")
    private fun parse(link: String) = (NodeUriParser.parse(link) as UriParseResult.Success).node

    @Test fun realityAndTransports() {
        val secret = java.util.UUID.randomUUID().toString()
        val r = parse(NodeLinkCodec.link(node, secret))
        assertEquals(node.name, r.name)
        assertEquals(node.server, r.server)
        assertEquals(secret, r.credential)
        assertEquals("mock", r.realityPublicKey)
        assertEquals("0123", r.realityShortId)
        assertEquals("xtls-rprx-vision", r.flow)
        assertEquals("", parse(NodeLinkCodec.link(node.copy(vlessFlow = ""), secret)).flow)
        val ws = node.copy(transport = NodeTransport.WS, security = NodeSecurity.TLS, wsPath = "/a?b=+&x", wsHost = "test.example")
        val w = parse(NodeLinkCodec.link(ws, secret))
        assertEquals(ws.wsPath, w.wsPath)
        assertEquals(ws.wsHost, w.wsHost)
        val grpc = node.copy(transport = NodeTransport.GRPC, grpcServiceName = "a+b/c")
        assertEquals(grpc.grpcServiceName, parse(NodeLinkCodec.link(grpc, secret)).serviceName)
    }

    @Test fun hyAndBatch() {
        val hy = node.copy(protocol = NodeProtocol.HYSTERIA2, credentialAlias = "hy2-v1-test", portHopping = "443,500-502")
        val pin = "f".repeat(64)
        val link = NodeLinkCodec.link(hy, HyOptions.pack("a@b+:?#", "混淆+&", pin))
        val h = parse(link)
        assertEquals("a@b+:?#", h.credential)
        assertEquals("混淆+&", h.salamander)
        assertEquals(pin, h.pin)
        assertEquals(hy.portHopping, h.hyPorts)
        val list = link + "\r\n" + NodeLinkCodec.link(node, "abc")
        val encoded = java.util.Base64.getEncoder().encodeToString(list.toByteArray())
        for (value in listOf(list, "\uFEFF$list", encoded)) {
            assertEquals(2, NodeUriParser.parseAll(NodeLinkCodec.normalize(value)).first.size)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectOversize() { NodeLinkCodec.normalize("x".repeat(NodeLinkCodec.LIMIT + 1)) }
}
