package com.vpspilot.feature.servers

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vpspilot.core.model.ServerListItem
import com.vpspilot.core.model.uiText
import kotlinx.coroutines.*
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.text.SimpleDateFormat
import java.util.*

@Composable
internal fun delayColor(ms: Int): Color {
    val dark = MaterialTheme.colorScheme.surface.luminance() < .45f
    return when (delayBand(ms)) {
        0 -> if (dark) Color(0xFF68DCAB) else Color(0xFF087354)
        1 -> if (dark) Color(0xFFFFD465) else Color(0xFF896600)
        2 -> if (dark) Color(0xFFFFAD67) else Color(0xFFAC4A00)
        else -> MaterialTheme.colorScheme.error
    }
}

private fun ConnectivityManager.path(): Pair<android.net.Network, String>? {
    val net = activeNetwork ?: return null
    val caps = getNetworkCapabilities(net) ?: return null
    return net to when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> return null
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "W"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "C"
        else -> return null
    }
}

private data class Record(val time: Long, val mode: String, val values: List<Int>) {
    fun encode() = "$time,$mode," + values.joinToString(",")
}
private fun decode(raw: String) = raw.lines().mapNotNull { line ->
    runCatching {
        val p = line.split(",")
        require(p.size == 22)
        Record(p[0].toLong(), p[1], p.drop(2).map { it.toInt() })
    }.getOrNull()
}

private fun nameOf(mode: String) = if (mode == "W") "Wi-Fi" else uiText("蜂窝", "Cellular")
private fun Int?.ms() = this?.let { "$it ms" } ?: "—"

@Composable
internal fun LineDialog(server: ServerListItem, vpnActive: Boolean, close: () -> Unit) {
    val context = LocalContext.current
    val cm = remember { context.getSystemService(ConnectivityManager::class.java) }
    val prefs = remember { context.getSharedPreferences("line_history", 0) }
    val key = remember(server.id, server.host, server.port) {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest("${server.host}:${server.port}".toByteArray())
        "${server.id}:" + android.util.Base64.encodeToString(digest, android.util.Base64.NO_WRAP)
    }
    var records by remember(key) { mutableStateOf(decode(prefs.getString(key, "").orEmpty())) }
    var values by remember(key) { mutableStateOf(records.firstOrNull()?.values.orEmpty()) }
    var mode by remember(key) { mutableStateOf(records.firstOrNull()?.mode.orEmpty()) }
    var running by remember(key) { mutableStateOf(false) }
    var note by remember(key) { mutableStateOf("") }
    val stats = remember(values) { LineStats(values) }
    LaunchedEffect(key, running, vpnActive) {
        if (!running) return@LaunchedEffect
        try {
            val path = cm?.path()
            if (path == null || vpnActive) {
                note = uiText("请先断开 VPN，连接 Wi-Fi 或蜂窝网络。", "Disconnect VPN and use Wi-Fi or cellular.")
                return@LaunchedEffect
            }
            mode = path.second
            values = emptyList()
            val net = path.first
            val dest = withContext(Dispatchers.IO) { InetSocketAddress(net.getByName(server.host), server.port) }
            repeat(20) { i ->
                if (i > 0) delay(500)
                if (cm?.path() != path) {
                    note = uiText("网络已切换，本轮未保存。", "Network changed. Run discarded.")
                    return@LaunchedEffect
                }
                val ms = withContext(Dispatchers.IO) {
                    try {
                        net.socketFactory.createSocket().use { socket ->
                            val start = System.nanoTime()
                            socket.connect(dest, 4000)
                            maxOf(1, ((System.nanoTime() - start) / 1000000).toInt())
                        }
                    } catch (_: SocketTimeoutException) { 0 }
                    catch (_: java.io.IOException) { -1 }
                }
                if (cm?.path() != path) {
                    note = uiText("网络已切换，本轮未保存。", "Network changed. Run discarded.")
                    return@LaunchedEffect
                }
                values = values + ms
            }
            records = (listOf(Record(System.currentTimeMillis(), mode, values)) + records)
                .groupBy { it.mode }.values.flatMap { it.take(5) }.sortedByDescending { it.time }
            prefs.edit().putString(key, records.joinToString("\n") { it.encode() }).apply()
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { note = uiText("网络或地址不可用，本轮未保存。", "Network or host unavailable. Run discarded.") }
        finally { running = false }
    }
    AlertDialog(onDismissRequest = close, title = { Text(uiText("线路诊断", "Line diagnostics")) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(server.name, style = MaterialTheme.typography.titleMedium)
                Text(uiText("SSH 端口 · 20 次 TCP 建连 · 单次限时 4 秒。无需登录，切换网络后请重新测试。",
                    "20 TCP connections to the SSH port, 4 s each. No login. Run again after changing networks."))
                if (vpnActive) Text(uiText("请先断开 VPN 再测直连。", "Disconnect VPN to test the direct path."))
                if (note.isNotEmpty()) Text(note, color = MaterialTheme.colorScheme.error)
                if (mode.isNotEmpty()) {
                    Text(nameOf(mode) + "   ${values.size}/20", style = MaterialTheme.typography.titleSmall)
                    repeat(4) { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(5) { col ->
                                val ms = values.getOrNull(row * 5 + col)
                                val tint = ms?.let { delayColor(it) } ?: MaterialTheme.colorScheme.outline
                                Box(Modifier.weight(1f).heightIn(min = 30.dp).background(tint.copy(alpha = .12f), RoundedCornerShape(6.dp)),
                                    contentAlignment = Alignment.Center) {
                                    Text(when (ms) {
                                        null -> "·"
                                        0 -> uiText("超时", "T/O")
                                        -1 -> uiText("失败", "Err")
                                        else -> ms.toString()
                                    }, color = tint, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    Text(uiText("中位数 ", "Median ") + stats.median.ms() + uiText("   平均 ", "   Avg ") + stats.mean.ms())
                    Text(uiText("最低 ", "Min ") + stats.low.ms() + uiText("   最高 ", "   Max ") + stats.high.ms())
                    Text(uiText("抖动（相邻成功耗时差均值）", "Jitter (mean adjacent difference) ") + stats.jitter.ms())
                    Text(uiText("超时 ${stats.timeouts} 次（${stats.timeoutRate}%） · 其他失败 ${stats.errors} 次",
                        "Timeouts ${stats.timeouts} (${stats.timeoutRate}%) · Errors ${stats.errors}"))
                    val base = records.firstOrNull { it.mode == "C" }?.let { LineStats(it.values).median }
                    if (mode == "W" && base != null && values.isNotEmpty()) {
                        val (one, two) = stats.hints(base)
                        Text(uiText("相对最近蜂窝中位数，约多等 1 秒 $one 次、3 秒 $two 次。仅为重传线索，不能确认丢包。",
                            "Compared with cellular median: +1 s × $one, +3 s × $two. Possible retries only, not measured loss."),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (records.isNotEmpty()) {
                    HorizontalDivider()
                    Text(uiText("历史 · 中位数 / 超时率", "History · median / timeout rate"), style = MaterialTheme.typography.titleSmall)
                    val format = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
                    records.forEach { r ->
                        val data = LineStats(r.values)
                        Text(format.format(Date(r.time)) + "   " + nameOf(r.mode) + "   " + data.median.ms() + " / ${data.timeoutRate}%",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(enabled = !running, onClick = {
                        prefs.edit().remove(key).apply()
                        records = emptyList()
                        values = emptyList()
                        mode = ""
                        note = ""
                    }) { Text(uiText("清除历史", "Clear history")) }
                }
            }
        },
        confirmButton = { Button(enabled = !running && !vpnActive, onClick = { note = ""; running = true }) {
            Text(if (running) uiText("测试中", "Running") else uiText("开始测试", "Start test"))
        } },
        dismissButton = { TextButton(onClick = close) { Text(if (running) uiText("停止", "Stop") else uiText("关闭", "Close")) } })
}
