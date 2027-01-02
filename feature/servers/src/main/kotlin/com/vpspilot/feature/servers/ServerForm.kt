package com.vpspilot.feature.servers

import com.vpspilot.core.model.uiText

/**
 * 服务器表单的字段与校验。
 *
 * 纯逻辑，可单元测试。
 */
data class ServerForm(
    val alias: String = "",
    val host: String = "",
    val port: String = "22",
    val username: String = "",
    val authType: AuthType = AuthType.PASSWORD,
    val password: String = "",
    val privateKey: String = "",
    val passphrase: String = "",
    val hostKeyFingerprint: String = "",
    /** 是否编辑已有条目 */
    val editingId: Long? = null,
    val originalAuth: AuthType? = null,
    val originalHost: String = ""
) {
    val reuseCredential: Boolean get() = isEditing && originalAuth == authType && host == originalHost &&
        (if (authType == AuthType.PASSWORD) password.isEmpty() else privateKey.isEmpty() && passphrase.isEmpty())
    val isEditing: Boolean get() = editingId != null
}

enum class AuthType {
    PASSWORD, PRIVATE_KEY;
    val displayName get() = if (this == PASSWORD) uiText("密码认证", "Password") else uiText("SSH Key（私钥）", "SSH private key")
}

/**
 * 表单校验错误。
 */
enum class FormField {
    ALIAS, HOST, PORT, USERNAME, PASSWORD, PRIVATE_KEY, PASSPHRASE, FINGERPRINT
}

/**
 * 服务器表单校验器。
 */
object ServerFormValidator {

    /**
     * 校验表单。
     *
     * @return 字段 → 错误信息；空 map 表示通过
     */
    fun validate(form: ServerForm): Map<FormField, String> {
        val errors = mutableMapOf<FormField, String>()

        if (form.alias.isBlank()) {
            errors[FormField.ALIAS] = uiText("名称不能为空", "Name required")
        } else if (form.alias.length > 64) {
            errors[FormField.ALIAS] = uiText("名称不能超过 64 字符", "Use up to 64 characters")
        }

        if (form.host.isBlank()) {
            errors[FormField.HOST] = uiText("主机地址不能为空", "Host required")
        } else if (form.host.contains(' ') || form.host.contains('/')) {
            errors[FormField.HOST] = uiText("只能是主机名或 IP，不要带空格或路径", "Use a hostname or IP without spaces or paths")
        }

        val portNum = form.port.toIntOrNull()
        if (portNum == null || portNum !in 1..65535) {
            errors[FormField.PORT] = uiText("端口必须是 1-65535 的数字", "Port must be 1–65535")
        }

        if (form.username.isBlank()) {
            errors[FormField.USERNAME] = uiText("用户名不能为空", "Username required")
        }

        if (!form.reuseCredential) when (form.authType) {
            AuthType.PASSWORD -> {
                if (form.password.isEmpty()) {
                    errors[FormField.PASSWORD] = uiText("密码不能为空", "Password required")
                }
            }
            AuthType.PRIVATE_KEY -> {
                if (form.privateKey.isBlank()) {
                    errors[FormField.PRIVATE_KEY] = uiText("私钥不能为空", "Private key required")
                } else if (!isPemLike(form.privateKey)) {
                    errors[FormField.PRIVATE_KEY] = uiText("请选择 OpenSSH 或 PEM 私钥，不能使用 .pub 公钥或 PPK 文件", "Select an OpenSSH or PEM private key, not .pub or PPK")
                }
            }
        }

        if (form.hostKeyFingerprint.isNotBlank() &&
            runCatching { com.vpspilot.core.model.HostFingerprint.hex(form.hostKeyFingerprint) }.isFailure) {
            errors[FormField.FINGERPRINT] = uiText("请填服务器主机密钥的 SHA256 指纹，不能填登录公钥或私钥", "Use the server host key SHA256 fingerprint, not the login key")
        }
        return errors
    }

    val PUBLIC_HINT: String get() = uiText("这是 SSH 公钥。请从最初生成密钥的设备导入配对私钥，如 id_rsa 或 id_ed25519（不带 .pub）。", "This is a public key. Import the matching private key without the .pub extension.")

    fun isPublicKey(input: String): Boolean {
        val trimmed = input.removePrefix("\uFEFF").trimStart()
        return trimmed.startsWith("ssh-rsa ") || trimmed.startsWith("ssh-ed25519 ") ||
            trimmed.startsWith("ecdsa-sha2-") || trimmed.startsWith("-----BEGIN PUBLIC KEY-----")
    }

    class PublicKeySelected : IllegalArgumentException()

    /** 私钥粗略格式检查 */
    fun isPemLike(key: String): Boolean {
        val lines = normalizeKey(key).lines()
        val header = lines.first()
        return lines.size >= 3 && header in listOf("OPENSSH PRIVATE KEY", "RSA PRIVATE KEY",
            "EC PRIVATE KEY", "PRIVATE KEY", "ENCRYPTED PRIVATE KEY").map { "-----BEGIN $it-----" } &&
            lines.last() == header.replace("BEGIN", "END") &&
            lines.subList(1, lines.lastIndex).any { it.isNotBlank() && !it.startsWith("-----") } &&
            lines.subList(1, lines.lastIndex).none { it.startsWith("-----") }
    }

    fun normalizeKey(key: String) = key.removePrefix("\uFEFF").trim().replace("\r\n", "\n").replace('\r', '\n')

        .replace("\\r\\n", "\n").replace("\\n", "\n").trim()

    fun readKey(input: java.io.InputStream): String {
        val buffer = ByteArray(65537)
        var size = 0
        while (size < buffer.size) {
            val count = input.read(buffer, size, buffer.size - size)
            if (count <= 0) break
            size += count
        }
        require(size < buffer.size)
        val key = normalizeKey(String(buffer, 0, size, Charsets.UTF_8))
        if (isPublicKey(key)) throw PublicKeySelected()
        return key.also { require(isPemLike(it)) }
    }

    /** 主机地址粗检（IPv4 或域名，不校验可解析性） */
    fun isPlausiblyHost(host: String): Boolean {
        val h = host.trim()
        if (h.isEmpty() || h.length > 253) return false
        if (h.contains(' ')) return false
        // IPv4 或主机名
        val ipv4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")
        if (ipv4.matches(h)) {
            return h.split('.').all { (it.toIntOrNull() ?: 256) in 0..255 }
        }
        return Regex("^[a-zA-Z0-9]([a-zA-Z0-9\\-.]*[a-zA-Z0-9])?$").matches(h)
    }
}
