package com.example.terminal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle

data class CharCell(
    var text: String = " ",
    var fgColor: Color = Color.Unspecified,
    var bgColor: Color = Color.Unspecified,
    var isBold: Boolean = false,
    var isItalic: Boolean = false,
    var isUnderline: Boolean = false,
    var isReverse: Boolean = false
) {
    fun copyFrom(other: CharCell) {
        this.text = other.text
        this.fgColor = other.fgColor
        this.bgColor = other.bgColor
        this.isBold = other.isBold
        this.isItalic = other.isItalic
        this.isUnderline = other.isUnderline
        this.isReverse = other.isReverse
    }

    fun reset() {
        text = " "
        fgColor = Color.Unspecified
        bgColor = Color.Unspecified
        isBold = false
        isItalic = false
        isUnderline = false
        isReverse = false
    }
}

class ScreenRow(val cells: Array<CharCell>) {
    var isWrapped: Boolean = false
}

class ScreenBuffer(var rows: Int = 24, var cols: Int = 80) {
    var buffer = Array(rows) { ScreenRow(Array(cols) { CharCell() }) }
    var altBuffer = Array(rows) { ScreenRow(Array(cols) { CharCell() }) }
    val scrollback = mutableListOf<ScreenRow>()
    var maxScrollback = 10000

    fun getSelectionText(selection: SelectionRange, snapshot: ScreenSnapshot = createSnapshot()): String {
        val allRows = mutableListOf<ScreenRow>()
        allRows.addAll(snapshot.scrollback)
        val copyRows = minOf(snapshot.rows, snapshot.activeBuffer.size)
        for (i in 0 until copyRows) {
            val r = snapshot.activeBuffer.getOrNull(i)
            if (r != null) {
                allRows.add(r)
            }
        }
        
        var currentMerged = StringBuilder()
        
        for (rIdx in allRows.indices) {
            val row = allRows.getOrNull(rIdx) ?: continue
            
            if (rIdx < selection.start.row || rIdx > selection.end.row) {
                continue
            }
            
            var lastSignificantCol = snapshot.cols - 1
            lastSignificantCol = minOf(lastSignificantCol, row.cells.size - 1)
            while (lastSignificantCol >= 0) {
                val cell = row.cells.getOrNull(lastSignificantCol)
                if (cell != null && cell.text == " ") {
                    lastSignificantCol--
                } else {
                    break
                }
            }
            
            val limitCol = minOf(lastSignificantCol, row.cells.size - 1)
            for (cIdx in 0..limitCol) {
                if (selection.contains(rIdx, cIdx)) {
                    val cell = row.cells.getOrNull(cIdx)
                    if (cell != null) {
                        currentMerged.append(cell.text)
                    }
                }
            }
            
            if (row.isWrapped) {
                // If it's wrapped, it continues on the next line without newline
                // But only if we are taking the entire line
                // For simplicity, just don't add a newline.
            } else {
                if (rIdx < selection.end.row) {
                    currentMerged.append('\n')
                }
            }
        }
        
        return currentMerged.toString()
    }

    fun getCursorAbsRow(): Int {
        return scrollback.size + cursorY
    }

    fun resize(newRows: Int, newCols: Int) {
        val newBuffer = Array(newRows) { ScreenRow(Array(newCols) { CharCell() }) }
        val newAltBuffer = Array(newRows) { ScreenRow(Array(newCols) { CharCell() }) }
        
        val copyRows = minOf(rows, newRows)
        
        for (y in 0 until copyRows) {
            val oldRow = buffer.getOrNull(y)
            val oldAltRow = altBuffer.getOrNull(y)
            if (oldRow != null) {
                newBuffer[y].isWrapped = oldRow.isWrapped
                val copyCols = minOf(newCols, oldRow.cells.size)
                for (x in 0 until copyCols) {
                    newBuffer[y].cells[x].copyFrom(oldRow.cells[x])
                }
            }
            if (oldAltRow != null) {
                newAltBuffer[y].isWrapped = oldAltRow.isWrapped
                val copyCols = minOf(newCols, oldAltRow.cells.size)
                for (x in 0 until copyCols) {
                    newAltBuffer[y].cells[x].copyFrom(oldAltRow.cells[x])
                }
            }
        }
        
        // Also normalize/resize scrollback in-place to ensure we discard older sized row arrays completely
        val updatedScrollback = scrollback.map { row ->
            val rowCopy = ScreenRow(Array(newCols) { CharCell() })
            rowCopy.isWrapped = row.isWrapped
            val maxCols = minOf(newCols, row.cells.size)
            for (x in 0 until maxCols) {
                rowCopy.cells[x].copyFrom(row.cells[x])
            }
            rowCopy
        }
        scrollback.clear()
        scrollback.addAll(updatedScrollback)

        buffer = newBuffer
        altBuffer = newAltBuffer
        
        rows = newRows
        cols = newCols
        
        cursorY = cursorY.coerceIn(0, rows - 1)
        cursorX = cursorX.coerceIn(0, cols - 1)
    }

    var useAltBuffer = false
    fun getActiveBuffer() = if (useAltBuffer) altBuffer else buffer

    var cursorX = 0
    var cursorY = 0
    var cursorVisible = true

    // Current ANSI state
    var currFg = Color.Unspecified
    var currBg = Color.Unspecified
    var currBold = false
    var currItalic = false
    var currUnderline = false
    var currReverse = false

    fun clearScreen() {
        val active = getActiveBuffer()
        val limitY = minOf(rows, active.size)
        for (y in 0 until limitY) {
            val rowObj = active.getOrNull(y) ?: continue
            rowObj.isWrapped = false
            val limitX = minOf(cols, rowObj.cells.size)
            for (x in 0 until limitX) {
                rowObj.cells.getOrNull(x)?.reset()
            }
        }
        cursorX = 0
        cursorY = 0
    }

    fun clearLine(y: Int) {
        val active = getActiveBuffer()
        if (y in 0 until rows) {
            val rowObj = active.getOrNull(y)
            if (rowObj != null) {
                rowObj.isWrapped = false
                val limitX = minOf(cols, rowObj.cells.size)
                for (x in 0 until limitX) {
                    rowObj.cells.getOrNull(x)?.reset()
                }
            }
        }
    }

    fun clearLineFromCursor() {
        val active = getActiveBuffer()
        if (cursorY in 0 until rows) {
            val rowObj = active.getOrNull(cursorY)
            if (rowObj != null) {
                val startX = cursorX.coerceIn(0, rowObj.cells.size)
                val limitX = minOf(cols, rowObj.cells.size)
                for (x in startX until limitX) {
                    rowObj.cells.getOrNull(x)?.reset()
                }
            }
        }
    }
    
    fun setCursorPos(row: Int, col: Int) {
        cursorY = (row - 1).coerceIn(0, rows - 1)
        cursorX = (col - 1).coerceIn(0, cols - 1)
    }

    fun putChar(text: String) {
        when (text) {
            "\r" -> cursorX = 0
            "\n" -> {
                cursorY++
                if (cursorY >= rows) {
                    scrollUp()
                    cursorY = rows - 1
                }
            }
            "\b" -> {
                if (cursorX > 0) cursorX--
            }
            "\t" -> {
                val spaces = 8 - (cursorX % 8)
                for (i in 0 until spaces) putChar(" ")
            }
            else -> {
                val active = getActiveBuffer()
                if (cursorX >= cols) {
                    // Mark this row as visually wrapped since we exceeded cols
                    if (cursorY in 0 until rows) {
                        active.getOrNull(cursorY)?.isWrapped = true
                    }
                    cursorX = 0
                    cursorY++
                    if (cursorY >= rows) {
                        scrollUp()
                        cursorY = rows - 1
                    }
                }
                
                if (cursorY in 0 until rows && cursorX in 0 until cols) {
                    val rowObj = active.getOrNull(cursorY)
                    if (rowObj != null && cursorX in 0 until rowObj.cells.size) {
                        val cell = rowObj.cells[cursorX]
                        cell.text = text
                        cell.fgColor = currFg
                        cell.bgColor = currBg
                        cell.isBold = currBold
                        cell.isItalic = currItalic
                        cell.isUnderline = currUnderline
                        cell.isReverse = currReverse
                    }
                }
                cursorX++
            }
        }
    }

    private fun scrollUp() {
        val active = getActiveBuffer()
        // Save top line to scrollback if not using alt buffer
        if (!useAltBuffer) {
            val firstRow = active.getOrNull(0)
            if (firstRow != null) {
                val topLineCopy = ScreenRow(Array(cols) { CharCell() })
                topLineCopy.isWrapped = firstRow.isWrapped
                val limitX = minOf(cols, firstRow.cells.size)
                for (x in 0 until limitX) {
                    val cell = firstRow.cells.getOrNull(x)
                    if (cell != null) {
                        topLineCopy.cells[x].copyFrom(cell)
                    }
                }
                scrollback.add(topLineCopy)
                if (scrollback.size > maxScrollback) {
                    scrollback.removeAt(0)
                }
            }
        }

        // Shift up
        val limitY = minOf(rows, active.size)
        for (y in 1 until limitY) {
            val prevRow = active.getOrNull(y - 1)
            val currRow = active.getOrNull(y)
            if (prevRow != null && currRow != null) {
                prevRow.isWrapped = currRow.isWrapped
                val limitX = minOf(cols, minOf(prevRow.cells.size, currRow.cells.size))
                for (x in 0 until limitX) {
                    val cell = currRow.cells.getOrNull(x)
                    if (cell != null) {
                        prevRow.cells[x].copyFrom(cell)
                    }
                }
            }
        }
        // Clear bottom row
        val bottomRow = active.getOrNull(rows - 1)
        if (bottomRow != null) {
            bottomRow.isWrapped = false
            val limitX = minOf(cols, bottomRow.cells.size)
            for (x in 0 until limitX) {
                bottomRow.cells.getOrNull(x)?.reset()
            }
        }
    }
    
    fun get256Color(index: Int): Color {
        if (index in 0..15) {
            return when (index) {
                0 -> Color(0xFF000000) // Black
                1 -> Color(0xFFCD0000) // Red
                2 -> Color(0xFF00CD00) // Green
                3 -> Color(0xFFCDCD00) // Yellow
                4 -> Color(0xFF0000EE) // Blue
                5 -> Color(0xFFCD00CD) // Magenta
                6 -> Color(0xFF00CDCD) // Cyan
                7 -> Color(0xFFE5E5E5) // White
                8 -> Color(0xFF7F7F7F) // Gray
                9 -> Color(0xFFFF0000) // Bright Red
                10 -> Color(0xFF00FF00) // Bright Green
                11 -> Color(0xFFFFFF00) // Bright Yellow
                12 -> Color(0xFF5C5CFF) // Bright Blue
                13 -> Color(0xFFFF00FF) // Bright Magenta
                14 -> Color(0xFF00FFFF) // Bright Cyan
                15 -> Color(0xFFFFFFFF) // Bright White
                else -> Color.Unspecified
            }
        } else if (index in 16..231) {
            val colorVal = index - 16
            val r = (colorVal / 36) % 6
            val g = (colorVal / 6) % 6
            val b = colorVal % 6
            val rv = if (r == 0) 0 else r * 40 + 55
            val gv = if (g == 0) 0 else g * 40 + 55
            val bv = if (b == 0) 0 else b * 40 + 55
            return Color(rv, gv, bv)
        } else if (index in 232..255) {
            val grayVal = (index - 232) * 10 + 8
            return Color(grayVal, grayVal, grayVal)
        }
        return Color.Unspecified
    }

    fun processEscapeSequence(rawSeq: String) {
        val seq = rawSeq.removePrefix("[")
        if (seq.endsWith("m")) {
            val codes = seq.removeSuffix("m").split(";").mapNotNull { it.toIntOrNull() }
            if (codes.isEmpty() || codes.contains(0)) {
                currFg = Color.Unspecified
                currBg = Color.Unspecified
                currBold = false
                currItalic = false
                currUnderline = false
                currReverse = false
            }
            var i = 0
            while (i < codes.size) {
                val code = codes[i]
                when (code) {
                    1 -> currBold = true
                    3 -> currItalic = true
                    4 -> currUnderline = true
                    7 -> currReverse = true
                    22 -> currBold = false
                    23 -> currItalic = false
                    24 -> currUnderline = false
                    27 -> currReverse = false
                    38 -> {
                        if (i + 1 < codes.size) {
                            val mode = codes[i + 1]
                            if (mode == 5 && i + 2 < codes.size) {
                                currFg = get256Color(codes[i + 2])
                                i += 2
                            } else if (mode == 2 && i + 4 < codes.size) {
                                val r = codes[i + 2].coerceIn(0, 255)
                                val g = codes[i + 3].coerceIn(0, 255)
                                val b = codes[i + 4].coerceIn(0, 255)
                                currFg = Color(r, g, b)
                                i += 4
                            }
                        }
                    }
                    48 -> {
                        if (i + 1 < codes.size) {
                            val mode = codes[i + 1]
                            if (mode == 5 && i + 2 < codes.size) {
                                currBg = get256Color(codes[i + 2])
                                i += 2
                            } else if (mode == 2 && i + 4 < codes.size) {
                                val r = codes[i + 2].coerceIn(0, 255)
                                val g = codes[i + 3].coerceIn(0, 255)
                                val b = codes[i + 4].coerceIn(0, 255)
                                currBg = Color(r, g, b)
                                i += 4
                            }
                        }
                    }
                    39 -> currFg = Color.Unspecified
                    49 -> currBg = Color.Unspecified
                    in 30..37 -> currFg = getAnsiColor(code)
                    in 40..47 -> currBg = getAnsiColor(code - 10)
                    in 90..97 -> currFg = getAnsiColor(code)
                    in 100..107 -> currBg = getAnsiColor(code - 10)
                }
                i++
            }
        } else if (seq.endsWith("H") || seq.endsWith("f")) {
            val codes = seq.dropLast(1).split(";").mapNotNull { it.toIntOrNull() }
            val r = codes.getOrNull(0) ?: 1
            val c = codes.getOrNull(1) ?: 1
            setCursorPos(r, c)
        } else if (seq.endsWith("A")) {
            val n = seq.dropLast(1).toIntOrNull() ?: 1
            cursorY = (cursorY - n).coerceAtLeast(0)
        } else if (seq.endsWith("B")) {
            val n = seq.dropLast(1).toIntOrNull() ?: 1
            cursorY = (cursorY + n).coerceAtMost(rows - 1)
        } else if (seq.endsWith("C")) {
            val n = seq.dropLast(1).toIntOrNull() ?: 1
            cursorX = (cursorX + n).coerceAtMost(cols - 1)
        } else if (seq.endsWith("D")) {
            val n = seq.dropLast(1).toIntOrNull() ?: 1
            cursorX = (cursorX - n).coerceAtLeast(0)
        } else if (seq.endsWith("J")) {
            val code = seq.dropLast(1).toIntOrNull() ?: 0
            when (code) {
                0 -> {
                    clearLineFromCursor()
                    for (y in cursorY + 1 until rows) {
                        clearLine(y)
                    }
                }
                1 -> {
                    val active = getActiveBuffer()
                    for (y in 0 until cursorY) clearLine(y)
                    for (x in 0..cursorX) active[cursorY].cells[x].reset()
                }
                2 -> clearScreen()
                3 -> {
                    clearScreen()
                    scrollback.clear()
                }
            }
        } else if (seq.endsWith("K")) {
            val code = seq.dropLast(1).toIntOrNull() ?: 0
            when (code) {
                0 -> clearLineFromCursor()
                1 -> {
                    val active = getActiveBuffer()
                    for (x in 0..cursorX) active[cursorY].cells[x].reset()
                }
                2 -> clearLine(cursorY)
            }
        } else if (seq == "?1049h" || seq == "?47h") {
            useAltBuffer = true
        } else if (seq == "?1049l" || seq == "?47l") {
            useAltBuffer = false
        } else if (seq == "?25h") {
            cursorVisible = true
        } else if (seq == "?25l") {
            cursorVisible = false
        }
    }
    
    private fun getAnsiColor(code: Int): Color {
        return when (code) {
            30, 90 -> Color.Gray
            31, 91 -> Color(0xFFE53935)
            32, 92 -> Color(0xFF4CAF50)
            33, 93 -> Color(0xFFFFEB3B)
            34, 94 -> Color(0xFF2196F3)
            35, 95 -> Color(0xFFE91E63)
            36, 96 -> Color(0xFF00BCD4)
            37, 97 -> Color.White
            else -> Color.Unspecified
        }
    }

    fun createSnapshot(): ScreenSnapshot {
        val active = getActiveBuffer()
        val copiedActive = Array(rows) { y ->
            val row = active.getOrNull(y)
            val rowCopy = ScreenRow(Array(cols) { CharCell() })
            if (row != null) {
                rowCopy.isWrapped = row.isWrapped
                val maxCols = minOf(cols, row.cells.size)
                for (x in 0 until maxCols) {
                    rowCopy.cells[x].copyFrom(row.cells[x])
                }
            }
            rowCopy
        }
        val copiedScrollback = scrollback.toList() // Scrollback rows are immutable once added, no need to deep copy!
        return ScreenSnapshot(
            scrollback = copiedScrollback,
            activeBuffer = copiedActive.toList(),
            useAltBuffer = useAltBuffer,
            cursorY = cursorY.coerceIn(0, rows - 1),
            cursorX = cursorX.coerceIn(0, cols - 1),
            cursorVisible = cursorVisible,
            rows = rows,
            cols = cols
        )
    }

    fun renderSpecificLogicalLines(
        snapshot: ScreenSnapshot,
        mappingsToRebuild: List<IntRange>,
        selection: SelectionRange?,
        cursorBlinkState: Boolean
    ): List<AnnotatedString> {
        val result = mutableListOf<AnnotatedString>()
        val allRows = snapshot.scrollback + snapshot.activeBuffer
        
        for (range in mappingsToRebuild) {
            var currentMerged = buildAnnotatedString { }
            for (absRow in range) {
                val rowObj = allRows.getOrNull(absRow) ?: continue
                val rowIdx = if (absRow < snapshot.scrollback.size) -1 else absRow - snapshot.scrollback.size
                val rowStr = renderSnapshotRow(rowObj, rowIdx, snapshot, absRow, selection, cursorBlinkState)
                currentMerged = buildAnnotatedString {
                    append(currentMerged)
                    append(rowStr)
                }
            }
            result.add(currentMerged)
        }
        return result
    }

    fun renderSnapshot(snapshot: ScreenSnapshot, selection: SelectionRange? = null, cursorBlinkState: Boolean = true): Pair<List<AnnotatedString>, List<IntRange>> {
        val result = mutableListOf<AnnotatedString>()
        val mappings = mutableListOf<IntRange>()
        var currentMerged = buildAnnotatedString { }
        var isMerging = false
        var mergeStartAbsRow = -1
        
        fun addRow(rowObj: ScreenRow?, rowIdx: Int, absRowIdx: Int) {
            if (rowObj == null) return
            val rowStr = renderSnapshotRow(rowObj, rowIdx, snapshot, absRowIdx, selection, cursorBlinkState)
            if (!isMerging) {
                mergeStartAbsRow = absRowIdx
                currentMerged = buildAnnotatedString { append(rowStr) }
            } else {
                currentMerged = buildAnnotatedString { 
                    append(currentMerged)
                    append(rowStr) 
                }
            }
            if (rowObj.isWrapped) {
                isMerging = true
            } else {
                result.add(currentMerged)
                mappings.add(mergeStartAbsRow..absRowIdx)
                isMerging = false
                currentMerged = buildAnnotatedString { }
            }
        }
        
        var absRow = 0
        val scrollbackSize = snapshot.scrollback.size
        for (i in 0 until scrollbackSize) {
            addRow(snapshot.scrollback.getOrNull(i), -1, absRow++)
        }
        
        // Add active buffer
        var lastNonEmptyRow = snapshot.rows - 1
        lastNonEmptyRow = minOf(lastNonEmptyRow, snapshot.activeBuffer.size - 1)
        if (!snapshot.useAltBuffer) {
            while (lastNonEmptyRow > snapshot.cursorY && lastNonEmptyRow > 0) {
                var isEmpty = true
                val rowObj = snapshot.activeBuffer.getOrNull(lastNonEmptyRow)
                if (rowObj != null) {
                    val limitX = minOf(snapshot.cols, rowObj.cells.size)
                    for (x in 0 until limitX) {
                        val cell = rowObj.cells.getOrNull(x)
                        if (cell != null && (cell.text != " " || cell.bgColor != Color.Unspecified || cell.isReverse)) {
                            isEmpty = false
                            break
                        }
                    }
                }
                if (!isEmpty) break
                lastNonEmptyRow--
            }
        }
        
        val activeBufferSize = snapshot.activeBuffer.size
        val renderActiveLimit = minOf(lastNonEmptyRow, activeBufferSize - 1)
        for (y in 0..renderActiveLimit) {
            addRow(snapshot.activeBuffer.getOrNull(y), y, absRow++)
        }
        
        if (isMerging) {
            result.add(currentMerged)
            mappings.add(mergeStartAbsRow..(absRow - 1))
        }
        
        return Pair(result, mappings)
    }

    private fun renderSnapshotRow(rowObj: ScreenRow, rowIdx: Int, snapshot: ScreenSnapshot, absRowIdx: Int, selection: SelectionRange?, cursorBlinkState: Boolean): AnnotatedString {
        val rowCells = rowObj.cells
        
        // Forensic assertions and validation logging before rendering
        val rowSize = rowCells.size
        val expectedCols = snapshot.cols
        val cursorY = snapshot.cursorY
        val cursorX = snapshot.cursorX
        val snapshotWidth = snapshot.cols
        
        if (rowSize != expectedCols) {
            android.util.Log.w("TerminalRenderer", "Warning: Row size ($rowSize) mismatch with expected snapshot columns ($expectedCols) at rowIdx $rowIdx, absRowIdx $absRowIdx.")
        }

        return buildAnnotatedString {
            var lastSignificantCol = snapshot.cols - 1
            lastSignificantCol = minOf(lastSignificantCol, rowCells.size - 1)
            while (lastSignificantCol >= 0) {
                val cell = rowCells.getOrNull(lastSignificantCol)
                if (cell != null) {
                    val isSelected = (selection != null && selection.contains(absRowIdx, lastSignificantCol))
                    val isSignificant = cell.text != " " || cell.bgColor != Color.Unspecified || cell.isReverse || isSelected
                    if (isSignificant) {
                        break
                    }
                }
                lastSignificantCol--
            }

            val limitCol = minOf(lastSignificantCol, rowCells.size - 1)
            for (x in 0..limitCol) {
                val cell = rowCells.getOrNull(x) ?: continue
                
                var fg = cell.fgColor
                var bg = cell.bgColor
                
                if (cell.isReverse) {
                    val tmp = fg
                    fg = if (bg == Color.Unspecified) Color.White else bg
                    bg = if (tmp == Color.Unspecified) Color.Black else tmp
                }
                
                // Selection overrides regular styles
                if (selection != null && selection.contains(absRowIdx, x)) {
                    val tmp = fg
                    fg = if (bg == Color.Unspecified || bg == Color.Transparent) Color.White else bg
                    bg = Color(0xFF4DB6AC) // Teal selection color
                }
                
                withStyle(SpanStyle(
                    color = if (fg == Color.Unspecified) Color(0xFFD4D4D4) else fg,
                    background = if (bg == Color.Unspecified) Color.Transparent else bg
                )) {
                    append(cell.text)
                }
            }
        }
    }
}

class ScreenSnapshot(
    val scrollback: List<ScreenRow>,
    val activeBuffer: List<ScreenRow>,
    val useAltBuffer: Boolean,
    val cursorY: Int,
    val cursorX: Int,
    val cursorVisible: Boolean,
    val rows: Int,
    val cols: Int
)

