package com.vpspilot.core.model

/**
 * 出口 IP 信息来源（即测的是哪条路径）。
 *
 * 四类来源严格区分，**绝不混用**：
 * 手机直连、VPN 出口、指定节点、VPS 自身。
 */
enum class ExitIpSource(val displayName: String) {
    /** A. 手机底层网络直连（绕过 VPN） */
    DIRECT("手机直连"),

    /** B. 当前 VPN 出口 */
    VPN("VPN 出口"),

    /** C. 指定代理节点出口 */
    NODE("指定节点"),

    /** D. VPS 自身公网 IP */
    VPS("VPS 自身")
}

/**
 * 单个出口 IP 的查询结果。
 *
 * 所有字段均来自真实查询；查不到则为 null，
 * **绝不用推测值填充**。
 */
data class ExitIpInfo(
    val source: ExitIpSource,
    /** 关联的节点 id（NODE 来源时） */
    val nodeId: Long? = null,
    /** 关联的服务器 id（VPS 来源时） */
    val serverId: Long? = null,

    val ipv4: String? = null,
    val ipv6: String? = null,

    val country: String? = null,
    val region: String? = null,
    val city: String? = null,
    val asn: String? = null,
    val asOrg: String? = null,
    val isp: String? = null,
    val hostingProvider: String? = null,
    val timezone: String? = null,

    /** 数据来源标识，如 "ipinfo.io" */
    val dataSource: String,
    /** 查询时间戳 */
    val queriedAt: Long = System.currentTimeMillis(),
    /** 查询是否成功 */
    val success: Boolean = true,
    val errorMessage: String? = null
)

/**
 * 同一出口 IP 在不同数据库下的归属信息。
 *
 * 需求要求：不同数据源给出不同地区时，
 * **分别展示，不强行合并为确定结论**。
 */
data class IpGeoConsensus(
    val ip: String,
    /** 各数据源各自的结论 */
    val sources: List<IpGeoEntry>,
    /** 是否所有数据源一致 */
    val consistent: Boolean
) {
    /** 是否存在地区分歧 */
    val hasDisagreement: Boolean get() = !consistent
}

data class IpGeoEntry(
    val provider: String,
    val country: String?,
    val region: String?,
    val city: String?,
    val asn: String?,
    val asOrg: String?
)

/**
 * 出口信息一致性校验。
 *
 * 比较：VPS 配置地址 / VPS 实际公网 / VPN 出口 / 各数据库结论。
 */
data class ExitConsistencyReport(
    /** 用户在应用里配置的服务器地址 */
    val configuredServerHost: String? = null,
    /** VPS 实际观测到的公网 IP */
    val observedVpsIp: String? = null,
    /** VPN 隧道出口 IPv4 */
    val vpnExitIpv4: String? = null,
    /** VPN 隧道出口 IPv6 */
    val vpnExitIpv6: String? = null,

    /** 配置地址与实际是否一致 */
    val serverHostMatches: Boolean? = null,
    /** VPN 出口与 VPS 公网是否一致 */
    val vpnMatchesVps: Boolean? = null,

    val geo: List<IpGeoConsensus> = emptyList()
)
