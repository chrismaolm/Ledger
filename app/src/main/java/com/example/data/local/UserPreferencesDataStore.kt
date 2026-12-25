package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.ledgerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "snap_ledger_preferences"
)

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class UserPreferences(
    val autoListenEnabled: Boolean = false,
    val autoRecordHighConfidence: Boolean = true,
    val monthlyBudgetCents: Long = 300000L, // ¥3000.00 default
    val dedupWindowMinutes: Int = 5,
    val screenshotTreeUri: String? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val highConfidenceThreshold: Float = 0.78f,
    val defaultRulesSeeded: Boolean = false
)

class UserPreferencesDataStore(private val context: Context) {

    private object Keys {
        val AUTO_LISTEN = booleanPreferencesKey("auto_listen_enabled")
        val AUTO_RECORD = booleanPreferencesKey("auto_record_high_confidence")
        val MONTHLY_BUDGET_CENTS = longPreferencesKey("monthly_budget_cents")
        val DEDUP_WINDOW_MIN = intPreferencesKey("dedup_window_minutes")
        val SCREENSHOT_TREE_URI = stringPreferencesKey("screenshot_tree_uri")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val HIGH_CONFIDENCE_THRESHOLD = floatPreferencesKey("high_confidence_threshold")
        val RULES_SEEDED = booleanPreferencesKey("default_rules_seeded")
    }

    val preferencesFlow: Flow<UserPreferences> = context.ledgerDataStore.data.map { prefs ->
        UserPreferences(
            autoListenEnabled = prefs[Keys.AUTO_LISTEN] ?: false,
            autoRecordHighConfidence = prefs[Keys.AUTO_RECORD] ?: true,
            monthlyBudgetCents = prefs[Keys.MONTHLY_BUDGET_CENTS] ?: 300000L,
            dedupWindowMinutes = prefs[Keys.DEDUP_WINDOW_MIN] ?: 5,
            screenshotTreeUri = prefs[Keys.SCREENSHOT_TREE_URI],
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            highConfidenceThreshold = prefs[Keys.HIGH_CONFIDENCE_THRESHOLD] ?: 0.78f,
            defaultRulesSeeded = prefs[Keys.RULES_SEEDED] ?: false
        )
    }

    suspend fun setAutoListenEnabled(enabled: Boolean) {
        context.ledgerDataStore.edit { it[Keys.AUTO_LISTEN] = enabled }
    }

    suspend fun setAutoRecordHighConfidence(enabled: Boolean) {
        context.ledgerDataStore.edit { it[Keys.AUTO_RECORD] = enabled }
    }

    suspend fun setMonthlyBudgetCents(cents: Long) {
        context.ledgerDataStore.edit { it[Keys.MONTHLY_BUDGET_CENTS] = cents.coerceAtLeast(0L) }
    }

    suspend fun setDedupWindowMinutes(minutes: Int) {
        context.ledgerDataStore.edit { it[Keys.DEDUP_WINDOW_MIN] = minutes.coerceIn(1, 60) }
    }

    suspend fun setScreenshotTreeUri(uri: String?) {
        context.ledgerDataStore.edit {
            if (uri == null) it.remove(Keys.SCREENSHOT_TREE_URI)
            else it[Keys.SCREENSHOT_TREE_URI] = uri
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.ledgerDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun markDefaultRulesSeeded() {
        context.ledgerDataStore.edit { it[Keys.RULES_SEEDED] = true }
    }
}
