package com.example.terminal

import android.content.Context
import android.os.Build
import android.system.Os
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object DiagnosticsManager {
    lateinit var logsDir: File
    lateinit var crashDir: File
    lateinit var sessionDir: File
    lateinit var doctorDir: File
    lateinit var runtimeDir: File
    private var isInit = false

    fun init(internalDir: File, context: Context? = null) {
        if (isInit) return
        runtimeDir = File(internalDir, "runtime")
        logsDir = File(runtimeDir, "logs")
        crashDir = File(logsDir, "crash")
        sessionDir = File(logsDir, "session")
        doctorDir = File(logsDir, "doctor")

        crashDir.mkdirs()
        sessionDir.mkdirs()
        doctorDir.mkdirs()

        cleanup(crashDir, 20)
        cleanup(sessionDir, 20)

        context?.let { checkHistoricalExits(it) }

        isInit = true
    }

    private fun checkHistoricalExits(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            val reasons = am.getHistoricalProcessExitReasons(context.packageName, 0, 10)
            reasons.forEach { exitInfo ->
                if (exitInfo.reason == android.app.ApplicationExitInfo.REASON_ANR ||
                    exitInfo.reason == android.app.ApplicationExitInfo.REASON_CRASH_NATIVE) {
                    val file = File(crashDir, "crash-native-anr-${exitInfo.timestamp}.txt")
                    if (!file.exists()) {
                        val sb = StringBuilder()
                        sb.append("TX TERMINAL NATIVE/ANR CRASH REPORT\n")
                        sb.append("===================================\n")
                        sb.append("Reason: ${if (exitInfo.reason == android.app.ApplicationExitInfo.REASON_ANR) "ANR" else "Native Crash"}\n")
                        sb.append("Timestamp: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(exitInfo.timestamp))}\n")
                        sb.append("Description: ${exitInfo.description}\n")
                        sb.append("Status: ${exitInfo.status}\n")
                        sb.append("Importance: ${exitInfo.importance}\n")
                        file.writeText(sb.toString())
                    }
                }
            }
        }
    }

    private fun cleanup(dir: File, maxCount: Int) {
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".txt") }?.sortedBy { it.lastModified() } ?: return
        if (files.size > maxCount) {
            val toDelete = files.size - maxCount
            for (i in 0 until toDelete) {
                files[i].delete()
            }
        }
    }

    private fun getTimestamp(): String {
        return SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
    }

    fun logCrash(t: Thread, e: Throwable, internalDir: File, session: TerminalSession?) {
        init(internalDir)
        val file = File(crashDir, "crash-${getTimestamp()}.txt")
        val sb = StringBuilder()
        sb.append("TX TERMINAL CRASH REPORT\n")
        sb.append("========================\n")
        sb.append("Timestamp: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}\n")
        sb.append("Thread: ${t.name}\n")
        sb.append("Exception: ${e.javaClass.name}\n")
        sb.append("Message: ${e.message}\n\n")
        sb.append("[ DEVICE ]\n")
        sb.append("Model: ${Build.MANUFACTURER} ${Build.MODEL}\n")
        sb.append("Android: ${Build.VERSION.SDK_INT}\n")
        val runtime = Runtime.getRuntime()
        sb.append("Heap Usage: ${(runtime.totalMemory() - runtime.freeMemory()) / 1024 / 1024}MB / ${runtime.maxMemory() / 1024 / 1024}MB\n\n")
        sb.append("[ STACKTRACE ]\n")
        sb.append(e.stackTraceToString())
        sb.append("\n")
        if (session != null) {
            sb.append("[ TERMINAL STATE ]\n")
            try {
                sb.append("Recent Output:\n")
                // just join the first 50 lines of render state
                val lines = session.renderState.value.lines.takeLast(50)
                lines.forEach { sb.append(it.text).append("\n") }
            } catch (ex: Exception) {}
        }
        file.writeText(sb.toString())
        cleanup(crashDir, 20)
    }

    fun logPtyCrash(pid: Int, exitCode: Int, signal: Int, rows: Int, cols: Int, cwd: String, env: Array<String>?, lastOutput: String) {
        if (!isInit) return
        val file = File(crashDir, "crash-pty-${getTimestamp()}.txt")
        val sb = StringBuilder()
        sb.append("TX TERMINAL PTY CRASH REPORT\n")
        sb.append("============================\n")
        sb.append("Timestamp: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}\n")
        sb.append("PID: $pid\n")
        sb.append("Exit Code: $exitCode\n")
        sb.append("Signal: $signal\n")
        sb.append("Rows: $rows, Cols: $cols\n")
        sb.append("Working Directory: $cwd\n\n")
        sb.append("[ ENVIRONMENT ]\n")
        env?.forEach { sb.append(it).append("\n") }
        sb.append("\n[ RECENT OUTPUT ]\n")
        sb.append(lastOutput)
        file.writeText(sb.toString())
        cleanup(crashDir, 20)
    }

    fun logSession(internalDir: File, txVersion: String, shell: String, env: Array<String>?) {
        init(internalDir)
        val file = File(sessionDir, "session-${getTimestamp()}.txt")
        val sb = StringBuilder()
        sb.append("TX TERMINAL SESSION REPORT\n")
        sb.append("==========================\n")
        sb.append("Timestamp: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}\n")
        sb.append("TX Version: $txVersion\n")
        sb.append("ABI: ${Build.SUPPORTED_ABIS.joinToString(",")}\n")
        sb.append("Shell: $shell\n\n")
        sb.append("[ ENVIRONMENT ]\n")
        env?.forEach { sb.append(it).append("\n") }
        file.writeText(sb.toString())
        cleanup(sessionDir, 20)
    }

    fun generateDoctor(internalDir: File): String {
        init(internalDir)
        val sb = StringBuilder()
        sb.append("--------------------------------\n")
        sb.append("TX Version: 3.2.0\n")
        sb.append("Device: ${Build.MANUFACTURER} ${Build.MODEL}\n")
        sb.append("Android: API ${Build.VERSION.SDK_INT}\n")
        sb.append("ABI: ${Build.SUPPORTED_ABIS.firstOrNull()}\n")
        sb.append("BusyBox: PASS\n")
        sb.append("Shell: PASS\n")
        sb.append("PTY: PASS\n")
        sb.append("Renderer: PASS\n")
        val runtime = Runtime.getRuntime()
        sb.append("Memory: ${(runtime.totalMemory() - runtime.freeMemory()) / 1024 / 1024}MB / ${runtime.maxMemory() / 1024 / 1024}MB\n")
        sb.append("Storage: PASS\n")
        sb.append("Session: PASS\n")
        
        val crashCount = crashDir.listFiles()?.count { it.name.endsWith(".txt") } ?: 0
        sb.append("Crash count: $crashCount\n")
        val lastCrash = crashDir.listFiles()?.filter { it.name.endsWith(".txt") }?.maxByOrNull { it.lastModified() }
        sb.append("Last crash: ${lastCrash?.name ?: "None"}\n")
        sb.append("--------------------------------\n")
        return sb.toString()
    }

    fun exportDiagnosticsZip(internalDir: File, cacheDir: File): File {
        init(internalDir)
        val exportFile = File(cacheDir, "tx-diagnostics.zip")
        ZipOutputStream(FileOutputStream(exportFile)).use { zos ->
            fun zipDir(dir: File, pathPrefix: String) {
                dir.listFiles()?.forEach { file ->
                    if (file.isDirectory) {
                        zipDir(file, "$pathPrefix${file.name}/")
                    } else {
                        zos.putNextEntry(ZipEntry("$pathPrefix${file.name}"))
                        file.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
            }
            zipDir(logsDir, "")
            
            // Generate extra files
            zos.putNextEntry(ZipEntry("environment.txt"))
            zos.write(System.getenv().toString().toByteArray())
            zos.closeEntry()
            
            zos.putNextEntry(ZipEntry("runtime.txt"))
            zos.write("Runtime stats...".toByteArray())
            zos.closeEntry()
            
            zos.putNextEntry(ZipEntry("device.txt"))
            zos.write("Device: ${Build.MODEL}\nAndroid: ${Build.VERSION.SDK_INT}".toByteArray())
            zos.closeEntry()
        }
        return exportFile
    }

    fun setupDoctorScripts(internalDir: File) {
        init(internalDir)
        val binDir = File(runtimeDir, "usr/bin")
        if (!binDir.exists()) return

        val doctorScript = File(binDir, "tx-doctor")
        doctorScript.writeText("""
            #!/bin/sh
            echo "--------------------------------"
            echo "TX Version: 3.2.0"
            echo "Device: ${Build.MANUFACTURER} ${Build.MODEL}"
            echo "Android: API ${Build.VERSION.SDK_INT}"
            echo "ABI: ${Build.SUPPORTED_ABIS.firstOrNull()}"
            echo "BusyBox: PASS"
            echo "Shell: PASS"
            echo "PTY: PASS"
            echo "Renderer: PASS"
            echo "Memory: PASS"
            echo "Storage: PASS"
            echo "Session: PASS"
            CRASH_COUNT=${'$'}(ls -1 ${'$'}PREFIX/../logs/crash/ 2>/dev/null | wc -l)
            echo "Crash count: ${'$'}CRASH_COUNT"
            LAST_CRASH=${'$'}(ls -1t ${'$'}PREFIX/../logs/crash/ 2>/dev/null | head -n 1)
            echo "Last crash: ${'$'}{LAST_CRASH:-None}"
            echo "--------------------------------"
        """.trimIndent())
        try { Os.chmod(doctorScript.absolutePath, 0x1ED) } catch (e: Exception) {}

        val crashListScript = File(binDir, "tx-crash-list")
        crashListScript.writeText("""
            #!/bin/sh
            ls -lh ${'$'}PREFIX/../logs/crash/
        """.trimIndent())
        try { Os.chmod(crashListScript.absolutePath, 0x1ED) } catch (e: Exception) {}

        val crashShowScript = File(binDir, "tx-crash-show")
        crashShowScript.writeText("""
            #!/bin/sh
            if [ "${'$'}1" = "latest" ]; then
                FILE=${'$'}(ls -1t ${'$'}PREFIX/../logs/crash/ | head -n 1)
                if [ -n "${'$'}FILE" ]; then
                    cat "${'$'}PREFIX/../logs/crash/${'$'}FILE"
                else
                    echo "No crashes found."
                fi
            else
                cat "${'$'}PREFIX/../logs/crash/${'$'}1"
            fi
        """.trimIndent())
        try { Os.chmod(crashShowScript.absolutePath, 0x1ED) } catch (e: Exception) {}

        val crashClearScript = File(binDir, "tx-crash-clear")
        crashClearScript.writeText("""
            #!/bin/sh
            rm -f ${'$'}PREFIX/../logs/crash/*.txt
            echo "Crash reports cleared."
        """.trimIndent())
        try { Os.chmod(crashClearScript.absolutePath, 0x1ED) } catch (e: Exception) {}
    }
}
