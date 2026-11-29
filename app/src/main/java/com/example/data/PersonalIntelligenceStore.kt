package com.example.data

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.personalIntelligenceDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "vesper_personal_memory")

@Immutable
data class PersonalMemoryFact(
  val id: String,
  val text: String,
  val category: String = "Personal",
  val createdAtMs: Long = System.currentTimeMillis(),
)

@Immutable
data class PersonalIntelligencePrefs(
  val enabled: Boolean = true,
  val usePastChatHistory: Boolean = true,
  val useGmailAndFilesContext: Boolean = true,
  val memories: List<PersonalMemoryFact> = emptyList(),
)

/**
 * Persistent on-device store (`vesper_personal_memory`) for Vesper Personal Intelligence.
 */
class PersonalIntelligenceStore(private val context: Context) {

  val prefsFlow: Flow<PersonalIntelligencePrefs> =
    context.personalIntelligenceDataStore.data.map { prefs ->
      PersonalIntelligencePrefs(
        enabled = prefs[KEY_ENABLED] ?: true,
        usePastChatHistory = prefs[KEY_USE_PAST_CHATS] ?: true,
        useGmailAndFilesContext = prefs[KEY_USE_GMAIL_FILES] ?: true,
        memories = decodeMemories(prefs[KEY_MEMORIES_JSON].orEmpty()),
      )
    }

  suspend fun setEnabled(enabled: Boolean) {
    context.personalIntelligenceDataStore.edit { prefs ->
      prefs[KEY_ENABLED] = enabled
    }
  }

  suspend fun setUsePastChatHistory(enabled: Boolean) {
    context.personalIntelligenceDataStore.edit { prefs ->
      prefs[KEY_USE_PAST_CHATS] = enabled
    }
  }

  suspend fun setUseGmailAndFilesContext(enabled: Boolean) {
    context.personalIntelligenceDataStore.edit { prefs ->
      prefs[KEY_USE_GMAIL_FILES] = enabled
    }
  }

  suspend fun addMemoryFact(
    text: String,
    category: String = "Personal",
  ): PersonalMemoryFact? {
    val clean = text.trim().replace(Regex("\\s+"), " ")
    if (clean.length < 3) return null

    var addedFact: PersonalMemoryFact? = null
    context.personalIntelligenceDataStore.edit { prefs ->
      val current = decodeMemories(prefs[KEY_MEMORIES_JSON].orEmpty())
      val alreadyExists = current.any { it.text.equals(clean, ignoreCase = true) }
      if (!alreadyExists) {
        val fact =
          PersonalMemoryFact(
            id = UUID.randomUUID().toString(),
            text = clean,
            category = category.ifBlank { "Personal" },
            createdAtMs = System.currentTimeMillis(),
          )
        addedFact = fact
        prefs[KEY_MEMORIES_JSON] = encodeMemories((listOf(fact) + current).take(MAX_MEMORIES))
      }
    }
    return addedFact
  }

  suspend fun deleteMemoryFact(id: String) {
    context.personalIntelligenceDataStore.edit { prefs ->
      val current = decodeMemories(prefs[KEY_MEMORIES_JSON].orEmpty())
      prefs[KEY_MEMORIES_JSON] = encodeMemories(current.filterNot { it.id == id })
    }
  }

  suspend fun deleteMemoryFacts(ids: Set<String>) {
    if (ids.isEmpty()) return
    context.personalIntelligenceDataStore.edit { prefs ->
      val current = decodeMemories(prefs[KEY_MEMORIES_JSON].orEmpty())
      prefs[KEY_MEMORIES_JSON] = encodeMemories(current.filterNot { it.id in ids })
    }
  }

  suspend fun replaceAllMemories(memories: List<PersonalMemoryFact>) {
    context.personalIntelligenceDataStore.edit { prefs ->
      prefs[KEY_MEMORIES_JSON] = encodeMemories(memories.take(MAX_MEMORIES))
    }
  }

  suspend fun clearAllMemories() {
    context.personalIntelligenceDataStore.edit { prefs ->
      prefs[KEY_MEMORIES_JSON] = "[]"
    }
  }

  private fun decodeMemories(raw: String): List<PersonalMemoryFact> {
    if (raw.isBlank()) return emptyList()
    return runCatching {
      val array = JSONArray(raw)
      buildList {
        for (i in 0 until array.length()) {
          val obj = array.optJSONObject(i) ?: continue
          val text = obj.optString("text").trim()
          if (text.isNotEmpty()) {
            add(
              PersonalMemoryFact(
                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                text = text,
                category = obj.optString("category").ifBlank { "Personal" },
                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
              ),
            )
          }
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun encodeMemories(list: List<PersonalMemoryFact>): String {
    val array = JSONArray()
    list.forEach { fact ->
      array.put(
        JSONObject().apply {
          put("id", fact.id)
          put("text", fact.text)
          put("category", fact.category)
          put("createdAtMs", fact.createdAtMs)
        },
      )
    }
    return array.toString()
  }

  private companion object {
    const val MAX_MEMORIES = 60
    val KEY_ENABLED = booleanPreferencesKey("personal_intelligence_enabled")
    val KEY_USE_PAST_CHATS = booleanPreferencesKey("use_past_chat_history")
    val KEY_USE_GMAIL_FILES = booleanPreferencesKey("use_gmail_files_context")
    val KEY_MEMORIES_JSON = stringPreferencesKey("saved_memories_json")
  }
}
