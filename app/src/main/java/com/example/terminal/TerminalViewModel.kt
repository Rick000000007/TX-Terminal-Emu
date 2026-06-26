package com.example.terminal

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import androidx.compose.ui.text.AnnotatedString

// TerminalRenderState and TerminalSession are now defined in TerminalSession.kt
// We don't need to define them here.

object Diagnostics {
    var ptyBytesReceived = 0L
    var screenBufferUpdates = 0L
    var stateFlowEmissions = 0L
    var uiRecompositions = 0L
    var droppedFrames = 0L
}

class TerminalViewModel(application: Application) : AndroidViewModel(application) {

    private val workingDir: File = application.getExternalFilesDir(null)?.resolve("TX") ?: application.filesDir.resolve("TX")
    private val internalDir: File = application.filesDir

    val sessions: StateFlow<List<TerminalSession>> = SessionManager.sessions
    val activeSessionIndex: StateFlow<Int> = SessionManager.activeSessionIndex

    private val _startupStatus = MutableStateFlow<String?>(null)
    val startupStatus: StateFlow<String?> = _startupStatus.asStateFlow()

    init {
        viewModelScope.launch {
            val supportedAbis = android.os.Build.SUPPORTED_ABIS
            val isCompatible = supportedAbis.any { it.contains("arm64") }
            val archStr = supportedAbis.firstOrNull() ?: "unknown"
            
            if (!isCompatible) {
                _startupStatus.value = "Architecture mismatch:\nDevice is not ARM64.\nFound: $archStr\n\nTX Terminal requires an AArch64 (ARMv8-A 64-bit) device."
                return@launch
            }

            try {
                RuntimeManager.initialize(application)
                _startupStatus.value = "Verifying TX Runtime..."
                RuntimeVerifier.verify()
                _startupStatus.value = null
                
                SessionManager.init(application)
            } catch (e: Exception) {
                _startupStatus.value = "Runtime Error:\n${e.message}\n\nFactory Reset required. Reinstall the APK."
            }
        }
    }

    fun saveSessionState() {
        SessionManager.saveSessionState(getApplication())
    }

    fun createNewSession(isFirstLaunch: Boolean = false, initialCwd: String? = null) {
        SessionManager.createNewSession(getApplication(), isFirstLaunch, initialCwd)
    }

    fun switchSession(index: Int) {
        SessionManager.switchSession(getApplication(), index)
    }

    fun closeSession(index: Int) {
        SessionManager.closeSession(getApplication(), index)
    }

    fun sendInput(input: String) {
        val activeIndex = activeSessionIndex.value
        val session = sessions.value.getOrNull(activeIndex) ?: return
        
        session.sendInput(input)
    }

    override fun onCleared() {
        super.onCleared()
        // Sessions are kept alive by the service/SessionManager in the background,
        // so we DO NOT stop sessions here anymore.
    }
}

