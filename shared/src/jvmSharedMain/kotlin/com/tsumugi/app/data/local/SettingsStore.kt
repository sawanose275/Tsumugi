package com.tsumugi.app.data.local

import android.content.Context
import androidx.core.content.edit
import com.tsumugi.app.data.model.AppSettings
import com.tsumugi.app.data.model.MangaReadingMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("tsumugi_settings", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _settings = MutableStateFlow(readInitial())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun readInitial(): AppSettings {
        val raw = prefs.getString("settings_json", null) ?: run {
            prefs.edit { putBoolean("migrated_rtl_default_v1", true) }
            return AppSettings()
        }
        val parsed = runCatching { json.decodeFromString<AppSettings>(raw) }.getOrDefault(AppSettings())
        if (!prefs.getBoolean("migrated_rtl_default_v1", false)) {
            val migrated = parsed.copy(defaultMangaMode = MangaReadingMode.RTL)
            prefs.edit {
                putString("settings_json", json.encodeToString(migrated))
                putBoolean("migrated_rtl_default_v1", true)
            }
            return migrated
        }
        return parsed
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit { putString("settings_json", json.encodeToString(next)) }
    }

    fun reset() {
        val fresh = AppSettings()
        _settings.value = fresh
        prefs.edit { putString("settings_json", json.encodeToString(fresh)) }
    }
}
