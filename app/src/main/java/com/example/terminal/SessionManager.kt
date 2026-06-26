package com.example.terminal

import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object SessionManager {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _sessions = MutableStateFlow<List<TerminalSession>>(emptyList())
    val sessions: StateFlow<List<TerminalSession>> = _sessions.asStateFlow()

    private val _activeSessionIndex = MutableStateFlow(0)
    val activeSessionIndex: StateFlow<Int> = _activeSessionIndex.asStateFlow()

    private var nextSessionId = 1
    private var isInitialized = false

    fun init(context: Context) {
        if (isInitialized) {
            updateService(context)
            return
        }
        isInitialized = true

        val sharedPrefs = context.getSharedPreferences("terminal_prefs", Context.MODE_PRIVATE)
        val restoreEnabled = sharedPrefs.getBoolean("restore_sessions_on_launch", true)
        val firstLaunchDone = sharedPrefs.getBoolean("first_launch_completed", false)

        if (!firstLaunchDone) {
            sharedPrefs.edit().putBoolean("first_launch_completed", true).apply()
            createNewSession(context, isFirstLaunch = true)
        } else if (restoreEnabled) {
            restoreSessions(context)
        } else {
            createNewSession(context, isFirstLaunch = false)
        }
        updateService(context)
    }

    fun createNewSession(context: Context, isFirstLaunch: Boolean = false, initialCwd: String? = null) {
        val id = nextSessionId++
        val session = TerminalSession(
            id = id,
            name = "Bash $id",
            scope = scope,
            isFirstLaunch = isFirstLaunch,
            initialCwd = initialCwd
        )

        val updatedSessions = _sessions.value + session
        _sessions.value = updatedSessions
        _activeSessionIndex.value = updatedSessions.size - 1

        session.start()
        saveSessionState(context)
        updateService(context)
    }

    fun switchSession(context: Context, index: Int) {
        if (index >= 0 && index < _sessions.value.size) {
            _activeSessionIndex.value = index
            saveSessionState(context)
        }
    }

    fun closeSession(context: Context, index: Int) {
        val currentSessions = _sessions.value
        val session = currentSessions.getOrNull(index) ?: return
        session.stop()

        val updatedSessions = currentSessions.toMutableList()
        updatedSessions.removeAt(index)

        if (updatedSessions.isEmpty()) {
            _sessions.value = emptyList()
            createNewSession(context, isFirstLaunch = false)
        } else {
            _sessions.value = updatedSessions
            val newActive = if (_activeSessionIndex.value >= updatedSessions.size) updatedSessions.size - 1 else _activeSessionIndex.value
            _activeSessionIndex.value = maxOf(0, newActive)
            saveSessionState(context)
        }
        updateService(context)
    }

    fun closeAllSessions(context: Context) {
        _sessions.value.forEach { it.stop() }
        _sessions.value = emptyList()
        createNewSession(context, isFirstLaunch = false)
    }

    fun exitTerminal(context: Context) {
        _sessions.value.forEach { it.stop() }
        _sessions.value = emptyList()
        saveSessionState(context)
        updateService(context)
        // Force quit the process to ensure completely clean shutdown of native resources
        android.os.Process.killProcess(android.os.Process.myPid())
    }

    fun saveSessionState(context: Context) {
        try {
            val jsonArray = JSONArray()
            _sessions.value.forEach { session ->
                val jsonTab = JSONObject()
                jsonTab.put("id", session.id)
                jsonTab.put("name", session.name)
                val realCwd = session.getCurrentCwd() ?: RuntimeManager.getHomeDir().absolutePath
                jsonTab.put("cwd", realCwd)
                jsonTab.put("scrollY", session.scrollYValue)
                jsonTab.put("autoFollow", session.autoFollowBottom)
                jsonArray.put(jsonTab)
            }

            val mainObj = JSONObject()
            mainObj.put("active_index", _activeSessionIndex.value)
            mainObj.put("tabs", jsonArray)

            val sharedPrefs = context.getSharedPreferences("terminal_prefs", Context.MODE_PRIVATE)
            sharedPrefs.edit().putString("saved_sessions_v2", mainObj.toString()).apply()
        } catch (e: Exception) {
            android.util.Log.e("SessionManager", "Failed to save session state", e)
        }
    }

    private fun restoreSessions(context: Context) {
        val sharedPrefs = context.getSharedPreferences("terminal_prefs", Context.MODE_PRIVATE)
        val savedStr = sharedPrefs.getString("saved_sessions_v2", null)
        if (!savedStr.isNullOrEmpty()) {
            try {
                val mainObj = JSONObject(savedStr)
                val jsonArray = mainObj.getJSONArray("tabs")
                val activeIdx = mainObj.optInt("active_index", 0)

                val restored = mutableListOf<TerminalSession>()
                var maxId = 0
                for (i in 0 until jsonArray.length()) {
                    val tabObj = jsonArray.getJSONObject(i)
                    val id = tabObj.getInt("id")
                    if (id > maxId) maxId = id
                    val name = tabObj.getString("name")
                    val cwd = tabObj.optString("cwd", RuntimeManager.getHomeDir().absolutePath)
                    val scrollY = tabObj.optDouble("scrollY", 0.0).toFloat()
                    val autoFollow = tabObj.optBoolean("autoFollow", true)

                    val session = TerminalSession(
                        id = id,
                        name = name,
                        scope = scope,
                        isFirstLaunch = false,
                        initialCwd = cwd
                    )
                    session.scrollYValue = scrollY
                    session.autoFollowBottom = autoFollow
                    restored.add(session)
                }

                if (restored.isNotEmpty()) {
                    nextSessionId = maxId + 1
                    _sessions.value = restored
                    _activeSessionIndex.value = activeIdx.coerceIn(0, restored.size - 1)
                    restored.forEach { it.start() }
                    return
                }
            } catch (e: Exception) {
                android.util.Log.e("SessionManager", "Failed to restore sessions", e)
            }
        }

        // Fallback if restore failed
        createNewSession(context, isFirstLaunch = false)
    }

    fun updateService(context: Context) {
        val sharedPrefs = context.getSharedPreferences("terminal_prefs", Context.MODE_PRIVATE)
        val backgroundSessionsEnabled = sharedPrefs.getBoolean("background_sessions_enabled", true)
        val hasActiveSessions = _sessions.value.isNotEmpty()

        val intent = Intent(context, TerminalService::class.java)
        if (backgroundSessionsEnabled && hasActiveSessions) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } else {
            context.stopService(intent)
        }
    }
}
