package com.example.terminal

import android.content.Context
import android.os.Build
import android.system.Os
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

object PackageManager {
    private const val TAG = "PackageManager"

    private fun getHomeDir(): File = RuntimeManager.getHomeDir()
    private fun getUsrDir(): File = RuntimeManager.getUsrDir()

    private fun getConfigDir(): File = File(getHomeDir(), ".config/tx-pkg")
    private fun getCacheDir(): File = File(getHomeDir(), ".cache/tx-pkg")
    private fun getStatusFile(): File = File(getConfigDir(), "status.json")
    private fun getRepoConfFile(): File = File(getConfigDir(), "repo.conf")
    private fun getOfflineDir(): File = File(getUsrDir(), "share/tx-pkg/core")
    private fun getBinDir(): File = File(getUsrDir(), "bin")
    private fun getLibTxDir(): File = File(getUsrDir(), "lib/tx")
    private fun getRecoveryDir(): File = File(getUsrDir(), "share/tx-pkg/recovery")
    private fun getEtcTxPkgDir(): File = File(getUsrDir(), "etc/tx-pkg")
    private fun getVarLibTxPkgDir(): File = File(getUsrDir(), "var/lib/tx-pkg")
    private fun getVarCacheTxPkgDir(): File = File(getUsrDir(), "var/cache/tx-pkg")
    private fun getVarLogTxPkgDir(): File = File(getUsrDir(), "var/log/tx-pkg")

    fun initialize(context: Context) {
        try {
            // Create directories if they do not exist
            val dirs = listOf(
                getConfigDir(),
                getCacheDir(),
                getOfflineDir(),
                getRecoveryDir(),
                getEtcTxPkgDir(),
                getVarLibTxPkgDir(),
                getVarCacheTxPkgDir(),
                getVarLogTxPkgDir(),
                getBinDir(),
                getLibTxDir()
            )
            dirs.forEach { dir ->
                if (!dir.exists()) {
                    dir.mkdirs()
                }
            }

            // Purge old files/binaries from bin directory to prevent conflicts/cleanup
            val oldBinFiles = listOf("tx", "pkg", "apt", "about", "help", "repo", "storage")
            oldBinFiles.forEach { name ->
                val file = File(getBinDir(), name)
                if (file.exists()) {
                    file.delete()
                }
            }

            // Extract CLI assets from tx-pkg/lib to PREFIX/lib/tx/ AND PREFIX/share/tx-pkg/recovery/
            val libAssets = context.assets.list("tx-pkg/lib") ?: emptyArray()
            libAssets.forEach { assetName ->
                // active copy
                val outFile = File(getLibTxDir(), assetName)
                context.assets.open("tx-pkg/lib/$assetName").use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                    }
                }
                try {
                    Os.chmod(outFile.absolutePath, 0x1ED) // octal 755
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to chmod +x $assetName in lib/tx", e)
                }

                // recovery copy
                val recoveryFile = File(getRecoveryDir(), assetName)
                context.assets.open("tx-pkg/lib/$assetName").use { input ->
                    FileOutputStream(recoveryFile).use { output ->
                        input.copyTo(output)
                    }
                }
                try {
                    Os.chmod(recoveryFile.absolutePath, 0x1ED) // octal 755
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to chmod +x $assetName in recovery", e)
                }
            }

            // Write recovery manifest in share/tx-pkg/recovery/
            val manifestFile = File(getRecoveryDir(), "recovery.json")
            if (!manifestFile.exists()) {
                manifestFile.writeText(
                    """
                    {
                      "version": "1.0.0",
                      "build_date": "2026-06-25",
                      "status": "recovery_ready"
                    }
                    """.trimIndent()
                )
            }

            // Write wrapper scripts in bin/ to bypass W^X block and make them discoverable by 'which' / 'command -v'
            val binWrappers = mapOf(
                "tx" to "tx",
                "pkg" to "tx",
                "apt" to "tx",
                "about" to "about",
                "help" to "help",
                "repo" to "repo",
                "storage" to "storage"
            )
            binWrappers.forEach { (binName, targetLibName) ->
                val binFile = File(getBinDir(), binName)
                if (binName == "tx" || binName == "pkg" || binName == "apt") {
                    binFile.writeText(
                        """
                        #!/system/bin/sh
                        exec "${RuntimeManager.nativeLibraryDir}/libtxpkg.so" "${'$'}@"
                        """.trimIndent()
                    )
                } else if (binName == "repo") {
                    binFile.writeText(
                        """
                        #!/system/bin/sh
                        exec "${RuntimeManager.nativeLibraryDir}/libtxpkg.so" repo "${'$'}@"
                        """.trimIndent()
                    )
                } else {
                    binFile.writeText(
                        """
                        #!/system/bin/sh
                        exec sh "${getLibTxDir().absolutePath}/$targetLibName" "${'$'}@"
                        """.trimIndent()
                    )
                }
                try {
                    Os.chmod(binFile.absolutePath, 0x1ED) // octal 755
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to chmod +x wrapper $binName", e)
                }
            }

            // Extract offline core packages to PREFIX/share/tx-pkg/core
            val coreAssets = context.assets.list("tx-pkg/core") ?: emptyArray()
            coreAssets.forEach { assetName ->
                val outFile = File(getOfflineDir(), assetName)
                context.assets.open("tx-pkg/core/$assetName").use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                    }
                }
            }

            // Write default repo.conf if it does not exist
            if (!getRepoConfFile().exists()) {
                getRepoConfFile().writeText(
                    """
                    REPO_URL="https://raw.githubusercontent.com/Rick000000007/tx-packages/main"
                    REPO_CHANNEL="stable"
                    """.trimIndent()
                )
            }

            // Write dynamic repositories.conf JSON for native C/C++ tx-pkg
            val nativeRepoConf = File(getHomeDir(), ".tx/etc/txpkg/repositories.conf")
            nativeRepoConf.parentFile.mkdirs()
            nativeRepoConf.writeText(
                """
                {
                  "repositories": [
                    {
                      "name": "main",
                      "url": "${getRepoUrl()}",
                      "channel": "${getRepoChannel()}",
                      "priority": 1,
                      "enabled": true
                    }
                  ]
                }
                """.trimIndent()
            )

            // Write default status.json if it does not exist
            if (!getStatusFile().exists() || getStatusFile().length() == 0L) {
                getStatusFile().writeText("[]")
            }

            // Pre-initialize native database directories and files
            val nativeDbDir = File(getHomeDir(), ".tx/var/lib/txpkg")
            if (!nativeDbDir.exists()) {
                nativeDbDir.mkdirs()
            }

            Log.i(TAG, "TX Package Manager initialized successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TX Package Manager", e)
        }
    }

    fun getRepoUrl(): String {
        try {
            val conf = getRepoConfFile()
            if (conf.exists()) {
                conf.readLines().forEach { line ->
                    if (line.startsWith("REPO_URL=")) {
                        return line.substringAfter("REPO_URL=").replace("\"", "").trim()
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read repo URL", e)
        }
        return "https://raw.githubusercontent.com/Rick000000007/tx-packages/main"
    }

    fun getRepoChannel(): String {
        try {
            val conf = getRepoConfFile()
            if (conf.exists()) {
                conf.readLines().forEach { line ->
                    if (line.startsWith("REPO_CHANNEL=")) {
                        return line.substringAfter("REPO_CHANNEL=").replace("\"", "").trim()
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read repo channel", e)
        }
        return "stable"
    }

    fun setRepoSettings(url: String, channel: String) {
        try {
            getRepoConfFile().writeText(
                """
                REPO_URL="$url"
                REPO_CHANNEL="$channel"
                """.trimIndent()
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write repo settings", e)
        }
    }

    fun getLastUpdateDate(): String {
        val dbFile = File(getCacheDir(), "Packages.json")
        if (dbFile.exists()) {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            return sdf.format(Date(dbFile.lastModified()))
        }
        val offlineDbFile = File(getOfflineDir(), "Packages.json")
        if (offlineDbFile.exists()) {
            return "Using offline core repository"
        }
        return "Never"
    }

    fun getInstalledPackages(): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        val dbFile = File(getHomeDir(), ".tx/var/lib/txpkg/txpkg.db")
        if (dbFile.exists()) {
            try {
                android.database.sqlite.SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    null,
                    android.database.sqlite.SQLiteDatabase.OPEN_READONLY
                ).use { db ->
                    db.rawQuery("SELECT name, version FROM packages WHERE status = 2", null).use { cursor ->
                        val nameIdx = cursor.getColumnIndex("name")
                        val verIdx = cursor.getColumnIndex("version")
                        if (nameIdx >= 0 && verIdx >= 0) {
                            while (cursor.moveToNext()) {
                                val name = cursor.getString(nameIdx)
                                val version = cursor.getString(verIdx)
                                if (name.isNotEmpty()) {
                                    result.add(name to version)
                                }
                            }
                        }
                    }
                }
                return result
            } catch (e: Exception) {
                Log.e(TAG, "Failed to read installed packages from native SQLite db", e)
            }
        }

        // Secondary fallback to status.json if SQL db does not exist yet
        try {
            val file = getStatusFile()
            if (file.exists() && file.length() > 0L) {
                val array = JSONArray(file.readText())
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val name = obj.optString("name", "")
                    val version = obj.optString("version", "")
                    if (name.isNotEmpty()) {
                        result.add(name to version)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read installed packages from fallback status.json", e)
        }
        return result
    }

    fun getCacheSize(): String {
        try {
            var size = 0L
            val files = getCacheDir().listFiles() ?: return "0 KB"
            files.forEach { file ->
                if (file.isFile && file.name != "Packages.json") {
                    size += file.length()
                }
            }
            if (size <= 0) return "0 KB"
            val kb = size / 1024
            if (kb < 1024) {
                return "$kb KB"
            }
            val mb = kb / 1024
            return "$mb MB"
        } catch (e: Exception) {
            return "0 KB"
        }
    }

    fun clearCache(): Boolean {
        return try {
            val files = getCacheDir().listFiles() ?: return true
            files.forEach { file ->
                if (file.isFile && file.name != "Packages.json") {
                    file.delete()
                }
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear cache", e)
            false
        }
    }

    fun updateRepository(): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            val urlString = "${getRepoUrl()}/repo/${getRepoChannel()}/Packages.json"
            val url = URL(urlString)
            connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 10000
            connection.readTimeout = 10000
            connection.requestMethod = "GET"
            
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val tempFile = File(getCacheDir(), "Packages.json.tmp")
                connection.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output)
                    }
                }
                val destFile = File(getCacheDir(), "Packages.json")
                if (destFile.exists()) destFile.delete()
                tempFile.renameTo(destFile)
                true
            } else {
                Log.e(TAG, "Failed to update repo, HTTP response: ${connection.responseCode}")
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update repository from network", e)
            // Fall back to copying local Packages.json to cache if cache is empty
            try {
                val cacheDb = File(getCacheDir(), "Packages.json")
                if (!cacheDb.exists()) {
                    val offlineDb = File(getOfflineDir(), "Packages.json")
                    if (offlineDb.exists()) {
                        offlineDb.copyTo(cacheDb)
                    }
                }
            } catch (ex: Exception) {
                Log.e(TAG, "Failed to fall back to offline database", ex)
            }
            false
        } finally {
            connection?.disconnect()
        }
    }
}
