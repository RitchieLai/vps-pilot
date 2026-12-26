package com.vpspilot.feature.vpn

import android.content.Intent
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.vpspilot.core.model.DirectAppPolicy
import com.vpspilot.core.model.uiText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun DirectAppPicker(prefs: SharedPreferences, locked: Boolean) {
    val context = LocalContext.current
    var saved by remember { mutableStateOf(prefs.getStringSet(DirectAppPolicy.KEY, emptySet()).orEmpty().toSet()) }
    var open by remember { mutableStateOf(false) }
    FilterChip(
        selected = false, enabled = !locked, onClick = { open = true },
        label = { Text(uiText("应用直连", "Bypass")) }
    )
    if (!open || locked) return
    var draft by remember { mutableStateOf(saved) }
    var query by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<Pair<String,String>>?>(null) }
    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val installed = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == context.packageName || pkg == "android") return@mapNotNull null
                    pkg to runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg)
                }.toMap().toMutableMap()
            if (runCatching { pm.getApplicationInfo("com.tencent.mm", 0) }.isSuccess)
                installed["com.tencent.mm"] = uiText("微信", "WeChat")
            saved.forEach { installed.putIfAbsent(it, it) }
            installed.toList().sortedWith(compareBy({ it.first != "com.tencent.mm" }, { it.first !in saved }, { it.second }))
        }
    }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(uiText("规则模式 · 应用直连", "Bypass in rules mode")) },
        text = {
            Column {
                Text(uiText("所选应用全部流量（包括小程序、网页和 DNS）不经过 VPN，使用本机网络和真实出口。全局模式或系统禁止非 VPN 连接时不生效。",
                    "Selected apps, including embedded pages and DNS, use your real network. Disabled in global mode or VPN lockdown."),
                    style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                    label = { Text(uiText("搜索应用或包名", "Search apps")) })
                val rows = apps
                if (rows == null) LinearProgressIndicator()
                else LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(rows.filter { it.first.contains(query,true) || it.second.contains(query,true) }, key = { it.first }) { (pkg,label) ->
                        Row(Modifier.fillMaxWidth().toggleable(pkg in draft) {
                            draft = if (it) draft + pkg else draft - pkg
                        }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = pkg in draft, onCheckedChange = null)
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(label, maxLines = 1)
                                Text(pkg, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = {
            prefs.edit().putStringSet(DirectAppPolicy.KEY, draft).apply()
            saved = draft
            open = false
        }) { Text(uiText("保存", "Save") + " (" + draft.size + ")") } },
        dismissButton = { TextButton(onClick = { open = false }) { Text(uiText("取消", "Cancel")) } }
    )
}
