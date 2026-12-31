package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nexoraDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nexora_ide_prefs"
)

class NexoraPreferences(private val context: Context) {
    private val keyOnboardingDone = booleanPreferencesKey("onboarding_done")
    private val keyTheme = stringPreferencesKey("theme_mode")
    private val keyLanguage = stringPreferencesKey("language_code")
    private val keyServerUrl = stringPreferencesKey("cloud_server_url")
    private val keyRememberMe = booleanPreferencesKey("remember_me")
    private val keyRememberedEmail = stringPreferencesKey("remembered_email")

    val onboardingCompleted: Flow<Boolean> = context.nexoraDataStore.data
        .map { prefs -> prefs[keyOnboardingDone] ?: false }

    val themePreference: Flow<ThemePreference> = context.nexoraDataStore.data
        .map { prefs ->
            when (prefs[keyTheme]) {
                "LIGHT" -> ThemePreference.LIGHT
                "DARK" -> ThemePreference.DARK
                else -> ThemePreference.SYSTEM
            }
        }

    val languageCode: Flow<String> = context.nexoraDataStore.data
        .map { prefs -> prefs[keyLanguage] ?: "EN" }

    val cloudServerUrl: Flow<String> = context.nexoraDataStore.data
        .map { prefs -> prefs[keyServerUrl] ?: "" }

    val rememberMe: Flow<Boolean> = context.nexoraDataStore.data
        .map { prefs -> prefs[keyRememberMe] ?: true }

    val rememberedEmail: Flow<String> = context.nexoraDataStore.data
        .map { prefs -> prefs[keyRememberedEmail] ?: "" }

    suspend fun setOnboardingCompleted(done: Boolean) {
        context.nexoraDataStore.edit { it[keyOnboardingDone] = done }
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        context.nexoraDataStore.edit { it[keyTheme] = theme.name }
    }

    suspend fun setLanguageCode(code: String) {
        context.nexoraDataStore.edit { it[keyLanguage] = code }
    }

    suspend fun setCloudServerUrl(url: String) {
        context.nexoraDataStore.edit { it[keyServerUrl] = url.trim() }
    }

    suspend fun setRememberedLogin(remember: Boolean, email: String) {
        context.nexoraDataStore.edit { prefs ->
            prefs[keyRememberMe] = remember
            prefs[keyRememberedEmail] = if (remember) email.trim() else ""
        }
    }
}
