package com.vpspilot.data.net.ipinfo

import com.vpspilot.core.model.ExitIpInfo
import com.vpspilot.core.model.ExitIpSource
import com.vpspilot.core.model.IpGeoConsensus
import com.vpspilot.core.model.IpGeoEntry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * IP 查询服务提供方。
 */
enum class IpInfoProvider(
    val id: String,
    val displayName: String,
    val endpoint: String
) {
    IPINFO("ipinfo", "ipinfo.io", "https://ipinfo.io/json"),
    IPIFY("ipify", "api.ipify.org", "https://api.ipify.org?format=json"),
    IFCFG("ifconfig", "ifconfig.co", "https://ifconfig.co/json")
}

/**
 * IP 查询结果（按数据源分别保留）。
 */
data class IpProviderResult(
    val provider: IpInfoProvider,
    val success: Boolean,
    val ip: String? = null,
    val country: String? = null,
    val region: String? = null,
    val city: String? = null,
    val asn: String? = null,
    val asOrg: String? = null,
    val isp: String? = null,
    val timezone: String? = null,
    val errorMessage: String? = null
)

/**
 * 出口 IP 查询器。
 *
 * 设计要点（需求要求）：
 * - **各数据源的结果分别保留**，不同源地区结论不一致时**不强行合并**
 * - 尽量减少外部查询并使用缓存
 * - 查询前需告知用户涉及的数据传输（由 UI 层负责提示）
 */
class IpInfoClient(
    private val proxy: java.net.Proxy? = null,
    private val timeoutSec: Long = 10
) {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(timeoutSec, TimeUnit.SECONDS)
            .readTimeout(timeoutSec, TimeUnit.SECONDS)
            .apply { if (proxy != null) proxy(proxy) }
            .build()
    }

    /** 简单内存缓存：key = provider id, value = (时间戳, 结果) */
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, IpProviderResult>>()
    private val cacheTtlMs = 5 * 60_000L   // 5 分钟

    /**
     * 查询单个数据源。
     */
    suspend fun queryOne(
        provider: IpInfoProvider,
        forceRefresh: Boolean = false
    ): IpProviderResult = withContext(Dispatchers.IO) {

        // 缓存命中（5 分钟内）
        if (!forceRefresh) {
            cache[provider.id]?.let { (at, cached) ->
                if (System.currentTimeMillis() - at < cacheTtlMs) return@withContext cached
            }
        }

        val result = try {
            val req = Request.Builder()
                .url(provider.endpoint)
                .header("User-Agent", "VPSPilot/1.0")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    IpProviderResult(provider, false, errorMessage = "HTTP ${resp.code}")
                } else {
                    parse(provider, resp.body?.string() ?: "")
                }
            }
        } catch (e: Exception) {
            IpProviderResult(provider, false, errorMessage = e.message ?: "请求失败")
        }

        cache[provider.id] = System.currentTimeMillis() to result
        result
    }

    /**
     * 查询多个数据源（用于地区一致性比对）。
     *
     * 逐个查（不并发），避免对第三方造成额外负担。
     */
    suspend fun queryMultiple(
        providers: List<IpInfoProvider> = listOf(
            IpInfoProvider.IPINFO,
            IpInfoProvider.IFCFG
        ),
        forceRefresh: Boolean = false
    ): List<IpProviderResult> = providers.map { queryOne(it, forceRefresh) }

    /**
     * 解析各数据源返回的 JSON。
     *
     * 字段名各异，逐个适配；解析失败返回 success = false。
     */
    private fun parse(provider: IpInfoProvider, body: String): IpProviderResult {
        return try {
            val j = Json.parseToJsonElement(body).jsonObject

            when (provider) {
                IpInfoProvider.IPINFO -> {
                    val org = str(j, "org") ?: ""
                    // ipinfo 的 org 形如 "AS4713 NTT Communications"
                    val asn = Regex("^AS(\\d+)").find(org)?.groupValues?.getOrNull(0)
                    val asOrg = org.removePrefix(asn ?: "").trim().ifEmpty { null }

                    IpProviderResult(
                        provider = provider, success = true,
                        ip = str(j, "ip"),
                        country = str(j, "country"),
                        region = str(j, "region"),
                        city = str(j, "city"),
                        asn = asn, asOrg = asOrg,
                        isp = asOrg,
                        timezone = str(j, "timezone")
                    )
                }

                IpInfoProvider.IPIFY -> {
                    IpProviderResult(
                        provider = provider, success = true,
                        ip = str(j, "ip")
                    )
                }

                IpInfoProvider.IFCFG -> {
                    IpProviderResult(
                        provider = provider, success = true,
                        ip = str(j, "ip"),
                        country = str(j, "country"),
                        region = str(j, "region_name"),
                        city = str(j, "city"),
                        asn = str(j, "asn"),
                        asOrg = str(j, "asn_org"),
                        timezone = str(j, "time_zone")
                    )
                }
            }
        } catch (e: Exception) {
            IpProviderResult(provider, false, errorMessage = "解析失败: ${e.message}")
        }
    }

    /**
     * 从 JsonObject 取字符串字段，空串视为 null。
     */
    private fun str(j: JsonObject, key: String): String? {
        val el = j[key] ?: return null
        return runCatching {
            el.jsonPrimitive.content
        }.getOrNull()?.takeIf { it.isNotEmpty() && it != "null" }
    }

    /**
     * 比较多个数据源的地理结论，生成一致性报告。
     *
     * 需求要求：**不同数据源给出不同地区时，分别展示各自结果，
     * 不强行合并为确定结论**。
     */
    fun buildConsensus(results: List<IpProviderResult>): IpGeoConsensus? {
        val ok = results.filter { it.success && it.ip != null }
        if (ok.isEmpty()) return null

        val ip = ok.first().ip!!
        val entries = ok.map {
            IpGeoEntry(
                provider = it.provider.displayName,
                country = it.country,
                region = it.region,
                city = it.city,
                asn = it.asn,
                asOrg = it.asOrg
            )
        }

        // 一致性判定：各源的国家字段是否相同（忽略 null）
        val countries = entries.mapNotNull { it.country }.distinct()
        val consistent = countries.size <= 1

        return IpGeoConsensus(ip = ip, sources = entries, consistent = consistent)
    }

    /** 清空缓存 */
    fun clearCache() = cache.clear()
}
