package com.vpspilot.feature.servers

import com.vpspilot.core.model.uiText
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
                keyError = uiText("请选择单个 OpenSSH 或 PEM 私钥（最大 64 KB），不要选择 .pub 公钥或 PPK。", "Choose one OpenSSH or PEM private key (64 KB max). Public keys and PPK are unsupported.")
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                keyError = uiText("无法读取文件，请重新选择本机文件。", "Cannot read file. Choose a local file.")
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
                text = if (form.isEditing) uiText("编辑服务器", "Edit server") else uiText("添加服务器", "Add server"),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            TextButton(onClick = onCancel) { Text(uiText("取消", "Cancel")) }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FormTextField(
                label = uiText("名称", "Name"),
                value = form.alias,
                onValueChange = { form = form.copy(alias = it) },
                placeholder = uiText("如：香港-主力", "e.g. Tokyo"),
                error = if (showErrors) errors[FormField.ALIAS] else null
            )

            FormTextField(
                label = uiText("主机地址", "Host"),
                value = form.host,
                onValueChange = { form = form.copy(host = it, hostKeyFingerprint = if (it == initial.host && form.port == initial.port) initial.hostKeyFingerprint else "") },
                placeholder = uiText("192.0.2.10 或 example.com", "192.0.2.10 or example.com"),
                error = if (showErrors) errors[FormField.HOST] else null
            )

            FormTextField(
                label = uiText("端口", "Port"),
                value = form.port,
                onValueChange = { form = form.copy(port = it, hostKeyFingerprint = if (it == initial.port && form.host == initial.host) initial.hostKeyFingerprint else "") },
                placeholder = "22",
                error = if (showErrors) errors[FormField.PORT] else null,
                keyboardType = KeyboardType.Number
            )

            FormTextField(
                label = uiText("用户名", "Username"),
                value = form.username,
                onValueChange = { form = form.copy(username = it) },
                placeholder = "root",
                error = if (showErrors) errors[FormField.USERNAME] else null
            )

            FormSectionTitle(uiText("认证方式", "Authentication"))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AuthType.entries.forEach { type ->
                    FilterChip(
                        selected = form.authType == type, enabled = !reading, modifier = Modifier.fillMaxWidth(),
                        onClick = { form = form.copy(authType = type) },
                        label = { Text(if (type == AuthType.PASSWORD) uiText("密码认证", "Password") else uiText("SSH Key（私钥）", "SSH private key")) }
                    )
                }
            }

            if (form.isEditing) Text(
                if (form.host == form.originalHost && form.authType == form.originalAuth)
                    uiText("凭据留空沿用已保存的密码或私钥。更换私钥时请一并填写所需口令。", "Leave blank to keep saved credentials. Supply the passphrase with a replacement key.")
                else uiText("主机或认证方式已更改，请重新提供凭据。", "Host or authentication changed. Enter credentials again."),
                style = MaterialTheme.typography.bodySmall)
            when (form.authType) {
                AuthType.PASSWORD -> FormTextField(
                    label = uiText("密码", "Password"),
                    value = form.password,
                    onValueChange = { form = form.copy(password = it) },
                    isPassword = true,
                    error = if (showErrors) errors[FormField.PASSWORD] else null,
                    helper = uiText("密码会加密存储在 Android Keystore 中", "Encrypted using Android Keystore")
                )

                AuthType.PRIVATE_KEY -> {
                    OutlinedButton(
                        onClick = { picker.launch(arrayOf("*/*")) },
                        enabled = !reading,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (reading) uiText("读取中…", "Reading…") else uiText("从手机选择 SSH 私钥文件", "Choose SSH private key")) }
                    Text(uiText("选择 id_ed25519、id_rsa 或 PEM 私钥，也可以在下方粘贴。公钥 .pub 留在服务器端。", "Choose id_ed25519, id_rsa or PEM, or paste below. Keep the public key on your server."),
                        style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(
                        enabled = !reading,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            try {
                                val clip = context.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip
                                val raw = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                                if (raw.isNullOrBlank()) {
                                    keyError = uiText("剪贴板没有可读取的文本，请重新复制私钥或选择文件。", "Clipboard has no readable text. Copy a key or choose a file.")
                                } else {
                                    require(raw.length <= 65536)
                                    val key = ServerFormValidator.readKey(raw.byteInputStream())
                                    form = form.copy(privateKey = key, passphrase = "")
                                    keyError = null
                                }
                            } catch (e: ServerFormValidator.PublicKeySelected) {
                                keyError = ServerFormValidator.PUBLIC_HINT
                            } catch (e: IllegalArgumentException) {
                                keyError = uiText("未载入。请复制完整的 OpenSSH 或 PEM 私钥，包含 BEGIN 和 END 行，最大 64 KB。", "Include the complete OpenSSH or PEM key with BEGIN and END lines (64 KB max).")
                            } catch (e: Exception) {
                                keyError = uiText("无法读取剪贴板，请重新复制或选择文件。", "Clipboard unavailable. Copy again or select a file.")
                            }
                        }
                    ) { Text(if (form.privateKey.isEmpty()) uiText("从剪贴板粘贴私钥", "Paste private key") else uiText("从剪贴板替换私钥", "Replace from clipboard")) }
                    if (keyError != null) Text(keyError.orEmpty(), color = MaterialTheme.colorScheme.error)
                    if (ServerFormValidator.isPemLike(form.privateKey)) {
                        Text(uiText("已载入私钥 · ", "Private key loaded · ") + ServerFormValidator.normalizeKey(form.privateKey).lines().size + uiText(" 行", " lines"),
                            color = MaterialTheme.colorScheme.primary)
                    }
                    if (form.privateKey.isNotEmpty()) {
                        TextButton(enabled = !reading, onClick = {
                            form = form.copy(privateKey = "", passphrase = "")
                            keyError = null
                        }) { Text(uiText("清除私钥", "Clear key")) }
                    }
                    FormTextField(
                        modifier = Modifier.heightIn(max = 144.dp),
                        label = uiText("粘贴 SSH 私钥", "SSH private key"),
                        value = form.privateKey,
                        enabled = !reading,
                        isPassword = true,
                        keyboardType = KeyboardType.Password,
                        onValueChange = {
                            when {
                                it.length > 65536 -> keyError = uiText("私钥不能超过 64 KB", "64 KB maximum")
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
                        label = uiText("私钥口令 Passphrase（可选）", "Passphrase (optional)"), keyboardType = KeyboardType.Password,
                        value = form.passphrase,
                        onValueChange = { form = form.copy(passphrase = it) },
                        isPassword = true,
                        helper = uiText("私钥未加密则留空", "Leave blank for an unencrypted key")
                    )
                }
            }

            FormSectionTitle(uiText("安全", "Security"))
            FormTextField(
                label = uiText("Host Key 指纹（可选）", "Host key fingerprint (optional)"),
                value = form.hostKeyFingerprint,
                onValueChange = { form = form.copy(hostKeyFingerprint = it) },
                error = errors[FormField.FINGERPRINT],
                helper = uiText("填写服务器主机指纹 SHA256:… 或 64 位十六进制。首次未填时需通过 VPS 控制台核验。", "Enter SHA256:… or 64 hex digits. If blank, verify through the VPS console on first use.")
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
            ) { Text(uiText("取消", "Cancel")) }

            Button(
                onClick = {
                    if (hasErrors) showErrors = true else onSave(form)
                },
                modifier = Modifier.weight(1f)
            ) { Text(if (form.isEditing) uiText("保存", "Save") else uiText("添加", "Add")) }
        }
    }
}
