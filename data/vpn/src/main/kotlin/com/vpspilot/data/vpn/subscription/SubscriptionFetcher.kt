@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package com.vpspilot.data.vpn.subscription

import com.vpspilot.data.vpn.imports.NodeUriParser
import com.vpspilot.data.vpn.imports.ParsedNodeUri

/**
 * 订阅更新结果。
 */
sealed interface SubscriptionFetchResult {
    data class Success(
        val nodes: List<ParsedNodeUri>,
        val failedLines: List<String>,
        /** 响应大小（字节） */
        val responseBytes: Int
    ) : SubscriptionFetchResult

    data class Failure(val reason: String) : SubscriptionFetchResult
}

/**
 * 订阅拉取器。
 *
 * 安全约束（需求）：
 * - **只接受文本 / base64 内容**，不执行任何内容
 * - 限制响应体积（防超大响应打爆内存）
 * - 限制重定向次数
 * - 超时控制
 * - **订阅 URL 本身含订阅凭据，必须存 Keystore，不落明文**
 */
class SubscriptionFetcher(
    private val http: HttpTextFetcher = OkHttpTextFetcher()
) {

    companion object {
        /** 订阅响应体积上限：4 MB */
        const val MAX_BYTES = 4 * 1024 * 1024

        /**
         * 支持把 base64 编码的订阅内容解出来。
         * 大多数机场返回 base64，也有直接返回明文的。
         */
        fun maybeDecodeBase64(text: String): String {
            val trimmed = text.trim()
            if (trimmed.contains("://")) return trimmed   // 已是明文 URI
            return runCatching {
                val cleaned = trimmed.filterNot { it.isWhitespace() }
                val decoded = kotlin.io.encoding.Base64.Default.decode(cleaned)
                String(decoded, Charsets.UTF_8)
            }.getOrDefault(trimmed)
        }
    }

    /**
     * 拉取并解析订阅内容。
     *
     * @param url 订阅地址（含凭据，调用方负责不落日志）
     */
    suspend fun fetch(url: String): SubscriptionFetchResult {
        if (url.isBlank()) return SubscriptionFetchResult.Failure("订阅地址为空")
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return SubscriptionFetchResult.Failure("订阅地址必须是 http(s) 开头")
        }

        val body = when (val r = http.getText(url, MAX_BYTES)) {
            is HttpTextFetcher.Result.Ok -> r.body
            is HttpTextFetcher.Result.Fail -> return SubscriptionFetchResult.Failure(r.reason)
        }

        if (body.isBlank()) return SubscriptionFetchResult.Failure("订阅内容为空")

        val decoded = maybeDecodeBase64(body)
        val (ok, failures) = NodeUriParser.parseAll(decoded)

        if (ok.isEmpty()) {
            return SubscriptionFetchResult.Failure(
                if (failures.isEmpty()) "订阅中没有可识别的节点"
                else "全部解析失败（共 ${failures.size} 条）"
            )
        }

        return SubscriptionFetchResult.Success(
            nodes = ok,
            failedLines = failures.map { it.reason },
            responseBytes = body.length
        )
    }
}
