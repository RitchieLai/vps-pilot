package com.vpspilot.data.ssh.session

import com.vpspilot.data.ssh.RemoteFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SFTP 会话的数据模型测试。
 *
 * 权限字符串格式化是纯逻辑，可本地验证。
 */
class RemoteFileTest {

    @Test
    fun `目录带 d 前缀_文件带短横线`() {
        val dir = RemoteFile(
            name = "etc", path = "/etc", isDirectory = true,
            size = 4096, permissions = "rwxr-xr-x"
        )
        assertEquals("drwxr-xr-x", dir.displayPermissions())

        val file = RemoteFile(
            name = "config.json", path = "/etc/config.json", isDirectory = false,
            size = 1024, permissions = "rw-r--r--"
        )
        assertEquals("-rw-r--r--", file.displayPermissions())
    }

    @Test
    fun `可执行文件被识别`() {
        val bin = RemoteFile(
            name = "backup.sh", path = "/root/backup.sh", isDirectory = false,
            size = 512, permissions = "rwxr-xr-x"
        )
        assertTrue(bin.isExecutable)

        val txt = RemoteFile(
            name = "notes.txt", path = "/root/notes.txt", isDirectory = false,
            size = 100, permissions = "rw-r--r--"
        )
        assertFalse(txt.isExecutable)
    }

    @Test
    fun `权限字符串为九位`() {
        val f = RemoteFile("a", "/a", false, 0, "rw-r--r--")
        assertEquals(9, f.permissions.length)
        // 三段各三位
        assertEquals("rw-", f.permissions.substring(0, 3))
        assertEquals("r--", f.permissions.substring(3, 6))
        assertEquals("r--", f.permissions.substring(6, 9))
    }

    @Test
    fun `无权限的权限字符串`() {
        val f = RemoteFile("a", "/a", false, 0, "---------")
        assertFalse(f.isExecutable)
        assertEquals("-" + "---------", f.displayPermissions())
    }
}
