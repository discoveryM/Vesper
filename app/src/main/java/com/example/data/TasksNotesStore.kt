package com.example.data

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.tasksNotesDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "vesper_tasks_notes_prefs",
)

@Immutable
data class TaskNoteItem(
  val id: String,
  val text: String,
  val kind: String = "Note",
  val isCompleted: Boolean = false,
  val createdTimestampMs: Long = System.currentTimeMillis(),
)

/**
 * Persistent Tasks & Notes store inside Vesper Intelligence.
 * Detects voice/chat capture triggers ("Note that...", "Save note...", "Remind me to...")
 * and manages completion toggles & deletions cleanly.
 */
class TasksNotesStore(private val context: Context) {

  val itemsFlow: Flow<List<TaskNoteItem>> =
    context.tasksNotesDataStore.data.map { prefs ->
      parseItemsJson(prefs[KEY_TASKS_JSON].orEmpty())
    }

  suspend fun addItem(text: String, kind: String = "Note"): TaskNoteItem? {
    val clean = text.trim().take(240)
    if (clean.isEmpty()) return null
    val entry =
      TaskNoteItem(
        id = UUID.randomUUID().toString(),
        text = clean,
        kind = kind,
        isCompleted = false,
        createdTimestampMs = System.currentTimeMillis(),
      )
    context.tasksNotesDataStore.edit { prefs ->
      val current = parseItemsJson(prefs[KEY_TASKS_JSON].orEmpty())
      if (current.none { it.text.equals(clean, ignoreCase = true) }) {
        val next = (listOf(entry) + current).take(80)
        prefs[KEY_TASKS_JSON] = encodeItemsJson(next)
      }
    }
    return entry
  }

  suspend fun toggleCompleted(id: String) {
    context.tasksNotesDataStore.edit { prefs ->
      val current = parseItemsJson(prefs[KEY_TASKS_JSON].orEmpty())
      val next = current.map { item ->
        if (item.id == id) item.copy(isCompleted = !item.isCompleted) else item
      }
      prefs[KEY_TASKS_JSON] = encodeItemsJson(next)
    }
  }

  suspend fun deleteItem(id: String) {
    context.tasksNotesDataStore.edit { prefs ->
      val current = parseItemsJson(prefs[KEY_TASKS_JSON].orEmpty())
      prefs[KEY_TASKS_JSON] = encodeItemsJson(current.filterNot { it.id == id })
    }
  }

  suspend fun clearCompleted() {
    context.tasksNotesDataStore.edit { prefs ->
      val current = parseItemsJson(prefs[KEY_TASKS_JSON].orEmpty())
      prefs[KEY_TASKS_JSON] = encodeItemsJson(current.filterNot { it.isCompleted })
    }
  }

  suspend fun replaceAllItems(items: List<TaskNoteItem>) {
    context.tasksNotesDataStore.edit { prefs ->
      prefs[KEY_TASKS_JSON] = encodeItemsJson(items)
    }
  }

  companion object {
    private val KEY_TASKS_JSON = stringPreferencesKey("tasks_notes_items_json")

    private val TASK_NOTE_PREFIX_REGEX =
      Regex(
        "^\\s*(?:" +
          "(?:please\\s+)?note\\s+that\\b[,:\\s-]*|" +
          "(?:please\\s+)?save\\s+(?:this\\s+)?note\\b[,:\\s-]*|" +
          "(?:please\\s+)?take\\s+a\\s+note\\b[,:\\s-]*|" +
          "(?:please\\s+)?remind\\s+me\\s+to\\b[,:\\s-]*|" +
          "(?:please\\s+)?add\\s+(?:a\\s+)?(?:task|reminder|note)\\b[,:\\s-]*" +
          ")(.+)$",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
      )

    /**
     * Extracts a structured Task or Note if the user used phrases like
     * "Note that...", "Save note...", or "Remind me to...". Returns Pair(text, kind).
     */
    fun extractTaskOrNote(rawInput: String): Pair<String, String>? {
      val trimmed = rawInput.trim()
      if (trimmed.length < 8) return null
      val match = TASK_NOTE_PREFIX_REGEX.find(trimmed) ?: return null
      val body = match.groupValues.getOrNull(1)?.trim().orEmpty()
      if (body.length < 3) return null
      val lower = trimmed.lowercase()
      val kind =
        if (lower.contains("remind me") || lower.contains("add task") || lower.contains("add a task")) {
          "Task"
        } else {
          "Note"
        }
      val normalized = body.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
      return normalized to kind
    }

    private fun parseItemsJson(raw: String): List<TaskNoteItem> {
      if (raw.isBlank()) return emptyList()
      return runCatching {
        val arr = JSONArray(raw)
        buildList {
          for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            val text = obj.optString("text")
            if (id.isNotBlank() && text.isNotBlank()) {
              add(
                TaskNoteItem(
                  id = id,
                  text = text,
                  kind = obj.optString("kind", "Note"),
                  isCompleted = obj.optBoolean("isCompleted", false),
                  createdTimestampMs = obj.optLong("createdTimestampMs", System.currentTimeMillis()),
                ),
              )
            }
          }
        }
      }.getOrDefault(emptyList())
    }

    private fun encodeItemsJson(items: List<TaskNoteItem>): String {
      val arr = JSONArray()
      items.forEach { item ->
        arr.put(
          JSONObject().apply {
            put("id", item.id)
            put("text", item.text)
            put("kind", item.kind)
            put("isCompleted", item.isCompleted)
            put("createdTimestampMs", item.createdTimestampMs)
          },
        )
      }
      return arr.toString()
    }
  }
}
