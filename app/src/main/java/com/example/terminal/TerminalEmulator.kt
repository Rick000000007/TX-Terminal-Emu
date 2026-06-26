package com.example.terminal

import androidx.compose.ui.text.AnnotatedString
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import kotlin.concurrent.withLock

class TerminalEmulator() {
    private val buffer = ScreenBuffer(24, 80)
    
    private enum class State { NORMAL, ESC, CSI, OSC }
    private var state = State.NORMAL
    private val escapeSequence = StringBuilder()
    private var lastWasCr = false

    private val lock = java.util.concurrent.locks.ReentrantLock()
    
    private val decoder = StandardCharsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPLACE)
        .onUnmappableCharacter(CodingErrorAction.REPLACE)
    private val byteBuf = ByteBuffer.allocate(32768)
    private val charBuf = CharBuffer.allocate(32768)
    private var highSurrogate: Char? = null

    fun processBytes(bytes: ByteArray, length: Int) {
        lock.withLock {
            var offset = 0
            while (offset < length) {
                val toPut = minOf(length - offset, byteBuf.remaining())
                byteBuf.put(bytes, offset, toPut)
                offset += toPut
                
                byteBuf.flip()
                decoder.decode(byteBuf, charBuf, false)
                byteBuf.compact()
                
                charBuf.flip()
                processDecodedChars()
                charBuf.compact()
            }
        }
    }

    private fun processDecodedChars() {
        while (charBuf.hasRemaining()) {
            val c = charBuf.get()

            // Control characters interrupt escape sequences in standard ANSI
            if (c == '\r') {
                state = State.NORMAL
                buffer.putChar("\r")
                lastWasCr = true
                continue
            } else if (c == '\n') {
                state = State.NORMAL
                if (!lastWasCr) {
                    // Line ending normalization: LF implies CR
                    buffer.putChar("\r")
                }
                buffer.putChar("\n")
                lastWasCr = false
                continue
            }

            lastWasCr = false

            when (state) {
                State.NORMAL -> {
                    if (c == '\u001B') {
                        state = State.ESC
                    } else if (c == '\u0007' || c == '\u007F' || c == '\u0000') {
                        // Ignore
                    } else if (c == '\u0008') {
                        buffer.putChar("\b")
                    } else {
                        if (c.isHighSurrogate()) {
                            highSurrogate = c
                        } else if (c.isLowSurrogate() && highSurrogate != null) {
                            buffer.putChar("" + highSurrogate + c)
                            highSurrogate = null
                        } else {
                            buffer.putChar(c.toString())
                            highSurrogate = null
                        }
                    }
                }
                State.ESC -> {
                    if (c == '[') {
                        state = State.CSI
                        escapeSequence.clear()
                    } else if (c == ']') {
                        state = State.OSC
                        escapeSequence.clear()
                    } else {
                        state = State.NORMAL
                    }
                }
                State.CSI -> {
                    if (c in '\u0040'..'\u007E') {
                        escapeSequence.append(c)
                        buffer.processEscapeSequence("[" + escapeSequence.toString())
                        state = State.NORMAL
                    } else {
                        escapeSequence.append(c)
                    }
                }
                State.OSC -> {
                    if (c == '\u0007') {
                        state = State.NORMAL
                    } else if (c == '\u001B') {
                        state = State.ESC
                    }
                }
            }
        }
    }

    fun render(selection: SelectionRange? = null, cursorBlinkState: Boolean = true): Pair<List<AnnotatedString>, List<IntRange>> {
        val snapshot = lock.withLock { buffer.createSnapshot() }
        return buffer.renderSnapshot(snapshot, selection, cursorBlinkState)
    }

    fun getSnapshot(): ScreenSnapshot {
        return lock.withLock { buffer.createSnapshot() }
    }

    fun renderWithSnapshot(snapshot: ScreenSnapshot, selection: SelectionRange? = null, cursorBlinkState: Boolean = true): Pair<List<AnnotatedString>, List<IntRange>> {
        return lock.withLock { buffer.renderSnapshot(snapshot, selection, cursorBlinkState) }
    }

    fun renderSpecificLogicalLines(snapshot: ScreenSnapshot, mappingsToRebuild: List<IntRange>, selection: SelectionRange?, cursorBlinkState: Boolean): List<AnnotatedString> {
        return lock.withLock { buffer.renderSpecificLogicalLines(snapshot, mappingsToRebuild, selection, cursorBlinkState) }
    }

    fun getSelectionText(range: SelectionRange, snapshot: ScreenSnapshot? = null): String {
        return lock.withLock { buffer.getSelectionText(range, snapshot ?: buffer.createSnapshot()) }
    }

    fun getCursorAbsRow(): Int {
        return lock.withLock { buffer.getCursorAbsRow() }
    }

    fun getCursorX(): Int {
        return lock.withLock { buffer.cursorX }
    }

    fun resize(rows: Int, cols: Int) {
        lock.withLock { buffer.resize(rows, cols) }
    }

    fun setMaxScrollback(limit: Int) {
        lock.withLock { buffer.maxScrollback = limit }
    }

    fun setCursorVisible(visible: Boolean) {
        lock.withLock { buffer.cursorVisible = visible }
    }
}



