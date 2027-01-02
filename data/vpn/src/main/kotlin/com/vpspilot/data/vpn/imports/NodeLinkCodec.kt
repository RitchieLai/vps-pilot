package com.vpspilot.data.vpn.imports

import com.vpspilot.core.model.*
import java.net.URLEncoder
import java.util.Base64

object NodeLinkCodec {
    const val LIMIT = 1024 * 1024
    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    fun normalize(text: String): String {
        require(text.length <= LIMIT)
        val raw = text.trim().removePrefix("\uFEFF").trim()
        val links = if ("://" in raw) raw else {
            val compact = raw.filterNot { it.isWhitespace() }.replace('-', '+').replace('_', '/')
            String(Base64.getDecoder().decode(compact), Charsets.UTF_8).trim()
        }
        require(links.isNotEmpty() && links.lineSequence().take(1001).count() <= 1000)
        return links
    }

    fun link(node: ProxyNode, secret: String): String {
        val host = node.server.removeSurrounding("[", "]")
        require(host.isNotBlank() && host.none { it.isWhitespace() || it in "/@?#[]" } && node.port in 1..65535)
        val endpoint = if (':' in host) "[$host]" else host
        val q = linkedMapOf<String, String>()
        node.sni?.takeIf { it.isNotBlank() }?.let { q["sni"] = it }
        val user = when (node.protocol) {
            NodeProtocol.VLESS -> {
                require(!node.allowInsecure)
                q["encryption"] = "none"
                q["security"] = node.security.name.lowercase()
                q["type"] = node.transport.name.lowercase()
                if (node.security == NodeSecurity.REALITY) {
                    q["pbk"] = node.realityPublicKey.orEmpty()
                    q["sid"] = node.realityShortId.orEmpty()
                }
                if (node.security != NodeSecurity.NONE) q["fp"] = node.realityFingerprint
                if (node.transport == NodeTransport.WS) {
                    q["path"] = node.wsPath ?: "/"
                    q["host"] = node.wsHost.orEmpty()
                }
                if (node.transport == NodeTransport.GRPC) q["serviceName"] = node.grpcServiceName.orEmpty()
                if (node.transport == NodeTransport.TCP && node.security != NodeSecurity.NONE) {
                    q["flow"] = node.vlessFlow ?: "xtls-rprx-vision"
                }
                require(secret.isNotBlank())
                "vless://" + encode(secret)
            }
            NodeProtocol.HYSTERIA2 -> {
                val (auth, obfs, pin) = HyOptions.unpack(node.credentialAlias, secret)
                require(auth.isNotBlank())
                if (obfs.isNotEmpty()) {
                    q["obfs"] = "salamander"
                    q["obfs-password"] = obfs
                }
                if (pin.isNotEmpty()) q["pinSHA256"] = pin
                node.portHopping?.takeIf { it.isNotBlank() }?.let { q["mport"] = it }
                "hysteria2://" + encode(auth)
            }
            else -> error("Unsupported protocol")
        }
        val query = q.entries.joinToString("&") { it.key + "=" + encode(it.value) }
        return "$user@$endpoint:" + node.port + (if (query.isEmpty()) "" else "?$query") + "#" + encode(node.name)
    }
}
