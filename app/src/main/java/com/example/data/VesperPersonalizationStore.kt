package com.example.data

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vesperPersonalizationDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "vesper_personalization")

@Immutable
data class VesperPersonalizationPrefs(
  val personality: String = "Balanced",
  val responseLength: String = "Balanced",
  val tone: String = "Friendly",
  val language: String = "Auto",
  val customInstructions: String = "",
  val useEmojis: Boolean = false,
  val suggestNextSteps: Boolean = true,
)

class VesperPersonalizationStore(private val context: Context) {
  val prefsFlow: Flow<VesperPersonalizationPrefs> =
    context.vesperPersonalizationDataStore.data.map { prefs ->
      VesperPersonalizationPrefs(
        personality = prefs[PERSONALITY] ?: "Balanced",
        responseLength = prefs[RESPONSE_LENGTH] ?: "Balanced",
        tone = prefs[TONE] ?: "Friendly",
        language = prefs[LANGUAGE] ?: "Auto",
        customInstructions = prefs[CUSTOM_INSTRUCTIONS] ?: "",
        useEmojis = prefs[USE_EMOJIS] ?: false,
        suggestNextSteps = prefs[SUGGEST_NEXT_STEPS] ?: true,
      )
    }

  suspend fun update(transform: (VesperPersonalizationPrefs) -> VesperPersonalizationPrefs) {
    context.vesperPersonalizationDataStore.edit { prefs ->
      val current = VesperPersonalizationPrefs(
        personality = prefs[PERSONALITY] ?: "Balanced",
        responseLength = prefs[RESPONSE_LENGTH] ?: "Balanced",
        tone = prefs[TONE] ?: "Friendly",
        language = prefs[LANGUAGE] ?: "Auto",
        customInstructions = prefs[CUSTOM_INSTRUCTIONS] ?: "",
        useEmojis = prefs[USE_EMOJIS] ?: false,
        suggestNextSteps = prefs[SUGGEST_NEXT_STEPS] ?: true,
      )
      val next = transform(current)
      prefs[PERSONALITY] = next.personality
      prefs[RESPONSE_LENGTH] = next.responseLength
      prefs[TONE] = next.tone
      prefs[LANGUAGE] = next.language
      prefs[CUSTOM_INSTRUCTIONS] = next.customInstructions.take(1200)
      prefs[USE_EMOJIS] = next.useEmojis
      prefs[SUGGEST_NEXT_STEPS] = next.suggestNextSteps
    }
  }

  private companion object {
    val PERSONALITY = stringPreferencesKey("personality")
    val RESPONSE_LENGTH = stringPreferencesKey("response_length")
    val TONE = stringPreferencesKey("tone")
    val LANGUAGE = stringPreferencesKey("language")
    val CUSTOM_INSTRUCTIONS = stringPreferencesKey("custom_instructions")
    val USE_EMOJIS = booleanPreferencesKey("use_emojis")
    val SUGGEST_NEXT_STEPS = booleanPreferencesKey("suggest_next_steps")
  }
}
