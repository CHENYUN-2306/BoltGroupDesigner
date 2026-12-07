package com.chenyun.boltgroupdesigner.data.local

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.chenyun.boltgroupdesigner.domain.model.Units
import java.io.IOException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.settings by preferencesDataStore("bolt_settings")
private val precisionKey = intPreferencesKey("precision")
private val forceKey = stringPreferencesKey("force")
private val momentKey = stringPreferencesKey("moment")
private val themeKey = stringPreferencesKey("theme")
private val liveKey = booleanPreferencesKey("live_calculation")
private val lengthKey = stringPreferencesKey("length")

enum class ThemeMode(val label: String) { System("跟随系统"), Light("浅色"), Dark("深色") }

data class UserSettings(val precision: Int = 3, val force: Units = Units.Kilonewton,
    val moment: Units = Units.NewtonMetre, val length: Units = Units.Millimetre,
    val theme: ThemeMode = ThemeMode.System, val live: Boolean = false)

class SettingsStore(context: Context) {
    private val data = context.applicationContext.settings
    val values = data.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }.map { p ->
        UserSettings((p[precisionKey] ?: 3).coerceIn(0, 6),
            if (p[forceKey] == Units.Newton.name) Units.Newton else Units.Kilonewton,
            if (p[momentKey] == Units.NewtonMillimetre.name) Units.NewtonMillimetre else Units.NewtonMetre,
            if (p[lengthKey] == Units.Metre.name) Units.Metre else Units.Millimetre,
            ThemeMode.entries.firstOrNull { it.name == p[themeKey] } ?: ThemeMode.System,
            p[liveKey] ?: false)
    }
    suspend fun setTheme(mode: ThemeMode) { data.edit { it[themeKey] = mode.name } }
    suspend fun setLive(enabled: Boolean) { data.edit { it[liveKey] = enabled } }
    suspend fun setPrecision(value: Int) { data.edit { it[precisionKey] = value.coerceIn(0, 6) } }
    suspend fun setUnit(unit: Units) {
        val key = when (unit) {
            Units.Newton, Units.Kilonewton -> forceKey
            Units.NewtonMetre, Units.NewtonMillimetre -> momentKey
            Units.Metre, Units.Millimetre -> lengthKey
        }
        data.edit { it[key] = unit.name }
    }
}
