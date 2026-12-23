package com.purelift.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.purelift.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "purelift_prefs")

class UserPreferencesRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val prefsKey = stringPreferencesKey("user_preferences_json")

    val preferences: Flow<UserPreferences> = context.userPrefsDataStore.data.map { prefs ->
        val raw = prefs[prefsKey]
        if (raw.isNullOrBlank()) {
            UserPreferences()
        } else {
            runCatching { json.decodeFromString<UserPreferences>(raw) }.getOrDefault(UserPreferences())
        }
    }

    suspend fun getCurrent(): UserPreferences = preferences.first()

    suspend fun update(transform: (UserPreferences) -> UserPreferences) {
        context.userPrefsDataStore.edit { prefs ->
            val current = prefs[prefsKey]?.let {
                runCatching { json.decodeFromString<UserPreferences>(it) }.getOrNull()
            } ?: UserPreferences()
            prefs[prefsKey] = json.encodeToString(transform(current))
        }
    }

    suspend fun replaceAll(value: UserPreferences) {
        context.userPrefsDataStore.edit { prefs ->
            prefs[prefsKey] = json.encodeToString(value)
        }
    }
}
