package com.example.terminal

import android.os.ParcelFileDescriptor
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.InputStream
import java.io.OutputStream

data class TerminalRenderState(
    val lines: List<androidx.compose.ui.text.AnnotatedString> = emptyList(),
    val cursorAbsRow: Int = 0,
    val cursorCol: Int = 0,
    val isCursorVisible: Boolean = true,
    val lineMappings: List<IntRange> = emptyList(),
    val snapshot: ScreenSnapshot? = null
)

class TerminalSession(
    val id: Int,
    val name: String,
    private val scope: CoroutineScope,
    val isFirstLaunch: Boolean = false,
    val initialCwd: String? = null
) {
    val selectionController = SelectionController()
    private val emulator = TerminalEmulator()
    private var pfd: ParcelFileDescriptor? = null
    private var reader: InputStream? = null
    private var writer: OutputStream? = null

    var pid: Int = -1
        private set

    var scrollYValue: Float = 0f
    var autoFollowBottom: Boolean = true

    private val _renderState = MutableStateFlow(TerminalRenderState())
    val renderState: StateFlow<TerminalRenderState> = _renderState.asStateFlow()

    private var isRunning = false
    private var readJob: Job? = null
    private var waitJob: Job? = null

    fun getCurrentCwd(): String? {
        if (pid <= 0) return null
        return try {
            java.io.File("/proc/$pid/cwd").canonicalPath
        } catch (e: Exception) {
            null
        }
    }

    fun start() {
        if (isRunning) return
        isRunning = true

        val fds = IntArray(1)
        pid = ShellLauncher.launch(24, 80, fds, isFirstLaunch, initialCwd)
        val masterFd = fds[0]

        if (pid < 0 || masterFd < 0) {
            _renderState.value = TerminalRenderState(
                lines = listOf(androidx.compose.ui.text.AnnotatedString("Failed to start shell."))
            )
            return
        }

        pfd = ParcelFileDescriptor.adoptFd(masterFd)
        reader = ParcelFileDescriptor.AutoCloseInputStream(pfd)
        writer = ParcelFileDescriptor.AutoCloseOutputStream(pfd)

        readJob = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(4096)
            try {
                while (isRunning) {
                    val read = reader?.read(buffer) ?: -1
                    if (read > 0) {
                        emulator.processBytes(buffer, read)
                        updateRenderState()
                    } else if (read == -1) {
                        break
                    }
                }
            } catch (e: Exception) {
                // Handle read exception
            }
        }

        waitJob = scope.launch(Dispatchers.IO) {
            val exitCode = NativePty.waitFor(pid)
            if (isRunning) {
                emulator.processBytes("\r\n[Process exited with code $exitCode]\r\n".toByteArray(), 36)
                updateRenderState()
                stop()
            }
        }
    }

    private fun updateRenderState() {
        val cursorRow = emulator.getCursorAbsRow()
        val cursorCol = emulator.getCursorX()
        val snapshot = emulator.getSnapshot()
        _renderState.value = TerminalRenderState(
            lines = emptyList(),
            cursorAbsRow = cursorRow,
            cursorCol = cursorCol,
            isCursorVisible = true,
            lineMappings = emptyList(),
            snapshot = snapshot
        )
    }

    fun setSelection(range: SelectionRange?) {
        updateRenderState()
    }

    fun getSelectionText(range: SelectionRange): String {
        return emulator.getSelectionText(range)
    }

    fun setFocused(focused: Boolean) {
        // focus handling
    }

    fun debugPrint(msg: String) {
        android.util.Log.d("TerminalSession", msg)
    }

    fun resize(rows: Int, cols: Int) {
        emulator.resize(rows, cols)
        if (pid > 0 && pfd != null) {
            NativePty.resize(pfd!!.fd, rows, cols)
        }
        updateRenderState()
    }

    fun setMaxScrollback(limit: Int) {
        emulator.setMaxScrollback(limit)
    }

    fun sendInput(input: String) {
        if (!isRunning) return
        scope.launch(Dispatchers.IO) {
            try {
                writer?.write(input.toByteArray(Charsets.UTF_8))
                writer?.flush()
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    fun stop() {
        if (!isRunning) return
        isRunning = false
        try {
            reader?.close()
            writer?.close()
            pfd?.close()
        } catch (e: Exception) {
            // Ignore
        }
        readJob?.cancel()
        waitJob?.cancel()
    }
}
