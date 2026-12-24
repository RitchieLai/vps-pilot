package com.vpspilot.feature.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vpspilot.core.model.DashboardData
import com.vpspilot.core.model.uiText
import com.vpspilot.core.ui.component.VpsCard
import com.vpspilot.core.ui.util.formatBytes
import com.vpspilot.core.ui.util.formatBytesPerSec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val coral = Color(0xFFF38A60)
private val blue = Color(0xFF438BFA)

@Composable
internal fun PanelTitle(icon: ImageVector, tint: Color, title: String, actions: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.background(tint.copy(.12f), RoundedCornerShape(10.dp)).padding(8.dp).size(21.dp), tint)
        Text(title, Modifier.weight(1f).padding(horizontal = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        actions()
    }
}

@Composable
fun NetworkChartCard(vpn: com.vpspilot.core.model.VpnState, traffic: NodeTraffic, ssh: () -> Unit, logs: () -> Unit) {
    val session = vpn as? com.vpspilot.core.model.VpnState.Connected
    val current = traffic.takeIf { session != null && it.session == session }
    val samples = current?.samples.orEmpty()
    val sent = current?.sent
    val received = current?.received
    val last = samples.lastOrNull()
    VpsCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            PanelTitle(Icons.Outlined.Speed, coral, uiText("流量统计", "Traffic")) {
                OutlinedButton(onClick = ssh, shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 9.dp)) { Text(uiText("连接 ›", "SSH ›")) }
                Spacer(Modifier.width(6.dp))
                OutlinedButton(onClick = logs, shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 9.dp)) { Text(uiText("日志 ›", "Logs ›")) }
            }
            Spacer(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outline.copy(.18f)))
            if (session == null) {
                Text(uiText("VPN 未连接，连接后显示节点流量", "Connect VPN to view node traffic"),
                    style = MaterialTheme.typography.bodyMedium)
                return@Column
            }
            Text(session.nodeName + uiText(" · 本次 VPN 连接", " · Current VPN session"),
                style = MaterialTheme.typography.bodySmall)
            TrafficPlot(samples)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat(Icons.Outlined.ArrowUpward, coral, uiText("上传速度", "Upload"), rate(last?.up))
                Stat(Icons.Outlined.CloudUpload, coral, uiText("累计上传", "Sent"), sent?.let { formatBytes(it) } ?: "—")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat(Icons.Outlined.ArrowDownward, blue, uiText("下载速度", "Download"), rate(last?.down))
                Stat(Icons.Outlined.CloudDownload, blue, uiText("累计下载", "Received"), received?.let { formatBytes(it) } ?: "—")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat(Icons.Outlined.TrendingUp, Color(0xFF39A467), uiText("上传峰值", "Peak up"), rate(samples.mapNotNull { it.up }.maxOrNull()))
                Stat(Icons.Outlined.TrendingDown, Color(0xFFE56062), uiText("下载峰值", "Peak down"), rate(samples.mapNotNull { it.down }.maxOrNull()))
            }
        }
    }
}

private fun rate(value: Long?) = value?.let { formatBytesPerSec(it) } ?: "—"

@Composable
private fun RowScope.Stat(icon: ImageVector, color: Color, label: String, value: String) {
    Row(Modifier.weight(1f).border(1.dp, MaterialTheme.colorScheme.outline.copy(.25f), RoundedCornerShape(12.dp)).background(color.copy(.075f), RoundedCornerShape(12.dp)).padding(9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (LocalDensity.current.fontScale < 1.3f) {
            Icon(icon, null, Modifier.background(color.copy(.18f), CircleShape).padding(6.dp).size(17.dp), color)
            Spacer(Modifier.width(7.dp))
        }
        Column {
            Text(label, fontSize = 12.sp, lineHeight = 16.sp)
            Text(value, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TrafficPlot(samples: List<TrafficSample>) {
    val end = samples.lastOrNull()?.at ?: System.currentTimeMillis()
    val top = maxOf(1024L, samples.maxOfOrNull { maxOf(it.up ?: 0L, it.down ?: 0L) } ?: 0L)
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val stamp = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    Column(Modifier.fillMaxWidth().border(1.dp, ink.copy(.20f), RoundedCornerShape(12.dp)).background(ink.copy(.045f), RoundedCornerShape(12.dp)).padding(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(uiText("10 分钟", "10 min"), Modifier.background(ink.copy(.09f), CircleShape).padding(horizontal = 9.dp), fontSize = 12.sp)
            Text(uiText("● 上传", "● Up"), color = coral, fontSize = 12.sp)
            Text(uiText("● 下载", "● Down"), color = blue, fontSize = 12.sp)
        }
        Row {
            Column(Modifier.height(110.dp).padding(end = 5.dp), verticalArrangement = Arrangement.SpaceBetween) {
                listOf(rate(top), rate(top / 2), "0").forEach { Text(it, fontSize = 10.sp, color = ink) }
            }
            Column(Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize().padding(vertical = 10.dp)) {
                        val w = size.width
                        val h = size.height
                        for (i in 0..4) {
                            val x = w * i / 4
                            val y = h * i / 4
                            drawLine(ink.copy(.14f), Offset(x, 0f), Offset(x, h))
                            drawLine(ink.copy(.14f), Offset(0f, y), Offset(w, y))
                        }
                        fun series(color: Color, select: (TrafficSample) -> Long?) {
                            var prev: Offset? = null
                            for (s in samples) {
                                val p = select(s)?.let { Offset(w * (1f - (end - s.at) / 600000f), h * (1f - it.toFloat() / top)) }
                                if (p != null) {
                                    prev?.let { drawLine(color, it, p, 1.7.dp.toPx()) }
                                    drawCircle(color, 1.6.dp.toPx(), p)
                                }
                                prev = p
                            }
                        }
                        series(coral) { it.up }
                        series(blue) { it.down }
                    }
                    if (samples.none { it.up != null || it.down != null }) Text(uiText("等待采样", "Sampling…"), fontSize = 12.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    for (i in 2 downTo 0) Text(stamp.format(Date(end - i * 300000L)), color = ink, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
fun SiteLatencyCard(state: DashboardUiState, isTesting: Boolean, onRetest: () -> Unit, onSingle: (String) -> Unit, onSites: (List<String>) -> Unit, modifier: Modifier = Modifier) {
    var edit by rememberSaveable { mutableStateOf(0) }
    if (edit != 0) SiteEditor(state.targets, edit == 1, { edit = 0 }) {
        edit = 0
        onSites(it)
    }
    VpsCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PanelTitle(Icons.Outlined.Wifi, blue, uiText("延迟测试", "Latency test")) {
                IconButton(onClick = { edit = 1 }) {
                    Icon(Icons.Outlined.Add, uiText("添加网站", "Add website"))
                }
                IconButton(onClick = { edit = 2 }, enabled = state.targets.isNotEmpty()) {
                    Icon(Icons.Outlined.Remove, uiText("删除网站", "Remove websites"))
                }
                IconButton(onClick = onRetest, enabled = !isTesting) {
                    if (isTesting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Outlined.Refresh, uiText("刷新延迟", "Refresh latency"))
                }
            }
            Text(state.probeLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
                val capacity = ((maxWidth.value + 5f) / (48f * scale + 5f)).toInt().coerceIn(1, 6)
                // Balance six sites into two equal rows when one row would truncate labels.
                val columns = if (state.targets.size == 6 && capacity in 3..5) 3 else capacity
                val tileWidth = minOf((maxWidth - 5.dp * (columns - 1)) / columns, (68f * scale).dp)
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    state.targets.chunked(columns).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)) {
                            row.forEach { name ->
                                val ms = state.results[name]
                                val ink = MaterialTheme.colorScheme.onSurfaceVariant
                                val tint = when {
                                    name !in state.results -> ink
                                    ms == null || ms > 500 -> MaterialTheme.colorScheme.error
                                    ms >= 200 -> Color(0xFFCE8614)
                                    else -> Color(0xFF289B55)
                                }
                                val busy = state.activeSite == name
                                val shape = RoundedCornerShape(9.dp)
                                Column(
                                    Modifier.width(tileWidth).clip(shape).background(ink.copy(.065f))
                                        .clickable(enabled = !busy, role = Role.Button,
                                            onClickLabel = uiText("重新测量 $name", "Retest $name")) { onSingle(name) }
                                        .padding(vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    if ('.' in name) RemoteMark(name) else SiteMark(name)
                                    Text(name.removePrefix("www."), color = ink, fontSize = 10.sp, lineHeight = 13.sp,
                                        letterSpacing = 0.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                    Box(
                                        Modifier.width(42.dp).height(20.dp)
                                            .background(tint.copy(alpha = .13f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 2.dp),
                                        contentAlignment = Alignment.Center
                                        ) {
                                        if (busy) CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
                                        else BasicText(
                                            text = when {
                                                ms != null -> "${ms}ms"
                                                name in state.results -> uiText("超时", "Timeout")
                                                else -> "—"
                                            },
                                            style = TextStyle(color = tint, fontWeight = FontWeight.SemiBold),
                                            maxLines = 1, softWrap = false,
                                            autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = 12.sp, stepSize = .5.sp)
                                        )
                                    }
                                }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.width(tileWidth)) }
                        }
                    }
                }
            }
        }
    }
}
