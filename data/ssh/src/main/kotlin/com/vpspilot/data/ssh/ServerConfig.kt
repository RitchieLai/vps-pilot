package com.vpspilot.data.ssh

import com.vpspilot.core.model.ServerListItem

fun ServerListItem.sshConfig(secret: String): SshConnectionConfig {
    val auth = when (authType) {
        "PASSWORD" -> SshAuthMethod.Password(secret)
        "PRIVATE_KEY" -> {
            val end = Regex("-----END [A-Z0-9 ]*PRIVATE KEY-----").find(secret)
                ?: error("无法读取 PEM 私钥")
            val boundary = end.range.last + 1
            val pass = secret.substring(boundary).trimStart('\n', '\r').ifEmpty { null }
            SshAuthMethod.PrivateKey(secret.take(boundary) + "\n", pass)
        }
        else -> error("未知认证类型")
    }
    return SshConnectionConfig(host, port, username, auth,
        expectedHostKeyFingerprint = pinnedFingerprint?.takeIf { it.isNotBlank() }?.let { com.vpspilot.core.model.HostFingerprint.hex(it) })
}
