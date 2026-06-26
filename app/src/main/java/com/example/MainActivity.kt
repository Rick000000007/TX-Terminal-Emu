package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.terminal.CrashHandler
import com.example.terminal.TerminalScreen
import com.example.terminal.TerminalViewModel
import com.example.ui.theme.MyApplicationTheme

import java.io.File

class MainActivity : ComponentActivity() {
    private val viewModel: TerminalViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Request notification permission dynamically on Android 13+
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
        }

        val internalDir = File(filesDir, "internal")
        com.example.terminal.DiagnosticsManager.init(internalDir, this)
        Thread.setDefaultUncaughtExceptionHandler(CrashHandler(this))
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = com.example.terminal.TerminalBackground
                ) {
                    TerminalScreen(viewModel = viewModel)
                }
            }
        }
    }
}
