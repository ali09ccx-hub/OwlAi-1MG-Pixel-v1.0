package com.example.localization

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore by preferencesDataStore(name = "owlai_studio_prefs")

data class StudioPreferences(
    val languageCode: String = "auto",
    val selectedModel: String = "gemini-3.8-flash",
    val highThinkingEnabled: Boolean = false,
    val searchGroundingEnabled: Boolean = false,
    val mapsGroundingEnabled: Boolean = false,
    val customGeminiApiKey: String = ""
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language_code")
        val MODEL = stringPreferencesKey("selected_model")
        val HIGH_THINKING = booleanPreferencesKey("high_thinking")
        val SEARCH_GROUNDING = booleanPreferencesKey("search_grounding")
        val MAPS_GROUNDING = booleanPreferencesKey("maps_grounding")
        val CUSTOM_GEMINI_API_KEY = stringPreferencesKey("custom_gemini_api_key")
    }

    private val supportedModels = setOf(
        "gemini-3.8-flash",
        "gemini-3.5-flash-lite",
        "gemini-4-argon"
    )

    val preferences: Flow<StudioPreferences> = context.studioDataStore.data.map { prefs ->
        val rawModel = prefs[Keys.MODEL] ?: "gemini-3.8-flash"
        val normalizedModel = if (rawModel in supportedModels) rawModel else "gemini-3.8-flash"
        StudioPreferences(
            languageCode = prefs[Keys.LANGUAGE] ?: "auto",
            selectedModel = normalizedModel,
            highThinkingEnabled = prefs[Keys.HIGH_THINKING] ?: false,
            searchGroundingEnabled = prefs[Keys.SEARCH_GROUNDING] ?: false,
            mapsGroundingEnabled = prefs[Keys.MAPS_GROUNDING] ?: false,
            customGeminiApiKey = prefs[Keys.CUSTOM_GEMINI_API_KEY].orEmpty()
        )
    }

    suspend fun setLanguage(code: String) {
        context.studioDataStore.edit { it[Keys.LANGUAGE] = code }
    }

    suspend fun setSelectedModel(model: String) {
        context.studioDataStore.edit { it[Keys.MODEL] = model }
    }

    suspend fun setHighThinking(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.HIGH_THINKING] = enabled }
    }

    suspend fun setSearchGrounding(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.SEARCH_GROUNDING] = enabled }
    }

    suspend fun setMapsGrounding(enabled: Boolean) {
        context.studioDataStore.edit { it[Keys.MAPS_GROUNDING] = enabled }
    }

    suspend fun setCustomGeminiApiKey(apiKey: String) {
        context.studioDataStore.edit { it[Keys.CUSTOM_GEMINI_API_KEY] = apiKey.trim() }
    }
}
