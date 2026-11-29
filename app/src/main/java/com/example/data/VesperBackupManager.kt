package com.example.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class BackupExportResult(
  val fileName: String,
  val uri: Uri,
)

/**
 * Full Local Backup & Restore Manager (.vesper JSON File):
 * Exports & imports Personal Intelligence memories, Knowledge Vault docs, Tasks, and settings.
 * Strictly on-device storage.
 */
object VesperBackupManager {

  suspend fun exportBackup(
    context: Context,
    memories: List<PersonalMemoryFact>,
    knowledgeDocs: List<KnowledgeDocument>,
    tasks: List<TaskNoteItem>,
    hyperPrefs: HyperModePrefs,
    personalPrefs: PersonalIntelligencePrefs,
  ): BackupExportResult =
    withContext(Dispatchers.IO) {
      val rootObj = JSONObject()
      rootObj.put("version", 1)
      rootObj.put("timestampMs", System.currentTimeMillis())

      // Memories
      val memArray = JSONArray()
      memories.forEach { m ->
        memArray.put(
          JSONObject()
            .put("id", m.id)
            .put("text", m.text)
            .put("category", m.category)
            .put("createdAtMs", m.createdAtMs),
        )
      }
      rootObj.put("memories", memArray)

      // Knowledge Vault Docs
      val docArray = JSONArray()
      knowledgeDocs.forEach { d ->
        docArray.put(
          JSONObject()
            .put("id", d.id)
            .put("fileName", d.fileName)
            .put("extension", d.extension)
            .put("contentText", d.contentText)
            .put("sizeLabel", d.sizeLabel),
        )
      }
      rootObj.put("knowledgeDocs", docArray)

      // Tasks & Notes
      val taskArray = JSONArray()
      tasks.forEach { t ->
        taskArray.put(
          JSONObject()
            .put("id", t.id)
            .put("text", t.text)
            .put("kind", t.kind)
            .put("isCompleted", t.isCompleted)
            .put("createdTimestampMs", t.createdTimestampMs),
        )
      }
      rootObj.put("tasks", taskArray)

      // Preferences
      val prefsObj = JSONObject()
        .put("hyperModeEnabled", hyperPrefs.hyperModeEnabled)
        .put("callerIdGuardEnabled", hyperPrefs.callerIdGuardEnabled)
        .put("personalIntelEnabled", personalPrefs.enabled)
        .put("usePastChatHistory", personalPrefs.usePastChatHistory)
      rootObj.put("preferences", prefsObj)

      val dir = File(context.cacheDir, "vesper_backups").apply { mkdirs() }
      val fileName = "vesper_backup_${System.currentTimeMillis()}.vesper"
      val outFile = File(dir, fileName)

      FileOutputStream(outFile).use { fos ->
        fos.write(rootObj.toString(2).toByteArray(Charsets.UTF_8))
      }

      val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
      BackupExportResult(fileName = fileName, uri = uri)
    }

  suspend fun restoreBackup(
    context: Context,
    uri: Uri,
    onRestored: (memoriesCount: Int, docsCount: Int, tasksCount: Int) -> Unit,
  ) = withContext(Dispatchers.IO) {
    runCatching {
      val inputStream: InputStream = context.contentResolver.openInputStream(uri) ?: return@runCatching
      val jsonString = inputStream.bufferedReader().use { it.readText() }
      val rootObj = JSONObject(jsonString)

      val memArray = rootObj.optJSONArray("memories") ?: JSONArray()
      val memories = buildList {
        for (i in 0 until memArray.length()) {
          val obj = memArray.getJSONObject(i)
          add(
            PersonalMemoryFact(
              id = obj.optString("id", java.util.UUID.randomUUID().toString()),
              text = obj.optString("text"),
              category = obj.optString("category", "General"),
              createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
            ),
          )
        }
      }

      val docArray = rootObj.optJSONArray("knowledgeDocs") ?: JSONArray()
      val docs = buildList {
        for (i in 0 until docArray.length()) {
          val obj = docArray.getJSONObject(i)
          add(
            KnowledgeDocument(
              id = obj.optString("id", java.util.UUID.randomUUID().toString()),
              fileName = obj.optString("fileName"),
              extension = obj.optString("extension"),
              contentText = obj.optString("contentText"),
              sizeLabel = obj.optString("sizeLabel"),
              addedTimestampMs = obj.optLong("addedTimestampMs", System.currentTimeMillis()),
            ),
          )
        }
      }

      val taskArray = rootObj.optJSONArray("tasks") ?: JSONArray()
      val tasks = buildList {
        for (i in 0 until taskArray.length()) {
          val obj = taskArray.getJSONObject(i)
          add(
            TaskNoteItem(
              id = obj.optString("id", java.util.UUID.randomUUID().toString()),
              text = obj.optString("text"),
              kind = obj.optString("kind", "Task"),
              isCompleted = obj.optBoolean("isCompleted", false),
              createdTimestampMs = obj.optLong("createdTimestampMs", System.currentTimeMillis()),
            ),
          )
        }
      }

      val piStore = PersonalIntelligenceStore(context)
      piStore.replaceAllMemories(memories)

      val kvStore = KnowledgeVaultStore(context)
      kvStore.replaceAllDocuments(docs)

      val tnStore = TasksNotesStore(context)
      tnStore.replaceAllItems(tasks)

      withContext(Dispatchers.Main) {
        onRestored(memories.size, docs.size, tasks.size)
      }
    }
  }
}
