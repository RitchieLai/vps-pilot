package com.vpspilot.data.ssh.collect

import com.vpspilot.core.model.CollectError
import com.vpspilot.core.model.CollectResult
import com.vpspilot.core.model.CpuMetrics
import com.vpspilot.core.model.DiskMetrics
import com.vpspilot.core.model.MemoryMetrics
import com.vpspilot.core.model.NetworkMetrics
import com.vpspilot.core.model.SystemInfo
import com.vpspilot.core.model.SystemSnapshot
import com.vpspilot.data.ssh.CommandResult
import com.vpspilot.data.ssh.SshClient
import com.vpspilot.data.ssh.parse.CpuTimes
import com.vpspilot.data.ssh.parse.DiskIoCounters
import com.vpspilot.data.ssh.parse.NetCounters
import com.vpspilot.data.ssh.parse.ProcParser

/**
 * 系统指标采集器。
 *
 * 关键设计：
 * - **两次采样计算 CPU 使用率与网络速率**（需求要求）
 * - 首次采集同时取静态信息（CPU 型号 / OS / 内核）
 * - 网卡变化、计数器归零（服务器重启）都能正确处理
 * - 复用 SSH 连接，不每次重连
 */
class MetricsCollector @javax.inject.Inject constructor(
    private val ssh: SshClient
) {

    /** 上一次采样的 CPU 累计值（总计 + 分核） */
    private var prevCpu: Map<String, CpuTimes>? = null

    /** 上一次采样的网卡计数器 */
    private var prevNet: Map<String, NetCounters>? = null

    /** 上一次采样的磁盘 IO 计数器 */
    private var prevDiskIo: Map<String, DiskIoCounters>? = null

    /** 上一次采样时间戳（客户端侧） */
    private var prevTimestampMs: Long = 0L

    /** 静态信息缓存（CPU 型号、OS、内核、架构、主机名） */
    private var staticCache: StaticInfo? = null

    /** 上一次的 uptime，用于检测服务器重启 */
    private var prevUptime: Long = 0L

    data class StaticInfo(
        val cpuModel: String? = null,
        val osName: String? = null,
        val kernel: String? = null,
        val arch: String? = null,
        val hostname: String? = null
    )

    /**
     * 执行一次采集。
     *
     * @param forceFull 强制走完整采集（首次或需要刷新静态信息时）
     */
    suspend fun collect(forceFull: Boolean = false): CollectResult {
        val start = System.currentTimeMillis()

        val needStatic = forceFull || staticCache == null
        val script = if (needStatic) CollectScript.FIRST_SAMPLE else CollectScript.NEXT_SAMPLE

        val res = ssh.execute(script, timeoutSec = 20)
        if (res.exitCode < 0 && res.stdout.isBlank()) {
            return CollectResult.Failure(CollectError.CommandTimeout(20))
        }

        val parts = CollectScript.split(res.stdout)
        if (parts.size != (if (needStatic) 12 else 8) || parts[0].isBlank() || parts[1].isBlank()) {
            return CollectResult.Failure(
                CollectError.ParseFailed(com.vpspilot.core.model.uiText("采集输出不完整，仅收到 ${parts.size} 段", "Incomplete server output: ${parts.size} sections"))
            )
        }

        return try {
            val snapshot = parse(parts, needStatic, start)
            CollectResult.Success(snapshot)
        } catch (e: Exception) {
            CollectResult.Failure(
                CollectError.ParseFailed(e.message ?: com.vpspilot.core.model.uiText("解析失败", "Could not parse metrics"))
            )
        }
    }

    /**
     * 解析各段输出。
     *
     * 段落顺序与 [CollectScript] 一致：
     * 0 stat, 1 meminfo, 2 net/dev, 3 diskstats, 4 loadavg, 5 uptime,
     * [6 cpuinfo, 7 os-release, 8 uname+hostname]（仅完整采集时）,
     * df, date+tz, [dev]
     */
    private fun parse(
        parts: List<String>,
        isFull: Boolean,
        startMs: Long
    ): SystemSnapshot {

        val stat = parts[0]
        val meminfo = parts[1]
        val netdev = parts[2]
        val diskstats = parts[3]
        val loadavg = parts[4]
        val uptimeStr = parts[5]

        // 完整采集时后面多三段
        val idx = if (isFull) 6 else 6
        val offset = if (isFull) 3 else 0

        var cpuModel: String? = staticCache?.cpuModel
        var osName: String? = staticCache?.osName
        var kernel: String? = staticCache?.kernel
        var arch: String? = staticCache?.arch
        var hostname: String? = staticCache?.hostname

        if (isFull) {
            cpuModel = ProcParser.parseCpuModel(parts.getOrElse(6) { "" })
            osName = ProcParser.parseOsRelease(parts.getOrElse(7) { "" })
            val unameLines = parts.getOrElse(8) { "" }.lines()
            kernel = unameLines.getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() }
            arch = unameLines.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
            hostname = unameLines.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() }
            staticCache = StaticInfo(cpuModel, osName, kernel, arch, hostname)
        }

        val dfOut = parts.getOrElse(idx + offset) { "" }
        val dateOut = parts.getOrElse(idx + offset + 1) { "" }

        // ── 时间解析 ──
        val dateLines = dateOut.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val serverTimeMs = dateLines.getOrNull(0)?.toLongOrNull() ?: 0L
        val timezone = dateLines.getOrNull(1)?.takeIf { it.isNotEmpty() }

        // ── 重启检测 ──
        val uptime = ProcParser.parseUptime(uptimeStr) ?: 0L
        val restarted = prevUptime > 0 && uptime < prevUptime
        if (restarted) {
            // 重启后所有计数器归零，重置基准
            prevCpu = null
            prevNet = null
            prevDiskIo = null
            prevTimestampMs = 0L
        }
        prevUptime = uptime

        val nowClient = System.currentTimeMillis()

        // ── CPU ──
        val cpuTimes = ProcParser.parseStatLines(stat)
        val cpu: CpuMetrics? = if (prevCpu != null) {
            ProcParser.buildCpuMetrics(prevCpu!!, cpuTimes, cpuModel)
        } else {
            // 首次采样无差值基准：返回静态信息，使用率置 0 并在 isValid 中体现
            ProcParser.buildCpuMetrics(cpuTimes, cpuTimes, cpuModel)?.copy(
                totalPercent = 0f, perCorePercent = emptyList(),
                userPercent = 0f, systemPercent = 0f,
                idlePercent = 0f, iowaitPercent = 0f, stealPercent = 0f
            )
        }
        prevCpu = cpuTimes

        // ── 内存 ──
        val memory: MemoryMetrics? = ProcParser.buildMemoryMetrics(meminfo)

        // ── 网络 ──
        val netCounters = ProcParser.parseNetDev(netdev)
        val primary = ProcParser.pickPrimaryInterface(netCounters)

        var rxPerSec = 0L
        var txPerSec = 0L
        if (primary != null && prevNet != null && prevTimestampMs > 0) {
            val prev = prevNet!![primary]
            val curr = netCounters[primary]
            if (prev != null && curr != null) {
                val rate = ProcParser.computeNetRates(prev, curr, prevTimestampMs, nowClient)
                if (rate != null) {
                    rxPerSec = rate.rxBytesPerSec
                    txPerSec = rate.txBytesPerSec
                }
            }
        }
        val network: NetworkMetrics? = if (primary != null) {
            ProcParser.buildNetworkMetrics(
                counters = netCounters,
                primary = primary,
                rxPerSec = rxPerSec,
                txPerSec = txPerSec
            )
        } else null
        prevNet = netCounters

        // ── 磁盘 ──
        val dfDisks = ProcParser.parseDf(dfOut)
        val diskIo = ProcParser.parseDiskStats(diskstats)
        val diskRates = if (prevDiskIo != null && prevTimestampMs > 0) {
            ProcParser.computeDiskRates(prevDiskIo!!, diskIo, prevTimestampMs, nowClient)
        } else emptyMap()

        val disks = dfDisks.map { d ->
            // 尝试把挂载点对应的设备速率带上
            val devName = d.filesystem.substringAfterLast('/')
            val rate = diskRates[devName]
            d.copy(
                readBytesPerSec = rate?.readBytesPerSec,
                writeBytesPerSec = rate?.writeBytesPerSec
            )
        }
        prevDiskIo = diskIo

        // ── 系统信息 ──
        val load = ProcParser.parseLoadavg(loadavg)
        val system = ProcParser.buildSystemInfo(
            osName = osName,
            kernel = kernel,
            arch = arch,
            hostname = hostname,
            uptimeSec = uptime,
            load = load,
            serverTimeMs = serverTimeMs,
            timezone = timezone
        )

        prevTimestampMs = nowClient

        return SystemSnapshot(
            cpu = cpu,
            memory = memory,
            disks = disks,
            network = network,
            system = system,
            collectedAt = serverTimeMs,
            collectCostMs = System.currentTimeMillis() - startMs
        )
    }

    /** 重置采集状态（切换服务器时调用） */
    fun reset() {
        prevCpu = null
        prevNet = null
        prevDiskIo = null
        prevTimestampMs = 0L
        staticCache = null
        prevUptime = 0L
    }
}
