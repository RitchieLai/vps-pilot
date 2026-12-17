package com.vpspilot.feature.servers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AuthType.entries.forEach { type ->
                    FilterChip(
                        selected = form.authType == type,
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
                    FormTextField(
                        label = "私钥",
                        value = form.privateKey,
                        onValueChange = { form = form.copy(privateKey = it) },
                        singleLine = false,
                        placeholder = "-----BEGIN OPENSSH PRIVATE KEY-----",
                        error = if (showErrors) errors[FormField.PRIVATE_KEY] else null
                    )
                    FormTextField(
                        label = "私钥口令（可选）",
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
                helper = "留空则首次连接时确认。指纹变化会阻止连接并提示核验。"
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
