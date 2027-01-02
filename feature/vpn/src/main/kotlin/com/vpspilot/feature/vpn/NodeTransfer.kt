package com.vpspilot.feature.vpn

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.content.FileProvider
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.vpspilot.core.model.uiText
import com.vpspilot.data.vpn.imports.NodeLinkCodec
import java.io.File
import kotlinx.coroutines.*

private fun Context.notifyUser(value: String) = Toast.makeText(this, value, Toast.LENGTH_LONG).show()

private fun decodeImage(context: Context, uri: android.net.Uri): String {
    val source = ImageDecoder.createSource(context.contentResolver, uri)
    val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSampleSize(maxOf(1, (maxOf(info.size.width, info.size.height) + 2047) / 2048))
    }
    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w*h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    bitmap.recycle()
    val data = RGBLuminanceSource(w, h, pixels)
    return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(data)), mapOf(DecodeHintType.TRY_HARDER to true)).text
}

@Composable
internal fun ImportActions(onRead: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    fun read(block: () -> String) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                onRead(withContext(Dispatchers.IO) { NodeLinkCodec.normalize(block()) })
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                context.notifyUser(uiText("无法读取配置。请选择清晰二维码或 1 MiB、1000 行以内的链接文件。", "Check QR image or links file (1 MiB, 1000 lines max)."))
            } finally { busy = false }
        }
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) read {
            requireNotNull(context.contentResolver.openInputStream(uri)).use { stream ->
                val bytes = ByteArray(NodeLinkCodec.LIMIT + 1)
                var size = 0
                while (size < bytes.size) {
                    val count = stream.read(bytes, size, bytes.size - size)
                    if (count <= 0) break
                    size += count
                }
                require(size <= NodeLinkCodec.LIMIT)
                String(bytes, 0, size, Charsets.UTF_8)
            }
        }
    }
    val image = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) read { decodeImage(context, uri) }
    }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        result.contents?.let { link -> read { link } }
    }
    fun scan() {
        runCatching {
            scanner.launch(ScanOptions().setDesiredBarcodeFormats("QR_CODE").setBeepEnabled(false)
                .setPrompt(uiText("扫描节点二维码", "Scan node QR code")))
        }.onFailure { context.notifyUser(uiText("无法开启相机，请从相册选择", "Select an image instead")) }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) scan() else context.notifyUser(uiText("未授权相机，可从相册选择", "Camera permission denied. Choose an image."))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { file.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.weight(1f)) {
            Text(uiText("配置文件", "File"))
        }
        OutlinedButton(onClick = {
            read { context.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty() }
        }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(uiText("剪贴板", "Clipboard")) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { permission.launch(android.Manifest.permission.CAMERA) },
            enabled = !busy, modifier = Modifier.weight(1f)) { Text(uiText("扫一扫", "Scan QR")) }
        OutlinedButton(onClick = { image.launch("image/*") }, enabled = !busy, modifier = Modifier.weight(1f)) {
            Text(uiText("相册识码", "QR image"))
        }
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
}

private fun qr(value: String): Bitmap {
    val matrix = QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, 900, 900)
    val pixels = IntArray(900*900) { i -> if (matrix[i%900,i/900]) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    return Bitmap.createBitmap(pixels, 900, 900, Bitmap.Config.ARGB_8888)
}

private suspend fun sendFile(context: Context, profile: String, bitmap: Bitmap?) {
    val uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "node_exports").apply { mkdirs() }
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 600000 }?.forEach { it.delete() }
        val file = File.createTempFile("Pilot-", if (bitmap == null) ".yaml" else ".png", dir)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ file.delete() }, 600000L)
        if (bitmap == null) file.writeText(profile, Charsets.UTF_8)
        else file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        FileProvider.getUriForFile(context, context.packageName + ".nodefiles", file)
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = if (bitmap == null) "application/yaml" else "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("VPN", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, null))
}

@Composable
internal fun ExportDialog(
    id: Long, name: String, allIds: List<Long>, requireAuth: Boolean,
    export: suspend (List<Long>) -> String, yaml: suspend (List<Long>) -> String, dismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var image by remember { mutableStateOf<Bitmap?>(null) }
    var all by remember { mutableStateOf(false) }
    val auth = remember { android.os.CancellationSignal() }
    DisposableEffect(Unit) { onDispose { auth.cancel() } }
    fun action(task: suspend () -> Unit) {
        busy = true
        scope.launch {
            try { task() }
            catch (e: CancellationException) { throw e }
            catch (_: com.vpspilot.data.vpn.imports.MihomoYaml.UnsupportedFlow) {
                context.notifyUser(uiText("当前 Flow 无法原样导出到 Mihomo，请改用链接分享。", "Unsupported Mihomo flow. Share a link instead."))
            }
            catch (_: Exception) { context.notifyUser(uiText("导出失败，请检查凭据、文件权限或二维码容量", "Export failed. Check credentials, storage or QR size.")) }
            finally { busy = false }
        }
    }
    var pending by remember { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/yaml")) { uri ->
        val text = pending
        pending = null
        if (uri != null && text != null) action {
            withContext(Dispatchers.IO) {
                requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(text) }
            }
            context.notifyUser(uiText("已保存配置文件", "File saved"))
            dismiss()
        }
    }
    fun authorize(next: () -> Unit) {
        if (!requireAuth) { next(); return }
        busy = true
        try {
            val prompt = android.hardware.biometrics.BiometricPrompt.Builder(context)
                .setTitle(uiText("验证身份后导出", "Verify to export"))
                .setDeviceCredentialAllowed(true).build()
            prompt.authenticate(auth, context.mainExecutor,
                object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult) {
                        busy = false
                        if (!auth.isCanceled) next()
                    }
                    override fun onAuthenticationError(code: Int, message: CharSequence) {
                        busy = false
                        if (!auth.isCanceled) context.notifyUser(message.toString())
                    }
                })
        } catch (_: Exception) {
            busy = false
            context.notifyUser(uiText("请先设置系统锁屏", "Set up a device screen lock"))
        }
    }
    fun share(kind: String) = authorize {
        action {
            val ids = if (all) allIds else listOf(id)
            if (kind == "file") {
                sendFile(context, yaml(ids), null)
                return@action
            }
            val link = export(ids)
            when (kind) {
                "qr" -> image = withContext(Dispatchers.Default) { qr(link) }
                "copy" -> {
                    val clip = ClipData.newPlainText("VPN", link)
                    clip.description.extras = android.os.PersistableBundle().apply {
                        putBoolean("android.content.extra.IS_SENSITIVE", true)
                    }
                    requireNotNull(context.getSystemService(ClipboardManager::class.java)).setPrimaryClip(clip)
                    context.notifyUser(uiText("已复制，请用完后清理剪贴板", "Copied. Clear clipboard after use."))
                    dismiss()
                }
                "text" -> context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, link)
                }, null))
            }
        }
    }
    AlertDialog(onDismissRequest = dismiss,
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text(if (all) uiText("全部节点", "All nodes") else name, maxLines = 2) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(uiText("包含明文连接凭据，仅分享给可信接收方。", "Contains access credentials. Share only with trusted recipients."))
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                val bitmap = image
                if (bitmap != null) {
                    Image(bitmap.asImageBitmap(), "QR", Modifier.fillMaxWidth().aspectRatio(1f))
                    Button(onClick = { action { sendFile(context, "", bitmap) } }, enabled = !busy) {
                        Text(uiText("分享二维码图片", "Share QR image"))
                    }
                    TextButton(onClick = { image = null }) { Text(uiText("返回", "Back")) }
                } else {
                    if (allIds.size > 1) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Checkbox(checked = all, onCheckedChange = { all = it }, enabled = !busy)
                            Text(uiText("全部节点", "All nodes") + " (" + allIds.size + ")")
                        }
                    }
                    if (!all) {
                        TextButton(enabled = !busy, onClick = { share("text") }) { Text(uiText("分享链接", "Share link")) }
                        TextButton(enabled = !busy, onClick = { share("qr") }) { Text(uiText("显示二维码", "Show QR")) }
                    }
                    TextButton(enabled = !busy, onClick = { share("copy") }) { Text(uiText("复制到剪贴板", "Copy links")) }
                    HorizontalDivider()
                    Text(uiText("Mihomo / Clash Meta 配置 · 导入后默认全部走所选节点，不含 Pilot 分流规则。",
                        "Mihomo / Clash Meta profile. All traffic uses the selected node. Pilot routing rules are excluded."),
                        style = MaterialTheme.typography.bodySmall)
                    TextButton(enabled = !busy, onClick = { share("file") }) { Text(uiText("分享 YAML 配置", "Share YAML profile")) }
                    TextButton(enabled = !busy, onClick = { authorize {
                        action {
                            pending = yaml(if (all) allIds else listOf(id))
                            save.launch("VPS-Pilot.yaml")
                        }
                    } }) {
                        Text(uiText("保存 YAML 配置", "Save YAML profile"))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(uiText("关闭", "Close")) } }
    )
}
