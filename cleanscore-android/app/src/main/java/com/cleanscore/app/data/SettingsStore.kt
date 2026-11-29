package com.cleanscore.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class AppSettings(
    val themeId: String = "obsidian",
    val dynamicColor: Boolean = false,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val keepScreenOnDefault: Boolean = true,
    val debugProOverride: Boolean = false,
)

/** Tiny SharedPreferences-backed settings store exposed as a StateFlow (no extra dependencies). */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("cleanscore_settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun read() = AppSettings(
        themeId = prefs.getString(KEY_THEME, "obsidian") ?: "obsidian",
        dynamicColor = prefs.getBoolean(KEY_DYNAMIC, false),
        soundEnabled = prefs.getBoolean(KEY_SOUND, true),
        hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true),
        keepScreenOnDefault = prefs.getBoolean(KEY_SCREEN_ON, true),
        debugProOverride = prefs.getBoolean(KEY_DEBUG_PRO, false),
    )

    private fun edit(transform: (AppSettings) -> AppSettings) {
        _settings.update(transform)
        val s = _settings.value
        prefs.edit()
            .putString(KEY_THEME, s.themeId)
            .putBoolean(KEY_DYNAMIC, s.dynamicColor)
            .putBoolean(KEY_SOUND, s.soundEnabled)
            .putBoolean(KEY_HAPTICS, s.hapticsEnabled)
            .putBoolean(KEY_SCREEN_ON, s.keepScreenOnDefault)
            .putBoolean(KEY_DEBUG_PRO, s.debugProOverride)
            .apply()
    }

    fun setTheme(id: String) = edit { it.copy(themeId = id) }
    fun setDynamicColor(on: Boolean) = edit { it.copy(dynamicColor = on) }
    fun setSound(on: Boolean) = edit { it.copy(soundEnabled = on) }
    fun setHaptics(on: Boolean) = edit { it.copy(hapticsEnabled = on) }
    fun setKeepScreenOnDefault(on: Boolean) = edit { it.copy(keepScreenOnDefault = on) }
    fun setDebugProOverride(on: Boolean) = edit { it.copy(debugProOverride = on) }

    private companion object {
        const val KEY_THEME = "theme"
        const val KEY_DYNAMIC = "dynamic_color"
        const val KEY_SOUND = "sound"
        const val KEY_HAPTICS = "haptics"
        const val KEY_SCREEN_ON = "keep_screen_on"
        const val KEY_DEBUG_PRO = "debug_pro"
    }
}
