package com.vpspilot.core.ui.component

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vpspilot.core.model.uiText
import kotlinx.coroutines.launch

class ActiveNodeException : IllegalStateException()

@Composable
fun SelectionBar(ids: Set<Long>, all: Set<Long>, servers: Boolean,
    change: (Set<Long>?) -> Unit, remove: suspend (Set<Long>) -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { change(null) }) { Text(uiText("取消", "Cancel")) }
        Text(uiText("已选 ${ids.size}", "${ids.size} selected"), Modifier.weight(1f))
        TextButton(onClick = { change(if (ids == all) emptySet() else all) }) {
            Text(if (ids == all) uiText("清空", "None") else uiText("全选", "All"))
        }
        TextButton(enabled = ids.isNotEmpty(), onClick = { confirm = true },
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
            Text(uiText("删除", "Delete"))
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { if (!busy) confirm = false },
        title = { Text(if (servers) uiText("删除 ${ids.size} 台服务器？", "Remove ${ids.size} servers?")
            else uiText("删除 ${ids.size} 个节点？", "Delete ${ids.size} nodes?")) },
        text = { Text(if (servers) uiText("仅移除本机配置、登录凭据及关联记录，不会删除远程 VPS。此操作无法撤销。",
            "Removes local profiles, credentials and related records only. Remote VPS instances are unaffected. This cannot be undone.")
            else uiText("将删除所选节点及其本机凭据，无法撤销。", "Selected nodes and local credentials will be permanently removed.")) },
        dismissButton = { TextButton(enabled = !busy, onClick = { confirm = false }) { Text(uiText("取消", "Cancel")) } },
        confirmButton = { TextButton(enabled = !busy && ids.isNotEmpty(), onClick = {
            busy = true
            scope.launch {
                try {
                    remove(ids)
                    change(null)
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: ActiveNodeException) {
                    android.widget.Toast.makeText(context, uiText("包含使用中的节点，请先断开 VPN 或取消勾选该节点", "Disconnect VPN or deselect the active node first."), android.widget.Toast.LENGTH_LONG).show()
                }
                catch (_: Exception) {
                    android.widget.Toast.makeText(context, uiText("删除失败，请重试", "Delete failed. Try again."), android.widget.Toast.LENGTH_LONG).show()
                } finally { busy = false; confirm = false }
            }
        }) { Text(uiText("确认删除", "Delete"), color = MaterialTheme.colorScheme.error) } })
}
