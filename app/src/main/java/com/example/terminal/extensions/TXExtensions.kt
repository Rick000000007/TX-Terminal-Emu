package com.example.terminal.extensions

/**
 * Interface for future Code Editor integration.
 * DO NOT IMPLEMENT PLACEHOLDERS.
 */
interface CodeEditorIntegration {
    fun openFile(path: String)
    fun saveFile(path: String, content: String)
}

/**
 * Interface for future Android SDK and NDK compilation pipelines.
 */
interface AndroidBuildSystemBridge {
    fun getGradlePath(): String
    fun getSdkPath(): String
    fun getCmakePath(): String
}

/**
 * Architecture for future GitHub and Version Control integrations.
 */
interface VersionControlIntegration {
    fun commit(message: String)
    fun push(remote: String, branch: String)
    fun clone(url: String, targetDirectory: String)
}

/**
 * Entry point for AI Assistant (Gemini) support within TX Terminal context.
 */
interface AIAssistantIntegration {
    fun queryAssistant(prompt: String): String
    fun generateCommand(intent: String): String
}
