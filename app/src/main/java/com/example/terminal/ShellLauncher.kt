package com.example.terminal

import android.util.Log

object ShellLauncher {
    
    private const val TAG = "ShellLauncher"

    fun launch(rows: Int, cols: Int, fdArray: IntArray, isFirstLaunch: Boolean = false, initialCwd: String? = null): Int {
        val busyboxPath = RuntimeManager.getBusyboxPath()
        val cwd = initialCwd ?: RuntimeManager.getHomeDir().canonicalPath
        
        val args = arrayOf("busybox", "ash", "--login")
        val envp = EnvironmentBuilder.build(isFirstLaunch)
        
        Log.i(TAG, "Launching shell: $busyboxPath")
        Log.i(TAG, "CWD: $cwd")
        Log.i(TAG, "PATH: ${envp.find { it.startsWith("PATH=") }}")

        val pid = NativePty.startProcess(
            busyboxPath,
            args,
            envp,
            cwd,
            rows,
            cols,
            fdArray
        )
        
        if (pid < 0) {
            Log.e(TAG, "Failed to start process")
        }
        
        return pid
    }
}
