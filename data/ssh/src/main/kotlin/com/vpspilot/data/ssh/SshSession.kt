package com.vpspilot.data.ssh

import kotlinx.coroutines.flow.Flow

/**
 * 交互式 PTY 终端会话。
 *
 * 生命周期：
 * - 由 [SshClient.openShell] 创建
 * - 调用 [close] 释放
 *
 * 数据流：
 * - [output] 是服务端发来的原始字节流（含 ANSI 转义序列），
 *   由终端模拟器负责解析渲染
 * - [write] 发送用户输入
 */
interface ShellSession {

    /** 终端输出流（原始字节，含控制序列） */
    val output: Flow<ByteArray>

    /** 会话是否仍存活 */
    val isAlive: Boolean

    /**
     * 向终端发送数据（键盘输入）。
     *
     * 注意：调用方需自行确保不把敏感输入写入日志。
     */
    suspend fun write(data: ByteArray)

    /**
     * 发送文本（按 UTF-8 编码）。
     */
    suspend fun write(text: String) = write(text.toByteArray(Charsets.UTF_8))

    /**
     * 调整终端尺寸（窗口大小变化时调用）。
     */
    suspend fun resize(columns: Int, rows: Int)

    /** 关闭会话 */
    suspend fun close()
}

/**
 * SFTP 文件会话。
 *
 * 所有破坏性操作（删除、覆盖）必须由上层显式确认后再调用。
 */
interface SftpSession {

    /** 列出目录内容 */
    suspend fun list(path: String): List<RemoteFile>

    /** 获取文件属性 */
    suspend fun stat(path: String): RemoteFile?

    /** 当前工作目录 */
    suspend fun pwd(): String

    /** 创建目录 */
    suspend fun mkdir(path: String)

    /** 删除文件 */
    suspend fun delete(path: String)

    /** 重命名 / 移动 */
    suspend fun rename(oldPath: String, newPath: String)

    /**
     * 下载文件到本地。
     *
     * @param onProgress 进度回调（已传字节, 总字节；总字节可能为 -1 表示未知）
     */
    suspend fun download(
        remotePath: String,
        localPath: String,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    )

    /**
     * 上传本地文件。
     */
    suspend fun upload(
        localPath: String,
        remotePath: String,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    )

    /**
     * 读取文本文件（限制最大字节，避免误读超大文件）。
     */
    suspend fun readText(remotePath: String, maxBytes: Int = 512 * 1024): String

    /**
     * 写入文本文件（覆盖）。
     */
    suspend fun writeText(remotePath: String, content: String)

    /** 关闭会话 */
    suspend fun close()
}

/**
 * 远程文件项。
 */
data class RemoteFile(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long,
    /** 权限字符串，如 "rwxr-xr-x" */
    val permissions: String,
    /** 数字权限，如 644 */
    val mode: Int = 0,
    val modifiedAt: Long = 0L
) {
    /** 是否可执行 */
    val isExecutable: Boolean get() = permissions.contains('x')

    /** 格式化权限，如 "-rw-r--r--" */
    fun displayPermissions(): String =
        (if (isDirectory) "d" else "-") + permissions
}

/**
 * 主机密钥校验器。
 *
 * **禁止实现为「接受所有主机密钥」**（需求明确要求）。
 */
fun interface SshHostKeyVerifier {
    /**
     * 校验主机密钥。
     *
     * @param host 主机地址
     * @param port 端口
     * @param keyType 密钥类型（如 "ssh-ed25519"）
     * @param fingerprint SHA-256 指纹（十六进制，无冒号）
     * @return 校验结果
     */
    fun verify(
        host: String,
        port: Int,
        keyType: String,
        fingerprint: String
    ): HostKeyCheckResult
}
