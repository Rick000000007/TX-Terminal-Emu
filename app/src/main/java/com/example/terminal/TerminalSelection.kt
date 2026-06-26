package com.example.terminal

data class SelectionPosition(val row: Int, val col: Int) : Comparable<SelectionPosition> {
    override fun compareTo(other: SelectionPosition): Int {
        if (this.row != other.row) return this.row.compareTo(other.row)
        return this.col.compareTo(other.col)
    }
}

data class SelectionRange(val start: SelectionPosition, val end: SelectionPosition) {
    fun contains(row: Int, col: Int): Boolean {
        val p = SelectionPosition(row, col)
        return p >= start && p <= end
    }
}

class SelectionController {
    var isActive: Boolean = false
    var startPos: SelectionPosition? = null
    var endPos: SelectionPosition? = null

    fun getRange(): SelectionRange? {
        if (!isActive) return null
        val s = startPos ?: return null
        val e = endPos ?: return null
        return if (s <= e) SelectionRange(s, e) else SelectionRange(e, s)
    }

    fun startSelection(row: Int, col: Int) {
        isActive = true
        startPos = SelectionPosition(row, col)
        endPos = SelectionPosition(row, col)
    }

    fun updateSelection(row: Int, col: Int) {
        if (isActive) {
            endPos = SelectionPosition(row, col)
        }
    }

    fun updateSelectionStart(row: Int, col: Int) {
        if (isActive) {
            startPos = SelectionPosition(row, col)
        }
    }

    fun updateSelectionEnd(row: Int, col: Int) {
        if (isActive) {
            endPos = SelectionPosition(row, col)
        }
    }

    fun clearSelection() {
        isActive = false
        startPos = null
        endPos = null
    }
}
