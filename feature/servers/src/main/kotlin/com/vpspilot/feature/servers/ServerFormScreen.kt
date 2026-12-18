package com.vpspilot.feature.servers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.vpspilot.core.design.theme.Spacing
import com.vpspilot.core.ui.component.FormSectionTitle
import com.vpspilot.core.ui.component.FormSwitchRow
import com.vpspilot.core.ui.component.FormTextField
import com.vpspilot.core.ui.component.FormSpacer

/**
 * 服务器添加 / 编辑表单。
 *
 * 字段：名称、地址、端口、用户名、认证方式（密码/私钥）、
 * 密码或私钥+口令、可选 Host Key 指纹。
 */
@Composable
fun ServerFormScreen(
    modifier: Modifier = Modifier,
    initial: ServerForm = ServerForm(),
    onCancel: () -> Unit = {},
    onSave: (ServerForm) -> Unit = {}
) {
    var form by remember { mutableStateOf(initial) }
    var showErrors by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var keyError by remember { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            reading = true
            keyError = null
            form = form.copy(privateKey = "", passphrase = "")
            try {
                val key = withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openInputStream(uri)).use { ServerFormValidator.readKey(it) }
                }
                form = form.copy(privateKey = key)
            } catch (e: ServerFormValidator.PublicKeySelected) {
                keyError = ServerFormValidator.PUBLIC_HINT
            } catch (e: IllegalArgumentException) {
                keyError = "请选择单个 OpenSSH 或 PEM 私钥（最大 64 KB），不要选择 .pub 公钥或 PPK。"
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                keyError = "无法读取文件，请重新选择本机文件。"
            } finally { reading = false }
        }
    }

    val errors = ServerFormValidator.validate(form)
    val hasErrors = errors.isNotEmpty()

    Column(modifier = modifier.fillMaxSize()) {
        // 顶栏
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.xl),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (form.isEditing) "编辑服务器" else "添加服务器",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            TextButton(onClick = onCancel) { Text("取消") }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FormTextField(
                label = "名称",
                value = form.alias,
                onValueChange = { form = form.copy(alias = it) },
                placeholder = "如：香港-主力",
                error = if (showErrors) errors[FormField.ALIAS] else null
            )

            FormTextField(
                label = "主机地址",
                value = form.host,
                onValueChange = { form = form.copy(host = it) },
                placeholder = "192.0.2.10 或 example.com",
                error = if (showErrors) errors[FormField.HOST] else null
            )

            FormTextField(
                label = "端口",
                value = form.port,
                onValueChange = { form = form.copy(port = it) },
                placeholder = "22",
                error = if (showErrors) errors[FormField.PORT] else null,
                keyboardType = KeyboardType.Number
            )

            FormTextField(
                label = "用户名",
                value = form.username,
                onValueChange = { form = form.copy(username = it) },
                placeholder = "root",
                error = if (showErrors) errors[FormField.USERNAME] else null
            )

            FormSectionTitle("认证方式")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AuthType.entries.forEach { type ->
                    FilterChip(
                        selected = form.authType == type, enabled = !reading, modifier = Modifier.fillMaxWidth(),
                        onClick = { form = form.copy(authType = type) },
                        label = { Text(type.displayName) }
                    )
                }
            }

            when (form.authType) {
                AuthType.PASSWORD -> FormTextField(
                    label = "密码",
                    value = form.password,
                    onValueChange = { form = form.copy(password = it) },
                    isPassword = true,
                    error = if (showErrors) errors[FormField.PASSWORD] else null,
                    helper = "密码会加密存储在 Android Keystore 中"
                )

                AuthType.PRIVATE_KEY -> {
                    OutlinedButton(
                        onClick = { picker.launch(arrayOf("*/*")) },
                        enabled = !reading,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (reading) "读取中…" else "从手机选择 SSH 私钥文件") }
                    Text("选择 id_ed25519、id_rsa 或 PEM 私钥，也可以在下方粘贴。公钥 .pub 留在服务器端。",
                        style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(
                        enabled = !reading,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            try {
                                val clip = context.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip
                                val raw = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                                if (raw.isNullOrBlank()) {
                                    keyError = "剪贴板没有可读取的文本，请重新复制私钥或选择文件。"
                                } else {
                                    require(raw.length <= 65536)
                                    val key = ServerFormValidator.readKey(raw.byteInputStream())
                                    form = form.copy(privateKey = key, passphrase = "")
                                    keyError = null
                                }
                            } catch (e: ServerFormValidator.PublicKeySelected) {
                                keyError = ServerFormValidator.PUBLIC_HINT
                            } catch (e: IllegalArgumentException) {
                                keyError = "未载入。请复制完整的 OpenSSH 或 PEM 私钥，包含 BEGIN 和 END 行，最大 64 KB。"
                            } catch (e: Exception) {
                                keyError = "无法读取剪贴板，请重新复制或选择文件。"
                            }
                        }
                    ) { Text(if (form.privateKey.isEmpty()) "从剪贴板粘贴私钥" else "从剪贴板替换私钥") }
                    if (keyError != null) Text(keyError.orEmpty(), color = MaterialTheme.colorScheme.error)
                    if (ServerFormValidator.isPemLike(form.privateKey)) {
                        Text("已载入私钥 · " + ServerFormValidator.normalizeKey(form.privateKey).lines().size + " 行",
                            color = MaterialTheme.colorScheme.primary)
                    }
                    if (form.privateKey.isNotEmpty()) {
                        TextButton(enabled = !reading, onClick = {
                            form = form.copy(privateKey = "", passphrase = "")
                            keyError = null
                        }) { Text("清除私钥") }
                    }
                    FormTextField(
                        modifier = Modifier.heightIn(max = 144.dp),
                        label = "粘贴 SSH 私钥",
                        value = form.privateKey,
                        enabled = !reading,
                        isPassword = true,
                        keyboardType = KeyboardType.Password,
                        onValueChange = {
                            when {
                                it.length > 65536 -> keyError = "私钥不能超过 64 KB"
                                ServerFormValidator.isPublicKey(it) -> keyError = ServerFormValidator.PUBLIC_HINT
                                else -> {
                                    keyError = null
                                    form = form.copy(privateKey = it, passphrase = "")
                                }
                            }
                        },
                        singleLine = false,
                        placeholder = "-----BEGIN OPENSSH PRIVATE KEY-----",
                        error = if (showErrors && keyError == null) errors[FormField.PRIVATE_KEY] else null
                    )
                    FormTextField(
                        label = "私钥口令 Passphrase（可选）", keyboardType = KeyboardType.Password,
                        value = form.passphrase,
                        onValueChange = { form = form.copy(passphrase = it) },
                        isPassword = true,
                        helper = "私钥未加密则留空"
                    )
                }
            }

            FormSectionTitle("安全")
            FormTextField(
                label = "Host Key 指纹（可选）",
                value = form.hostKeyFingerprint,
                onValueChange = { form = form.copy(hostKeyFingerprint = it) },
                error = errors[FormField.FINGERPRINT],
                helper = "填写服务器主机指纹 SHA256:… 或 64 位十六进制。首次未填时需通过 VPS 控制台核验。"
            )

            FormSpacer(24)
        }

        // 底部按钮
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.xl),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f)
            ) { Text("取消") }

            Button(
                onClick = {
                    if (hasErrors) showErrors = true else onSave(form)
                },
                modifier = Modifier.weight(1f)
            ) { Text(if (form.isEditing) "保存" else "添加") }
        }
    }
}
