package com.vpspilot.data.ssh.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ProcParser 单元测试。
 *
 * 用真实的 /proc 输出片段做测试数据，覆盖：
 * - CPU 两次采样差值
 * - 计数器归零（服务器重启）
 * - 网卡筛选（虚拟网卡排除）
 * - 内存 MemAvailable 优先
 * - 异常输入容错
 */
class ProcParserTest {

    // ── CPU ──

    @Test
    fun `解析 proc stat 的 cpu 行`() {
        val out = """
            cpu  1412233 27398 522625 112417140 59143 0 14014 5415 0 0
            cpu0 1412233 27398 522625 112417140 59143 0 14014 5415 0 0
            intr 108770952 0 9 0
        """.trimIndent()
        val m = ProcParser.parseStatLines(out)
        assertTrue(m.containsKey("cpu"))
        assertTrue(m.containsKey("cpu0"))
        val c = m["cpu"]!!
        assertEquals(1412233L, c.user)
        assertEquals(112417140L, c.idle)
        assertEquals(59143L, c.iowait)
        assertEquals(5415L, c.steal)
    }

    @Test
    fun `两次采样计算 CPU 使用率`() {
        // 构造：总增量 1100（user+200, system+100, idle+800）
        // busy = 1100 - 800 = 300 → 使用率 300/1100 = 27.27%
        val prev = CpuTimes(user=100, nice=0, system=100, idle=800, iowait=0, irq=0, softirq=0, steal=0)
        val curr = CpuTimes(user=300, nice=0, system=200, idle=1600, iowait=0, irq=0, softirq=0, steal=0)

        val d = ProcParser.computeCpuUsage(prev, curr)
        assertNotNull(d)
        assertEquals(27.27f, d!!.totalPercent, 0.5f)
        // 细分项：user 200/1100 = 18.18%，system 100/1100 = 9.09%
        assertEquals(18.18f, d.userPercent, 0.5f)
        assertEquals(9.09f, d.systemPercent, 0.5f)
        assertEquals(72.72f, d.idlePercent, 0.5f)
    }

    @Test
    fun `CPU 计数器未变化时返回 null`() {
        val t = CpuTimes(100,0,100,800,0,0,0,0)
        assertNull(ProcParser.computeCpuUsage(t, t))
    }

    @Test
    fun `CPU 计数器归零（重启）返回 null 不产生负值`() {
        val prev = CpuTimes(5000,0,3000,90000,0,0,0,0)
        val curr = CpuTimes(10,0,5,100,0,0,0,0)   // 重启后从头计数
        assertNull(ProcParser.computeCpuUsage(prev, curr))
    }

    @Test
    fun `分核使用率正确计算`() {
        val prev = mapOf(
            "cpu" to CpuTimes(100,0,100,800,0,0,0,0),
            "cpu0" to CpuTimes(50,0,50,400,0,0,0,0),
            "cpu1" to CpuTimes(50,0,50,400,0,0,0,0)
        )
        val curr = mapOf(
            "cpu" to CpuTimes(300,0,200,1600,0,0,0,0),
            "cpu0" to CpuTimes(150,0,100,800,0,0,0,0),
            "cpu1" to CpuTimes(150,0,100,800,0,0,0,0)
        )
        val m = ProcParser.buildCpuMetrics(prev, curr, "Test CPU")
        assertNotNull(m)
        assertEquals(2, m!!.cores)
        assertEquals(2, m.perCorePercent.size)
        assertEquals("Test CPU", m.model)
    }

    @Test
    fun `解析 cpuinfo 型号`() {
        val out = "processor\t: 0\nmodel name\t: Intel Xeon E5-2680 v4\ncpu MHz\t: 2400"
        assertEquals("Intel Xeon E5-2680 v4", ProcParser.parseCpuModel(out))
    }

    // ── 内存 ──

    @Test
    fun `内存使用率基于 MemAvailable 计算`() {
        val out = """
            MemTotal:        8134900 kB
            MemFree:         1234567 kB
            MemAvailable:    5678901 kB
            Buffers:           12345 kB
            Cached:          2345678 kB
            SwapTotal:       2097148 kB
            SwapFree:        1234567 kB
        """.trimIndent()
        val m = ProcParser.buildMemoryMetrics(out)
        assertNotNull(m)
        assertEquals(8134900L, m!!.totalKb)
        // used = total - available = 2455999
        assertEquals(2455999L, m.usedKb)
        assertEquals(5678901L, m.availableKb)
        // 使用率 ≈ 30.19%
        assertEquals(30.19f, m.usagePercent, 0.1f)
        // swap used = 2097148 - 1234567 = 862581
        assertEquals(862581L, m.swapUsedKb)
    }

    @Test
    fun `无 MemAvailable 时退化为 free加缓存`() {
        val out = """
            MemTotal:        4000 kB
            MemFree:         1000 kB
            Buffers:          500 kB
            Cached:          1500 kB
        """.trimIndent()
        val m = ProcParser.buildMemoryMetrics(out)
        assertNotNull(m)
        assertEquals(3000L, m!!.availableKb)   // 1000+500+1500
        assertEquals(1000L, m.usedKb)          // 4000-3000
    }

    @Test
    fun `内存输出为空时返回 null`() {
        assertNull(ProcParser.buildMemoryMetrics(""))
    }

    // ── 网络 ──

    @Test
    fun `解析 proc net dev`() {
        val out = """
            Inter-|   Receive                                                |  Transmit
             face |bytes    packets errs drop fifo frame compressed multicast|bytes    packets errs drop fifo colls carrier compressed
                lo: 12345     100    0    0    0     0          0         0    12345       100    0    0    0     0       0          0
              eth0: 1234567    1000    2    3    0     0          0         0  7654321      2000    1    4    0     0       0          0
        """.trimIndent()
        val m = ProcParser.parseNetDev(out)
        assertTrue(m.containsKey("eth0"))
        val e = m["eth0"]!!
        assertEquals(1234567L, e.rxBytes)
        assertEquals(7654321L, e.txBytes)
        assertEquals(2L, e.rxErrors)
        assertEquals(3L, e.rxDropped)
        assertEquals(4L, e.txDropped)
    }

    @Test
    fun `虚拟网卡被识别并排除`() {
        assertTrue(ProcParser.isVirtualInterface("lo"))
        assertTrue(ProcParser.isVirtualInterface("docker0"))
        assertTrue(ProcParser.isVirtualInterface("veth1234"))
        assertTrue(ProcParser.isVirtualInterface("br-abcdef"))
        assertTrue(ProcParser.isVirtualInterface("tun0"))
        assertTrue(ProcParser.isVirtualInterface("wg0"))
        assertFalse(ProcParser.isVirtualInterface("eth0"))
        assertFalse(ProcParser.isVirtualInterface("ens3"))
    }

    @Test
    fun `主网卡选取流量最大者`() {
        val counters = mapOf(
            "lo" to NetCounters(99999999, 99999999, 0,0,0,0),
            "docker0" to NetCounters(500000, 500000, 0,0,0,0),
            "eth0" to NetCounters(1000, 2000, 0,0,0,0)
        )
        // lo 和 docker0 是虚拟网卡，虽流量大但应被排除
        assertEquals("eth0", ProcParser.pickPrimaryInterface(counters))
    }

    @Test
    fun `网络速率由字节差与时间差计算`() {
        val prev = NetCounters(1_000_000, 500_000, 0,0,0,0)
        val curr = NetCounters(3_000_000, 1_500_000, 0,0,0,0)
        // 2 秒内 rx +2MB, tx +1MB → 1MB/s, 0.5MB/s
        val rate = ProcParser.computeNetRates(prev, curr, 1_000_000L, 1_002_000L)
        assertNotNull(rate)
        assertEquals(1_000_000L, rate!!.rxBytesPerSec)
        assertEquals(500_000L, rate.txBytesPerSec)
    }

    @Test
    fun `计数器归零时不产生负速率`() {
        val prev = NetCounters(9_000_000, 5_000_000, 0,0,0,0)
        val curr = NetCounters(100, 50, 0,0,0,0)   // 重启归零
        assertNull(ProcParser.computeNetRates(prev, curr, 0L, 2000L))
    }

    @Test
    fun `时间差为零时返回 null`() {
        val c = NetCounters(1000, 2000, 0,0,0,0)
        assertNull(ProcParser.computeNetRates(c, c, 5000L, 5000L))
    }

    // ── 磁盘 ──

    @Test
    fun `解析 df 输出并排除伪文件系统`() {
        val out = """
            Filesystem     1024-blocks    Used Available Capacity Mounted on
            /dev/vda2          23456789 12345678  11111111      53% /
            tmpfs                498140        0    498140       0% /dev/shm
            /dev/vda1             99999    30000     69999      30% /boot
        """.trimIndent()
        val list = ProcParser.parseDf(out)
        assertEquals(2, list.size)   // tmpfs 被排除
        assertEquals("/", list[0].mountPoint)
        assertEquals(53f, list[0].usagePercent, 0.1f)
        assertEquals("/boot", list[1].mountPoint)
    }

    @Test
    fun `解析 diskstats 并跳过分区`() {
        val out = """
           202       0 vda 1000 0 8000 0 500 0 4000 0 0 0 0
           202       1 vda1 500 0 4000 0 200 0 2000 0 0 0 0
           259       0 nvme0n1 100 0 1000 0 50 0 500 0 0 0 0
        """.trimIndent()
        val m = ProcParser.parseDiskStats(out)
        assertTrue(m.containsKey("vda"))
        assertFalse(m.containsKey("vda1"))   // 分区被跳过
        assertTrue(m.containsKey("nvme0n1"))
        assertEquals(8000 * 512L, m["vda"]!!.readBytes)
        assertEquals(4000 * 512L, m["vda"]!!.writtenBytes)
    }

    // ── 系统信息 ──

    @Test
    fun `解析 loadavg 与 uptime`() {
        val l = ProcParser.parseLoadavg("0.15 0.10 0.05 1/234 5678")
        assertNotNull(l)
        assertEquals(0.15f, l!!.first, 0.001f)
        assertEquals(0.10f, l.second, 0.001f)
        assertEquals(0.05f, l.third, 0.001f)

        assertEquals(123456L, ProcParser.parseUptime("123456.78 987654.32"))
    }

    @Test
    fun `解析 os-release 的 PRETTY_NAME`() {
        val out = """
            NAME="Ubuntu"
            VERSION="22.04.5 LTS (Jammy Jellyfish)"
            PRETTY_NAME="Ubuntu 22.04.5 LTS"
            VERSION_ID="22.04"
        """.trimIndent()
        assertEquals("Ubuntu 22.04.5 LTS", ProcParser.parseOsRelease(out))
    }

    @Test
    fun `异常输入不崩溃`() {
        // 空串、乱码、截断
        assertNull(ProcParser.parseCpuModel(""))
        assertNull(ProcParser.buildMemoryMetrics("garbage"))
        assertNull(ProcParser.parseLoadavg(""))
        assertTrue(ProcParser.parseDf("").isEmpty())
        assertTrue(ProcParser.parseNetDev("").isEmpty())
        assertTrue(ProcParser.parseStatLines("").isEmpty())
    }

    @Test
    fun `解析 IPv4 地址`() {
        val out = """
            2: eth0: <BROADCAST,MULTICAST,UP,LOWER_UP> mtu 1400
                inet 192.0.2.138/24 brd 192.0.2.255 scope global eth0
        """.trimIndent()
        assertEquals("192.0.2.138", ProcParser.parseIpv4(out))
    }

    @Test
    fun `解析 IPv6 时排除链路本地与回环`() {
        val out = """
                inet6 fe80::1/64 scope link
                inet6 ::1/128 scope host
                inet6 2001:db8::abcd/64 scope global
        """.trimIndent()
        assertEquals("2001:db8::abcd", ProcParser.parseIpv6(out))
    }
}
