package com.vpspilot.data.ssh

import android.util.Log
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.vpspilot.core.model.CollectError
import com.vpspilot.data.ssh.session.JschSftpSession
import com.vpspilot.data.ssh.session.JschShellSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * 基于 JSch 的 SSH 客户端实现。
 *
 * 安全要点：
 * - 主机密钥必须校验，**绝不自动接受**（需求硬性要求）
 * - 凭据只存在内存，不落盘、不写日志
 * - 日志中不输出命令内容与输出内容
 */
class JschSshClient(
    private val hostKeyVerifier: SshHostKeyVerifier
) : SshClient {

    private var session: Session? = null

    private val _state = MutableStateFlow<SshSessionState>(SshSessionState.Disconnected)
    override val state: StateFlow<SshSessionState> = _state.asStateFlow()

    private var currentConfig: SshConnectionConfig? = null

    override fun isConnected(): Boolean = session?.isConnected == true

    override suspend fun connect(config: SshConnectionConfig): ConnectResult =
        withContext(Dispatchers.IO) {
            _state.value = SshSessionState.Connecting(config.host, config.port)

            try {
                val jsch = JSch()

                // 私钥认证：把私钥内容写入内存
                if (config.auth is SshAuthMethod.PrivateKey) {
                    val auth = config.auth
                    jsch.addIdentity(
                        "vpspilot-key",
                        auth.privateKeyPem.toByteArray(Charsets.UTF_8),
                        null,
                        auth.passphrase?.toByteArray(Charsets.UTF_8)
                    )
                }

                val newSession = jsch.getSession(config.username, config.host, config.port)

                if (config.auth is SshAuthMethod.PrivateKey) {
                    newSession.setConfig("PreferredAuthentications", "publickey")
                }
                // 密码认证
                if (config.auth is SshAuthMethod.Password) {
                    newSession.setPassword(config.auth.password.toByteArray(Charsets.UTF_8))
                }

                newSession.setTimeout(config.readTimeoutSec * 1000)
                newSession.setServerAliveInterval(config.keepAliveIntervalSec * 1000)
                newSession.setServerAliveCountMax(3)

                // ── 主机密钥校验 ──
                newSession.setConfig("StrictHostKeyChecking", "yes")
                var capturedFingerprint: String? = null
                var rejected: HostKeyCheckResult? = null

                newSession.hostKeyRepository = object : com.jcraft.jsch.HostKeyRepository {
                    override fun check(host: String, key: ByteArray): Int {
                        val fp = sha256Hex(key)
                        val type = keyTypeName(key)
                        val expected = config.expectedHostKeyFingerprint
                        val verdict = when {
                            expected != null && expected != fp ->
                                HostKeyCheckResult.Mismatch(expected, fp, type)
                            else -> hostKeyVerifier.verify(config.host, config.port, type, fp)
                        }
                        if (verdict != HostKeyCheckResult.Match) {
                            rejected = verdict
                            return com.jcraft.jsch.HostKeyRepository.CHANGED
                        }
                        capturedFingerprint = fp
                        return com.jcraft.jsch.HostKeyRepository.OK
                    }

                    override fun add(hostkey: com.jcraft.jsch.HostKey, ui: com.jcraft.jsch.UserInfo?) {}
                    override fun remove(host: String, type: String) {}
                    override fun remove(host: String, type: String, key: ByteArray) {}
                    override fun getKnownHostsRepositoryID(): String = "vps-pilot-memory"
                    override fun getHostKey(): Array<com.jcraft.jsch.HostKey> = emptyArray()
                    override fun getHostKey(host: String?, type: String?): Array<com.jcraft.jsch.HostKey> = emptyArray()
                }

                try {
                    newSession.connect(config.connectTimeoutSec * 1000)
                } catch (e: com.jcraft.jsch.JSchException) {
                    newSession.disconnect()
                    when (val check = rejected) {
                        is HostKeyCheckResult.NeedConfirm -> {
                            _state.value = SshSessionState.Disconnected
                            return@withContext ConnectResult.HostKeyConfirmationRequired(check.fingerprint, check.keyType)
                        }
                        is HostKeyCheckResult.Mismatch -> {
                            val err = CollectError.HostKeyMismatch(check.expected, check.actual)
                            _state.value = SshSessionState.Failed(err)
                            return@withContext ConnectResult.Failure(err)
                        }
                        else -> throw e
                    }
                }
                val fp = capturedFingerprint ?: run {
                    newSession.disconnect()
                    throw com.jcraft.jsch.JSchException("Missing host key")
                }

                session = newSession
                currentConfig = config
                _state.value = SshSessionState.Connected(
                    host = config.host,
                    port = config.port,
                    hostKeyFingerprint = fp,
                    connectedSince = System.currentTimeMillis()
                )
                ConnectResult.Success
            } catch (e: com.jcraft.jsch.JSchException) {
                val err = classify(e)
                _state.value = SshSessionState.Failed(err)
                ConnectResult.Failure(err)
            } catch (e: Exception) {
                val err = CollectError.Unknown(e.message ?: com.vpspilot.core.model.uiText("未知错误", "Unknown error"))
                _state.value = SshSessionState.Failed(err)
                ConnectResult.Failure(err)
            }
        }

    override suspend fun disconnect() {
        withContext(Dispatchers.IO) {
            _state.value = SshSessionState.Disconnecting
            runCatching { session?.disconnect() }
            session = null
            currentConfig = null
            _state.value = SshSessionState.Disconnected
        }
    }

    override suspend fun execute(command: String, timeoutSec: Int): CommandResult =
        withContext(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            val s = session
                ?: return@withContext CommandResult("", com.vpspilot.core.model.uiText("未连接", "Disconnected"), -1, 0)

            var channel: ChannelExec? = null
            try {
                channel = s.openChannel("exec") as ChannelExec
                channel.setCommand(command)
                channel.inputStream = null

                val out = java.io.ByteArrayOutputStream()
                val err = java.io.ByteArrayOutputStream()
                channel.setOutputStream(out)
                channel.setErrStream(err)
                channel.connect(timeoutSec * 1000)

                // 等待命令结束
                val deadline = System.currentTimeMillis() + timeoutSec * 1000L
                while (!channel.isClosed && System.currentTimeMillis() < deadline) {
                    Thread.sleep(50)
                }
                val exit = if (channel.isClosed) channel.exitStatus else -1

                CommandResult(
                    stdout = out.toString(Charsets.UTF_8.name()),
                    stderr = err.toString(Charsets.UTF_8.name()),
                    exitCode = exit,
                    durationMs = System.currentTimeMillis() - start
                )
            } catch (e: Exception) {
                CommandResult("", e.message ?: com.vpspilot.core.model.uiText("执行失败", "Command failed"), -1, System.currentTimeMillis() - start)
            } finally {
                runCatching { channel?.disconnect() }
            }
        }

    override suspend fun openShell(
        termType: String,
        columns: Int,
        rows: Int
    ): ShellSession = withContext(Dispatchers.IO) {
        val s = session ?: throw IllegalStateException(com.vpspilot.core.model.uiText("未连接 SSH", "SSH is disconnected"))
        JschShellSession(s, termType, columns, rows)
    }

    override suspend fun openSftp(): SftpSession = withContext(Dispatchers.IO) {
        val s = session ?: throw IllegalStateException(com.vpspilot.core.model.uiText("未连接 SSH", "SSH is disconnected"))
        JschSftpSession(s)
    }

    override suspend fun sendKeepAlive() {
        withContext(Dispatchers.IO) {
            runCatching { session?.sendKeepAliveMsg() }
        }
    }

    // ── 辅助 ──

    /** SHA-256 指纹（十六进制小写） */
    private fun sha256Hex(data: ByteArray): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        return digest.digest(data).joinToString("") { "%02x".format(it) }
    }

    /** 从 SSH 公钥字节里取密钥类型名 */
    private fun keyTypeName(key: ByteArray): String {
        if (key.size < 4) return "unknown"
        val len = ((key[0].toInt() and 0xff) shl 24) or
                ((key[1].toInt() and 0xff) shl 16) or
                ((key[2].toInt() and 0xff) shl 8) or
                (key[3].toInt() and 0xff)
        if (len <= 0 || len > key.size - 4) return "unknown"
        return String(key, 4, len, Charsets.UTF_8)
    }

    /** 把 JSch 异常归类为业务错误 */
    private fun classify(e: com.jcraft.jsch.JSchException): CollectError {
        val msg = e.message ?: ""
        return when {
            msg.contains("Auth fail", ignoreCase = true) ||
                msg.contains("Auth cancel", ignoreCase = true) ->
                CollectError.SshAuthFailed(msg)

            msg.contains("timeout", ignoreCase = true) ||
                msg.contains("Connection timed out", ignoreCase = true) ->
                CollectError.CommandTimeout(0)

            msg.contains("UnknownHost", ignoreCase = true) ||
                msg.contains("Connection refused", ignoreCase = true) ||
                msg.contains("No route", ignoreCase = true) ||
                msg.contains("Connection reset", ignoreCase = true) ->
                CollectError.SshConnectFailed(msg)

            else -> CollectError.SshConnectFailed(msg.ifEmpty { com.vpspilot.core.model.uiText("连接失败", "Connection failed") })
        }
    }
}
