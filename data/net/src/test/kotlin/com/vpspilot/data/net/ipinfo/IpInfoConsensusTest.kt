package com.vpspilot.data.net.ipinfo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * IpInfoClient 的纯逻辑测试（不发起网络请求）。
 *
 * 重点验证需求要求：
 * - 不同数据源的地区结论**不强行合并**
 * - 一致性判定正确
 */
class IpInfoConsensusTest {

    private fun result(
        provider: IpInfoProvider,
        ip: String? = "192.0.2.10",
        country: String? = "JP",
        region: String? = null,
        city: String? = null,
        asn: String? = null,
        asOrg: String? = null,
        success: Boolean = true
    ) = IpProviderResult(
        provider = provider, success = success, ip = ip,
        country = country, region = region, city = city,
        asn = asn, asOrg = asOrg
    )

    @Test
    fun `各源结论一致时 consistent 为 true`() {
        val client = IpInfoClient()
        val results = listOf(
            result(IpInfoProvider.IPINFO, country = "JP"),
            result(IpInfoProvider.IFCFG, country = "JP")
        )
        val c = client.buildConsensus(results)
        assertNotNull(c)
        assertTrue(c!!.consistent)
        assertFalse(c.hasDisagreement)
    }

    @Test
    fun `各源结论不一致时 consistent 为 false 且各自保留`() {
        val client = IpInfoClient()
        val results = listOf(
            result(IpInfoProvider.IPINFO, country = "JP", city = "Tokyo"),
            result(IpInfoProvider.IFCFG, country = "US", city = "Los Angeles")
        )
        val c = client.buildConsensus(results)
        assertNotNull(c)
        assertFalse(c!!.consistent)
        assertTrue(c.hasDisagreement)

        // 需求：分别展示各自结果，不强行合并
        assertEquals(2, c.sources.size)
        assertEquals("JP", c.sources[0].country)
        assertEquals("US", c.sources[1].country)
        assertEquals("Tokyo", c.sources[0].city)
        assertEquals("Los Angeles", c.sources[1].city)
    }

    @Test
    fun `某源失败时只统计成功源`() {
        val client = IpInfoClient()
        val results = listOf(
            result(IpInfoProvider.IPINFO, country = "JP", success = true),
            result(IpInfoProvider.IFCFG, success = false, ip = null)
        )
        val c = client.buildConsensus(results)
        assertNotNull(c)
        assertEquals(1, c!!.sources.size)
        assertTrue(c.consistent)
    }

    @Test
    fun `全部失败时返回 null`() {
        val client = IpInfoClient()
        val results = listOf(
            result(IpInfoProvider.IPINFO, success = false, ip = null),
            result(IpInfoProvider.IFCFG, success = false, ip = null)
        )
        assertEquals(null, client.buildConsensus(results))
    }

    @Test
    fun `国家字段缺失时不误判为不一致`() {
        val client = IpInfoClient()
        val results = listOf(
            result(IpInfoProvider.IPINFO, country = "JP"),
            result(IpInfoProvider.IFCFG, country = null)
        )
        val c = client.buildConsensus(results)
        assertNotNull(c)
        // 只有一个非空 country → 视为一致（不因缺失而报分歧）
        assertTrue(c!!.consistent)
    }

    @Test
    fun `Consensus 保留 ip 字段`() {
        val client = IpInfoClient()
        val c = client.buildConsensus(listOf(result(IpInfoProvider.IPINFO)))
        assertEquals("192.0.2.10", c!!.ip)
    }
}
