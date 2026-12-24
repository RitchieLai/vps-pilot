package com.vpspilot.feature.dashboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vpspilot.core.model.uiText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import android.graphics.BitmapFactory
import java.io.File
import java.util.concurrent.TimeUnit

internal fun siteName(raw: String): String? {
    val input = raw.trim()
    if (input.any { it.isWhitespace() } || '@' in input) return null
    val url = (if ("://" in input) input else "https://$input").toHttpUrlOrNull() ?: return null
    val host = url.host
    if (url.port != (if (url.isHttps) 443 else 80) || host.length > 240 ||
        !host.matches(Regex("([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?[.])+[a-z][a-z0-9-]{1,62}")) ||
        host.substringAfterLast('.') in setOf("local", "localhost", "internal", "lan")) return null
    return when (host.removePrefix("www.")) {
        "x.com", "twitter.com", "mobile.twitter.com", "mobile.x.com" -> "X"
        "google.com" -> "Google"
        "github.com" -> "GitHub"
        "chatgpt.com" -> "ChatGPT"
        "gemini.google.com" -> "Gemini"
        "youtube.com" -> "YouTube"
        else -> host
    }
}

@Composable
internal fun SiteEditor(names: List<String>, add: Boolean, dismiss: () -> Unit, save: (List<String>) -> Unit) {
    var raw by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    val site = remember(raw) { siteName(raw) }
    val duplicate = site != null && site in names
    val title = if (add) uiText("添加网站", "Add website") else uiText("删除网站", "Remove websites")
    AlertDialog(onDismissRequest = dismiss, title = { Text(title) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (add) {
                OutlinedTextField(value = raw, onValueChange = { raw = it }, singleLine = true,
                    label = { Text(uiText("域名或网址", "Domain or URL")) },
                    placeholder = { Text("www.apple.com") })
                Text(when {
                    duplicate -> uiText("此网站已添加", "Already added")
                    site == null && raw.isNotBlank() -> uiText("请输入有效的公开网站域名", "Enter a public website domain")
                    else -> uiText("仅保留域名，用 HTTPS 测试并从该站获取图标。", "Only the host is saved. Tests and icon requests use HTTPS.")
                }, style = MaterialTheme.typography.bodySmall)
            } else names.forEach { name ->
                Row(Modifier.fillMaxWidth().toggleable(name in selected) {
                    selected = if (it) selected + name else selected - name
                }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(name in selected, onCheckedChange = null)
                    Text(name, Modifier.padding(start = 12.dp))
                }
            }
        }
    }, confirmButton = {
        TextButton(enabled = if (add) site != null && !duplicate else selected.isNotEmpty(), onClick = {
            save(if (add) names + requireNotNull(site) else names.filterNot { it in selected })
        }) { Text(if (add) uiText("添加", "Add") else uiText("确认删除", "Remove")) }
    }, dismissButton = { TextButton(onClick = dismiss) { Text(uiText("取消", "Cancel")) } })
}

private val icons by lazy {
    OkHttpClient.Builder().followRedirects(false).callTimeout(4, TimeUnit.SECONDS)
        .dns(object : okhttp3.Dns {
            override fun lookup(hostname: String) = okhttp3.Dns.SYSTEM.lookup(hostname).filterNot {
                it.isLoopbackAddress || it.isLinkLocalAddress || it.isSiteLocalAddress ||
                    it.isAnyLocalAddress || it.isMulticastAddress ||
                    (it.address.size == 16 && (it.address[0].toInt() and 254) == 252) ||
                    (it.address.size == 4 && it.address[0].toInt() == 100 && (it.address[1].toInt() and 192) == 64)
            }.ifEmpty { throw java.net.UnknownHostException() }
        }).build()
}

private fun decodeIcon(bytes: ByteArray): android.graphics.Bitmap? {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    if (opts.outWidth !in 1..1024 || opts.outHeight !in 1..1024) return null
    opts.inJustDecodeBounds = false
    while (maxOf(opts.outWidth, opts.outHeight) / opts.inSampleSize.coerceAtLeast(1) > 128)
        opts.inSampleSize = opts.inSampleSize.coerceAtLeast(1) * 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}

private fun icon(dir: File, host: String): android.graphics.Bitmap? {
    val file = File(dir, "site-$host")
    val age = System.currentTimeMillis() - file.lastModified()
    if (file.exists() && age in 0L until (if (file.length() == 0L) 3600000L else 604800000L))
        return if (file.length() == 0L) null else decodeIcon(file.readBytes())
    for (path in listOf("/favicon.ico", "/apple-touch-icon.png", "/favicon.png")) {
        val bytes = runCatching {
            icons.newCall(Request.Builder().url("https://$host$path").build()).execute().use {
                if (!it.isSuccessful || it.body.source().request(262145L)) null else it.body.bytes()
            }
        }.getOrNull() ?: continue
        val bitmap = decodeIcon(bytes) ?: continue
        file.writeBytes(bytes)
        return bitmap
    }
    if (file.length() > 0L) {
        file.setLastModified(System.currentTimeMillis())
        return decodeIcon(file.readBytes())
    }
    file.writeBytes(byteArrayOf())
    return null
}

@Composable
internal fun RemoteMark(host: String) = key(host) {
    val dir = LocalContext.current.cacheDir
    val bitmap by produceState<android.graphics.Bitmap?>(null, host) {
        value = withContext(Dispatchers.IO) { runCatching { icon(dir, host) }.getOrNull() }
    }
    val image = bitmap
    if (image != null) Image(image.asImageBitmap(), null, Modifier.size(21.dp))
    else Box(Modifier.size(21.dp), contentAlignment = Alignment.Center) {
        Text(host.removePrefix("www.").take(1).uppercase(), style = MaterialTheme.typography.titleLarge)
    }
}
