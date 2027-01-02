package com.vpspilot.data.vpn.config

import com.vpspilot.core.model.NodeProtocol
import com.vpspilot.core.model.NodeSecurity
import com.vpspilot.core.model.NodeTransport
import com.vpspilot.core.model.ProxyNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.vpspilot.data.vpn.imports.*

/**
 * XrayConfigBuilder 单元测试。
 *
 * 验证生成的 JSON 结构符合 Xray-core 配置规范。
 * 使用字符串断言而非 JSON 解析，以确保字段顺序与格式稳定可预期。
 */
class XrayConfigBuilderTest {
    @Test fun optionalTcpCompatibilityStaysInsideVpn() {
        for (domains in listOf(null, listOf("example.org"))) {
            val json = XrayConfigBuilder.buildForNode(vlessRealityNode(), "fixture", 10808,
                systemTun = true, proxyDomains = domains, splitDns = false, tcpCompat = true)
            assertTrue(json.contains(""""rewriteNetwork":"tcp""""))
            assertTrue(json.contains("domain:googlevideo.com"))
            assertTrue(json.contains("dialerProxy"))
            assertFalse(json.contains("localhost"))
        }
    }
    @Test fun playFallbackOnlyForEligibleOwnersAndRulesTun() {
        for (split in listOf(true, false)) {
            val config = XrayConfigBuilder.buildForNode(vlessRealityNode(), "fixture", 10808,
                systemTun = true, proxyDomains = listOf("example.org"), splitDns = split,
                playUids = setOf(10502, 0, -1, 10501))
            assertTrue(config.contains("domain:gvt1.com"))
            assertTrue(config.contains(""""port":"443,5228-5230","ip":["0.0.0.0/0","::/0"],"process":["10501","10502"],"outboundTag":"proxy""""))
        }
        for (domains in listOf(null, listOf("example.org"))) {
            val config = XrayConfigBuilder.buildForNode(vlessRealityNode(), "fixture", 10808,
                systemTun = true, proxyDomains = domains, playUids = if (domains == null) setOf(10501) else emptySet())
            assertFalse(config.contains("\"process\""))
        }
    }


    @Test fun countsProxyOnlyAcrossReads() {
        val first = com.vpspilot.data.vpn.addProxyBytes(com.vpspilot.core.model.VpnTraffic(),
            "proxy,uplink,41;direct,downlink,900;proxy,downlink,72;")
        val next = com.vpspilot.data.vpn.addProxyBytes(first, "proxy,uplink,2;proxy,downlink,3;")
        assertEquals(43L, next.totalUploadBytes)
        assertEquals(75L, next.totalDownloadBytes)
        assertEquals(next, com.vpspilot.data.vpn.addProxyBytes(next, ""))
    }

    @Test fun exitLookupIsFixedAndRoutedThroughNode() {
        val node = vlessRealityNode()
        for (domains in listOf(null, listOf("example.org"))) {
            val config = XrayConfigBuilder.buildForNode(node, "fixture", 10808, systemTun = true,
                proxyDomains = domains, exitQueryPort = 41234)
            assertTrue(config.contains(""""statsOutboundUplink":true,"statsOutboundDownlink":true"""))
            assertTrue(config.contains(""""listen":"127.0.0.1","port":41234"""))
            assertTrue(config.contains(""""rewriteAddress":"ipwho.is","rewritePort":443"""))
            if (domains != null) assertTrue(config.contains(""""inboundTag":["pilot-exit"],"outboundTag":"proxy""""))
            else assertFalse(config.contains("freedom"))
        }
        assertFalse(XrayConfigBuilder.buildForNode(node, "fixture", 10808).contains("pilot-exit"))
    }

    @Test fun rulesAreOptInForTunAndNeverAffectProbes() {
        val node = vlessRealityNode()
        val rules = XrayConfigBuilder.buildForNode(node, "dummy", 10808, systemTun = true,
            proxyDomains = listOf("youtube.com", "googlevideo.com"))
        assertTrue(rules.contains("\"outbounds\":[{\"tag\":\"direct\""))
        assertTrue(rules.contains("\"domain:youtube.com\",\"domain:googlevideo.com\""))
        assertTrue(rules.contains("\"sniffing\":{\"enabled\":true"))
        assertTrue(rules.contains(""""port":"53","outboundTag":"pilot-dns""""))
        assertTrue(rules.contains(""""dialerProxy":"proxy""""))
        assertTrue(rules.contains(""""routeOnly":false"""))
        assertTrue(rules.contains(""""localhost"]"""))
        assertFalse(rules.contains("/dns-query"))
        val local = rules.substringAfter(""""action":"hijack"""").substringBefore("]")
        assertTrue(local.contains("domain:servicewechat.com") && local.contains("domain:qq.com"))
        assertTrue(rules.contains(""""action":"direct""""))
        for (host in listOf("chatgpt.com", "openai.com", "oaistatic.com", "oaiusercontent.com",
            "google.com", "googleapis.com", "googleusercontent.com", "gstatic.com")) {
            assertTrue(rules.contains("domain:$host"))
            assertFalse(local.contains("domain:$host"))
        }
        for (tun in listOf(true, false)) {
            val config = XrayConfigBuilder.buildForNode(node, "dummy", 10808, systemTun = tun)
            assertFalse(config.contains("freedom"))
            assertFalse(config.contains("routing"))
            assertFalse(config.contains("pilot-dns") || config.contains("localhost"))
        }
    }

    @Test fun compatibilityModePreservesRawProxyDns() {
        assertFalse(com.vpspilot.core.model.DirectAppPolicy.DEFAULT_SPLIT_DNS)
        val config = XrayConfigBuilder.buildForNode(vlessRealityNode(), "fixture", 10808,
            systemTun = true, proxyDomains = listOf("example.org"), splitDns = false)
        assertTrue(config.contains("domain:oaistatic.com") && config.contains("domain:googleapis.com"))
        assertTrue(config.contains(""""routeOnly":false"""))
        assertFalse(config.contains("dialerProxy") || config.contains("hijack") || config.contains("/dns-query"))
    }

    @Test fun proxyDnsCanBeRestoredAndLockdownNeverUsesLocalDns() {
        val policy = com.vpspilot.core.model.DirectAppPolicy
        assertEquals(com.vpspilot.core.model.RouteMode.Global, policy.mode(false, false, true))
        assertEquals(com.vpspilot.core.model.RouteMode.Rules, policy.mode(true, false, true))
        assertEquals(com.vpspilot.core.model.RouteMode.RulesProxyDns, policy.mode(true, true, true))
        assertEquals(com.vpspilot.core.model.RouteMode.RulesProxyDns, policy.mode(true, false, false))
        val old = XrayConfigBuilder.buildForNode(vlessRealityNode(), "fixture", 10808,
            systemTun = true, proxyDomains = listOf("example.org"), splitDns = false)
        assertTrue(old.contains(""""port":"53","outboundTag":"proxy""""))
        assertTrue(old.contains("domain:example.org") && old.contains("freedom"))
        assertFalse(old.contains("localhost") || old.contains("pilot-dns"))
    }

    @Test fun bypassIsExplicitAndRulesOnly() {
        val policy = com.vpspilot.core.model.DirectAppPolicy
        val chosen = setOf("com.tencent.mm", "android", "", "com.vpspilot")
        assertEquals(setOf("com.tencent.mm"), policy.select(true, false, chosen, "com.vpspilot"))
        assertTrue(policy.select(false, false, chosen, "com.vpspilot").isEmpty())
        assertTrue(policy.select(true, true, chosen, "com.vpspilot").isEmpty())
        assertTrue(policy.select(true, false, emptySet(), "com.vpspilot").isEmpty())
    }

    @Test fun domesticHostExceptionsNeverApplyToGlobalOrProbe() {
        val n = vlessRealityNode()
        val rules = XrayConfigBuilder.buildForNode(n, "fixture", 10808, systemTun = true, proxyDomains = listOf("youtube.com"))
        assertTrue(rules.contains("domain:qq.com") && rules.contains("domain:qpic.cn"))
        assertTrue(rules.contains("domain:youtube.com"))
        for (tun in listOf(true, false)) {
            assertFalse(XrayConfigBuilder.buildForNode(n, "fixture", 10808, systemTun = tun).contains("domainsExcluded"))
        }
    }

    private fun vlessRealityNode() = ProxyNode(
        name = "测试节点",
        protocol = NodeProtocol.VLESS,
        server = "192.0.2.10",
        port = 443,
        credentialAlias = "test-alias",
        security = NodeSecurity.REALITY,
        transport = NodeTransport.TCP,
        sni = "www.microsoft.com",
        // 测试用假数据，非真实节点凭据
        realityPublicKey = "TEST_PUBLIC_KEY_0000000000000000000000000000",
        realityShortId = "0123456789abcdef"
    )

    @Test
    fun `VLESS Reality 配置包含必需字段`() {
        val json = XrayConfigBuilder.buildForNode(
            node = vlessRealityNode(),
            credential = "11111111-2222-4333-8444-555555555555",
            localSocksPort = 10808
        )

        // 基础结构
        assertTrue("应包含 log", json.contains("\"log\""))
        assertTrue("应包含 socks 入站", json.contains("\"protocol\":\"socks\""))
        assertTrue("应监听本地端口", json.contains("\"port\":10808"))
        assertTrue("应监听 127.0.0.1", json.contains("\"listen\":\"127.0.0.1\""))

        // VLESS 出站
        assertTrue(json.contains("\"protocol\":\"vless\""))
        assertTrue(json.contains("\"address\":\"192.0.2.10\""))
        assertTrue(json.contains("\"port\":443"))
        assertTrue(json.contains("\"id\":\"11111111-2222-4333-8444-555555555555\""))
        assertTrue(json.contains("\"encryption\":\"none\""))

        // REALITY 安全层
        assertTrue(json.contains("\"security\":\"reality\""))
        assertTrue(json.contains("\"serverName\":\"www.microsoft.com\""))
        assertTrue(json.contains("\"publicKey\":\"TEST_PUBLIC_KEY_0000000000000000000000000000\""))
        assertTrue(json.contains("\"shortId\":\"0123456789abcdef\""))
        assertTrue(json.contains("\"fingerprint\":\"chrome\""))
    }

    @Test
    fun `VLESS 加 Reality 加 TCP 应启用 vision flow`() {
        val json = XrayConfigBuilder.buildForNode(
            node = vlessRealityNode(),
            credential = "uuid-here",
            localSocksPort = 10808
        )
        assertTrue(
            "REALITY + TCP 应带 xtls-rprx-vision",
            json.contains("\"flow\":\"xtls-rprx-vision\"")
        )
    }

    @Test
    fun `VLESS 加 WebSocket 不应带 vision flow`() {
        val node = vlessRealityNode().copy(
            transport = NodeTransport.WS,
            wsPath = "/ws",
            wsHost = "example.com"
        )
        val json = XrayConfigBuilder.buildForNode(node, "uuid", 10808)

        assertTrue("WS 的 flow 应为空", json.contains("\"flow\":\"\""))
        assertFalse("WS 不应出现 vision", json.contains("xtls-rprx-vision"))
        assertTrue("应包含 ws 网络", json.contains("\"network\":\"ws\""))
        assertTrue("应包含 ws 路径", json.contains("\"path\":\"/ws\""))
        assertTrue("应包含 Host 头", json.contains("\"Host\":\"example.com\""))
    }

    @Test
    fun `VLESS 加 gRPC 应生成 serviceName`() {
        val node = vlessRealityNode().copy(
            transport = NodeTransport.GRPC,
            grpcServiceName = "mygrpc"
        )
        val json = XrayConfigBuilder.buildForNode(node, "uuid", 10808)

        assertTrue(json.contains("\"network\":\"grpc\""))
        assertTrue(json.contains("\"serviceName\":\"mygrpc\""))
        assertFalse(json.contains("xtls-rprx-vision"))
    }

    @Test
    fun `VLESS TLS 模式生成 tlsSettings`() {
        val node = vlessRealityNode().copy(
            security = NodeSecurity.TLS,
            realityPublicKey = null,
            realityShortId = null
        )
        val json = XrayConfigBuilder.buildForNode(node, "uuid", 10808)

        assertTrue(json.contains("\"security\":\"tls\""))
        assertTrue(json.contains("\"tlsSettings\""))
        assertTrue(json.contains("\"allowInsecure\":false"))
        assertFalse("TLS 模式不应出现 realitySettings", json.contains("realitySettings"))
    }

    @Test
    fun `无 TLS 节点生成 security none`() {
        val node = vlessRealityNode().copy(
            security = NodeSecurity.NONE,
            realityPublicKey = null,
            realityShortId = null,
            sni = null
        )
        val json = XrayConfigBuilder.buildForNode(node, "uuid", 10808)

        assertTrue(json.contains("\"security\":\"none\""))
        assertFalse(json.contains("realitySettings"))
        assertFalse(json.contains("tlsSettings"))
    }

    @Test
    fun `allowInsecure 为 true 时正确输出`() {
        val node = vlessRealityNode().copy(
            security = NodeSecurity.TLS,
            allowInsecure = true
        )
        val json = XrayConfigBuilder.buildForNode(node, "uuid", 10808)
        assertTrue(json.contains("\"allowInsecure\":true"))
    }

    @Test
    fun `IPv6 地址自动添加方括号`() {
        val node = vlessRealityNode().copy(server = "2001:db8::1")
        val json = XrayConfigBuilder.buildForNode(node, "uuid", 10808)
        assertTrue("IPv6 应用方括号包裹", json.contains("\"address\":\"[2001:db8::1]\""))
    }

    @Test fun hy2NativeTunAndProbe() {
        val uri = "hy2://abc%40d+e@example.org:443,2000-2010/?sni=test.example&obfs=salamander&obfs-password=abc%22def"
        val n = (NodeUriParser.parse(uri) as UriParseResult.Success).node
        assertEquals("abc@d+e", n.credential)
        assertEquals("443,2000-2010", n.hyPorts)
        val node = vlessRealityNode().copy(protocol = n.protocol, server = n.server,
            port = n.port, sni = n.sni, portHopping = n.hyPorts, credentialAlias = HyOptions.PREFIX + "test")
        val secret = HyOptions.pack(n.credential, n.salamander, "a".repeat(64))
        for (tun in listOf(true, false)) {
            val config = XrayConfigBuilder.buildForNode(node, secret, 10808, systemTun = tun)
            assertTrue(config.contains("\"protocol\":\"hysteria\""))
            assertTrue(config.contains("\"network\":\"hysteria\""))
            assertTrue(config.contains("\"auth\":\"abc@d+e\""))
            assertTrue(config.contains("\"password\":\"abc\\\"def\""))
            assertTrue(config.contains("\"remotePorts\":\"443,2000-2010\""))
            assertTrue(config.contains("\"pinnedPeerCertSha256\":\"" + "a".repeat(64) + "\""))
            assertFalse(config.contains("realitySettings"))
        }
        val rules = XrayConfigBuilder.buildForNode(node, secret, 10808, systemTun = true, proxyDomains = listOf("example.org"))
        assertTrue(rules.contains("freedom") && rules.contains("hysteriaSettings"))
        assertTrue(rules.contains("pilot-dns") && rules.contains("dialerProxy"))
    }

    @Test fun legacyHyPasswordAndDefaults() {
        val parsed = (NodeUriParser.parse("hysteria2://secret@[2001:db8::1]/") as UriParseResult.Success).node
        assertEquals(443, parsed.port)
        val config = XrayConfigBuilder.buildForNode(vlessRealityNode().copy(protocol = parsed.protocol), "a:b", 10808)
        assertTrue(config.contains("\"auth\":\"a:b\""))
        assertFalse(config.contains("finalmask"))
        assertEquals(listOf("abc","",""), HyOptions.unpack("hy2-v1-test", HyOptions.pack("abc","","")))
    }

    @Test fun invalidHyOptionsFailClosed() {
        for (param in listOf("insecure=1", "obfs=salamander", "mport=65536", "pinSHA256=abcd")) {
            assertTrue(NodeUriParser.parse("hy2://p@example.org:443?$param") is UriParseResult.Failure)
        }
    }

    @Test
    fun `生成的JSON括号配平`() {
        val json = XrayConfigBuilder.buildForNode(vlessRealityNode(), "uuid", 10808)
        val open = json.count { it == '{' }
        val close = json.count { it == '}' }
        assertEquals("花括号应成对", open, close)

        val openBracket = json.count { it == '[' }
        val closeBracket = json.count { it == ']' }
        assertEquals("方括号应成对", openBracket, closeBracket)
    }

    @Test
    fun `特殊字符正确转义`() {
        // WS 传输才会渲染 path，故必须先切换到 WS
        val node = vlessRealityNode().copy(
            transport = NodeTransport.WS,
            wsPath = "/path\"with\\quote"
        )
        val json = XrayConfigBuilder.buildForNode(node, "uuid", 10808)
        assertTrue("引号应被转义", json.contains("\\\""))
        assertTrue("反斜杠应被转义", json.contains("\\\\"))
    }

    @Test
    fun `不同端口生成正确`() {
        val json = XrayConfigBuilder.buildForNode(
            node = vlessRealityNode().copy(port = 20843),
            credential = "uuid",
            localSocksPort = 10809
        )
        assertTrue(json.contains("\"port\":20843"))
        assertTrue(json.contains("\"port\":10809"))
    }

    @Test fun tunPreservesEmptyFlow() {
        val json = XrayConfigBuilder.buildForNode(vlessRealityNode().copy(vlessFlow = ""), "fixture", 10808, systemTun = true)
        assertTrue(json.contains("\"protocol\":\"tun\""))
        assertFalse(json.contains("socks-in"))
        assertTrue(json.contains("\"flow\":\"\""))
    }
}
