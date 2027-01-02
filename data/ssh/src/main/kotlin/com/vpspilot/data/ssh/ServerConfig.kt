package com.vpspilot.data.ssh

import com.vpspilot.core.model.ServerListItem

fun ServerListItem.sshConfig(secret: String): SshConnectionConfig {
    val auth = when (authType) {
        "PASSWORD" -> SshAuthMethod.Password(secret)
        "PRIVATE_KEY" -> {
            val end = Regex("-----END [A-Z0-9 ]*PRIVATE KEY-----").find(secret)
                ?: error(com.vpspilot.core.model.uiText("无法读取 PEM 私钥", "Cannot read PEM private key"))
            val boundary = end.range.last + 1
            val pass = secret.substring(boundary).trimStart('\n', '\r').ifEmpty { null }
            SshAuthMethod.PrivateKey(secret.take(boundary) + "\n", pass)
        }
        else -> error(com.vpspilot.core.model.uiText("未知认证类型", "Unknown authentication method"))
    }
    return SshConnectionConfig(host, port, username, auth,
        expectedHostKeyFingerprint = pinnedFingerprint?.takeIf { it.isNotBlank() }?.let { com.vpspilot.core.model.HostFingerprint.hex(it) })
}
