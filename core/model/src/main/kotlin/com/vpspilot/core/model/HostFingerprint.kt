package com.vpspilot.core.model

import java.util.Base64

object HostFingerprint {
    fun hex(input: String): String {
        val raw = input.trim()
        val compact = raw.replace(":", "")
        if (compact.matches(Regex("[0-9a-fA-F]{64}"))) return compact.lowercase()
        val value = raw.removePrefix("SHA256:")
        require(value.matches(Regex("[A-Za-z0-9+/]{43}=?"))) { com.vpspilot.core.model.uiText("需要服务器 SHA256 指纹", "Enter the server SHA256 fingerprint") }
        val bytes = Base64.getDecoder().decode(value)
        require(bytes.size == 32 && Base64.getEncoder().withoutPadding().encodeToString(bytes) == value.removeSuffix("="))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun display(input: String): String {
        val bytes = hex(input).chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        return "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(bytes)
    }
}
