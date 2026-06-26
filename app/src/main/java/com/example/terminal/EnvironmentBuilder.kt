package com.example.terminal

import java.io.File

object EnvironmentBuilder {

    fun build(isFirstLaunch: Boolean = false): Array<String> {
        val envMap = mutableMapOf<String, String>()
        
        val homeDir = RuntimeManager.getHomeDir()
        val homePath = homeDir.canonicalPath
        val usrPath = RuntimeManager.getUsrDir().canonicalPath
        val tmpPath = RuntimeManager.getTmpDir().canonicalPath
        
        val filesBinPath = File(RuntimeManager.baseDir(), "bin").canonicalPath
        envMap["HOME"] = homePath
        envMap["PREFIX"] = usrPath
        envMap["TMPDIR"] = tmpPath
        envMap["PATH"] = "${RuntimeManager.nativeLibraryDir}:${filesBinPath}:${usrPath}/bin:/system/bin"
        envMap["TERM"] = "xterm-256color"
        envMap["LANG"] = "C.UTF-8"
        envMap["TX_RUNTIME_VERSION"] = "1.0.0"
        envMap["TX_BOOTSTRAP_VERSION"] = "1.0.0"
        
        // Write .ashrc profile dynamically
        val ashrc = File(homeDir, ".ashrc")
        try {
            val welcomeScript = """
                echo -e "\e[1;36mWelcome to TX Terminal\e[0m"
                echo ""
                echo -e "About"
                echo ""
                echo -e "Help"
                echo ""
                echo -e "Repo"
                echo ""
                echo -e "Setup Storage"
                echo ""
            """.trimIndent()

            ashrc.writeText("""
                # TX Terminal Startup Environment
                alias ls='ls --color=auto'
                alias ll='ls -la --color=auto'
                alias la='ls -A --color=auto'
                alias l='ls -CF --color=auto'
                alias grep='grep --color=auto'
                
                # Source package manager core and shell functions in-process
                if [ -f "${'$'}PREFIX/lib/tx/tx-core.sh" ]; then
                    . "${'$'}PREFIX/lib/tx/tx-core.sh"
                fi
                
                $welcomeScript
                
                # Proper PS1 expansion relative to HOME
                PS1='$(pwd | sed "s|^${'$'}HOME|~|") \$ '
            """.trimIndent())
        } catch (e: Exception) {
            // Ignore write exception
        }
        envMap["ENV"] = ashrc.absolutePath
        
        // Include system variables that might be needed by some apps
        System.getenv("ANDROID_DATA")?.let { envMap["ANDROID_DATA"] = it }
        System.getenv("ANDROID_ROOT")?.let { envMap["ANDROID_ROOT"] = it }
        System.getenv("ANDROID_ART_ROOT")?.let { envMap["ANDROID_ART_ROOT"] = it }
        System.getenv("ANDROID_I18N_ROOT")?.let { envMap["ANDROID_I18N_ROOT"] = it }
        System.getenv("ANDROID_TZDATA_ROOT")?.let { envMap["ANDROID_TZDATA_ROOT"] = it }
        System.getenv("BOOTCLASSPATH")?.let { envMap["BOOTCLASSPATH"] = it }

        return envMap.map { "${it.key}=${it.value}" }.toTypedArray()
    }
}
