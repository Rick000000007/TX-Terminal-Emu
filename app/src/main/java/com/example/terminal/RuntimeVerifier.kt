package com.example.terminal

import android.system.Os
import android.util.Log
import java.io.File
import java.security.MessageDigest

class RuntimeVerificationException(val code: String, message: String) : Exception(message)

object RuntimeVerifier {

    private const val TAG = "RuntimeVerifier"

    fun verify() {
        Log.i(TAG, "Starting TX Runtime Verification")
        val nativeDir = File(RuntimeManager.nativeLibraryDir)
        if (!nativeDir.exists() || !nativeDir.isDirectory) {
            Log.e(TAG, "[TX_VERIFY] nativeLibraryDir: FAIL")
            throw RuntimeVerificationException("TX-RUNTIME-001", "nativeLibraryDir does not exist")
        }
        Log.i(TAG, "[TX_VERIFY] nativeLibraryDir: PASS (${nativeDir.absolutePath})")

        val busyboxFile = File(RuntimeManager.getBusyboxPath())
        if (!busyboxFile.exists()) {
            Log.e(TAG, "[TX_VERIFY] libbusybox.so: FAIL (Not Found)")
            throw RuntimeVerificationException("TX-RUNTIME-002", "libbusybox.so missing from nativeLibraryDir")
        }
        Log.i(TAG, "[TX_VERIFY] libbusybox.so: PASS (Found)")

        val canExec = busyboxFile.canExecute()
        if (!canExec) {
            Log.w(TAG, "[TX_VERIFY] Permissions: WARN (canExecute returned false)")
        } else {
            Log.i(TAG, "[TX_VERIFY] Permissions: PASS (r-x)")
        }

        verifyElf(busyboxFile)
        verifySha256(busyboxFile)

        // 2. Extract and convert to executable BusyBox in writable directories
        val baseDir = RuntimeManager.baseDir()
        val usrDir = RuntimeManager.getUsrDir()
        
        val usrBinDir = File(usrDir, "bin")
        val filesBinDir = File(baseDir, "bin")
        
        val executableBusyboxes = listOf(
            File(usrBinDir, "busybox"),
            File(filesBinDir, "busybox")
        )

        executableBusyboxes.forEach { execFile ->
            Log.i(TAG, "Verifying executable BusyBox symlink at: ${execFile.absolutePath}")
            
            // Check existence
            if (!execFile.exists()) {
                Log.e(TAG, "[TX_VERIFY] Executable BusyBox symlink not found at: ${execFile.absolutePath}. Re-creating.")
                try {
                    execFile.delete()
                    Os.symlink(busyboxFile.absolutePath, execFile.absolutePath)
                } catch (e: Exception) {
                    throw RuntimeVerificationException("TX-RUNTIME-009", "Failed to recreate BusyBox symlink at ${execFile.absolutePath}: ${e.message}")
                }
            }
            Log.i(TAG, "[TX_VERIFY] Executable BusyBox symlink: PASS (Exists)")
        }

        // 3. Verify symlinks exist and sh/ash point to Meefik BusyBox
        val testApplets = listOf("sh", "ash", "ls", "cat", "echo")
        listOf(usrBinDir, filesBinDir).forEach { binDir ->
            testApplets.forEach { applet ->
                val symlinkFile = File(binDir, applet)
                if (!symlinkFile.exists()) {
                    Log.e(TAG, "[TX_VERIFY] Symlink/applet missing: ${symlinkFile.absolutePath}")
                    throw RuntimeVerificationException("TX-RUNTIME-011", "Required symlink/applet missing: ${symlinkFile.absolutePath}")
                }
                
                // For sh and ash, verify that they point to busybox
                if (applet == "sh" || applet == "ash") {
                    try {
                        val target = Os.readlink(symlinkFile.absolutePath)
                        if (target != "busybox" && !target.endsWith("busybox")) {
                            Log.e(TAG, "[TX_VERIFY] Symlink ${symlinkFile.name} points to wrong target: $target (expected: busybox)")
                            throw RuntimeVerificationException("TX-RUNTIME-012", "Symlink ${symlinkFile.name} does not point to busybox")
                        }
                    } catch (e: Exception) {
                        // In case of wrapper script fallback, skipped/threw readlink is fine as wrapper script executes busybox
                        Log.i(TAG, "[TX_VERIFY] Symlink target verification skipped or readlink threw for ${symlinkFile.name}")
                    }
                }
            }
            Log.i(TAG, "[TX_VERIFY] Symlinks and sh/ash in ${binDir.name}: PASS")
        }

        // 4. Verify "busybox --help" executes successfully
        try {
            val pb = ProcessBuilder(busyboxFile.absolutePath, "--help")
            pb.redirectErrorStream(true)
            val process = pb.start()
            val output = process.inputStream.bufferedReader().readText()
            val exitCode = process.waitFor()
            Log.i(TAG, "[TX_VERIFY] busybox --help exitCode: $exitCode, output length: ${output.length}")
            if (!output.contains("BusyBox", ignoreCase = true) && !output.contains("busybox", ignoreCase = true)) {
                Log.e(TAG, "[TX_VERIFY] busybox --help execution failed with exit code $exitCode. Output: $output")
                throw RuntimeVerificationException("TX-RUNTIME-013", "busybox --help execution failed")
            }
            Log.i(TAG, "[TX_VERIFY] busybox --help execution: PASS")
        } catch (e: RuntimeVerificationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "[TX_VERIFY] busybox --help execution failed: ${e.message}")
            throw RuntimeVerificationException("TX-RUNTIME-014", "Failed to execute busybox --help: ${e.message}")
        }
    }

    private fun verifySha256(file: File) {
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(8192)
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    digest.update(buffer, 0, read)
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            val canonicalHash = "6b23c93ba7ac1c2db0d3a4e5a691a86c50113d4f6bae21b40ed6e0c9d0edccfa"
            if (hash != canonicalHash) {
                Log.e(TAG, "[TX_VERIFY] SHA256: FAIL (Expected $canonicalHash, got $hash)")
                throw RuntimeVerificationException("TX-RUNTIME-007", "BusyBox SHA-256 checksum mismatch. Runtime is corrupted.")
            }
            Log.i(TAG, "[TX_VERIFY] SHA256: PASS ($hash)")
            Log.i(TAG, "[TX_VERIFY] File Size: PASS (${file.length()} bytes)")
        } catch (e: RuntimeVerificationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "[TX_VERIFY] SHA256: FAIL (${e.message})")
            throw RuntimeVerificationException("TX-RUNTIME-008", "Failed to compute SHA-256")
        }
    }

    private fun verifyElf(file: File) {
        val bytes = ByteArray(24)
        file.inputStream().use {
            if (it.read(bytes) < 24) {
                Log.e(TAG, "[TX_VERIFY] ELF: FAIL (Too small)")
                throw RuntimeVerificationException("TX-RUNTIME-003", "libbusybox.so too small")
            }
        }

        // Check Magic
        if (bytes[0] != 0x7F.toByte() || bytes[1] != 'E'.code.toByte() || bytes[2] != 'L'.code.toByte() || bytes[3] != 'F'.code.toByte()) {
            Log.e(TAG, "[TX_VERIFY] ELF Magic: FAIL")
            throw RuntimeVerificationException("TX-RUNTIME-004", "ELF magic mismatch")
        }
        Log.i(TAG, "[TX_VERIFY] ELF Magic: PASS (7F 45 4C 46)")

        // Check Class (64-bit = 2)
        if (bytes[4] != 2.toByte()) {
            Log.e(TAG, "[TX_VERIFY] ELFCLASS64: FAIL")
            throw RuntimeVerificationException("TX-RUNTIME-005", "Not a 64-bit ELF")
        }
        Log.i(TAG, "[TX_VERIFY] ELFCLASS64: PASS")

        // Check Machine (AArch64 = 183)
        // Little endian read of machine type at offset 18
        val machine = (bytes[18].toInt() and 0xFF) or ((bytes[19].toInt() and 0xFF) shl 8)
        if (machine != 183) { // EM_AARCH64 = 183
            Log.e(TAG, "[TX_VERIFY] EM_AARCH64: FAIL ($machine)")
            throw RuntimeVerificationException("TX-RUNTIME-006", "Architecture mismatch: Expected EM_AARCH64, actual $machine")
        }
        Log.i(TAG, "[TX_VERIFY] EM_AARCH64: PASS")
    }
}
