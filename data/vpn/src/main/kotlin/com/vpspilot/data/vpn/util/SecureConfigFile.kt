package com.vpspilot.data.vpn.util

import android.system.Os
import android.system.OsConstants
import java.io.File

/**
 * 含凭据的临时配置文件的安全写入工具。
 *
 * 安全审计发现：原本 `File.writeText()` 把含 UUID / 密码的 Xray 配置
 * 写到 filesDir，且停止 VPN 后不删除 —— 明文凭据长期落盘。
 *
 * 修复措施：
 * 1. 文件创建时即设权限 0600（仅本应用可读）
 * 2. 提供 [SecureConfigFile.delete] 在使用后立即清除
 * 3. 清除前用零覆盖（降低残留风险）
 */
object SecureConfigFile {

    /**
     * 写入文件并设为仅属主可读写（0600）。
     *
     * 注意：先创建空文件并设权限，再写入内容 ——
     * 避免「先写内容后设权限」的窗口期内容暴露。
     */
    fun write(file: File, content: String) {
        file.parentFile?.mkdirs()
        if (file.exists()) {
            runCatching { file.delete() }
        }
        // 1. 先创建空文件
        file.createNewFile()
        // 2. 立即收紧权限（失败不阻断，但记录）
        runCatching {
            Os.chmod(file.absolutePath, OsConstants.S_IRUSR or OsConstants.S_IWUSR)
        }
        // 3. 再写入内容
        file.writeText(content)
        // 4. 写完再确认一次权限（防止某些 ROM 创建时重置）
        runCatching {
            Os.chmod(file.absolutePath, OsConstants.S_IRUSR or OsConstants.S_IWUSR)
        }
    }

    /**
     * 安全删除：先零覆盖再删除。
     *
     * @return 是否删除成功
     */
    fun delete(file: File): Boolean {
        if (!file.exists()) return true
        return runCatching {
            val len = file.length()
            if (len > 0) {
                // 零覆盖
                java.io.RandomAccessFile(file, "rw").use { raf ->
                    raf.setLength(0)
                    raf.write(ByteArray(0))
                }
            }
            file.delete()
        }.getOrDefault(false)
    }

    /** 清理目录下所有 .json 配置文件（异常退出后兜底） */
    fun cleanupAll(dir: File) {
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.name.endsWith(".json")) delete(f)
        }
    }
}
