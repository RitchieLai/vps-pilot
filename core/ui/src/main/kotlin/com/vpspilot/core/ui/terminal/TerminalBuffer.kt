package com.vpspilot.core.ui.terminal

/**
 * 终端屏幕缓冲区。
 *
 * 职责：把 ANSI 字节流解析成「字符网格 + 光标位置 + 属性」。
 *
 * 支持（对应需求）：
 * - 光标移动（CUU/CUD/CUF/CUB/CUP/HVP）
 * - 清屏（ED/EL）
 * - 颜色（SGR：30-37/90-97 前景，40-47/100-107 背景，38/48 扩展色）
 * - 滚动缓冲区（scrollback）
 * - 自动换行、换行符、回车、退格、制表符
 *
 * 纯 Kotlin，不依赖 Android — 可单元测试。
 */
class TerminalBuffer(
    var cols: Int = 80,
    var rows: Int = 24,
    /** 滚动缓冲区最大行数 */
    val maxScrollback: Int = 1000
) {

    /** 一个字符单元：字符 + 属性 */
    data class Cell(
        val ch: Char = ' ',
        val fg: Int = -1,        // -1 表示默认色；否则 0-255（256 色）+ 256 表示 truecolor 未用
        val bg: Int = -1,
        val bold: Boolean = false,
        val underline: Boolean = false,
        val inverse: Boolean = false
    )

    /** 屏幕行 */
    var lines: Array<Array<Cell>> = Array(rows) { Array(cols) { Cell() } }
        private set

    /** 滚动缓冲区（滚出屏幕的历史行） */
    val scrollback = ArrayDeque<List<Cell>>()

    /** 光标位置（0 基） */
    var cursorRow: Int = 0
        private set
    var cursorCol: Int = 0
        private set

    /** 当前 SGR 属性 */
    private var curFg = -1
    private var curBg = -1
    private var curBold = false
    private var curUnderline = false
    private var curInverse = false

    /** 是否处于自动换行等待状态（延迟换行） */
    private var wrapPending = false

    /** 解析器的转义状态机 */
    private enum class EscState { NORMAL, ESC, CSI, OSC }
    private var escState = EscState.NORMAL
    private val csiParams = StringBuilder()

    // ── 对外接口 ──

    /**
     * 喂入字节流。
     *
     * 按 UTF-8 解码 —— 注意多字节字符可能被分段，
     * 这里用一个小的字节缓冲把不完整的序列留到下次。
     */
    private val pendingBytes = java.io.ByteArrayOutputStream()

    fun feed(bytes: ByteArray) {
        pendingBytes.write(bytes)
        val buf = pendingBytes.toByteArray()
        pendingBytes.reset()

        var i = 0
        while (i < buf.size) {
            val b = buf[i]
            // 尝试解码一个 UTF-8 字符
            val (ch, len) = decodeUtf8(buf, i)
            if (len == 0) {
                // 不完整序列：留给下次
                pendingBytes.write(buf, i, buf.size - i)
                break
            }
            if (ch != null) handleChar(ch)
            i += len
        }
    }

    /** 解码一个 UTF-8 字符；返回 (字符, 字节数)，len==0 表示不完整 */
    private fun decodeUtf8(buf: ByteArray, pos: Int): Pair<Char?, Int> {
        val b = buf[pos].toInt() and 0xFF
        return when {
            b < 0x80 -> (b.toChar()) to 1
            b in 0xC0..0xDF -> {
                if (pos + 1 >= buf.size) return null to 0
                val cp = ((b and 0x1F) shl 6) or (buf[pos + 1].toInt() and 0x3F)
                cp.toChar() to 2
            }
            b in 0xE0..0xEF -> {
                if (pos + 2 >= buf.size) return null to 0
                val cp = ((b and 0x0F) shl 12) or
                        ((buf[pos + 1].toInt() and 0x3F) shl 6) or
                        (buf[pos + 2].toInt() and 0x3F)
                cp.toChar() to 3
            }
            else -> '?' to 1
        }
    }

    /** 处理单个字符（可能是控制字符或普通字符） */
    private fun handleChar(ch: Char) {
        when (escState) {
            EscState.NORMAL -> handleNormal(ch)
            EscState.ESC -> handleEsc(ch)
            EscState.CSI -> handleCsi(ch)
            EscState.OSC -> handleOsc(ch)
        }
    }

    private fun handleNormal(ch: Char) {
        when (ch) {
            '\u001B' -> escState = EscState.ESC       // ESC
            '\r' -> { cursorCol = 0; wrapPending = false }   // CR
            '\n' -> { lineFeed() }                             // LF
            '\u0008' -> {                                    // BS
                if (cursorCol > 0) cursorCol--
                wrapPending = false
            }
            '\t' -> {                                        // TAB
                val next = ((cursorCol / 8) + 1) * 8
                cursorCol = next.coerceAtMost(cols - 1)
                wrapPending = false
            }
            '\u0007' -> Unit                                 // BEL（忽略）
            else -> {
                if (ch.code >= 0x20) putChar(ch)              // 可打印字符
            }
        }
    }

    private fun handleEsc(ch: Char) {
        when (ch) {
            '[' -> { escState = EscState.CSI; csiParams.clear() }
            ']' -> { escState = EscState.OSC }
            '(', ')' -> Unit   // 字符集选择，忽略
            'M' -> {           // 反向换行
                if (cursorRow > 0) cursorRow--
                escState = EscState.NORMAL
            }
            else -> escState = EscState.NORMAL
        }
    }

    private fun handleCsi(ch: Char) {
        // CSI 参数：数字和 ; 组成，后面跟一个终止字母
        if (ch in '0'..'9' || ch == ';' || ch == '?') {
            csiParams.append(ch)
            return
        }

        val raw = csiParams.toString()
        val private = raw.startsWith("?")
        val nums = (if (private) raw.substring(1) else raw)
            .split(';').mapNotNull { it.toIntOrNull() }

        when (ch) {
            'A' -> cursorRow = (cursorRow - (nums.firstOrNull() ?: 1)).coerceAtLeast(0)   // 上
            'B' -> cursorRow = (cursorRow + (nums.firstOrNull() ?: 1)).coerceAtMost(rows - 1)   // 下
            'C' -> cursorCol = (cursorCol + (nums.firstOrNull() ?: 1)).coerceAtMost(cols - 1)   // 右
            'D' -> cursorCol = (cursorCol - (nums.firstOrNull() ?: 1)).coerceAtLeast(0)   // 左
            'G' -> cursorCol = ((nums.firstOrNull() ?: 1) - 1).coerceIn(0, cols - 1)      // 列定位
            'd' -> cursorRow = ((nums.firstOrNull() ?: 1) - 1).coerceIn(0, rows - 1)      // 行定位
            'H', 'f' -> {   // CUP 光标定位（行;列）
                val r = nums.getOrNull(0) ?: 1
                val c = nums.getOrNull(1) ?: 1
                cursorRow = (r - 1).coerceIn(0, rows - 1)
                cursorCol = (c - 1).coerceIn(0, cols - 1)
            }
            'J' -> clearScreen(nums.firstOrNull() ?: 0)   // ED 清屏
            'K' -> clearLine(nums.firstOrNull() ?: 0)     // EL 清行
            'm' -> applySgr(nums)                          // SGR 颜色/样式
            'L' -> insertLines(nums.firstOrNull() ?: 1)    // 插入行
            'M' -> deleteLines(nums.firstOrNull() ?: 1)    // 删除行
            'P' -> deleteChars(nums.firstOrNull() ?: 1)    // 删除字符
            '@' -> insertChars(nums.firstOrNull() ?: 1)    // 插入字符
            'h', 'l' -> Unit   // 模式设置（如 ?25h 光标可见），忽略
            else -> Unit
        }
        escState = EscState.NORMAL
    }

    private fun handleOsc(ch: Char) {
        // OSC 序列以 BEL 或 ESC\ 结束，这里简单跳过
        if (ch == '\u0007' || ch == '\u001B') escState = EscState.NORMAL
    }

    // ── 文本写入 ──

    private fun putChar(ch: Char) {
        if (wrapPending) {
            cursorCol = 0
            lineFeed()
            wrapPending = false
        }

        if (cursorRow in 0 until rows && cursorCol in 0 until cols) {
            lines[cursorRow][cursorCol] = Cell(
                ch = ch, fg = curFg, bg = curBg,
                bold = curBold, underline = curUnderline, inverse = curInverse
            )
        }

        cursorCol++
        if (cursorCol >= cols) {
            cursorCol = cols - 1
            wrapPending = true   // 延迟换行：等下一个字符到来才真的换行
        }
    }

    private fun lineFeed() {
        wrapPending = false
        if (cursorRow < rows - 1) {
            cursorRow++
        } else {
            // 滚屏：把第一行推到 scrollback
            scrollback.addLast(lines[0].toList())
            while (scrollback.size > maxScrollback) scrollback.removeFirst()

            for (r in 0 until rows - 1) lines[r] = lines[r + 1]
            lines[rows - 1] = Array(cols) { Cell() }
        }
    }

    private fun clearScreen(mode: Int) {
        when (mode) {
            0 -> {   // 光标到屏幕末尾
                for (c in cursorCol until cols) lines[cursorRow][c] = Cell()
                for (r in cursorRow + 1 until rows) lines[r] = Array(cols) { Cell() }
            }
            1 -> {   // 屏幕开头到光标
                for (r in 0 until cursorRow) lines[r] = Array(cols) { Cell() }
                for (c in 0..cursorCol) lines[cursorRow][c] = Cell()
            }
            2, 3 -> {   // 全屏清除
                lines = Array(rows) { Array(cols) { Cell() } }
            }
        }
        wrapPending = false
    }

    private fun clearLine(mode: Int) {
        when (mode) {
            0 -> for (c in cursorCol until cols) lines[cursorRow][c] = Cell()
            1 -> for (c in 0..cursorCol) lines[cursorRow][c] = Cell()
            2 -> lines[cursorRow] = Array(cols) { Cell() }
        }
    }

    private fun insertLines(n: Int) {
        val count = n.coerceAtLeast(1)
        val blank = Array(cols) { Cell() }
        var r = rows - 1
        while (r >= cursorRow + count) {
            lines[r] = lines[r - count]
            r--
        }
        for (i in cursorRow until (cursorRow + count).coerceAtMost(rows)) {
            lines[i] = blank.copyOf()
        }
    }

    private fun deleteLines(n: Int) {
        val count = n.coerceAtLeast(1)
        for (r in cursorRow until rows - count) {
            lines[r] = lines[r + count]
        }
        for (r in (rows - count).coerceAtLeast(cursorRow) until rows) {
            lines[r] = Array(cols) { Cell() }
        }
    }

    private fun deleteChars(n: Int) {
        val count = n.coerceAtLeast(1)
        val row = lines[cursorRow]
        for (c in cursorCol until cols - count) row[c] = row[c + count]
        for (c in (cols - count).coerceAtLeast(cursorCol) until cols) row[c] = Cell()
    }

    private fun insertChars(n: Int) {
        val count = n.coerceAtLeast(1)
        val row = lines[cursorRow]
        var c = cols - 1
        while (c >= cursorCol + count) {
            row[c] = row[c - count]
            c--
        }
        for (i in cursorCol until (cursorCol + count).coerceAtMost(cols)) {
            row[i] = Cell()
        }
    }

    // ── SGR 颜色 ──

    private fun applySgr(nums: List<Int>) {
        if (nums.isEmpty()) {
            resetSgr()
            return
        }
        var i = 0
        while (i < nums.size) {
            when (val n = nums[i]) {
                0 -> resetSgr()
                1 -> curBold = true
                4 -> curUnderline = true
                7 -> curInverse = true
                22 -> curBold = false
                24 -> curUnderline = false
                27 -> curInverse = false
                in 30..37 -> curFg = n - 30                 // 标准前景色
                in 90..97 -> curFg = n - 90 + 8             // 亮色前景
                in 40..47 -> curBg = n - 40                 // 标准背景色
                in 100..107 -> curBg = n - 100 + 8          // 亮色背景
                39 -> curFg = -1                            // 默认前景
                49 -> curBg = -1                            // 默认背景
                38, 48 -> {                                 // 扩展色
                    val isFg = n == 38
                    val mode = nums.getOrNull(i + 1) ?: return
                    if (mode == 5) {
                        val idx = nums.getOrNull(i + 2) ?: 0
                        if (isFg) curFg = idx else curBg = idx
                        i += 2
                    } else if (mode == 2) {
                        // truecolor：用 256+ 标记暂不展开，存为近似 256 色
                        val r = nums.getOrNull(i + 2) ?: 0
                        val g = nums.getOrNull(i + 3) ?: 0
                        val b = nums.getOrNull(i + 4) ?: 0
                        val approx = 232 + (r + g + b) / 3 / 11
                        if (isFg) curFg = approx.coerceIn(0, 255)
                        else curBg = approx.coerceIn(0, 255)
                        i += 4
                    }
                }
            }
            i++
        }
    }

    private fun resetSgr() {
        curFg = -1; curBg = -1
        curBold = false; curUnderline = false; curInverse = false
    }

    // ── 视图转换 ──

    /**
     * 取当前可见行（供 Compose 渲染）。
     */
    fun visibleLines(): List<List<Cell>> =
        lines.map { it.toList() }

    /**
     * 重置尺寸（窗口大小变化）。
     */
    fun resize(newCols: Int, newRows: Int) {
        if (newCols <= 0 || newRows <= 0) return
        val newLines = Array(newRows) { r ->
            Array(newCols) { c ->
                if (r < rows && c < cols) lines[r][c] else Cell()
            }
        }
        cols = newCols
        rows = newRows
        lines = newLines
        cursorRow = cursorRow.coerceIn(0, newRows - 1)
        cursorCol = cursorCol.coerceIn(0, newCols - 1)
    }

    /** 清空全部内容 */
    fun clear() {
        lines = Array(rows) { Array(cols) { Cell() } }
        scrollback.clear()
        cursorRow = 0; cursorCol = 0
        wrapPending = false
        resetSgr()
        escState = EscState.NORMAL
        pendingBytes.reset()
    }
}
