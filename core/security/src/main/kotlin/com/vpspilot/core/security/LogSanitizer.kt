package com.vpspilot.core.security

/**
 * 日志脱敏器。
 *
 * 用于在写日志前移除敏感信息，满足安全要求第 3 条
 * "不允许在日志、崩溃报告中输出敏感信息"。
 *
 * 纯 Kotlin 实现，可单元测试。
 */
object LogSanitizer {

    private const val MASK = "***REDACTED***"

    /**
     * UUID 格式：8-4-4-4-12 位十六进制。
     * 常见于 VLESS UUID、节点 ID 等。
     */
    private val UUID_REGEX = Regex(
        "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"
    )

    /**
     * 代理协议 URI。整条替换，避免暴露地址与凭据。
     */
    private val PROXY_URI_REGEX = Regex(
        "(vless|vmess|trojan|ss|ssr|hysteria2?|hy2|tuic)://[^\\s\"']+",
        RegexOption.IGNORE_CASE
    )

    /**
     * PEM 私钥块（RSA / EC / OPENSSH / DSA）。
     */
    private val PEM_KEY_REGEX = Regex(
        "-----BEGIN [A-Z ]*PRIVATE KEY-----[\\s\\S]*?-----END [A-Z ]*PRIVATE KEY-----"
    )

    /**
     * key=value 或 key: value 形式的凭据字段。
     * 匹配 password / passwd / token / secret / key / auth 等键名。
     *
     * 键名两侧允许引号包围（兼容 JSON / YAML 写法），例如：
     *   password=xxx
     *   passwd: xxx
     *   "password": "xxx"
     *   'token': 'xxx'
     */
    private val KV_SECRET_REGEX = Regex(
        "(?i)([\"']?(?:password|passwd|pwd|secret|token|api[_-]?key|private[_-]?key|passphrase)[\"']?\\s*[=:]\\s*)" +
            "(\"[^\"]*\"|'[^']*'|[^\\s,;&}\\]]+)"
    )

    /**
     * Bearer token（Authorization 头）。
     */
    private val BEARER_REGEX = Regex("(?i)bearer\\s+[A-Za-z0-9\\-._~+/]+=*")

    /**
     * REALITY shortId（16 位十六进制，常出现在配置中）。
     * 虽非严格机密，但与节点绑定，一并脱敏更稳妥。
     */
    private val SHORT_ID_REGEX = Regex("(?i)short_?id[\"'\\s:=]+([0-9a-f]{16}|[0-9a-f]{2})")

    /**
     * 对文本执行全部脱敏规则。
     *
     * @param input 原始文本
     * @return 脱敏后文本；输入为 null 时返回空串
     */
    fun sanitize(input: String?): String {
        if (input.isNullOrEmpty()) return ""

        var result = input

        // 顺序重要：先处理结构化的（PEM、URI），再处理通用模式
        result = PEM_KEY_REGEX.replace(result, "-----BEGIN PRIVATE KEY----- $MASK -----END PRIVATE KEY-----")
        result = PROXY_URI_REGEX.replace(result, "$MASK://")
        result = BEARER_REGEX.replace(result, "Bearer $MASK")
        result = KV_SECRET_REGEX.replace(result) { match ->
            // group(1) 为键名与分隔符，整体保留；group(2) 为值，替换掉
            val keyPart = match.groupValues[1]
            "$keyPart\"$MASK\""
        }
        result = SHORT_ID_REGEX.replace(result) { match ->
            "short_id=$MASK"
        }
        result = UUID_REGEX.replace(result, MASK)

        return result
    }

    /**
     * 脱敏 IP 地址（保留段结构便于排查，隐藏具体数字）。
     *
     * 例：192.0.2.138 → 192.***.***.138
     *
     * @param preserveFirst 保留前几段
     * @param preserveLast 保留后几段
     */
    fun maskIp(ip: String, preserveFirst: Int = 1, preserveLast: Int = 1): String {
        // IPv4
        val v4 = ip.split(".")
        if (v4.size == 4 && v4.all { it.toIntOrNull() in 0..255 }) {
            return v4.mapIndexed { index, seg ->
                if (index < preserveFirst || index >= 4 - preserveLast) seg else "***"
            }.joinToString(".")
        }

        // IPv6：保留首尾分组
        if (ip.contains(":")) {
            val groups = ip.split(":")
            if (groups.size >= 3) {
                return groups.mapIndexed { index, g ->
                    if (index < preserveFirst || index >= groups.size - preserveLast) g else "***"
                }.joinToString(":")
            }
        }

        return "***"
    }

    /**
     * 判断文本中是否仍存在未脱敏的敏感内容。
     * 用于单元测试与调试断言。
     */
    fun containsSensitive(text: String): Boolean {
        return UUID_REGEX.containsMatchIn(text) ||
            PROXY_URI_REGEX.containsMatchIn(text) ||
            PEM_KEY_REGEX.containsMatchIn(text) ||
            BEARER_REGEX.containsMatchIn(text)
    }
}
