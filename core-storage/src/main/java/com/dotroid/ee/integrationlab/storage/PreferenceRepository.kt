package com.dotroid.ee.integrationlab.storage

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "lab_preferences")

class PreferenceRepository(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme")

    val theme: Flow<String> = context.dataStore.data.map { prefs -> prefs[themeKey] ?: "SYSTEM" }

    suspend fun setTheme(value: String) {
        context.dataStore.edit { prefs -> prefs[themeKey] = value }
    }
}
