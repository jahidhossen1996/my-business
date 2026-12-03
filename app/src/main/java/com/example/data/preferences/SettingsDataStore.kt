package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "my_business_settings")

enum class AppLanguage(val code: String) {
    ENGLISH("en"),
    BANGLA("bn");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
    }
}

enum class ThemeMode(val code: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromCode(code: String?): ThemeMode =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: SYSTEM
    }
}

data class AppSettings(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val businessName: String = "My Business",
    val businessPhone: String = "",
    val businessAddress: String = "",
    val currencyCode: String = "BDT",
    val pinEnabled: Boolean = false,
    val pinHash: String = "",
    val lowStockAlertsEnabled: Boolean = true,
    val dailyReminderEnabled: Boolean = false
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BUSINESS_NAME = stringPreferencesKey("business_name")
        val BUSINESS_PHONE = stringPreferencesKey("business_phone")
        val BUSINESS_ADDRESS = stringPreferencesKey("business_address")
        val CURRENCY_CODE = stringPreferencesKey("currency_code")
        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val LOW_STOCK_ALERTS = booleanPreferencesKey("low_stock_alerts")
        val DAILY_REMINDER = booleanPreferencesKey("daily_reminder")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            themeMode = ThemeMode.fromCode(prefs[Keys.THEME_MODE]),
            businessName = prefs[Keys.BUSINESS_NAME]?.takeIf { it.isNotBlank() } ?: "My Business",
            businessPhone = prefs[Keys.BUSINESS_PHONE] ?: "",
            businessAddress = prefs[Keys.BUSINESS_ADDRESS] ?: "",
            currencyCode = prefs[Keys.CURRENCY_CODE]?.takeIf { it.isNotBlank() } ?: "BDT",
            pinEnabled = prefs[Keys.PIN_ENABLED] ?: false,
            pinHash = prefs[Keys.PIN_HASH] ?: "",
            lowStockAlertsEnabled = prefs[Keys.LOW_STOCK_ALERTS] ?: true,
            dailyReminderEnabled = prefs[Keys.DAILY_REMINDER] ?: false
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = themeMode.code }
    }

    suspend fun updateBusinessProfile(name: String, phone: String, address: String) {
        context.dataStore.edit {
            it[Keys.BUSINESS_NAME] = name.trim().ifBlank { "My Business" }
            it[Keys.BUSINESS_PHONE] = phone.trim()
            it[Keys.BUSINESS_ADDRESS] = address.trim()
        }
    }

    suspend fun setPin(pin: String) {
        val hash = hashPin(pin)
        context.dataStore.edit {
            it[Keys.PIN_ENABLED] = true
            it[Keys.PIN_HASH] = hash
        }
    }

    suspend fun disablePin() {
        context.dataStore.edit {
            it[Keys.PIN_ENABLED] = false
            it[Keys.PIN_HASH] = ""
        }
    }

    suspend fun setLowStockAlertsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LOW_STOCK_ALERTS] = enabled }
    }

    suspend fun setDailyReminderEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DAILY_REMINDER] = enabled }
    }

    suspend fun restoreProfileSettings(name: String, phone: String, address: String) {
        context.dataStore.edit {
            it[Keys.BUSINESS_NAME] = name.trim().ifBlank { "My Business" }
            it[Keys.BUSINESS_PHONE] = phone.trim()
            it[Keys.BUSINESS_ADDRESS] = address.trim()
        }
    }

    companion object {
        fun hashPin(pin: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(("my_business_pin_salt_" + pin.trim()).toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun verifyPin(pin: String, storedHash: String): Boolean {
            if (storedHash.isBlank()) return false
            return hashPin(pin) == storedHash
        }
    }
}
