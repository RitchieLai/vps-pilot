package com.vpspilot.data.vpn.imports

import com.vpspilot.core.model.NodeProtocol
import com.vpspilot.core.model.NodeSecurity
import com.vpspilot.core.model.NodeTransport

/**
 * 从分享链接（URI）解析出的节点。
 */
data class ParsedNodeUri(
    val name: String,
    val protocol: NodeProtocol,
    val server: String,
    val port: Int,
    val credential: String,

    val security: NodeSecurity = NodeSecurity.NONE,
    val sni: String = "",
    val realityPublicKey: String = "",
    val realityShortId: String = "",
    val realityFingerprint: String = "chrome",

    val transport: NodeTransport = NodeTransport.TCP,
    val wsPath: String = "/",
    val wsHost: String = "",

    /** 原始 URI（用于报错时定位） */
    val rawUri: String = "",
    val flow: String = "",
    val serviceName: String = "",
    val hyPorts: String? = null,
    val salamander: String = "",
    val pin: String = ""
)

/**
 * URI 解析结果。
 */
sealed interface UriParseResult {
    data class Success(val node: ParsedNodeUri) : UriParseResult
    data class Failure(val reason: String, val rawUri: String) : UriParseResult
}

/**
 * 节点分享链接解析器。
 *
 * 支持：
 * - `vless://uuid@host:port?type=tcp&security=reality&sni=...&pbk=...&sid=...#name`
 * - `hysteria2://password@host:port?sni=...&insecure=1#name`
 * - `hy2://` 是 hysteria2 的别名
 *
 * ⚠️ 需求要求：**导入前进行格式验证**，并对不支持的字段给出明确提示；
 * **禁止执行订阅内容中包含的任意脚本**（本类只做字符串解析，不执行任何东西）。
 */
object NodeUriParser {

    /**
     * 解析单个 URI。
     */
    fun parse(uri: String): UriParseResult {
        val raw = uri.trim()
        if (raw.isEmpty()) return UriParseResult.Failure(com.vpspilot.core.model.uiText("URI 为空", "Empty URI"), raw)

        val scheme = raw.substringBefore("://", missingDelimiterValue = "")
            .lowercase()
        if (scheme.isEmpty()) {
            return UriParseResult.Failure(com.vpspilot.core.model.uiText("不是有效的分享链接（缺少 scheme）", "Missing link scheme"), raw)
        }

        return when (scheme) {
            "vless" -> parseVless(raw)
            "hysteria2", "hy2" -> parseHysteria2(raw)
            else -> UriParseResult.Failure(com.vpspilot.core.model.uiText("不支持的协议：$scheme", "Unsupported protocol: $scheme"), raw)
        }
    }

    /**
     * 批量解析（订阅内容是多行文本）。
     *
     * @return 成功解析的节点 + 失败原因列表
     */
    fun parseAll(text: String): Pair<List<ParsedNodeUri>, List<UriParseResult.Failure>> {
        val ok = mutableListOf<ParsedNodeUri>()
        val failures = mutableListOf<UriParseResult.Failure>()

        text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .forEach { line ->
                when (val r = parse(line)) {
                    is UriParseResult.Success -> ok.add(r.node)
                    is UriParseResult.Failure -> failures.add(r)
                }
            }

        return ok to failures
    }

    // ── VLESS ──

    private fun parseVless(uri: String): UriParseResult {
        // vless://uuid@host:port?params#name
        val body = uri.substringAfter("://")
        val (mainPart, name) = splitFragment(body)
        val (authority, query) = splitQuery(mainPart)

        // authority = uuid@host:port
        val at = authority.lastIndexOf('@')
        if (at <= 0) {
            return UriParseResult.Failure(com.vpspilot.core.model.uiText("VLESS 链接缺少 UUID", "VLESS link is missing a UUID"), uri)
        }
        val uuid = decode(authority.substring(0, at).replace("+", "%2B"))
        val hostPort = authority.substring(at + 1).removeSuffix("/")

        val (host, port) = splitHostPort(hostPort)
            ?: return UriParseResult.Failure(com.vpspilot.core.model.uiText("无法解析主机与端口", "Invalid host or port"), uri)

        val q = parseQuery(query)

        val security = when (q["security"]?.lowercase()) {
            "tls" -> NodeSecurity.TLS
            "reality" -> NodeSecurity.REALITY
            else -> NodeSecurity.NONE
        }

        val transport = when (q["type"]?.lowercase()) {
            "ws" -> NodeTransport.WS
            "grpc" -> NodeTransport.GRPC
            else -> NodeTransport.TCP
        }

        return UriParseResult.Success(
            ParsedNodeUri(
                name = name.ifBlank { "$host:$port" },
                protocol = NodeProtocol.VLESS,
                server = host,
                port = port,
                credential = uuid,
                security = security,
                sni = q["sni"] ?: q["serverName"] ?: "",
                realityPublicKey = q["pbk"] ?: "",
                realityShortId = q["sid"] ?: "",
                realityFingerprint = q["fp"] ?: "chrome",
                transport = transport,
                wsPath = q["path"] ?: "/",
                wsHost = q["host"] ?: "",
                rawUri = uri,
                flow = q["flow"].orEmpty(),
                serviceName = q["serviceName"].orEmpty()
            )
        )
    }

    // ── Hysteria2 ──

    private fun parseHysteria2(uri: String): UriParseResult {
        val body = uri.substringAfter("://")
        val (mainPart, name) = splitFragment(body)
        val (authority, query) = splitQuery(mainPart)

        // authority = password@host:port
        val at = authority.lastIndexOf('@')
        if (at <= 0) {
            return UriParseResult.Failure(com.vpspilot.core.model.uiText("Hysteria2 链接缺少密码", "Missing Hysteria2 password"), uri)
        }
        val password = decode(authority.substring(0, at).replace("+", "%2B"))
        val endpoint = authority.substring(at + 1).removeSuffix("/")
        val q = parseQuery(query.replace("+", "%2B"))
        val explicitPort = if (endpoint.startsWith("[")) endpoint.contains("]:") else ':' in endpoint
        val host = (if (explicitPort) endpoint.substringBeforeLast(':') else endpoint).removeSurrounding("[", "]")
        val ports = if (explicitPort) endpoint.substringAfterLast(':') else "443"
        val range = q["mport"] ?: q["ports"] ?: ports
        if (host.isBlank() || host.any { it.isWhitespace() || it == '/' } || password.isBlank() ||
            !HyOptions.validPorts(ports) || !HyOptions.validPorts(range))
            return UriParseResult.Failure(com.vpspilot.core.model.uiText("HY2 主机、密码或端口范围无效", "Invalid HY2 host, password or port range"), "")
        val port = ports.substringBefore(',').substringBefore('-').toInt()
        val pin = (q["pinSHA256"] ?: q["pinsha256"] ?: q["pcs"]).orEmpty().replace(":", "")
        if (!HyOptions.validPin(pin) || (listOf("insecure","allowInsecure").any {
            q[it]?.lowercase() in listOf("1","true") } && pin.isEmpty()))
            return UriParseResult.Failure(com.vpspilot.core.model.uiText("HY2 请使用受信任证书或提供 pinSHA256（64 位十六进制）", "Use a trusted certificate or a 64-digit hexadecimal pinSHA256 for HY2"), "")
        val obfs = q["obfs"].orEmpty().lowercase()
        val secret = (q["obfs-password"] ?: q["obfsPassword"]).orEmpty()
        if (obfs !in listOf("", "salamander") || (obfs == "salamander") != secret.isNotEmpty())
            return UriParseResult.Failure(com.vpspilot.core.model.uiText("HY2 仅支持 Salamander 混淆，需同时提供混淆密码", "HY2 supports Salamander only and requires its password"), "")
        return UriParseResult.Success(ParsedNodeUri(
            name = name.ifBlank { "$host:$port" }, protocol = NodeProtocol.HYSTERIA2,
            server = host, port = port, credential = password, security = NodeSecurity.TLS,
            sni = q["sni"] ?: "", hyPorts = range.takeUnless { it == port.toString() },
            salamander = secret, pin = pin, rawUri = uri
        ))
    }

    // ── 工具 ──

    /** 拆出 #name 部分（URL 编码的） */
    private fun splitFragment(s: String): Pair<String, String> {
        val idx = s.indexOf('#')
        if (idx < 0) return s to ""
        val body = s.substring(0, idx)
        val frag = s.substring(idx + 1)
        return body to decode(frag)
    }

    /** 拆出 ?query 部分 */
    private fun splitQuery(s: String): Pair<String, String> {
        val idx = s.indexOf('?')
        if (idx < 0) return s to ""
        return s.substring(0, idx) to s.substring(idx + 1)
    }

    /**
     * 拆 host:port（支持 IPv6 的 [::1]:443 写法）。
     */
    private fun splitHostPort(s: String): Pair<String, Int>? {
        if (s.isEmpty()) return null

        // IPv6: [::1]:443
        if (s.startsWith("[")) {
            val close = s.indexOf(']')
            if (close < 0) return null
            val host = s.substring(1, close)
            val rest = s.substring(close + 1)
            val port = rest.removePrefix(":").toIntOrNull() ?: return null
            return host to port
        }

        val colon = s.lastIndexOf(':')
        if (colon < 0) return null
        val host = s.substring(0, colon)
        val port = s.substring(colon + 1).toIntOrNull() ?: return null
        if (port !in 1..65535) return null
        return host to port
    }

    /** 解析 query 参数为 map（值做 URL 解码） */
    private fun parseQuery(query: String): Map<String, String> {
        if (query.isEmpty()) return emptyMap()
        return query.split('&').mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val k = pair.substring(0, idx)
            val v = decode(pair.substring(idx + 1))
            k to v
        }.toMap()
    }

    /** URL 解码（不依赖 java.net.URLDecoder 的 + 转空格行为） */
    private fun decode(s: String): String {
        return runCatching {
            java.net.URLDecoder.decode(s, "UTF-8")
        }.getOrDefault(s)
    }
}


/** Extra secrets stay in the same encrypted credential as the password. */
object HyOptions {
    const val PREFIX = "hy2-v1-"
    fun validPin(pin: String) = pin.isEmpty() || Regex("[a-fA-F0-9]{64}").matches(pin)
    fun validPorts(value: String): Boolean {
        if (value.length !in 1..256) return false
        return value.split(',').all { part ->
            val first = part.substringBefore('-').toIntOrNull()
            val last = part.substringAfter('-').toIntOrNull()
            part.matches(Regex("[0-9]{1,5}(-[0-9]{1,5})?")) && first != null && last != null &&
                first in 1..65535 && last in first..65535
        }
    }
    fun pack(password: String, obfs: String, pin: String) = listOf(password, obfs, pin).joinToString(":") {
        java.util.Base64.getEncoder().encodeToString(it.toByteArray())
    }
    fun unpack(alias: String, secret: String): List<String> =
        if (!alias.startsWith(PREFIX)) listOf(secret, "", "")
        else secret.split(':').also { require(it.size == 3) }.map {
            String(java.util.Base64.getDecoder().decode(it), Charsets.UTF_8)
        }
}
