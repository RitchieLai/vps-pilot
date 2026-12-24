package com.vpspilot.feature.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vpspilot.core.model.VpnState
import com.vpspilot.core.model.uiText
import com.vpspilot.core.ui.component.VpsCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

internal data class ExitInfo(val flag: String, val country: String, val code: String,
    val ip: String, val asn: String, val org: String, val zone: String, val stamp: String)

private val ipClient by lazy {
    OkHttpClient.Builder().followRedirects(false).callTimeout(8, TimeUnit.SECONDS).build()
}

private fun queryExit(vpn: VpnState): ExitInfo {
    val client: OkHttpClient
    val request: Request
    if (vpn is VpnState.Connected) {
        val port = requireNotNull(vpn.exitQueryPort)
        // Keep TLS hostname verification and SNI, but dial only this session's loopback tunnel.
        client = OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY)
            .dns(object : okhttp3.Dns {
                override fun lookup(hostname: String): List<java.net.InetAddress> {
                    check(hostname == "ipwho.is")
                    return listOf(java.net.InetAddress.getByName("127.0.0.1"))
                }
            }).followRedirects(false).retryOnConnectionFailure(false)
            .callTimeout(10, TimeUnit.SECONDS).build()
        request = Request.Builder().url("https://ipwho.is:$port/").header("Host", "ipwho.is")
            .header("Connection", "close").build()
    } else {
        check(vpn == VpnState.Disconnected || vpn is VpnState.Error)
        client = ipClient
        request = Request.Builder().url("https://ipwho.is/").build()
    }
    return client.newCall(request).execute().use { response ->
        check(response.isSuccessful && !response.body.source().request(65537L))
        val json = JSONObject(response.body.string())
        check(json.optBoolean("success"))
        val network = json.optJSONObject("connection")
        val asn = network?.optLong("asn")?.takeIf { it > 0 }?.let { "AS$it" } ?: "—"
        ExitInfo(json.optJSONObject("flag")?.optString("emoji").orEmpty(),
            json.optString("country", "—"), json.optString("country_code", "—"),
            json.getString("ip"), asn, network?.optString("org")?.takeIf { it.isNotBlank() }
                ?: network?.optString("isp", "—") ?: "—",
            json.optJSONObject("timezone")?.optString("id", "—") ?: "—",
            java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date()))
    }
}

@Composable
internal fun rememberIpPanel(vpn: VpnState): @Composable () -> Unit = key(vpn) {
    val connected = vpn is VpnState.Connected
    val ready = connected || vpn == VpnState.Disconnected || vpn is VpnState.Error
    var revision by remember { mutableStateOf(if (connected) 1 else 0) }
    var pending by remember { mutableStateOf(connected) }
    var result by remember { mutableStateOf<ExitInfo?>(null) }
    LaunchedEffect(revision) {
        if (revision > 0) {
            result = withContext(Dispatchers.IO) { runCatching { queryExit(vpn) }.getOrNull() }
            pending = false
        }
    }
    val refresh = {
        pending = true
        result = null
        revision++
        Unit
    }
    val panel: @Composable () -> Unit = { IpInfoCard(result, pending, revision, refresh, connected, ready) }
    panel
}

@Composable
private fun IpInfoCard(result: ExitInfo?, pending: Boolean, revision: Int, refresh: () -> Unit, connected: Boolean, ready: Boolean) {
    var visible by remember(result) { mutableStateOf(false) }
    VpsCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PanelTitle(Icons.Outlined.LocationOn, Color(0xFF438BFA), uiText("IP 信息", "IP information")) {
                IconButton(enabled = ready && !pending, onClick = refresh) {
                    if (pending) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Outlined.Refresh, uiText("刷新 IP", "Refresh IP"))
                }
            }
            HorizontalDivider()
            val data = result
            if (data == null) {
                Text(when {
                    !ready -> uiText("等待 VPN 状态更新…", "Waiting for VPN…")
                    pending -> uiText("正在查询 VPN 出口…", "Checking VPN exit…").takeIf { connected } ?: uiText("查询中…", "Checking…")
                    connected -> uiText("VPN 出口查询失败，请刷新重试", "VPN exit lookup failed. Tap refresh to retry.")
                    revision > 0 -> uiText("查询失败，请点刷新重试", "Lookup failed. Tap refresh to retry.")
                    else -> uiText("点刷新，通过 ipwho.is 查询本机 Pilot 出口。", "Tap refresh to check Pilot’s public IP via ipwho.is.")
                }, style = MaterialTheme.typography.bodyMedium)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(data.flag, fontSize = 32.sp)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(data.country, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(data.code, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(uiText("IP 地址", "IP address"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(if (visible) data.ip else "•••.•••.•••.•••", Modifier.weight(1f), textAlign = TextAlign.End)
                    IconButton(onClick = { visible = !visible }) {
                        Icon(if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            if (visible) uiText("隐藏", "Hide") else uiText("查看", "Reveal"))
                    }
                }
                IpField("ASN", data.asn)
                IpField(uiText("组织", "Organization"), data.org)
                IpField(uiText("时区", "Time zone"), data.zone)
                Text((if (connected) uiText("VPN 出口 · ", "VPN exit · ") else uiText("本机 Pilot 出口 · ", "Pilot app egress · ")) + data.stamp + " · ipwho.is",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun IpField(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1f), textAlign = TextAlign.End, fontWeight = FontWeight.Medium)
    }
}
