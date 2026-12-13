package com.vpspilot.core.model

/**
 * 代理节点协议类型。
 *
 * 当前实现：VLESS 系列 + Hysteria2。
 * 预留 TROJAN / SHADOWSOCKS / TUIC 供后续扩展。
 */
enum class NodeProtocol(val displayName: String) {
    VLESS("VLESS"),
    HYSTERIA2("Hysteria2"),

    // 预留：内核支持但本应用暂未开放 UI
    TROJAN("Trojan"),
    SHADOWSOCKS("Shadowsocks"),
    TUIC("TUIC");

    val isImplemented: Boolean
        get() = this == VLESS || this == HYSTERIA2
}

/** 传输层类型 */
enum class NodeTransport {
    /** 原始 TCP */
    TCP,
    /** WebSocket */
    WS,
    /** gRPC */
    GRPC
}

/** TLS 安全类型 */
enum class NodeSecurity {
    /** 无 TLS */
    NONE,
    /** 标准 TLS */
    TLS,
    /** REALITY */
    REALITY
}

/**
 * 一个代理节点的完整配置。
 *
 * 安全约束：
 * - UUID / 密码等凭据**不存于此模型**，只保存 [credentialAlias] 指向 Keystore
 * - REALITY 公钥（publicKey）与 shortId 属公开信息，可直接持有
 */
data class ProxyNode(
    val id: Long = 0L,
    val name: String,
    val protocol: NodeProtocol,
    val server: String,
    val port: Int,

    /** Keystore 别名；凭据本体在 Keystore 内 */
    val credentialAlias: String,

    val security: NodeSecurity = NodeSecurity.NONE,
    val transport: NodeTransport = NodeTransport.TCP,

    /** TLS SNI / REALITY 的目标域名 */
    val sni: String? = null,

    /** REALITY 公钥（X25519, base64url）；公开信息 */
    val realityPublicKey: String? = null,

    /** REALITY shortId（hex） */
    val realityShortId: String? = null,

    /** REALITY fingerprint，默认 chrome */
    val realityFingerprint: String = "chrome",

    /** WebSocket 路径 */
    val wsPath: String? = null,

    /** WebSocket Host 头 */
    val wsHost: String? = null,

    /** gRPC 服务名 */
    val grpcServiceName: String? = null,

    /** 是否跳过证书校验（自签证书场景，仅限用户自有服务器） */
    val allowInsecure: Boolean = false,

    /** Hysteria2 端口跳跃区间，如 "20000-20100"；null 表示单端口 */
    val portHopping: String? = null,

    /** Hysteria2 上行带宽（Mbps），0 表示由客户端自动探测 */
    val upMbps: Int = 0,

    /** Hysteria2 下行带宽（Mbps） */
    val downMbps: Int = 0,

    val groupId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    /**
     * 生成用于分享/显示的地址摘要，可隐藏服务器地址。
     */
    fun displayEndpoint(mask: Boolean = false): String {
        val host = if (mask) {
            val parts = server.split(".")
            if (parts.size == 4) "${parts[0]}.***.***.${parts[3]}" else "***"
        } else server
        val portText = portHopping?.let { "$port (跳跃 $it)" } ?: port.toString()
        return "$host:$portText"
    }

    /**
     * 该节点依赖的内核能力是否可用。
     * Hysteria2 需要 sing-box；Xray 内核不支持。
     */
    val requiresSingBox: Boolean
        get() = protocol == NodeProtocol.HYSTERIA2
}

/** VPN 连接状态 */
sealed interface VpnState {
    /** 未连接 */
    data object Disconnected : VpnState

    /** 正在连接 */
    data class Connecting(val nodeId: Long, val nodeName: String) : VpnState

    /** 已连接 */
    data class Connected(
        val nodeId: Long,
        val nodeName: String,
        val connectedSince: Long
    ) : VpnState

    /** 发生错误 */
    data class Error(val message: String, val cause: Throwable? = null) : VpnState
}
