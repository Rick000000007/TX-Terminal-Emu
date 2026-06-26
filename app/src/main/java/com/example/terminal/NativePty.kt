package com.example.terminal

object NativePty {
    init {
        System.loadLibrary("txpty")
    }

    external fun startProcess(
        cmd: String,
        args: Array<String>,
        envVars: Array<String>,
        cwd: String,
        rows: Int,
        cols: Int,
        fdArray: IntArray
    ): Int

    external fun resize(fd: Int, rows: Int, cols: Int)
    
    external fun waitFor(pid: Int): Int
}
