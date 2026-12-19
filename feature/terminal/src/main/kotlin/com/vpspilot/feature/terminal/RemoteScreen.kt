package com.vpspilot.feature.terminal

import com.vpspilot.core.model.uiText
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vpspilot.core.model.ServerRepository
import com.vpspilot.core.security.CredentialStore
import com.vpspilot.data.ssh.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

internal fun safePart(name: String) = name.isNotBlank() && name != "." && name != ".." &&
    name.none { it.isISOControl() || it in "/\\*?[]" }

private val sources = linkedMapOf(
    "system" to "journalctl -q --no-pager -n 200 2>/dev/null || tail -n 200 /var/log/syslog 2>/dev/null || tail -n 200 /var/log/messages",
    "SSH" to "tail -n 200 /var/log/auth.log 2>/dev/null || tail -n 200 /var/log/secure 2>/dev/null || journalctl -q --no-pager -u ssh -u sshd -n 200",
    "kernel" to "journalctl -q --no-pager -k -n 200 2>/dev/null || dmesg | tail -n 200",
    "Xray" to "journalctl -q --no-pager -u xray -n 200"
)

@HiltViewModel
class RemoteViewModel @Inject constructor(
    private val ssh: SshClient,
    private val servers: ServerRepository,
    private val credentials: CredentialStore
) : ViewModel() {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf("")
        private set
    var path by mutableStateOf("/")
        private set
    var files by mutableStateOf(emptyList<RemoteFile>())
        private set
    var preview by mutableStateOf<String?>(null)
    var source by mutableStateOf("system")
        private set
    var output by mutableStateOf("")
        private set
    var title by mutableStateOf("")
        private set
    private var started = false

    fun start(id: Long, logs: Boolean) {
        if (started) return
        started = true
        refresh(id, logs)
    }

    private fun request(id: Long, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = ""
        viewModelScope.launch {
            try {
                val server = servers.observeServers().first().first { it.id == id }
                title = server.name
                val secret = withContext(Dispatchers.IO) { credentials.get(server.credentialAlias) }
                if (secret.isNullOrBlank()) {
                    error = uiText("无法读取服务器凭据", "Could not read credentials")
                    return@launch
                }
                when (val result = ssh.connect(server.sshConfig(secret))) {
                    is ConnectResult.HostKeyConfirmationRequired -> error = uiText("请先返回看板核对主机指纹", "Verify the host key on the dashboard first")
                    is ConnectResult.Failure -> error = uiText("连接失败 · ", "Connection failed · ") + result.error.javaClass.simpleName
                    ConnectResult.Success -> action()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = uiText("操作失败，请检查网络、路径及账号权限 · ", "Check network, path and permissions · ") + e.javaClass.simpleName
            } finally {
                withContext(NonCancellable) { ssh.disconnect() }
                busy = false
            }
        }
    }

    fun refresh(id: Long, logs: Boolean) {
        if (logs) log(id, source) else browse(id, path)
    }

    fun log(id: Long, name: String) = request(id) {
        source = name
        output = ""
        val command = sources.getValue(name)
        val result = ssh.execute("( " + command + " ) 2>/dev/null | tail -c 65536", 15)
        output = result.stdout.ifBlank { uiText("没有可读记录，请检查日志服务和当前用户权限。", "No readable entries. Check service and permissions.") }
    }

    fun browse(id: Long, target: String, folder: String? = null, file: RemoteFile? = null) = request(id) {
        require(target.startsWith("/") && (target == "/" || target.drop(1).split('/').all(::safePart)))
        val sftp = ssh.openSftp()
        try {
            if (file != null) {
                require(safePart(file.name) && (file.mode and 0xf000) == 0x8000)
                val content = sftp.readText(file.path, 65536)
                output = if ('\u0000' in content) uiText("二进制文件无法预览", "Binary file") else content.ifEmpty { uiText("空文件", "Empty file") }
                preview = file.name
            } else {
                if (folder != null) {
                    require(safePart(folder))
                    sftp.mkdir(target.trimEnd('/') + "/" + folder)
                }
                files = sftp.list(target)
                path = target
            }
        } finally {
            withContext(NonCancellable) { sftp.close() }
        }
    }
}

@Composable
fun RemoteScreen(id: Long, logs: Boolean, onExit: () -> Unit, vm: RemoteViewModel = hiltViewModel()) {
    LaunchedEffect(id) { vm.start(id, logs) }
    var folder by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf("") }
    val back: () -> Unit = {
        when {
            vm.preview != null -> vm.preview = null
            !logs && vm.path != "/" && !vm.busy -> vm.browse(id, vm.path.substringBeforeLast('/').ifEmpty { "/" })
            else -> onExit()
        }
    }
    BackHandler(onBack = back)
    val listState = rememberLazyListState()
    LaunchedEffect(vm.path) { listState.scrollToItem(0) }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = back) { Text(uiText("返回", "Back")) }
            TextButton(onClick = onExit) { Text(uiText("回看板", "Dashboard")) }
            if (vm.preview == null) TextButton(enabled = !vm.busy, onClick = { vm.refresh(id, logs) }) { Text(uiText("刷新", "Refresh")) }
        }
        Text((if (logs) uiText("查看日志", "Logs") else uiText("文件管理", "Files")) + " · " + vm.title, style = MaterialTheme.typography.titleLarge)
        if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (vm.error.isNotEmpty()) Text(vm.error, color = MaterialTheme.colorScheme.error)
        if (logs) {
            Row {
                sources.keys.forEach { name ->
                    FilterChip(selected = vm.source == name, enabled = !vm.busy,
                        onClick = { vm.log(id, name) }, label = { Text(when (name) { "system" -> uiText("系统", "System"); "kernel" -> uiText("内核", "Kernel"); else -> name }) })
                }
            }
            OutlinedTextField(value = filter, onValueChange = { filter = it },
                singleLine = true, label = { Text(uiText("筛选日志 · 最近 200 行，最多 64 KiB", "Filter last 200 lines · 64 KiB max")) })
        } else {
            Text(vm.path)
            if (vm.preview == null) TextButton(enabled = !vm.busy, onClick = { folder = "" }) { Text(uiText("新建文件夹", "New folder")) }
            else Text(vm.preview.orEmpty() + uiText(" · 预览前 64 KiB", " · First 64 KiB"))
        }
        if (logs || vm.preview != null) {
            val lines = remember(vm.output, filter) {
                vm.output.lines().filter { it.contains(filter, ignoreCase = true) }
            }
            key(vm.source, filter, vm.preview) {
                LazyColumn {
                    if (lines.isEmpty()) item { Text(uiText("没有匹配的记录", "No matches")) }
                    items(lines) { line ->
                        SelectionContainer { Text(line, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp)) }
                    }
                }
            }
        } else {
            LazyColumn(state = listState) {
                if (!vm.busy && vm.error.isEmpty() && vm.files.isEmpty()) item { Text(uiText("空目录", "Empty directory")) }
                items(vm.files) { f ->
                    val allowed = safePart(f.name) && (f.isDirectory || (f.mode and 0xf000) == 0x8000)
                    Column(Modifier.fillMaxWidth().clickable(enabled = allowed && !vm.busy) {
                        if (f.isDirectory) vm.browse(id, f.path) else vm.browse(id, vm.path, file = f)
                    }.padding(vertical = 10.dp)) {
                        Text(f.name + if (f.isDirectory) "/" else "")
                        Text(f.permissions + "  " + f.size + " B" + if (allowed) "" else uiText(" · 不支持打开", " · Unsupported"),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    folder?.let { name ->
        AlertDialog(onDismissRequest = { folder = null }, title = { Text(uiText("新建文件夹", "New folder")) },
            text = { OutlinedTextField(value = name, onValueChange = { folder = it }, singleLine = true) },
            confirmButton = { TextButton(enabled = safePart(name), onClick = {
                vm.browse(id, vm.path, folder = name)
                folder = null
            }) { Text(uiText("创建", "Create")) } },
            dismissButton = { TextButton(onClick = { folder = null }) { Text(uiText("取消", "Cancel")) } })
    }
}
