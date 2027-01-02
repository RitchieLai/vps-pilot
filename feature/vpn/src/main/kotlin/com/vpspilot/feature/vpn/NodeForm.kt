package com.vpspilot.feature.vpn

/**
 * 节点表单。
 *
 * 支持 VLESS（TCP/TLS/Reality/WS/gRPC）与 Hysteria2。
 */
data class NodeForm(
    val name: String = "",
    val protocol: NodeProtocolUi = NodeProtocolUi.VLESS,
    val server: String = "",
    val port: String = "443",
    val credential: String = "",          // UUID 或 Hysteria2 密码

    // TLS / Reality
    val security: NodeSecurityUi = NodeSecurityUi.REALITY,
    val sni: String = "",
    val realityPublicKey: String = "",
    val realityShortId: String = "",
    val realityFingerprint: String = "chrome",

    // Transport
    val transport: NodeTransportUi = NodeTransportUi.TCP,
    val wsPath: String = "/",
    val wsHost: String = "",

    val hyPorts: String = "",
    val pin: String = "",
    val salamander: String = "",
    val serviceName: String = "",
    val flow: String? = null,
    val originalEmptyShortId: Boolean = false,
    val editingId: Long? = null
) {
    val isEditing: Boolean get() = editingId != null
}

enum class NodeProtocolUi(val displayName: String) {
    VLESS("VLESS"),
    HYSTERIA2("Hysteria2")
}

enum class NodeSecurityUi {
    NONE, TLS, REALITY;
    val displayName get() = if (this == NONE) com.vpspilot.core.model.uiText("无", "None") else name
}

enum class NodeTransportUi(val displayName: String) {
    TCP("TCP"),
    WS("WebSocket"),
    GRPC("gRPC")
}

/**
 * 节点表单校验。
 */
object NodeFormValidator {

    fun validate(form: NodeForm): Map<String, String> {
        val errors = mutableMapOf<String, String>()

        if (form.name.isBlank()) errors["name"] = com.vpspilot.core.model.uiText("节点名称不能为空", "Enter a node name")
        if (form.server.isBlank()) errors["server"] = com.vpspilot.core.model.uiText("服务器地址不能为空", "Enter a server address")

        val portNum = form.port.toIntOrNull()
        if (portNum == null || portNum !in 1..65535) {
            errors["port"] = com.vpspilot.core.model.uiText("端口必须是 1-65535", "Port must be between 1 and 65535")
        }

        if (form.credential.isBlank()) {
            errors["credential"] = if (form.protocol == NodeProtocolUi.VLESS)
                com.vpspilot.core.model.uiText("UUID 不能为空", "Enter the UUID") else com.vpspilot.core.model.uiText("密码不能为空", "Enter the password")
        } else if (form.protocol == NodeProtocolUi.VLESS && !isUuid(form.credential)) {
            errors["credential"] = com.vpspilot.core.model.uiText("UUID 格式不正确", "Invalid UUID format")
        }

        // REALITY 必填项
        if (form.protocol == NodeProtocolUi.HYSTERIA2) {
            if (form.hyPorts.isNotBlank() && !com.vpspilot.data.vpn.imports.HyOptions.validPorts(form.hyPorts))
                errors["hyPorts"] = "1-65535 · 443,20000-20100"
            if (!com.vpspilot.data.vpn.imports.HyOptions.validPin(form.pin.replace(":", "")))
                errors["pin"] = "SHA-256 · 64 hex"
        } else if (form.security == NodeSecurityUi.REALITY) {
            if (form.sni.isBlank()) errors["sni"] = com.vpspilot.core.model.uiText("REALITY 需要填写 SNI", "REALITY requires an SNI")
            if (form.realityPublicKey.isBlank())
                errors["realityPublicKey"] = com.vpspilot.core.model.uiText("REALITY 需要公钥", "REALITY requires a public key")
            if (!(form.isEditing && form.originalEmptyShortId && form.realityShortId.isEmpty()) &&
                !Regex("(?:[0-9A-Fa-f]{2}){1,8}").matches(form.realityShortId))
                errors["realityShortId"] = com.vpspilot.core.model.uiText("请填写 1–8 字节十六进制短 ID", "Enter a 1–8 byte hexadecimal short ID")
        }

        return errors
    }

    /**
     * UUID 格式校验（8-4-4-4-12 十六进制）。
     */
    fun isUuid(s: String): Boolean =
        Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
            .matches(s.trim())
}
