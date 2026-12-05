package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "playpulse_prefs")

data class LimitSettings(
    val dailyLimitMinutes: Int = 60,
    val earlyWarningPercent: Int = 80,
    val backgroundGuardEnabled: Boolean = true,
    val vibrationAlertEnabled: Boolean = true,
    val inAppPopupEnabled: Boolean = true,
    val includedPackages: Set<String> = emptySet(),
    val excludedPackages: Set<String> = emptySet(),
    val lastWarnedDateKey: String = "",
    val lastWarnedLevel: Int = 0
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val DAILY_LIMIT_MINUTES = intPreferencesKey("daily_limit_minutes")
        val EARLY_WARNING_PERCENT = intPreferencesKey("early_warning_percent")
        val BACKGROUND_GUARD_ENABLED = booleanPreferencesKey("background_guard_enabled")
        val VIBRATION_ALERT_ENABLED = booleanPreferencesKey("vibration_alert_enabled")
        val IN_APP_POPUP_ENABLED = booleanPreferencesKey("in_app_popup_enabled")
        val INCLUDED_PACKAGES = stringSetPreferencesKey("included_packages")
        val EXCLUDED_PACKAGES = stringSetPreferencesKey("excluded_packages")
        val LAST_WARNED_DATE_KEY = stringPreferencesKey("last_warned_date_key")
        val LAST_WARNED_LEVEL = intPreferencesKey("last_warned_level")
    }

    val settingsFlow: Flow<LimitSettings> = context.dataStore.data.map { prefs ->
        LimitSettings(
            dailyLimitMinutes = (prefs[Keys.DAILY_LIMIT_MINUTES] ?: 60).coerceIn(10, 600),
            earlyWarningPercent = prefs[Keys.EARLY_WARNING_PERCENT] ?: 80,
            backgroundGuardEnabled = prefs[Keys.BACKGROUND_GUARD_ENABLED] ?: true,
            vibrationAlertEnabled = prefs[Keys.VIBRATION_ALERT_ENABLED] ?: true,
            inAppPopupEnabled = prefs[Keys.IN_APP_POPUP_ENABLED] ?: true,
            includedPackages = prefs[Keys.INCLUDED_PACKAGES] ?: emptySet(),
            excludedPackages = prefs[Keys.EXCLUDED_PACKAGES] ?: emptySet(),
            lastWarnedDateKey = prefs[Keys.LAST_WARNED_DATE_KEY] ?: "",
            lastWarnedLevel = prefs[Keys.LAST_WARNED_LEVEL] ?: 0
        )
    }

    suspend fun getCurrentSettings(): LimitSettings = settingsFlow.first()

    suspend fun setDailyLimitMinutes(minutes: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DAILY_LIMIT_MINUTES] = minutes.coerceIn(10, 600)
            // Reset alert state when user updates their daily limit so new threshold alerts accurately
            prefs[Keys.LAST_WARNED_LEVEL] = 0
        }
    }

    suspend fun setEarlyWarningPercent(percent: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.EARLY_WARNING_PERCENT] = percent
            if ((prefs[Keys.LAST_WARNED_LEVEL] ?: 0) == 1) {
                prefs[Keys.LAST_WARNED_LEVEL] = 0
            }
        }
    }

    suspend fun setBackgroundGuardEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.BACKGROUND_GUARD_ENABLED] = enabled
        }
    }

    suspend fun setVibrationAlertEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.VIBRATION_ALERT_ENABLED] = enabled
        }
    }

    suspend fun setInAppPopupEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.IN_APP_POPUP_ENABLED] = enabled
        }
    }

    suspend fun setAppTracked(packageName: String, isDefaultGame: Boolean, tracked: Boolean) {
        context.dataStore.edit { prefs ->
            val included = (prefs[Keys.INCLUDED_PACKAGES] ?: emptySet()).toMutableSet()
            val excluded = (prefs[Keys.EXCLUDED_PACKAGES] ?: emptySet()).toMutableSet()
            if (isDefaultGame) {
                if (tracked) {
                    excluded.remove(packageName)
                } else {
                    excluded.add(packageName)
                }
            } else {
                if (tracked) {
                    included.add(packageName)
                } else {
                    included.remove(packageName)
                }
            }
            prefs[Keys.INCLUDED_PACKAGES] = included
            prefs[Keys.EXCLUDED_PACKAGES] = excluded
        }
    }

    suspend fun updateWarningState(dateKey: String, level: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_WARNED_DATE_KEY] = dateKey
            prefs[Keys.LAST_WARNED_LEVEL] = level
        }
    }
}
