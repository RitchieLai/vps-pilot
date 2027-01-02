package com.vpspilot.data.ssh.collect

/**
 * 采集命令脚本。
 *
 * 设计要点（需求要求）：
 * - **多项只读采集合并为一次 SSH 执行**，减少网络往返
 * - 只读操作，不修改系统状态
 * - 尽量走 /proc，避免依赖外部命令
 *
 * 输出以明确的分隔标记切分，便于解析。
 */
object CollectScript {

    const val SEP = "<<<VPSPILOT>>>"

    /**
     * 首次采集：包含静态信息（CPU 型号、OS、内核等）。
     *
     * 只在首次或服务器重启后执行，之后复用。
     */
    val FIRST_SAMPLE: String = buildString {
        append("echo '${SEP}'\n")
        append("cat /proc/stat 2>/dev/null\n")
        append("echo '${SEP}'\n")
        append("cat /proc/meminfo 2>/dev/null\n")
        append("echo '${SEP}'\n")
        append("cat /proc/net/dev 2>/dev/null\n")
        append("echo '${SEP}'\n")
        append("cat /proc/diskstats 2>/dev/null\n")
        append("echo '${SEP}'\n")
        append("cat /proc/loadavg 2>/dev/null\n")
        append("echo '${SEP}'\n")
        append("cat /proc/uptime 2>/dev/null\n")
        append("echo '${SEP}'\n")
        append("grep -m1 'model name' /proc/cpuinfo 2>/dev/null\n")
        append("echo '${SEP}'\n")
        append("head -20 /etc/os-release 2>/dev/null\n")
        append("echo '${SEP}'\n")
        append("uname -r 2>/dev/null; uname -m 2>/dev/null; hostname 2>/dev/null\n")
        append("echo '${SEP}'\n")
        append("df -kP 2>/dev/null\n")
        append("echo '${SEP}'\n")
        append("date +%s%3N 2>/dev/null; date +%Z 2>/dev/null\n")
        append("echo '${SEP}'\n")
        // 主网卡 IP（取默认路由对应网卡）
        append("ip route get 1.1.1.1 2>/dev/null | awk '{for(i=1;i<=NF;i++) if(\$i==\"dev\") print \$(i+1)}' | head -1\n")
        append("echo '${SEP}'\n")
    }

    /**
     * 后续采集：只取会变化的指标。
     *
     * 比首次采样少 3 条命令（无 cpuinfo / os-release / uname）。
     */
    val NEXT_SAMPLE: String = buildString {
        append("echo '${SEP}'\n")
        append("cat /proc/stat 2>/dev/null\n")
        append("echo '${SEP}'\n")
        append("cat /proc/meminfo 2>/dev/null\n")
        append("echo '${SEP}'\n")
        append("cat /proc/net/dev 2>/dev/null\n")
        append("echo '${SEP}'\n")
        append("cat /proc/diskstats 2>/dev/null\n")
        append("echo '${SEP}'\n")
        append("cat /proc/loadavg 2>/dev/null\n")
        append("echo '${SEP}'\n")
        append("cat /proc/uptime 2>/dev/null\n")
        append("echo '${SEP}'\n")
        append("df -kP 2>/dev/null\n")
        append("echo '${SEP}'\n")
        append("date +%s%3N 2>/dev/null; date +%Z 2>/dev/null\n")
        append("echo '${SEP}'\n")
    }

    /**
     * 取指定网卡的 IP 地址（需传入网卡名，防注入）。
     */
    fun ipQuery(interfaceName: String): String {
        val safe = interfaceName.filter { it.isLetterOrDigit() || it == '_' || it == '.' || it == '-' }
        return "ip -4 addr show $safe 2>/dev/null; echo '${SEP}'; ip -6 addr show $safe 2>/dev/null"
    }

    /**
     * 按分隔符切分输出。
     *
     * @return 至少返回 1 项；若输出为空则返回空列表
     */
    fun split(output: String): List<String> {
        if (output.isEmpty()) return emptyList()
        val framed = output.split(SEP)
        if (framed.size < 3) return emptyList()
        return framed.drop(1).dropLast(1).map { it.trim() }
    }
}
