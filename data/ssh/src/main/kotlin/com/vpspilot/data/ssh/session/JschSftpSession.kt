package com.vpspilot.data.ssh.session

import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.Session
import com.jcraft.jsch.SftpException
import com.vpspilot.data.ssh.RemoteFile
import com.vpspilot.data.ssh.SftpSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

/**
 * 基于 JSch ChannelSftp 的 SFTP 会话。
 *
 * 能力（对应需求）：
 * - 浏览远程目录 / 上传 / 下载 / 新建目录 / 重命名
 * - 查看与编辑文本文件
 * - 文件权限展示
 * - 传输进度
 *
 * ⚠️ 破坏性操作（删除、覆盖）由上层 UI 确认后再调用 ——
 * 本类**不做隐式确认**，但也不阻止调用。
 */
class JschSftpSession(
    private val session: Session
) : SftpSession {

    private val channel: ChannelSftp = (session.openChannel("sftp") as ChannelSftp).apply {
        connect(10_000)
    }

    override suspend fun list(path: String): List<RemoteFile> = withContext(Dispatchers.IO) {
        val result = mutableListOf<RemoteFile>()
        runCatching {
            // JSch 的 ls() 返回 java.util.Vector<LsEntry>（javap 核实），
            // 需转成 List 才能在 Kotlin 里遍历
            @Suppress("UNCHECKED_CAST")
            val entries = channel.ls(path) as List<ChannelSftp.LsEntry>
            for (entry in entries) {
                val name = entry.filename
                // 跳过 . 和 ..
                if (name == "." || name == "..") continue

                val attrs = entry.attrs
                val fullPath = if (path.endsWith("/")) path + name else "$path/$name"

                result += RemoteFile(
                    name = name,
                    path = fullPath,
                    isDirectory = attrs.isDir,
                    size = attrs.size,
                    permissions = modeToString(attrs.permissions),
                    mode = attrs.permissions,
                    modifiedAt = attrs.mTime.toLong() * 1000L
                )
            }
        }
        result.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
    }

    override suspend fun stat(path: String): RemoteFile? = withContext(Dispatchers.IO) {
        runCatching {
            val attrs = channel.stat(path)
            RemoteFile(
                name = path.substringAfterLast('/'),
                path = path,
                isDirectory = attrs.isDir,
                size = attrs.size,
                permissions = modeToString(attrs.permissions),
                mode = attrs.permissions,
                modifiedAt = attrs.mTime.toLong() * 1000L
            )
        }.getOrNull()
    }

    override suspend fun pwd(): String = withContext(Dispatchers.IO) {
        runCatching { channel.pwd() }.getOrDefault("/")
    }

    override suspend fun mkdir(path: String) {
        withContext(Dispatchers.IO) { channel.mkdir(path) }
    }

    override suspend fun delete(path: String) {
        withContext(Dispatchers.IO) {
            val attrs = runCatching { channel.stat(path) }.getOrNull()
            if (attrs?.isDir == true) channel.rmdir(path) else channel.rm(path)
        }
    }

    override suspend fun rename(oldPath: String, newPath: String) {
        withContext(Dispatchers.IO) { channel.rename(oldPath, newPath) }
    }

    override suspend fun download(
        remotePath: String,
        localPath: String,
        onProgress: (Long, Long) -> Unit
    ) {
        withContext(Dispatchers.IO) {
        val total = runCatching { channel.stat(remotePath).size }.getOrDefault(-1L)
        val target = File(localPath)
        target.parentFile?.mkdirs()

        var transferred = 0L
        val buf = ByteArray(16 * 1024)

        channel.get(remotePath).use { input: InputStream ->
            FileOutputStream(target).use { out ->
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    transferred += n
                    onProgress(transferred, total)
                }
            }
        }
        }
    }

    override suspend fun upload(
        localPath: String,
        remotePath: String,
        onProgress: (Long, Long) -> Unit
    ) = withContext(Dispatchers.IO) {
        val src = File(localPath)
        val total = src.length()
        var transferred = 0L
        val buf = ByteArray(16 * 1024)

        // 分块上传以支持进度回调。
        // 覆盖语义：ChannelSftp.put(InputStream, path, mode) 默认 OVERWRITE，
        // 覆盖确认由上层 UI 负责（需求要求的「覆盖需明确确认」）。
        val out = channel.put(remotePath, ChannelSftp.OVERWRITE)
        src.inputStream().use { input ->
            out.use {
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    transferred += n
                    onProgress(transferred, total)
                }
            }
        }
        Unit
    }

    override suspend fun readText(remotePath: String, maxBytes: Int): String =
        withContext(Dispatchers.IO) {
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8 * 1024)
            var read = 0

            channel.get(remotePath).use { input ->
                while (read < maxBytes) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    val allow = minOf(n, maxBytes - read)
                    out.write(buf, 0, allow)
                    read += allow
                }
            }
            out.toString(Charsets.UTF_8.name())
        }

    override suspend fun writeText(remotePath: String, content: String) =
        withContext(Dispatchers.IO) {
            val bytes = content.toByteArray(Charsets.UTF_8)
            channel.put(
                ByteArrayInputStreamLocal(bytes),
                remotePath,
                ChannelSftp.OVERWRITE
            )
            Unit
        }

    override suspend fun close() {
        withContext(Dispatchers.IO) {
            runCatching { channel.disconnect() }
        }
    }

    /**
     * 把 JSch 的数字权限转成 rwxr-xr-x 形式。
     */
    private fun modeToString(mode: Int): String {
        val sb = StringBuilder()
        for (shift in intArrayOf(6, 3, 0)) {
            val bits = (mode shr shift) and 7
            sb.append(if (bits and 4 != 0) 'r' else '-')
            sb.append(if (bits and 2 != 0) 'w' else '-')
            sb.append(if (bits and 1 != 0) 'x' else '-')
        }
        return sb.toString()
    }
}

/** 本地 ByteArrayInputStream 别名，避免与 kotlin.io 冲突 */
private fun ByteArrayInputStreamLocal(bytes: ByteArray): java.io.InputStream =
    java.io.ByteArrayInputStream(bytes)
