package com.vpspilot.core.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TerminalBuffer 单元测试。
 *
 * 覆盖：普通文本、UTF-8、控制字符、CSI 光标/清屏、SGR 颜色、滚屏。
 */
class TerminalBufferTest {

    private fun TerminalBuffer.feedText(s: String) = feed(s.toByteArray(Charsets.UTF_8))

    private fun TerminalBuffer.rowText(r: Int): String =
        lines[r].joinToString("") { it.ch.toString() }.trimEnd()

    private fun TerminalBuffer.cell(r: Int, c: Int) = lines[r][c]

    // ── 基础文本 ──

    @Test
    fun `普通文本写入正确`() {
        val tb = TerminalBuffer(cols = 20, rows = 3)
        tb.feedText("hello")
        assertEquals("hello", tb.rowText(0))
        assertEquals(5, tb.cursorCol)
        assertEquals(0, tb.cursorRow)
    }

    @Test
    fun `UTF-8 中文正确解码`() {
        val tb = TerminalBuffer(cols = 20, rows = 3)
        tb.feedText("你好世界")
        assertEquals("你好世界", tb.rowText(0))
        assertEquals(4, tb.cursorCol)   // 4 个字符
    }

    @Test
    fun `换行与回车`() {
        val tb = TerminalBuffer(cols = 20, rows = 3)
        tb.feedText("abc\r\ndef")
        assertEquals("abc", tb.rowText(0))
        assertEquals("def", tb.rowText(1))
        assertEquals(1, tb.cursorRow)
        assertEquals(3, tb.cursorCol)
    }

    @Test
    fun `退格键回退光标`() {
        val tb = TerminalBuffer(cols = 20, rows = 3)
        tb.feedText("abc\u0008")
        assertEquals(2, tb.cursorCol)
    }

    @Test
    fun `Tab 跳到下一个 8 的倍数`() {
        val tb = TerminalBuffer(cols = 40, rows = 3)
        tb.feedText("abc\t")
        assertEquals(8, tb.cursorCol)
    }

    @Test
    fun `自动换行`() {
        val tb = TerminalBuffer(cols = 5, rows = 3)
        tb.feedText("abcdef")
        assertEquals("abcde", tb.rowText(0))
        assertEquals("f", tb.rowText(1))
        assertEquals(1, tb.cursorRow)
    }

    // ── CSI 光标移动 ──

    @Test
    fun `光标上下左右移动`() {
        val tb = TerminalBuffer(cols = 20, rows = 10)
        tb.feedText("hello")
        // CUP 到 (3,5) 然后移动
        tb.feedText("\u001B[3;5H")
        assertEquals(2, tb.cursorRow)
        assertEquals(4, tb.cursorCol)

        tb.feedText("\u001B[2A")   // 上移 2
        assertEquals(0, tb.cursorRow)

        tb.feedText("\u001B[3B")   // 下移 3
        assertEquals(3, tb.cursorRow)

        tb.feedText("\u001B[4C")   // 右移 4
        assertEquals(8, tb.cursorCol)

        tb.feedText("\u001B[2D")   // 左移 2
        assertEquals(6, tb.cursorCol)
    }

    @Test
    fun `光标不会越界`() {
        val tb = TerminalBuffer(cols = 10, rows = 5)
        tb.feedText("\u001B[999A")   // 上移到极限
        assertEquals(0, tb.cursorRow)
        tb.feedText("\u001B[999D")
        assertEquals(0, tb.cursorCol)
    }

    @Test
    fun `列定位 G 与行定位 d`() {
        val tb = TerminalBuffer(cols = 20, rows = 10)
        tb.feedText("\u001B[5G")     // 第5列（1基）→ col 4
        assertEquals(4, tb.cursorCol)
        tb.feedText("\u001B[3d")     // 第3行 → row 2
        assertEquals(2, tb.cursorRow)
    }

    // ── 清屏 / 清行 ──

    @Test
    fun `清屏 ED 模式2 清空全屏`() {
        val tb = TerminalBuffer(cols = 10, rows = 3)
        tb.feedText("line1\r\nline2\r\nline3")
        tb.feedText("\u001B[2J")
        assertEquals("", tb.rowText(0))
        assertEquals("", tb.rowText(1))
        assertEquals("", tb.rowText(2))
    }

    @Test
    fun `清行 EL 模式2 清掉整行`() {
        val tb = TerminalBuffer(cols = 10, rows = 3)
        tb.feedText("hello")
        tb.feedText("\u001B[2K")
        assertEquals("", tb.rowText(0))
        // 其他行不受影响
    }

    @Test
    fun `清行 EL 模式0 只清光标之后`() {
        val tb = TerminalBuffer(cols = 20, rows = 3)
        tb.feedText("abcdef")
        tb.feedText("\u001B[3G")    // 移到第3列
        tb.feedText("\u001B[0K")    // 清到行尾
        assertEquals("ab", tb.rowText(0))
    }

    // ── SGR 颜色 ──

    @Test
    fun `标准前景色 31 是红色`() {
        val tb = TerminalBuffer(cols = 20, rows = 3)
        tb.feedText("\u001B[31mred")
        val cell = tb.cell(0, 0)
        assertEquals(1, cell.fg)   // 31 - 30 = 1（红）
        assertEquals('r', cell.ch)
    }

    @Test
    fun `亮色前景 91`() {
        val tb = TerminalBuffer(cols = 20, rows = 3)
        tb.feedText("\u001B[91mx")
        assertEquals(9, tb.cell(0, 0).fg)   // 91-90+8
    }

    @Test
    fun `背景色 42`() {
        val tb = TerminalBuffer(cols = 20, rows = 3)
        tb.feedText("\u001B[42mx")
        assertEquals(2, tb.cell(0, 0).bg)
    }

    @Test
    fun `加粗与下划线`() {
        val tb = TerminalBuffer(cols = 20, rows = 3)
        tb.feedText("\u001B[1;4mbold")
        assertTrue(tb.cell(0, 0).bold)
        assertTrue(tb.cell(0, 0).underline)
    }

    @Test
    fun `SGR 0 重置全部属性`() {
        val tb = TerminalBuffer(cols = 20, rows = 3)
        tb.feedText("\u001B[1;31ma")
        assertTrue(tb.cell(0, 0).bold)
        tb.feedText("\u001B[0mb")
        val cell = tb.cell(0, 1)
        assertFalse(cell.bold)
        assertEquals(-1, cell.fg)
    }

    @Test
    fun `256 色 38 5 n`() {
        val tb = TerminalBuffer(cols = 20, rows = 3)
        tb.feedText("\u001B[38;5;208mx")
        assertEquals(208, tb.cell(0, 0).fg)
    }

    @Test
    fun `默认前景 39 重置`() {
        val tb = TerminalBuffer(cols = 20, rows = 3)
        tb.feedText("\u001B[31m\u001B[39mx")
        assertEquals(-1, tb.cell(0, 0).fg)
    }

    // ── 滚屏 ──

    @Test
    fun `滚屏把首行推入滚动缓冲区`() {
        val tb = TerminalBuffer(cols = 10, rows = 3)
        tb.feedText("l1\r\nl2\r\nl3\r\nl4")
        // 3 行屏幕：l2, l3, l4；l1 进 scrollback
        assertEquals(1, tb.scrollback.size)
        val first = tb.scrollback.first().joinToString("") { it.ch.toString() }.trimEnd()
        assertEquals("l1", first)
        assertEquals("l2", tb.rowText(0))
    }

    @Test
    fun `滚动缓冲区有上限`() {
        val tb = TerminalBuffer(cols = 5, rows = 2, maxScrollback = 3)
        repeat(10) { tb.feedText("x$it\r\n") }
        assertTrue(tb.scrollback.size <= 3)
    }

    // ── 尺寸变化 ──

    @Test
    fun `resize 后尺寸与光标正确`() {
        val tb = TerminalBuffer(cols = 10, rows = 5)
        tb.feedText("hello")
        tb.resize(20, 10)
        assertEquals(20, tb.cols)
        assertEquals(10, tb.rows)
        assertEquals("hello", tb.rowText(0))
        assertTrue(tb.cursorCol < 20)
    }

    // ── 边界 ──

    @Test
    fun `非法 UTF8 不崩溃`() {
        val tb = TerminalBuffer(cols = 10, rows = 3)
        tb.feed(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x41))
        // 不抛异常即可
        assertTrue(tb.rows == 3)
    }

    @Test
    fun `不完整 UTF8 序列留待下次`() {
        val tb = TerminalBuffer(cols = 10, rows = 3)
        // "你" = E4 BD A0，只发前两字节
        tb.feed(byteArrayOf(0xE4.toByte(), 0xBD.toByte()))
        assertEquals(0, tb.cursorCol)   // 还没解码出字符
        // 再补最后一字节
        tb.feed(byteArrayOf(0xA0.toByte()))
        assertEquals(1, tb.cursorCol)
        assertEquals('你', tb.cell(0, 0).ch)
    }

    @Test
    fun `clear 完全重置`() {
        val tb = TerminalBuffer(cols = 10, rows = 3)
        tb.feedText("hello\r\nworld")
        tb.clear()
        assertEquals("", tb.rowText(0))
        assertEquals(0, tb.cursorRow)
        assertEquals(0, tb.cursorCol)
        assertTrue(tb.scrollback.isEmpty())
    }
}
