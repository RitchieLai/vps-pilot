package com.vpspilot.data.vpn.config

import com.vpspilot.core.model.NodeProtocol
import com.vpspilot.core.model.NodeSecurity
import com.vpspilot.core.model.NodeTransport
import com.vpspilot.core.model.ProxyNode
import com.vpspilot.data.vpn.imports.HyOptions

/**
 * Xray 配置文件生成器。
 *
 * 将 [ProxyNode] 转换为 Xray-core 可加载的 JSON 配置。
 *
 * 设计要点：
 * - 输出为纯 JSON 字符串，不依赖任何序列化框架，便于单元测试
 * - 生成的配置用于「测速」和「代理」两种场景，通过参数区分
 * - 所有字段名严格遵循 Xray-core 官方配置规范
 *
 * 注意：本类只处理 Xray 支持的协议（VLESS / Trojan / Shadowsocks / TUIC）。
 * HY2 使用 Xray 原生 Hysteria 2 传输。
 */
object XrayConfigBuilder {
    // Only these services opt into local A/AAAA lookup. All other queries retain
    // Android's original wire format and DNS destination via the VPN outbound.
    private val domestic = listOf(
        "qq.com", "wechat.com", "weixin.com", "qpic.cn",
        "qlogo.cn", "tenpay.com", "wechatpay.cn", "taobao.com",
        "alipay.com", "jd.com", "meituan.com", "douyin.com",
        "bilibili.com", "servicewechat.com", "gtimg.com", "myqcloud.com",
        "tencent.com", "qqmail.com", "alicdn.com", "tmall.com",
        "amap.com", "autonavi.com", "jdcloud.com", "360buyimg.com",
        "dianping.com", "meituan.net", "baidu.com", "bdstatic.com",
        "hdslb.com", "bilivideo.com", "douyincdn.com", "snssdk.com",
        "xiaohongshu.com", "xhscdn.com", "pinduoduo.com", "yangkeduo.com",
        "netease.com", "163.com", "126.com",
    )
    private val aiServices = listOf(
        "chatgpt.com", "openai.com", "oaistatic.com", "oaiusercontent.com",
        "oaistatsig.com", "cdn.openaimerge.com", "challenges.cloudflare.com",
        "google.com", "googleapis.com", "gstatic.com", "googleusercontent.com"
    )
    private fun domainRules(names: List<String>) = names.joinToString(",") { "\"domain:$it\"" }


    /**
     * 生成用于「单个节点延迟测速」的配置。
     *
     * 结构：本地 SOCKS 入站 → outbound 指向目标节点。
     * 这样可通过 [libv2ray.CoreController.measureDelay] 或
     * 本地 SOCKS 端口测速。
     *
     * @param node 目标节点
     * @param credential 已解密的凭据（UUID 或密码），由调用方从 Keystore 取得
     * @param localSocksPort 本地 SOCKS5 监听端口
     * @param logLevel 日志级别
     * @return Xray JSON 配置字符串
     */
    fun buildForNode(
        node: ProxyNode,
        credential: String,
        localSocksPort: Int,
        logLevel: String = "warning",
        systemTun: Boolean = false,
        proxyDomains: List<String>? = null,
        exitQueryPort: Int? = null,
        splitDns: Boolean = true,
        playUids: Set<Int> = emptySet(),
        tcpCompat: Boolean = false
    ): String {
        return buildString {
            append("{")
            append("\"log\":{\"loglevel\":\"").append(logLevel).append("\"},")

            if (systemTun) append(""""stats":{},"policy":{"system":{"statsOutboundUplink":true,"statsOutboundDownlink":true}},""")
            // One fixed HTTPS destination only. No general-purpose local proxy.
            val exitInbound = exitQueryPort?.let { port ->
                require(systemTun && port in 1024..65535)
                """,{"tag":"pilot-exit","listen":"127.0.0.1","port":$port,"protocol":"tunnel","settings":{"rewriteAddress":"ipwho.is","rewritePort":443,"allowedNetwork":"tcp"}}"""
            }.orEmpty()
            val compat = tcpCompat && systemTun
            val google = listOf("google.com", "googleapis.com", "googleusercontent.com",
                "gvt1.com", "gvt2.com", "gvt3.com", "ggpht.com", "gstatic.com",
                "youtube.com", "googlevideo.com", "ytimg.com", "youtubei.googleapis.com")
            val quicRule = """{"type":"field","inboundTag":["pilot-tun"],"network":"udp","port":"443","domain":[${domainRules(google)}],"outboundTag":"google-quic-off"}"""
            val dnsRule = """{"type":"field","inboundTag":["pilot-tun"],"ip":["1.1.1.1","8.8.8.8"],"network":"tcp,udp","port":"53","outboundTag":"pilot-dns"}"""
            if (proxyDomains != null) {
                require(systemTun && proxyDomains.isNotEmpty())
                val safe = Regex("[a-z0-9.-]+")
                require(proxyDomains.all { safe.matches(it) })
                val domains = domainRules((proxyDomains + aiServices + google).distinct())
                if (splitDns) append(""""dns":{"servers":["localhost"]},""")
                append(""""inbounds":[{"tag":"pilot-tun","port":0,"protocol":"tun","settings":{"name":"vpspilot","mtu":1400},"sniffing":{"enabled":true,"routeOnly":false,"destOverride":["http","tls","quic"],"domainsExcluded":[${domainRules(domestic)}]}}$exitInbound],""")
                append(""""routing":{"domainStrategy":"AsIs","rules":[""")
                if (exitQueryPort != null) append("""{"type":"field","inboundTag":["pilot-exit"],"outboundTag":"proxy"},""")
                if (compat) append("$quicRule,")
                if (splitDns || compat) {
                    // Match only Android VPN DNS endpoints; upstream requests cannot loop back.
                    append("$dnsRule,")
                } else {
                    append("""{"type":"field","ip":["1.1.1.1","8.8.8.8"],"port":"53","outboundTag":"proxy"},""")
                }
                append("""{"type":"field","ip":["1.1.1.1","8.8.8.8"],"port":"853","outboundTag":"proxy"},""")
                append("""{"type":"field","domain":[$domains],"outboundTag":"proxy"}""")
                val owners = playUids.filter { it >= 10000 }.sorted().joinToString(",") { "\"$it\"" }
                if (owners.isNotEmpty()) {
                    append(""",{"type":"field","inboundTag":["pilot-tun"],"network":"tcp,udp","port":"443,5228-5230","ip":["0.0.0.0/0","::/0"],"process":[$owners],"outboundTag":"proxy"}""")
                }
                append("]},")
            } else if (compat) {
                append(""""inbounds":[{"tag":"pilot-tun","port":0,"protocol":"tun","settings":{"name":"vpspilot","mtu":1400},"sniffing":{"enabled":true,"routeOnly":true,"destOverride":["quic"]}}$exitInbound],""")
                append(""""routing":{"domainStrategy":"AsIs","rules":[$dnsRule,$quicRule]},""")
            } else if (systemTun) {
                append(""" "inbounds":[{"port":0,"protocol":"tun","settings":{"name":"vpspilot","mtu":1400}}$exitInbound],""".trimStart())
            } else {
            // 本地 SOCKS 入站
            append("\"inbounds\":[{")
            append("\"tag\":\"socks-in\",")
            append("\"port\":").append(localSocksPort).append(",")
            append("\"listen\":\"127.0.0.1\",")
            append("\"protocol\":\"socks\",")
            append("\"settings\":{\"auth\":\"noauth\",\"udp\":true}")
            append("}],")

            }
            // 出站：目标节点
            append("\"outbounds\":[")
            // Xray uses the first outbound for unmatched traffic.
            if (proxyDomains != null) append("""{"tag":"direct","protocol":"freedom","settings":{}},""")
            append(if (node.protocol == NodeProtocol.HYSTERIA2) hysteria(node, credential) else buildOutbound(node, credential))
            if (compat) append(""",{"tag":"google-quic-off","protocol":"blackhole","settings":{}}""")
            if (proxyDomains != null && splitDns || compat) {
                val rewrite = if (compat) """"rewriteNetwork":"tcp",""" else ""
                // "direct" here means forwarding the DNS packet unmodified. dialerProxy
                // forces that forward through the node, not through the direct outbound.
                append(""",{"tag":"pilot-dns","protocol":"dns","streamSettings":{"sockopt":{"dialerProxy":"proxy"}},"settings":{${rewrite}"rules":[""")
                if (proxyDomains != null && splitDns) append("""{"action":"hijack","qType":"1,28","domain":[${domainRules(domestic)}]},""")
                append("""{"action":"direct"}]}}""")
            }
            append("]")
            append("}")
        }
    }

    /**
     * 生成 outbound 片段。
     */
    private fun hysteria(node: ProxyNode, secret: String): String = buildString {
        val (password, obfs, pin) = HyOptions.unpack(node.credentialAlias, secret)
        require(password.isNotBlank() && HyOptions.validPin(pin) && node.port in 1..65535)
        val host = node.server.removeSurrounding("[", "]")
        val sni = node.sni?.takeIf { it.isNotBlank() } ?: host
        append("""{"tag":"proxy","protocol":"hysteria","settings":{"version":2,"address":"${escape(host)}","port":${node.port}},"streamSettings":{""")
        append(""""network":"hysteria","security":"tls","tlsSettings":{"serverName":"${escape(sni)}","alpn":["h3"]""")
        if (pin.isNotEmpty()) append(""","pinnedPeerCertSha256":"$pin"""")
        append("""},"hysteriaSettings":{"version":2,"auth":"${escape(password)}"}""")
        val masks = mutableListOf<String>()
        node.portHopping?.takeIf { it.isNotBlank() }?.let {
            require(HyOptions.validPorts(it))
            masks += """{"type":"udphop","settings":{"mode":"intervalRemote","remotePorts":"$it","interval":30}}"""
        }
        if (obfs.isNotEmpty()) masks += """{"type":"salamander","settings":{"password":"${escape(obfs)}"}}"""
        if (masks.isNotEmpty()) append(""","finalmask":{"udp":[${masks.joinToString(",")}]}""")
        append("}}")
    }

    private fun buildOutbound(node: ProxyNode, credential: String): String = buildString {
        append("{\"tag\":\"proxy\",")
        append("\"protocol\":\"").append(protocolName(node.protocol)).append("\",")

        // 服务器地址 + 端口
        val address = if (node.server.contains(":") && !node.server.startsWith("[")) {
            // IPv6 需要方括号
            "[${node.server}]"
        } else node.server
        append("\"settings\":")
        append(buildSettings(node, credential, address))
        append(",")

        append("\"streamSettings\":")
        append(buildStreamSettings(node))
        append("}")
    }

    private fun protocolName(p: NodeProtocol): String = when (p) {
        NodeProtocol.VLESS -> "vless"
        NodeProtocol.TROJAN -> "trojan"
        NodeProtocol.SHADOWSOCKS -> "shadowsocks"
        NodeProtocol.TUIC -> "tuic"
        NodeProtocol.HYSTERIA2 -> error("HY2 使用独立出站生成器")
    }

    private fun buildSettings(node: ProxyNode, credential: String, address: String): String =
        when (node.protocol) {
            NodeProtocol.VLESS -> buildString {
                append("{\"vnext\":[{")
                append("\"address\":\"").append(address).append("\",")
                append("\"port\":").append(node.port).append(",")
                append("\"users\":[{")
                append("\"id\":\"").append(credential).append("\",")
                // VLESS 在 REALITY/TLS + TCP 下使用 xtls-rprx-vision
                append("\"encryption\":\"none\",")
                append("\"flow\":\"").append(vlessFlow(node)).append("\"")
                append("}]}]}")
            }

            NodeProtocol.TROJAN -> buildString {
                append("{\"servers\":[{")
                append("\"address\":\"").append(address).append("\",")
                append("\"port\":").append(node.port).append(",")
                append("\"password\":\"").append(credential).append("\"")
                append("}]}")
            }

            NodeProtocol.SHADOWSOCKS -> buildString {
                // 凭据格式要求为 "method:password"
                append("{\"servers\":[{")
                append("\"address\":\"").append(address).append("\",")
                append("\"port\":").append(node.port).append(",")
                append("\"method\":\"aes-256-gcm\",")
                append("\"password\":\"").append(credential).append("\"")
                append("}]}")
            }

            NodeProtocol.TUIC -> "{}"   // 预留

            NodeProtocol.HYSTERIA2 -> error("HY2 使用独立出站生成器")
        }

    /**
     * VLESS flow 判定。
     *
     * xtls-rprx-vision 仅在 REALITY 或 TLS + TCP/RAW 传输下有效；
     * WS / gRPC 下必须为空。
     */
    private fun vlessFlow(node: ProxyNode): String {
        val isTlsLike = node.security == NodeSecurity.TLS || node.security == NodeSecurity.REALITY
        val isRawTcp = node.transport == NodeTransport.TCP
        if (!isTlsLike || !isRawTcp) return ""
        val flow = node.vlessFlow ?: "xtls-rprx-vision"
        require(flow in setOf("", "xtls-rprx-vision", "xtls-rprx-vision-udp443"))
        return flow
    }

    /**
     * 生成 streamSettings 片段（传输层 + 安全层）。
     */
    private fun buildStreamSettings(node: ProxyNode): String = buildString {
        append("{")

        // 传输层
        append("\"network\":\"").append(networkName(node.transport)).append("\"")

        when (node.transport) {
            NodeTransport.TCP -> { /* 无需额外配置 */ }

            NodeTransport.WS -> {
                append(",\"wsSettings\":{")
                append("\"path\":\"").append(escape(node.wsPath ?: "/")).append("\"")
                node.wsHost?.let {
                    append(",\"headers\":{\"Host\":\"").append(escape(it)).append("\"}")
                }
                append("}")
            }

            NodeTransport.GRPC -> {
                append(",\"grpcSettings\":{")
                append("\"serviceName\":\"").append(escape(node.grpcServiceName ?: "")).append("\"")
                append("}")
            }
        }

        // 安全层
        when (node.security) {
            NodeSecurity.NONE -> append(",\"security\":\"none\"")

            NodeSecurity.TLS -> {
                append(",\"security\":\"tls\",")
                append("\"tlsSettings\":{")
                append("\"serverName\":\"").append(escape(node.sni ?: node.server)).append("\",")
                append("\"allowInsecure\":").append(node.allowInsecure)
                append("}")
            }

            NodeSecurity.REALITY -> {
                append(",\"security\":\"reality\",")
                append("\"realitySettings\":{")
                append("\"serverName\":\"").append(escape(node.sni ?: "")).append("\",")
                append("\"fingerprint\":\"").append(escape(node.realityFingerprint)).append("\",")
                append("\"publicKey\":\"").append(escape(node.realityPublicKey ?: "")).append("\",")
                append("\"shortId\":\"").append(escape(node.realityShortId ?: "")).append("\",")
                append("\"spiderX\":\"/\"")
                append("}")
            }
        }

        append("}")
    }

    private fun networkName(t: NodeTransport): String = when (t) {
        NodeTransport.TCP -> "tcp"
        NodeTransport.WS -> "ws"
        NodeTransport.GRPC -> "grpc"
    }

    /**
     * JSON 字符串转义。
     */
    private fun escape(s: String): String = buildString {
        for (c in s) {
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (c.code < 0x20) {
                    append("\\u").append(c.code.toString(16).padStart(4, '0'))
                } else {
                    append(c)
                }
            }
        }
    }
}
