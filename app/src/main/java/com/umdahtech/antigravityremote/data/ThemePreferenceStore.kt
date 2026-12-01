package com.umdahtech.antigravityremote.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light");

    fun next(): ThemeMode = if (this == DARK) LIGHT else DARK
}

class ThemePreferenceStore(context: Context) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _themeMode = MutableStateFlow(loadMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    fun cycleThemeMode(): ThemeMode {
        val next = _themeMode.value.next()
        setThemeMode(next)
        return next
    }

    fun isTaskAlertEnabled(): Boolean = prefs.getBoolean(KEY_TASK_ALERT, false)

    fun setTaskAlertEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TASK_ALERT, enabled).apply()
    }

    fun getCachedChatJson(profileId: String): String? =
        prefs.getString("$KEY_CHAT_CACHE_PREFIX$profileId", null)

    fun saveCachedChatJson(profileId: String, json: String) {
        prefs.edit().putString("$KEY_CHAT_CACHE_PREFIX$profileId", json).apply()
    }

    fun getLastActiveCwd(profileId: String): String =
        prefs.getString("$KEY_LAST_CWD_PREFIX$profileId", "").orEmpty()

    fun saveLastActiveCwd(profileId: String, cwd: String) {
        if (cwd.isNotBlank()) {
            prefs.edit().putString("$KEY_LAST_CWD_PREFIX$profileId", cwd).apply()
        }
    }

    private fun loadMode(): ThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, ThemeMode.DARK.name)
        return runCatching { ThemeMode.valueOf(raw ?: ThemeMode.DARK.name) }
            .getOrDefault(ThemeMode.DARK)
    }

    companion object {
        private const val PREFS_NAME = "antigravity_remote_ui_prefs"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_TASK_ALERT = "task_alert_enabled"
        private const val KEY_CHAT_CACHE_PREFIX = "chat_cache_"
        private const val KEY_LAST_CWD_PREFIX = "last_cwd_"
    }
}
