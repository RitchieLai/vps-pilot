package com.vpspilot.core.ui.terminal

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 扩展键盘与修饰键组合的单元测试。
 */
class TerminalKeysTest {

    @Test
    fun `CTRL 组合字母生成控制字符`() {
        // Ctrl+A → 0x01, Ctrl+C → 0x03, Ctrl+Z → 0x1A
        assertEquals(0x01.toByte(), TerminalKeyComposer.applyCtrl('a'))
        assertEquals(0x01.toByte(), TerminalKeyComposer.applyCtrl('A'))
        assertEquals(0x03.toByte(), TerminalKeyComposer.applyCtrl('c'))
        assertEquals(0x1A.toByte(), TerminalKeyComposer.applyCtrl('z'))
        assertEquals(0x04.toByte(), TerminalKeyComposer.applyCtrl('d'))
    }

    @Test
    fun `CTRL 加 @ 产生 NUL`() {
        assertEquals(0x00.toByte(), TerminalKeyComposer.applyCtrl('@'))
    }

    @Test
    fun `ALT 组合加 ESC 前缀`() {
        val result = TerminalKeyComposer.applyAlt('x')
        assertArrayEquals(byteArrayOf(0x1B, 'x'.code.toByte()), result)
    }

    @Test
    fun `普通字符原样发送`() {
        assertArrayEquals("a".toByteArray(), TerminalKeyComposer.compose('a'))
        assertArrayEquals("中".toByteArray(Charsets.UTF_8), TerminalKeyComposer.compose('中'))
    }

    @Test
    fun `CTRL 生效时优先于普通输入`() {
        val r = TerminalKeyComposer.compose('c', ctrlActive = true)
        assertEquals(1, r.size)
        assertEquals(0x03.toByte(), r[0])   // Ctrl+C
    }

    @Test
    fun `CTRL 与 ALT 同时按下`() {
        val r = TerminalKeyComposer.compose('c', ctrlActive = true, altActive = true)
        assertArrayEquals(byteArrayOf(0x1B, 0x03), r)
    }

    @Test
    fun `ALT 单独按下`() {
        val r = TerminalKeyComposer.compose('f', altActive = true)
        assertArrayEquals(byteArrayOf(0x1B, 'f'.code.toByte()), r)
    }

    @Test
    fun `CTRL 对非字母字符无效_回退普通`() {
        // Ctrl+/ 没有标准定义，应回退到普通字符
        val r = TerminalKeyComposer.compose('/', ctrlActive = true)
        assertArrayEquals("/".toByteArray(), r)
    }

    // ── 按键表的转义序列 ──

    @Test
    fun `方向键使用 ANSI 序列`() {
        assertArrayEquals("\u001B[A".toByteArray(), TerminalKey.UP.bytes)
        assertArrayEquals("\u001B[B".toByteArray(), TerminalKey.DOWN.bytes)
        assertArrayEquals("\u001B[C".toByteArray(), TerminalKey.RIGHT.bytes)
        assertArrayEquals("\u001B[D".toByteArray(), TerminalKey.LEFT.bytes)
    }

    @Test
    fun `HOME END PGUP PGDN 序列正确`() {
        assertArrayEquals("\u001B[H".toByteArray(), TerminalKey.HOME.bytes)
        assertArrayEquals("\u001B[F".toByteArray(), TerminalKey.END.bytes)
        assertArrayEquals("\u001B[5~".toByteArray(), TerminalKey.PGUP.bytes)
        assertArrayEquals("\u001B[6~".toByteArray(), TerminalKey.PGDN.bytes)
    }

    @Test
    fun `CTRL 组合键的字节值`() {
        assertArrayEquals(byteArrayOf(0x03), TerminalKey.CTRL_C.bytes)
        assertArrayEquals(byteArrayOf(0x04), TerminalKey.CTRL_D.bytes)
        assertArrayEquals(byteArrayOf(0x1A), TerminalKey.CTRL_Z.bytes)
    }

    @Test
    fun `ESC 与 TAB 是单字节控制字符`() {
        assertArrayEquals(byteArrayOf(0x1B), TerminalKey.ESC.bytes)
        assertArrayEquals(byteArrayOf(0x09), TerminalKey.TAB.bytes)
    }

    @Test
    fun `CTRL 与 ALT 是修饰键没有字节`() {
        assertTrue(TerminalKey.CTRL.isModifier)
        assertTrue(TerminalKey.ALT.isModifier)
        assertEquals(null, TerminalKey.CTRL.bytes)
        assertEquals(null, TerminalKey.ALT.bytes)
    }

    @Test
    fun `默认键栏包含需求列出的所有键`() {
        val labels = TerminalKey.DEFAULT.map { it.label }
        listOf("ESC", "TAB", "CTRL", "ALT", "↑", "↓", "←", "→",
               "HOME", "END", "PGUP", "PGDN", "/", "|", "-")
            .forEach { assertTrue("缺少 $it", labels.contains(it)) }
    }
}
