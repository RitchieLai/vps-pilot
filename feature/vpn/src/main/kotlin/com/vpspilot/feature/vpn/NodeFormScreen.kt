package com.vpspilot.feature.vpn

import com.vpspilot.core.model.uiText
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import com.vpspilot.core.ui.component.FormSpacer
import com.vpspilot.core.ui.component.FormTextField

/**
 * 节点添加 / 编辑表单。
 *
 * 支持 VLESS（TCP/TLS/REALITY/WS/gRPC）与 Hysteria2。
 */
@Composable
fun NodeFormScreen(
    modifier: Modifier = Modifier,
    initial: NodeForm = NodeForm(),
    onCancel: () -> Unit = {},
    onSave: (NodeForm) -> Unit = {}
) {
    var form by remember { mutableStateOf(initial) }
    var showErrors by remember { mutableStateOf(false) }
    val errors = NodeFormValidator.validate(form)

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.xl),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (form.isEditing) uiText("编辑节点", "Edit node") else uiText("添加节点", "Add node"),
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
                label = uiText("节点名称", "Node name"),
                value = form.name,
                onValueChange = { form = form.copy(name = it) },
                placeholder = uiText("如：香港-HY2", "e.g. Tokyo-HY2"),
                error = if (showErrors) errors["name"] else null
            )

            FormSectionTitle(uiText("协议", "Protocol"))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NodeProtocolUi.entries.forEach { p ->
                    FilterChip(
                        selected = form.protocol == p,
                        onClick = { form = form.copy(protocol = p) },
                        label = { Text(p.displayName) }
                    )
                }
            }

            FormTextField(
                label = uiText("服务器地址", "Server address"),
                value = form.server,
                onValueChange = { form = form.copy(server = it) },
                error = if (showErrors) errors["server"] else null
            )

            FormTextField(
                label = uiText("端口", "Port"),
                value = form.port,
                onValueChange = { form = form.copy(port = it) },
                keyboardType = KeyboardType.Number,
                error = if (showErrors) errors["port"] else null
            )

            FormTextField(
                label = if (form.protocol == NodeProtocolUi.VLESS) "UUID" else uiText("密码", "Password"),
                value = form.credential,
                onValueChange = { form = form.copy(credential = it) },
                isPassword = true,
                error = if (showErrors) errors["credential"] else null,
                helper = uiText("校验通过后加密存入 Keystore", "Encrypted after validation")
            )

            if (form.protocol == NodeProtocolUi.HYSTERIA2) {
                FormSectionTitle("TLS · QUIC")
                FormTextField(label = "SNI", value = form.sni, onValueChange = { form = form.copy(sni = it.trim()) })
                FormTextField(label = uiText("证书 SHA-256 指纹（可选）", "Certificate SHA-256 (optional)"),
                    value = form.pin, onValueChange = { form = form.copy(pin = it.trim()) },
                    error = if (showErrors) errors["pin"] else null)
                FormTextField(label = uiText("Salamander 混淆密码（可选）", "Salamander password (optional)"),
                    value = form.salamander, isPassword = true, keyboardType = KeyboardType.Password,
                    onValueChange = { form = form.copy(salamander = it) })
                FormTextField(label = uiText("跳跃端口（可选）", "Port hopping (optional)"),
                    placeholder = "20000-20100", value = form.hyPorts,
                    onValueChange = { form = form.copy(hyPorts = it.trim()) },
                    error = if (showErrors) errors["hyPorts"] else null)
            }

            // ── VLESS 专属 ──
            if (form.protocol == NodeProtocolUi.VLESS) {
                FormSectionTitle(uiText("传输层安全", "Transport security"))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NodeSecurityUi.entries.forEach { s ->
                        FilterChip(
                            selected = form.security == s,
                            onClick = { form = form.copy(security = s) },
                            label = { Text(s.displayName) }
                        )
                    }
                }

                if (form.security != NodeSecurityUi.NONE) {
                    FormTextField(
                        label = "SNI",
                        value = form.sni,
                        onValueChange = { form = form.copy(sni = it) },
                        placeholder = "www.microsoft.com",
                        error = if (showErrors) errors["sni"] else null
                    )
                }

                if (form.security == NodeSecurityUi.REALITY) {
                    FormTextField(
                        label = uiText("REALITY 公钥", "REALITY public key"),
                        value = form.realityPublicKey,
                        onValueChange = { form = form.copy(realityPublicKey = it) },
                        error = if (showErrors) errors["realityPublicKey"] else null
                    )
                    FormTextField(
                        label = "REALITY shortId",
                        value = form.realityShortId,
                        onValueChange = { form = form.copy(realityShortId = it) },
                        error = if (showErrors) errors["realityShortId"] else null
                    )
                    FormTextField(
                        label = uiText("指纹（fingerprint）", "Fingerprint"),
                        value = form.realityFingerprint,
                        onValueChange = { form = form.copy(realityFingerprint = it) },
                        helper = uiText("默认 chrome", "Default chrome")
                    )
                }

                FormSectionTitle(uiText("传输方式", "Transport"))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NodeTransportUi.entries.forEach { t ->
                        FilterChip(
                            selected = form.transport == t,
                            onClick = { form = form.copy(transport = t) },
                            label = { Text(t.displayName) }
                        )
                    }
                }

                if (form.transport == NodeTransportUi.GRPC) {
                    FormTextField(label = uiText("gRPC 服务名", "gRPC service name"),
                        value = form.serviceName, onValueChange = { form = form.copy(serviceName = it) })
                }
                if (form.transport == NodeTransportUi.TCP && form.security != NodeSecurityUi.NONE) {
                    FormSectionTitle("Flow")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("", "xtls-rprx-vision", "xtls-rprx-vision-udp443").forEach { mode ->
                            FilterChip(selected = (form.flow ?: "xtls-rprx-vision") == mode,
                                onClick = { form = form.copy(flow = mode) },
                                label = { Text(mode.ifEmpty { uiText("无", "None") }) })
                        }
                    }
                }
                if (form.transport == NodeTransportUi.WS) {
                    FormTextField(
                        label = uiText("WS 路径", "WS path"),
                        value = form.wsPath,
                        onValueChange = { form = form.copy(wsPath = it) }
                    )
                    FormTextField(
                        label = uiText("WS Host（可选）", "WS host (optional)"),
                        value = form.wsHost,
                        onValueChange = { form = form.copy(wsHost = it) }
                    )
                }
            }

            FormSpacer(24)
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.xl),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text(uiText("取消", "Cancel")) }
            Button(
                onClick = {
                    if (errors.isNotEmpty()) showErrors = true else onSave(form)
                },
                modifier = Modifier.weight(1f)
            ) { Text(if (form.isEditing) uiText("保存", "Save") else uiText("添加", "Add")) }
        }
    }
}
