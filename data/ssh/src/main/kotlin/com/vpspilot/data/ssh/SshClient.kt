package com.vpspilot.data.ssh

import com.vpspilot.core.model.CollectError
import kotlinx.coroutines.flow.StateFlow

/**
 * SSH 连接状态。
 */
sealed interface SshSessionState {
    /** 未连接 */
    data object Disconnected : SshSessionState

    /** 连接中 */
    data class Connecting(val host: String, val port: Int) : SshSessionState

    /** 已连接 */
    data class Connected(
        val host: String,
        val port: Int,
        /** 已协商的主机密钥指纹（SHA-256） */
        val hostKeyFingerprint: String,
        val connectedSince: Long
    ) : SshSessionState

    /** 断开中 */
    data object Disconnecting : SshSessionState

    /** 连接失败 */
    data class Failed(val error: CollectError) : SshSessionState
}

/**
 * SSH 认证方式。
 */
sealed interface SshAuthMethod {
    /** 密码认证 */
    data class Password(val password: String) : SshAuthMethod

    /** 私钥认证（可选口令） */
    data class PrivateKey(
        val privateKeyPem: String,
        val passphrase: String? = null
    ) : SshAuthMethod
}

/**
 * SSH 连接配置。
 *
 * ⚠️ 凭据仅存在于内存，绝不落盘、绝不写日志。
 */
data class SshConnectionConfig(
    val host: String,
    val port: Int = 22,
    val username: String,
    val auth: SshAuthMethod,

    /** 连接超时（秒） */
    val connectTimeoutSec: Int = 15,

    /** 会话读取超时（秒） */
    val readTimeoutSec: Int = 30,

    /** KeepAlive 间隔（秒），0 表示关闭 */
    val keepAliveIntervalSec: Int = 30,

    /**
     * 已固定的主机密钥指纹（SHA-256 十六进制，无冒号）。
     * null 表示首次连接，需向用户展示并确认。
     */
    val expectedHostKeyFingerprint: String? = null
)

/**
 * 主机密钥校验结果。
 */
sealed interface HostKeyCheckResult {
    /** 首次连接，需用户确认指纹 */
    data class NeedConfirm(val fingerprint: String, val keyType: String) : HostKeyCheckResult

    /** 指纹匹配，可信 */
    data object Match : HostKeyCheckResult

    /** 指纹不匹配 —— 可能的中间人攻击 */
    data class Mismatch(
        val expected: String?,
        val actual: String,
        val keyType: String
    ) : HostKeyCheckResult
}

/**
 * SSH 客户端抽象。
 *
 * 实现：JSch（com.github.mwiede:jsch）
 * 测试：可用 [FakeSshClient] 注入假实现
 */
interface SshClient {

    /**
     * 建立连接。
     *
     * Host Key 校验由实现方通过 [SshHostKeyVerifier] 完成，
     * 校验不通过必须**拒绝连接**。
     */
    suspend fun connect(config: SshConnectionConfig): ConnectResult

    /** 断开连接 */
    suspend fun disconnect()

    /** 当前是否已连接 */
    fun isConnected(): Boolean

    /** 连接状态流 */
    val state: StateFlow<SshSessionState>

    /**
     * 执行单条命令，返回标准输出。
     *
     * @param command 要执行的命令
     * @param timeoutSec 超时秒数
     */
    suspend fun execute(
        command: String,
        timeoutSec: Int = 15
    ): CommandResult

    /**
     * 打开交互式 PTY 会话（供终端使用）。
     */
    suspend fun openShell(termType: String = "xterm-256color", columns: Int = 80, rows: Int = 24): ShellSession

    /**
     * 打开 SFTP 会话。
     */
    suspend fun openSftp(): SftpSession

    /** 发送 KeepAlive 探测 */
    suspend fun sendKeepAlive()
}

/** 连接结果 */
sealed interface ConnectResult {
    data object Success : ConnectResult
    data class Failure(val error: CollectError) : ConnectResult
    /** 需要用户确认主机密钥 */
    data class HostKeyConfirmationRequired(
        val fingerprint: String,
        val keyType: String
    ) : ConnectResult
}

/** 命令执行结果 */
data class CommandResult(
    val stdout: String,
    val stderr: String,
    val exitCode: Int,
    val durationMs: Long
) {
    val isSuccess: Boolean get() = exitCode == 0
}
