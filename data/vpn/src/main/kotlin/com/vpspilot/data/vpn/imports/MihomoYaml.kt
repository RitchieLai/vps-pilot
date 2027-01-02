package com.vpspilot.data.vpn.imports

import com.vpspilot.core.model.*
import kotlinx.serialization.json.JsonPrimitive

/** One complete, local-only Mihomo profile. Never persist this builder or log its contents. */
class MihomoYaml {
    private val group = "Pilot"
    private val names = mutableListOf<String>()
    private val used = mutableSetOf(group, "DIRECT", "REJECT", "REJECT-DROP", "PASS", "COMPATIBLE", "GLOBAL")
    private val out = StringBuilder("mode: rule\nallow-lan: false\nlog-level: warning\nproxies:\n")

    private fun q(value: String): String = JsonPrimitive(value).toString().replace(
        Regex("[\\u007f-\\u009f\\u2028\\u2029\\ufeff]")
    ) { "\\u" + it.value[0].code.toString(16).padStart(4, '0') }

    fun add(n: ProxyNode, secret: String) {
        require(names.size < 1000 && !n.allowInsecure)
        val host = n.server.removeSurrounding("[", "]")
        require(host.isNotBlank() && host.none { it.isWhitespace() || it in "/@?#[]" } && n.port in 1..65535)
        val base = n.name.trim().ifEmpty { n.protocol.displayName }
        var name = base
        var suffix = 2
        while (!used.add(name)) name = "$base (${suffix++})"
        names.add(name)
        fun field(key: String, value: String) {
            out.append("    ").append(key).append(": ").append(q(value)).append('\n')
        }
        out.append("  - name: ").append(q(name)).append('\n')
        field("server", host)
        out.append("    port: ").append(n.port).append('\n')
        val sni = n.sni?.takeIf { it.isNotBlank() } ?: host
        when (n.protocol) {
            NodeProtocol.VLESS -> {
                require(secret.isNotBlank())
                field("type", "vless")
                field("uuid", secret)
                field("network", n.transport.name.lowercase())
                out.append("    udp: true\n")
                val tls = n.security != NodeSecurity.NONE
                out.append("    tls: ").append(tls).append('\n')
                if (tls) {
                    field("servername", sni)
                    field("client-fingerprint", n.realityFingerprint.ifBlank { "chrome" })
                    if (n.transport == NodeTransport.TCP) {
                        val flow = n.vlessFlow ?: "xtls-rprx-vision"
                        if (flow != "" && flow != "xtls-rprx-vision") throw UnsupportedFlow()
                        if (flow.isNotEmpty()) field("flow", flow)
                    }
                }
                if (n.security == NodeSecurity.REALITY) {
                    require(!n.realityPublicKey.isNullOrBlank())
                    out.append("    reality-opts:\n")
                    field("  public-key", n.realityPublicKey.orEmpty())
                    field("  short-id", n.realityShortId.orEmpty())
                }
                when (n.transport) {
                    NodeTransport.WS -> {
                        out.append("    ws-opts:\n")
                        field("  path", n.wsPath ?: "/")
                        n.wsHost?.takeIf { it.isNotBlank() }?.let {
                            out.append("      headers:\n")
                            field("    Host", it)
                        }
                    }
                    NodeTransport.GRPC -> {
                        out.append("    grpc-opts:\n")
                        field("  grpc-service-name", n.grpcServiceName.orEmpty())
                    }
                    NodeTransport.TCP -> Unit
                }
            }
            NodeProtocol.HYSTERIA2 -> {
                val (auth, obfs, pin) = HyOptions.unpack(n.credentialAlias, secret)
                require(auth.isNotBlank() && HyOptions.validPin(pin))
                field("type", "hysteria2")
                field("password", auth)
                field("sni", sni)
                if (obfs.isNotEmpty()) {
                    field("obfs", "salamander")
                    field("obfs-password", obfs)
                }
                if (pin.isNotEmpty()) field("fingerprint", pin)
                n.portHopping?.takeIf { it.isNotBlank() }?.let {
                    require(HyOptions.validPorts(it))
                    field("ports", it)
                }
                if (n.upMbps > 0) field("up", n.upMbps.toString() + " Mbps")
                if (n.downMbps > 0) field("down", n.downMbps.toString() + " Mbps")
            }
            else -> error("Unsupported protocol")
        }
        require(out.length <= NodeLinkCodec.LIMIT)
    }

    fun profile(): String {
        require(names.isNotEmpty())
        return buildString {
            append(out)
            append("proxy-groups:\n  - name: ").append(q(group)).append("\n    type: select\n    proxies:\n")
            names.forEach { append("      - ").append(q(it)).append('\n') }
            append("rules:\n  - ").append(q("MATCH,$group")).append('\n')
        }.also { require(it.toByteArray().size <= NodeLinkCodec.LIMIT) }
    }

    class UnsupportedFlow : IllegalArgumentException()
}
