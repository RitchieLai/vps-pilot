package com.vpspilot.core.ui.terminal

/**
 * 扩展键盘按键定义。
 *
 * 需求列出的键：
 * ESC、TAB、CTRL、ALT、上下左右、HOME、END、PGUP、PGDN、斜杠、管道符、连字符等
 *
 * 每个键对应要发送的字节序列。
 */
data class TerminalKey(
    val label: String,
    /** 发送的内容（普通键） */
    val bytes: ByteArray? = null,
    /** 修饰键（CTRL/ALT）：按下后再点其他键时组合 */
    val isModifier: Boolean = false,
    /** 按键类型标识 */
    val kind: Kind = Kind.NORMAL
) {
    enum class Kind {
        NORMAL, ESC, TAB, CTRL, ALT, ARROW, HOME, END,
        PGUP, PGDN, DELETE, CTRL_C, CTRL_D, CTRL_Z
    }

    companion object {
        // ── 控制字符 ──
        val ESC = TerminalKey("ESC", byteArrayOf(0x1B), kind = Kind.ESC)
        val TAB = TerminalKey("TAB", byteArrayOf(0x09), kind = Kind.TAB)
        val CTRL = TerminalKey("CTRL", null, isModifier = true, kind = Kind.CTRL)
        val ALT = TerminalKey("ALT", null, isModifier = true, kind = Kind.ALT)

        // ── 方向键（ANSI 转义序列）──
        val UP = TerminalKey("↑", "\u001B[A".toByteArray(), kind = Kind.ARROW)
        val DOWN = TerminalKey("↓", "\u001B[B".toByteArray(), kind = Kind.ARROW)
        val RIGHT = TerminalKey("→", "\u001B[C".toByteArray(), kind = Kind.ARROW)
        val LEFT = TerminalKey("←", "\u001B[D".toByteArray(), kind = Kind.ARROW)

        // ── 导航键 ──
        val HOME = TerminalKey("HOME", "\u001B[H".toByteArray(), kind = Kind.HOME)
        val END = TerminalKey("END", "\u001B[F".toByteArray(), kind = Kind.END)
        val PGUP = TerminalKey("PGUP", "\u001B[5~".toByteArray(), kind = Kind.PGUP)
        val PGDN = TerminalKey("PGDN", "\u001B[6~".toByteArray(), kind = Kind.PGDN)

        // ── 特殊控制组合 ──
        val CTRL_C = TerminalKey("^C", byteArrayOf(0x03), kind = Kind.CTRL_C)
        val CTRL_D = TerminalKey("^D", byteArrayOf(0x04), kind = Kind.CTRL_D)
        val CTRL_Z = TerminalKey("^Z", byteArrayOf(0x1A), kind = Kind.CTRL_Z)

        // ── 符号键 ──
        val SLASH = TerminalKey("/", "/".toByteArray())
        val PIPE = TerminalKey("|", "|".toByteArray())
        val DASH = TerminalKey("-", "-".toByteArray())
        val UNDERSCORE = TerminalKey("_", "_".toByteArray())
        val TILDE = TerminalKey("~", "~".toByteArray())
        val DOT = TerminalKey(".", ".".toByteArray())

        /** 默认键栏（两行滚动） */
        val DEFAULT: List<TerminalKey> = listOf(
            ESC, TAB, CTRL, ALT,
            UP, DOWN, LEFT, RIGHT,
            HOME, END, PGUP, PGDN,
            CTRL_C, CTRL_D, CTRL_Z,
            SLASH, PIPE, DASH, UNDERSCORE, TILDE, DOT
        )
    }
}

/**
 * 扩展键盘与 CTRL/ALT 的组合处理。
 *
 * 纯逻辑，可单元测试。
 */
object TerminalKeyComposer {

    /**
     * 把 CTRL 修饰符应用到一个字符上。
     *
     * 规则（与 Linux 终端一致）：Ctrl+A → 0x01, Ctrl+C → 0x03 ...
     * 对字母，转 ASCII 后减 0x60。
     */
    fun applyCtrl(ch: Char): Byte {
        val upper = ch.uppercaseChar()
        return when {
            upper in 'A'..'Z' -> (upper.code - 64).toByte()
            ch == '@' -> 0x00
            else -> 0
        }
    }

    /**
     * 把 ALT 修饰符应用到字符上。
     *
     * 规则：Alt+X → ESC + X
     */
    fun applyAlt(ch: Char): ByteArray =
        byteArrayOf(0x1B) + ch.toString().toByteArray(Charsets.UTF_8)

    /**
     * 生成实际要发送的字节。
     *
     * @param ch 用户输入的字符
     * @param ctrlActive CTRL 是否按下
     * @param altActive ALT 是否按下
     */
    fun compose(
        ch: Char,
        ctrlActive: Boolean = false,
        altActive: Boolean = false
    ): ByteArray {
        // CTRL 优先
        if (ctrlActive) {
            val b = applyCtrl(ch)
            if (b.toInt() != 0) {
                return if (altActive) byteArrayOf(0x1B, b) else byteArrayOf(b)
            }
        }
        if (altActive) return applyAlt(ch)
        return ch.toString().toByteArray(Charsets.UTF_8)
    }
}
