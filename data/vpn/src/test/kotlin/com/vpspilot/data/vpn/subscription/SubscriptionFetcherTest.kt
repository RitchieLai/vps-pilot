@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package com.vpspilot.data.vpn.subscription

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SubscriptionFetcher 的 base64 解码逻辑测试。
 */
class SubscriptionFetcherTest {

    @Test
    fun `明文 URI 原样返回`() {
        val text = "vless://uuid@example.com:443?type=tcp#A"
        assertEquals(text, SubscriptionFetcher.maybeDecodeBase64(text))
    }

    @Test
    fun `base64 内容能解码`() {
        val plain = "vless://uuid@example.com:443?type=tcp#NodeA"
        val encoded = kotlin.io.encoding.Base64.Default.encode(plain.toByteArray())
        val decoded = SubscriptionFetcher.maybeDecodeBase64(encoded)
        assertEquals(plain, decoded)
    }

    @Test
    fun `base64 含换行也能解码`() {
        val plain = "vless://uuid@192.0.2.10:443?type=tcp#A\nvless://uuid2@192.0.2.11:443?type=tcp#B"
        val encoded = kotlin.io.encoding.Base64.Default.encode(plain.toByteArray())
        // 模拟机场常见做法：每 76 字符换行
        val wrapped = encoded.chunked(76).joinToString("\n")
        val decoded = SubscriptionFetcher.maybeDecodeBase64(wrapped)
        assertEquals(plain, decoded)
    }

    @Test
    fun `非法 base64 返回原文`() {
        val garbage = "这不是 base64 也不是 URI！"
        assertTrue(SubscriptionFetcher.maybeDecodeBase64(garbage) == garbage)
    }

    @Test
    fun `空字符串不崩溃`() {
        assertEquals("", SubscriptionFetcher.maybeDecodeBase64(""))
    }
}
