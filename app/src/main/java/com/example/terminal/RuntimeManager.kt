package com.example.terminal

import android.content.Context
import android.system.Os
import android.util.Log
import java.io.File

object RuntimeManager {

    private lateinit var appContext: Context
    private lateinit var homeDir: File
    private lateinit var usrDir: File
    private lateinit var tmpDir: File
    lateinit var nativeLibraryDir: String
        private set

    fun initialize(context: Context) {
        appContext = context.applicationContext
        
        val baseDir = appContext.filesDir
        homeDir = File(baseDir, "home")
        usrDir = File(baseDir, "usr")
        tmpDir = File(baseDir, "tmp")
        
        nativeLibraryDir = appContext.applicationInfo.nativeLibraryDir

        setupDirectories()
        setupMeefikRuntime()
        PackageManager.initialize(appContext)
    }

    private fun setupDirectories() {
        val dirs = listOf(
            homeDir,
            usrDir,
            tmpDir,
            File(usrDir, "etc"),
            File(usrDir, "share"),
            File(usrDir, "var"),
            File(baseDir(), ".tx")
        )
        
        dirs.forEach { dir ->
            if (!dir.exists()) {
                dir.mkdirs()
            }
        }
    }

    private fun setupMeefikRuntime() {
        val baseDir = baseDir()
        val usrBinDir = File(usrDir, "bin")
        val filesBinDir = File(baseDir, "bin")

        listOf(usrBinDir, filesBinDir).forEach { dir ->
            if (!dir.exists()) {
                dir.mkdirs()
            }
        }

        val jniBusyboxPath = getBusyboxPath()
        val jniBusybox = File(jniBusyboxPath)
        if (!jniBusybox.exists()) {
            Log.e("RuntimeManager", "Meefik libbusybox.so not found at $jniBusyboxPath")
            return
        }

        val destUsrBusybox = File(usrBinDir, "busybox")
        val destFilesBusybox = File(filesBinDir, "busybox")

        // In modern Android, we cannot execute copied files in writable app directories (W^X block).
        // Therefore, we permanently create "busybox" as a symlink pointing directly to the executable libbusybox.so
        // in the app's nativeLibraryDir (jniLibs).
        listOf(destUsrBusybox, destFilesBusybox).forEach { destFile ->
            try {
                destFile.delete()
                Log.i("RuntimeManager", "Creating BusyBox symlink from ${destFile.absolutePath} to $jniBusyboxPath")
                Os.symlink(jniBusyboxPath, destFile.absolutePath)
            } catch (e: Exception) {
                Log.e("RuntimeManager", "Failed to create symlink for busybox to ${destFile.absolutePath}", e)
                // Fallback as wrapper script
                try {
                    destFile.writeText("#!/system/bin/sh\nexec $jniBusyboxPath \"$@\"\n")
                    Os.chmod(destFile.absolutePath, 0x1ED)
                } catch (ex: Exception) {
                    Log.e("RuntimeManager", "Failed to create fallback wrapper script for ${destFile.absolutePath}", ex)
                }
            }
        }

        // Generate applet symlinks
        val applets = getBusyboxApplets()
        Log.i("RuntimeManager", "Generating ${applets.size} BusyBox symlinks...")
        
        createSymlinksInDir(usrBinDir, applets, "busybox")
        createSymlinksInDir(filesBinDir, applets, "busybox")
    }

    private fun getBusyboxApplets(): List<String> {
        try {
            val process = ProcessBuilder(getBusyboxPath(), "--list").start()
            val applets = process.inputStream.bufferedReader().readLines()
            if (applets.isNotEmpty()) {
                return applets
            }
        } catch (e: Exception) {
            Log.e("RuntimeManager", "Failed to run busybox --list dynamically", e)
        }
        return listOf(
            "sh", "ash", "ls", "cp", "mv", "rm", "cat", "echo", "pwd", "grep",
            "mkdir", "rmdir", "chmod", "chown", "ln", "sleep", "date", "uname",
            "which", "whoami", "id", "groups", "env", "printenv", "sed", "awk",
            "tar", "gzip", "gunzip", "zcat", "bunzip2", "bzip2", "bzcat", "lzcat",
            "lzma", "unlzma", "xz", "unxz", "xzcat", "unzip", "zip"
        )
    }

    private fun createSymlinksInDir(dir: File, applets: List<String>, targetName: String) {
        applets.forEach { applet ->
            val symlinkFile = File(dir, applet)
            if (symlinkFile.name == targetName) return@forEach

            symlinkFile.delete()
            try {
                Os.symlink(targetName, symlinkFile.absolutePath)
            } catch (e: Exception) {
                try {
                    symlinkFile.writeText("#!/system/bin/sh\nexec ${dir.absolutePath}/$targetName $applet \"$@\"\n")
                    Os.chmod(symlinkFile.absolutePath, 0x1ED)
                } catch (ex: Exception) {
                    Log.e("RuntimeManager", "Failed to create symlink or wrapper for $applet", ex)
                }
            }
        }
    }
    
    fun baseDir(): File = appContext.filesDir
    fun getHomeDir(): File = homeDir
    fun getUsrDir(): File = usrDir
    fun getTmpDir(): File = tmpDir
    
    fun getBusyboxPath(): String {
        return File(nativeLibraryDir, "libbusybox.so").absolutePath
    }
}
