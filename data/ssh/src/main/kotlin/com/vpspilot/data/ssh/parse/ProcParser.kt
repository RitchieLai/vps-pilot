package com.vpspilot.data.ssh.parse

import com.vpspilot.core.model.CpuMetrics
import com.vpspilot.core.model.DiskMetrics
import com.vpspilot.core.model.MemoryMetrics
import com.vpspilot.core.model.NetworkMetrics
import com.vpspilot.core.model.SystemInfo

/**
 * /proc 与系统命令输出解析器。
 *
 * 设计原则：
 * - **纯函数**，不依赖 Android / JSch，便于单元测试
 * - 对异常输入（空串、缺字段、格式变化）容错，返回 null 而非崩溃
 * - 所有数值单位明确（KB / 字节 / 秒）
 *
 * 覆盖的接口：
 * /proc/stat · /proc/meminfo · /proc/net/dev
 * /proc/diskstats · /proc/loadavg · /proc/uptime
 * /etc/os-release · `df` · `ip addr`
 */
object ProcParser {

    // ────────────────────────────────────────────
    // CPU
    // ────────────────────────────────────────────

    /**
     * 解析 /proc/stat 的 CPU 行。
     *
     * 格式：
     *   cpu  3357 0 4313 1362393 130 0 1000 100 0 0
     *   字段：user nice system idle iowait irq softirq steal guest guest_nice
     *
     * @return 每行的累计 jiffies；键为 "cpu"（总计）或 "cpu0"、"cpu1"...
     */
    fun parseStatLines(statOutput: String): Map<String, CpuTimes> {
        val result = mutableMapOf<String, CpuTimes>()

        statOutput.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (!trimmed.startsWith("cpu")) return@forEach

            val parts = trimmed.split(Regex("\\s+"))
            if (parts.size < 5) return@forEach

            val name = parts[0]
            val values = parts.drop(1).mapNotNull { it.toLongOrNull() }
            if (values.size < 4) return@forEach

            result[name] = CpuTimes(
                user = values.getOrElse(0) { 0 },
                nice = values.getOrElse(1) { 0 },
                system = values.getOrElse(2) { 0 },
                idle = values.getOrElse(3) { 0 },
                iowait = values.getOrElse(4) { 0 },
                irq = values.getOrElse(5) { 0 },
                softirq = values.getOrElse(6) { 0 },
                steal = values.getOrElse(7) { 0 }
            )
        }

        return result
    }

    /**
     * 两次采样计算 CPU 使用率。
     *
     * 公式：
     *   totalDelta = Σ(各项差值)
     *   busyDelta  = totalDelta - idleDelta
     *   usage      = busyDelta / totalDelta * 100
     *
     * 边界处理：
     * - 如果 totalDelta <= 0（计数器未变、或服务器重启导致归零）返回 null
     * - 结果钳制在 0..100
     *
     * @return 第一次采样即基准，第二次采样的使用率；以及细分项
     */
    fun computeCpuUsage(
        prev: CpuTimes,
        curr: CpuTimes
    ): CpuUsageDelta? {
        val totalDelta = curr.total - prev.total
        if (totalDelta <= 0) return null

        val idleDelta = curr.idle - prev.idle
        val iowaitDelta = curr.iowait - prev.iowait
        val userDelta = (curr.user - prev.user) + (curr.nice - prev.nice)
        val systemDelta = (curr.system - prev.system) + (curr.irq - prev.irq) + (curr.softirq - prev.softirq)
        val stealDelta = curr.steal - prev.steal

        // 空闲时间：idle + iowait（Linux 的 top 把 iowait 也算空闲）
        val idleTotal = idleDelta + iowaitDelta
        val busyDelta = totalDelta - idleTotal

        fun pct(v: Long) = (v.toFloat() / totalDelta * 100f).coerceIn(0f, 100f)

        return CpuUsageDelta(
            totalPercent = pct(busyDelta),
            userPercent = pct(userDelta),
            systemPercent = pct(systemDelta),
            idlePercent = pct(idleDelta),
            iowaitPercent = pct(iowaitDelta),
            stealPercent = pct(stealDelta)
        )
    }

    /**
     * 组装完整 CPU 指标。
     *
     * @param prevStat 上一次的 /proc/stat 合计与分核
     * @param currStat 本次的
     * @param model CPU 型号（来自 /proc/cpuinfo，可为 null）
     */
    fun buildCpuMetrics(
        prevStat: Map<String, CpuTimes>,
        currStat: Map<String, CpuTimes>,
        model: String? = null
    ): CpuMetrics? {
        val prevTotal = prevStat["cpu"] ?: return null
        val currTotal = currStat["cpu"] ?: return null

        val totalUsage = computeCpuUsage(prevTotal, currTotal) ?: return null

        // 分核使用率
        val coreKeys = currStat.keys.filter { it.startsWith("cpu") && it != "cpu" }
            .sortedBy { it.removePrefix("cpu").toIntOrNull() ?: 0 }

        val perCore = coreKeys.mapNotNull { key ->
            val p = prevStat[key] ?: return@mapNotNull null
            val c = currStat[key] ?: return@mapNotNull null
            computeCpuUsage(p, c)?.totalPercent
        }

        return CpuMetrics(
            model = model,
            cores = coreKeys.size,
            totalPercent = totalUsage.totalPercent,
            perCorePercent = perCore,
            userPercent = totalUsage.userPercent,
            systemPercent = totalUsage.systemPercent,
            idlePercent = totalUsage.idlePercent,
            iowaitPercent = totalUsage.iowaitPercent,
            stealPercent = totalUsage.stealPercent
        )
    }

    /** 从 /proc/cpuinfo 取型号 */
    fun parseCpuModel(cpuinfoOutput: String): String? {
        return cpuinfoOutput.lineSequence()
            .firstOrNull { it.startsWith("model name") }
            ?.substringAfter(':')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    // ────────────────────────────────────────────
    // 内存
    // ────────────────────────────────────────────

    /**
     * 解析 /proc/meminfo。
     *
     * 格式示例：
     *   MemTotal:        8134900 kB
     *   MemFree:         1234567 kB
     *   MemAvailable:    5678901 kB
     *   Buffers:           12345 kB
     *   Cached:          2345678 kB
     *   SwapTotal:       2097148 kB
     *   SwapFree:        1234567 kB
     */
    fun parseMeminfo(output: String): Map<String, Long> {
        val map = mutableMapOf<String, Long>()

        output.lineSequence().forEach { line ->
            val idx = line.indexOf(':')
            if (idx <= 0) return@forEach
            val key = line.substring(0, idx).trim()
            val value = line.substring(idx + 1).trim()
                .substringBefore(' ')
                .toLongOrNull()
            if (value != null) map[key] = value
        }
        return map
    }

    /**
     * 构建内存指标。
     *
     * 使用率优先用 MemAvailable：
     *   used = MemTotal - MemAvailable
     * 若无 MemAvailable（老内核 < 3.14），退化为：
     *   used = MemTotal - MemFree - Buffers - Cached
     */
    fun buildMemoryMetrics(output: String): MemoryMetrics? {
        val m = parseMeminfo(output)
        val total = m["MemTotal"] ?: return null
        if (total <= 0) return null

        val free = m["MemFree"] ?: 0
        val buffers = m["Buffers"] ?: 0
        val cached = m["Cached"] ?: 0

        // 优先 MemAvailable
        val available = m["MemAvailable"] ?: (free + buffers + cached).coerceAtLeast(0)
        val used = (total - available).coerceAtLeast(0)

        val swapTotal = m["SwapTotal"] ?: 0
        val swapFree = m["SwapFree"] ?: swapTotal
        val swapUsed = (swapTotal - swapFree).coerceAtLeast(0)

        return MemoryMetrics(
            totalKb = total,
            usedKb = used,
            availableKb = available,
            cachedKb = cached,
            buffersKb = buffers,
            swapTotalKb = swapTotal,
            swapUsedKb = swapUsed
        )
    }

    // ────────────────────────────────────────────
    // 网络
    // ────────────────────────────────────────────

    /**
     * 解析 /proc/net/dev。
     *
     * 格式：
     *   eth0: 1234567 1000 0 0 0 0 0 0  7654321 2000 0 0 0 0 0 0
     *   接收: bytes packets errs drop fifo frame compressed multicast
     *   发送: bytes packets errs drop fifo colls carrier compressed
     */
    fun parseNetDev(output: String): Map<String, NetCounters> {
        val result = mutableMapOf<String, NetCounters>()

        output.lineSequence().drop(2).forEach { line ->
            val idx = line.indexOf(':')
            if (idx <= 0) return@forEach
            val name = line.substring(0, idx).trim()
            val fields = line.substring(idx + 1).trim().split(Regex("\\s+"))
            if (fields.size < 16) return@forEach

            val nums = fields.mapNotNull { it.toLongOrNull() }
            if (nums.size < 16) return@forEach

            result[name] = NetCounters(
                rxBytes = nums[0],
                rxErrors = nums[2],
                rxDropped = nums[3],
                txBytes = nums[8],
                txErrors = nums[10],
                txDropped = nums[11]
            )
        }
        return result
    }

    /**
     * 是否应被排除的虚拟网卡。
     *
     * 避免把 docker0 / veth / lo 等计入总流量，
     * 否则会造成重复统计（同一份流量既过物理网卡又过虚拟网卡）。
     */
    fun isVirtualInterface(name: String): Boolean {
        val n = name.lowercase()
        return n == "lo" || n.startsWith("lo") && n.length <= 4 ||
            n.startsWith("docker") || n.startsWith("veth") ||
            n.startsWith("br-") || n.startsWith("virbr") ||
            n.startsWith("tun") || n.startsWith("tap") ||
            n.startsWith("wg") || n.startsWith("tailscale") ||
            n.startsWith("cni") || n.startsWith("flannel") ||
            n.startsWith("kube") || n.startsWith("dummy") ||
            n.startsWith("sit") || n.startsWith("ip6tnl")
    }

    /**
     * 选出主网卡（用于展示）。
     *
     * 策略：排除虚拟网卡后，取累计流量最大的那个。
     * 若全部被排除（如只有 lo），返回 null。
     */
    fun pickPrimaryInterface(counters: Map<String, NetCounters>): String? =
        counters.filterKeys { !isVirtualInterface(it) }
            .maxByOrNull { it.value.totalBytes }
            ?.key

    /**
     * 计算网络速率。
     *
     * 处理：
     * - 计数器归零（服务器重启）→ 返回 null，不产生负值或跳变
     * - 时间差 <= 0 → 返回 null
     *
     * @param prevTimeMs 上次采样的客户端时间戳
     * @param currTimeMs 本次采样的客户端时间戳
     */
    fun computeNetRates(
        prev: NetCounters,
        curr: NetCounters,
        prevTimeMs: Long,
        currTimeMs: Long
    ): NetRate? {
        val dtSec = (currTimeMs - prevTimeMs) / 1000.0
        if (dtSec <= 0) return null

        val rxDelta = curr.rxBytes - prev.rxBytes
        val txDelta = curr.txBytes - prev.txBytes

        // 计数器归零（重启）→ 差值会是负数，判定为无效
        if (rxDelta < 0 || txDelta < 0) return null

        return NetRate(
            rxBytesPerSec = (rxDelta / dtSec).toLong().coerceAtLeast(0),
            txBytesPerSec = (txDelta / dtSec).toLong().coerceAtLeast(0)
        )
    }

    /**
     * 组装网络指标。
     *
     * @param counters 当前网卡计数器
     * @param primary 主网卡名（可由 [pickPrimaryInterface] 得出）
     */
    fun buildNetworkMetrics(
        counters: Map<String, NetCounters>,
        primary: String,
        rxPerSec: Long = 0,
        txPerSec: Long = 0,
        ipv4: String? = null,
        ipv6: String? = null
    ): NetworkMetrics? {
        val c = counters[primary] ?: return null
        return NetworkMetrics(
            interfaceName = primary,
            ipv4 = ipv4,
            ipv6 = ipv6,
            rxBytesPerSec = rxPerSec,
            txBytesPerSec = txPerSec,
            rxBytes = c.rxBytes,
            txBytes = c.txBytes,
            rxErrors = c.rxErrors,
            txErrors = c.txErrors,
            rxDropped = c.rxDropped,
            txDropped = c.txDropped
        )
    }

    // ────────────────────────────────────────────
    // 磁盘
    // ────────────────────────────────────────────

    /**
     * 解析 `df -kP` 输出（POSIX 格式，单位 KB）。
     *
     * 格式：
     *   Filesystem     1024-blocks    Used Available Capacity Mounted on
     *   /dev/vda2          23456789 12345678  11111111      53% /
     *
     * 排除伪文件系统（tmpfs / devtmpfs / overlay 等）。
     */
    fun parseDf(output: String): List<DiskMetrics> {
        val result = mutableListOf<DiskMetrics>()

        output.lineSequence().drop(1).forEach { line ->
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size < 6) return@forEach

            val fs = parts[0]
            // 排除不支持持久存储的伪文件系统
            if (fs.startsWith("tmpfs") || fs.startsWith("devtmpfs") ||
                fs.startsWith("udev") || fs.startsWith("none") ||
                fs.startsWith("overlay") && false  // overlay 在容器中可能是根，暂保留
            ) return@forEach

            val total = parts[1].toLongOrNull() ?: return@forEach
            val used = parts[2].toLongOrNull() ?: return@forEach
            val avail = parts[3].toLongOrNull() ?: return@forEach
            val pct = parts[4].replace("%", "").toFloatOrNull() ?: 0f
            val mount = parts[5]

            if (total <= 0) return@forEach

            result += DiskMetrics(
                filesystem = fs,
                mountPoint = mount,
                totalKb = total,
                usedKb = used,
                availableKb = avail,
                usagePercent = pct.coerceIn(0f, 100f)
            )
        }
        return result
    }

    /**
     * 解析 /proc/diskstats 的读写扇区数。
     *
     * 格式（Linux 5.x）：
     *   major minor name reads_completed reads_merged sectors_read
     *   read_ms writes_completed writes_merged sectors_written write_ms ...
     *
     * 扇区数 × 512 = 字节数。
     */
    fun parseDiskStats(output: String): Map<String, DiskIoCounters> {
        val result = mutableMapOf<String, DiskIoCounters>()

        output.lineSequence().forEach { line ->
            val p = line.trim().split(Regex("\\s+"))
            if (p.size < 14) return@forEach

            val name = p[2]
            // 只取整盘（如 vda、sda），跳过分区（vda1、sda2）
            if (name.any { it.isDigit() } && !name.startsWith("nvme")) {
                // sda1 / vda2 这类分区；nvme0n1p1 也含数字，需特殊判断
                val isPartition = Regex("^(sd|hd|vd|xvd)[a-z]+\\d+$").matches(name)
                if (isPartition) return@forEach
            }

            val sectorsRead = p[5].toLongOrNull() ?: return@forEach
            val sectorsWritten = p[9].toLongOrNull() ?: return@forEach

            result[name] = DiskIoCounters(
                readBytes = sectorsRead * 512L,
                writtenBytes = sectorsWritten * 512L
            )
        }
        return result
    }

    /**
     * 计算磁盘读写速率。
     */
    fun computeDiskRates(
        prev: Map<String, DiskIoCounters>,
        curr: Map<String, DiskIoCounters>,
        prevTimeMs: Long,
        currTimeMs: Long
    ): Map<String, DiskRate> {
        val dtSec = (currTimeMs - prevTimeMs) / 1000.0
        if (dtSec <= 0) return emptyMap()

        val result = mutableMapOf<String, DiskRate>()
        curr.forEach { (name, c) ->
            val p = prev[name] ?: return@forEach
            val rd = c.readBytes - p.readBytes
            val wr = c.writtenBytes - p.writtenBytes
            if (rd < 0 || wr < 0) return@forEach   // 计数器归零
            result[name] = DiskRate(
                readBytesPerSec = (rd / dtSec).toLong(),
                writeBytesPerSec = (wr / dtSec).toLong()
            )
        }
        return result
    }

    // ────────────────────────────────────────────
    // 系统信息
    // ────────────────────────────────────────────

    /** 解析 /proc/loadavg：`0.15 0.10 0.05 1/234 5678` */
    fun parseLoadavg(output: String): Triple<Float, Float, Float>? {
        val p = output.trim().split(Regex("\\s+"))
        if (p.size < 3) return null
        val l1 = p[0].toFloatOrNull() ?: return null
        val l5 = p[1].toFloatOrNull() ?: return null
        val l15 = p[2].toFloatOrNull() ?: return null
        return Triple(l1, l5, l15)
    }

    /** 解析 /proc/uptime：`123456.78 987654.32`（空闲时间） */
    fun parseUptime(output: String): Long? {
        val first = output.trim().split(Regex("\\s+")).firstOrNull() ?: return null
        return first.toDoubleOrNull()?.toLong()
    }

    /**
     * 解析 /etc/os-release。
     *
     * 格式：
     *   PRETTY_NAME="Ubuntu 22.04.5 LTS"
     *   VERSION_ID="22.04"
     */
    fun parseOsRelease(output: String): String? {
        val map = mutableMapOf<String, String>()
        output.lineSequence().forEach { line ->
            val idx = line.indexOf('=')
            if (idx <= 0) return@forEach
            val key = line.substring(0, idx).trim()
            val value = line.substring(idx + 1).trim().trim('"', '\'')
            map[key] = value
        }
        return map["PRETTY_NAME"]?.takeIf { it.isNotBlank() }
            ?: map["NAME"]?.let { name ->
                map["VERSION"]?.let { "$name $it" } ?: name
            }
    }

    /**
     * 组装系统信息。
     */
    fun buildSystemInfo(
        osName: String?,
        kernel: String?,
        arch: String?,
        hostname: String?,
        uptimeSec: Long,
        load: Triple<Float, Float, Float>?,
        serverTimeMs: Long,
        timezone: String?
    ): SystemInfo = SystemInfo(
        osName = osName,
        kernelVersion = kernel,
        architecture = arch,
        hostname = hostname,
        uptimeSeconds = uptimeSec,
        load1 = load?.first ?: 0f,
        load5 = load?.second ?: 0f,
        load15 = load?.third ?: 0f,
        serverTimeMs = serverTimeMs,
        timezone = timezone
    )

    /**
     * 解析 `ip -4 addr show <iface>` 中的 IPv4 地址。
     */
    fun parseIpv4(output: String): String? =
        Regex("inet\\s+(\\d+\\.\\d+\\.\\d+\\.\\d+)")
            .find(output)?.groupValues?.getOrNull(1)

    /**
     * 解析 IPv6 地址（取全局地址，排除 fe80 链路本地）。
     */
    fun parseIpv6(output: String): String? =
        Regex("inet6\\s+([0-9a-fA-F:]+)/")
            .findAll(output)
            .map { it.groupValues[1] }
            .firstOrNull { !it.startsWith("fe80") && it != "::1" }
}

/**
 * /proc/stat 的原始累计值（jiffies）。
 */
data class CpuTimes(
    val user: Long,
    val nice: Long,
    val system: Long,
    val idle: Long,
    val iowait: Long,
    val irq: Long,
    val softirq: Long,
    val steal: Long
) {
    /** 总时间 = 所有项之和 */
    val total: Long
        get() = user + nice + system + idle + iowait + irq + softirq + steal
}

/** CPU 使用率差分结果 */
data class CpuUsageDelta(
    val totalPercent: Float,
    val userPercent: Float,
    val systemPercent: Float,
    val idlePercent: Float,
    val iowaitPercent: Float,
    val stealPercent: Float
)

/** 网卡计数器 */
data class NetCounters(
    val rxBytes: Long,
    val txBytes: Long,
    val rxErrors: Long,
    val txErrors: Long,
    val rxDropped: Long,
    val txDropped: Long
) {
    val totalBytes: Long get() = rxBytes + txBytes
}

/** 网络速率 */
data class NetRate(
    val rxBytesPerSec: Long,
    val txBytesPerSec: Long
)

/** 磁盘 IO 累计值 */
data class DiskIoCounters(
    val readBytes: Long,
    val writtenBytes: Long
)

/** 磁盘读写速率 */
data class DiskRate(
    val readBytesPerSec: Long,
    val writeBytesPerSec: Long
)
