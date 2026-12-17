package com.vpspilot.data.ssh.session

import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.Session
import com.vpspilot.data.ssh.ShellSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream

/**
 * 基于 JSch ChannelShell 的 PTY 交互式终端会话。
 *
 * 能力（对应需求）：
 * - 真正的 PTY（通过 ChannelShell，非 exec）
 * - ANSI 颜色 / UTF-8：原样透传字节流，由终端模拟器解析
 * - 光标移动 / 终端尺寸变化：`resize()` 调 `setPtySize`
 * - vim / nano / top / htop / less：需要 PTY，ChannelShell 支持
 * - Ctrl+C / Ctrl+D / Ctrl+Z：由终端模拟器发送对应控制字节
 * - 滚动缓冲区：由终端模拟器维护
 *
 * ⚠️ 安全：本类**不记录**任何输入输出内容（需求要求禁止记录终端敏感输入）。
 */
class JschShellSession(
    private val session: Session,
    termType: String,
    columns: Int,
    rows: Int
) : ShellSession {

    private val channel: ChannelShell = (session.openChannel("shell") as ChannelShell).apply {
        setPtyType(termType, columns, rows, 0, 0)
        // 允许窗口大小动态调整
        setPty(true)
    }

    private var closed = false

    init {
        channel.connect(10_000)
    }

    /**
     * 终端输出流（原始字节）。
     *
     * 用 channelFlow：后台线程阻塞读 InputStream，
     * 每读到一块就 emit，关闭时自动清理。
     *
     * 注意：这里不做 UTF-8 解码 —— 多字节字符可能被 TCP 分段切破，
     * 必须由有状态终端模拟器按字节流解析。
     */
    override val output: Flow<ByteArray> = channelFlow {
        // ⚠️ channelFlow 的 lambda 里 `channel` 会解析成 ProducerScope.channel，
        // 必须用限定名拿到本类的 JSch channel
        val jschChannel = this@JschShellSession.channel
        val input: InputStream = jschChannel.getInputStream()
        val buf = ByteArray(4096)

        try {
            while (!closed && jschChannel.isConnected) {
                val n = runCatching { input.read(buf) }.getOrDefault(-1)
                if (n <= 0) break
                // 拷贝一份，避免下次 read 覆盖同一数组
                trySend(buf.copyOf(n))
            }
        } finally {
            runCatching { jschChannel.disconnect() }
        }

        awaitClose {
            runCatching { jschChannel.disconnect() }
        }
    }

    override val isAlive: Boolean
        get() = !closed && channel.isConnected && !channel.isClosed

    override suspend fun write(data: ByteArray) {
        withContext(Dispatchers.IO) {
            if (closed) return@withContext
            runCatching {
                val out: OutputStream = this@JschShellSession.channel.getOutputStream()
                out.write(data)
                out.flush()
            }
        }
    }

    override suspend fun resize(columns: Int, rows: Int) {
        withContext(Dispatchers.IO) {
            if (closed) return@withContext
            runCatching {
                // JSch 的 setPtySize 会发送 SIGWINCH 给远端进程
                channel.setPtySize(columns, rows, 0, 0)
            }
        }
    }

    override suspend fun close() {
        withContext(Dispatchers.IO) {
            if (closed) return@withContext
            closed = true
            runCatching { channel.disconnect() }
        }
    }
}
