package com.vpspilot.core.ui.util

/**
 * 隐私模式下的地址脱敏。
 *
 * 需求：开启隐私模式后，界面上的 IP / 节点地址末段隐藏。
 *
 * 规则：
 * - IPv4：`192.0.2.138` → `192.0.2.***`
 * - 域名：`sub.example.com` → `sub.***.com`（保留第一段与顶级域）
 * - IPv6：`2001:db8::1` → `2001:db8:***`
 * - 空串原样返回
 *
 * 注意：**只用于显示**（不改动数据本身）。
 */
object IpMasking {

    /**
     * 脱敏一个地址。
     *
     * @param privacyMode 为 false 时原样返回
     */
    fun mask(address: String, privacyMode: Boolean): String {
        if (!privacyMode) return address
        val s = address.trim()
        if (s.isEmpty()) return s

        // IPv6（含多个冒号）
        if (s.count { it == ':' } >= 2) {
            val parts = s.split("::")
            if (parts.size == 2) {
                return "${parts[0]}::***"
            }
            val segments = s.split(':')
            return if (segments.size >= 2) {
                segments.dropLast(1).joinToString(":") + ":***"
            } else "***"
        }

        // IPv4（4 段纯数字）
        val ipv4 = s.split('.')
        if (ipv4.size == 4 && ipv4.all { it.toIntOrNull() != null }) {
            return "${ipv4[0]}.${ipv4[1]}.${ipv4[2]}.***"
        }

        // 域名
        val labels = s.split('.')
        if (labels.size >= 2) {
            val tld = labels.last()
            return if (labels.size == 2) {
                "***.$tld"
            } else {
                "${labels.first()}.***.$tld"
            }
        }

        // 其他：直接打码
        return "***"
    }

    /**
     * 脱敏 `host:port` 形式。
     */
    fun maskHostPort(hostPort: String, privacyMode: Boolean): String {
        if (!privacyMode) return hostPort
        val idx = hostPort.lastIndexOf(':')
        if (idx <= 0) return mask(hostPort, true)
        val host = hostPort.substring(0, idx)
        val port = hostPort.substring(idx + 1)
        return "${mask(host, true)}:$port"
    }
}
