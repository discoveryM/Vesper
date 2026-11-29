package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.zip.Inflater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Context.knowledgeVaultDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "vesper_knowledge_vault_prefs",
)

@Immutable
data class KnowledgeDocument(
  val id: String,
  val fileName: String,
  val extension: String,
  val contentText: String,
  val sizeLabel: String,
  val addedTimestampMs: Long,
)

@Immutable
data class KnowledgeVaultPrefs(
  val useInChat: Boolean = true,
  val documents: List<KnowledgeDocument> = emptyList(),
)

/**
 * Local Knowledge Vault ("Ask My Docs") storing .txt, .md, and .pdf document text on-device
 * and retrieving ranked excerpts with source citations for chat answers & practice quizzes.
 */
class KnowledgeVaultStore(private val context: Context) {

  val prefsFlow: Flow<KnowledgeVaultPrefs> =
    context.knowledgeVaultDataStore.data.map { prefs ->
      KnowledgeVaultPrefs(
        useInChat = prefs[KEY_USE_IN_CHAT] ?: true,
        documents = parseDocumentsJson(prefs[KEY_DOCUMENTS_JSON].orEmpty()),
      )
    }

  suspend fun setUseInChat(enabled: Boolean) {
    context.knowledgeVaultDataStore.edit { prefs ->
      prefs[KEY_USE_IN_CHAT] = enabled
    }
  }

  suspend fun replaceAllDocuments(docs: List<KnowledgeDocument>) {
    context.knowledgeVaultDataStore.edit { prefs ->
      prefs[KEY_DOCUMENTS_JSON] = encodeDocumentsJson(docs)
    }
  }

  suspend fun importDocument(uri: Uri): KnowledgeDocument? =
    withContext(Dispatchers.IO) {
      val displayName = queryDisplayName(uri) ?: "document.txt"
      val ext = displayName.substringAfterLast('.', "").lowercase()
      if (ext !in SUPPORTED_EXTENSIONS) return@withContext null

      val rawBytes =
        context.contentResolver.openInputStream(uri)?.use { stream ->
          val buffer = ByteArrayOutputStream()
          val chunk = ByteArray(8192)
          var total = 0
          while (total < MAX_FILE_BYTES) {
            val read = stream.read(chunk)
            if (read <= 0) break
            buffer.write(chunk, 0, read)
            total += read
          }
          buffer.toByteArray()
        } ?: return@withContext null

      val extractedText =
        when (ext) {
          "pdf" -> extractTextFromPdfBytes(rawBytes)
          else -> rawBytes.toString(Charsets.UTF_8)
        }.trim()
          .take(MAX_STORED_CHARS_PER_DOC)

      if (extractedText.isBlank()) return@withContext null

      val doc =
        KnowledgeDocument(
          id = UUID.randomUUID().toString(),
          fileName = displayName,
          extension = ext.uppercase(),
          contentText = extractedText,
          sizeLabel = formatByteSize(rawBytes.size.toLong()),
          addedTimestampMs = System.currentTimeMillis(),
        )

      context.knowledgeVaultDataStore.edit { prefs ->
        val existing = parseDocumentsJson(prefs[KEY_DOCUMENTS_JSON].orEmpty())
        val updated = (listOf(doc) + existing.filterNot { it.fileName == doc.fileName }).take(20)
        prefs[KEY_DOCUMENTS_JSON] = encodeDocumentsJson(updated)
      }
      doc
    }

  suspend fun deleteDocument(docId: String) {
    context.knowledgeVaultDataStore.edit { prefs ->
      val existing = parseDocumentsJson(prefs[KEY_DOCUMENTS_JSON].orEmpty())
      prefs[KEY_DOCUMENTS_JSON] = encodeDocumentsJson(existing.filterNot { it.id == docId })
    }
  }

  suspend fun clearAllDocuments() {
    context.knowledgeVaultDataStore.edit { prefs ->
      prefs[KEY_DOCUMENTS_JSON] = "[]"
    }
  }

  private fun queryDisplayName(uri: Uri): String? {
    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
  }

  private fun formatByteSize(bytes: Long): String {
    return when {
      bytes < 1024L -> "${bytes} B"
      bytes < 1024L * 1024L -> "${maxOf(1L, bytes / 1024L)} KB"
      else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024f * 1024f))
    }
  }

  companion object {
    val SUPPORTED_EXTENSIONS = setOf("txt", "md", "pdf")
    private const val MAX_FILE_BYTES = 2 * 1024 * 1024
    private const val MAX_STORED_CHARS_PER_DOC = 24_000
    private val KEY_USE_IN_CHAT = booleanPreferencesKey("use_knowledge_vault_in_chat")
    private val KEY_DOCUMENTS_JSON = stringPreferencesKey("knowledge_vault_documents_json")

    /**
     * Searches saved Knowledge Vault documents and returns formatted, citable excerpts
     * whenever "Use Knowledge Vault" is enabled.
     */
    fun buildVaultSearchContext(
      prefs: KnowledgeVaultPrefs,
      query: String,
      maxChars: Int = 3600,
    ): Pair<String, List<String>> {
      if (!prefs.useInChat || prefs.documents.isEmpty()) return "" to emptyList()

      val terms =
        query
          .lowercase()
          .split(Regex("[^a-z0-9]+"))
          .filter { it.length >= 3 && it !in STOP_WORDS }
          .distinct()

      val scoredChunks = mutableListOf<Triple<Int, String, String>>()
      prefs.documents.forEach { doc ->
        val chunks =
          doc.contentText
            .split(Regex("\\n\\s*\\n"))
            .flatMap { para ->
              if (para.length <= 600) listOf(para) else para.chunked(550)
            }
            .map { it.trim() }
            .filter { it.length >= 12 }

        chunks.forEachIndexed { idx, chunk ->
          val lower = chunk.lowercase()
          val termMatches = terms.count { lower.contains(it) }
          val fileNameMatches = if (terms.any { doc.fileName.lowercase().contains(it) }) 2 else 0
          val score = termMatches * 3 + fileNameMatches + (if (idx == 0) 1 else 0)
          if (terms.isEmpty() || termMatches > 0 || fileNameMatches > 0 || idx == 0) {
            scoredChunks.add(Triple(score, doc.fileName, chunk))
          }
        }
      }

      val topChunks =
        scoredChunks
          .sortedByDescending { it.first }
          .take(5)

      if (topChunks.isEmpty()) return "" to emptyList()

      val citedDocs = topChunks.map { it.second }.distinct()
      val contextBlock =
        buildString {
          appendLine("KNOWLEDGE VAULT DOCUMENTS (Local Ask My Docs):")
          appendLine("Cite matching filenames inline as [Source: filename] whenever using these notes or generating practice quizzes:")
          topChunks.forEach { (_, fileName, excerpt) ->
            appendLine("--- [Source: $fileName] ---")
            appendLine(excerpt.take(650))
          }
        }.trim().take(maxChars)

      return contextBlock to citedDocs
    }

    /**
     * Pure-Kotlin PDF text stream extractor supporting uncompressed & FlateDecode PDF streams.
     */
    fun extractTextFromPdfBytes(bytes: ByteArray): String {
      val latinText = String(bytes, Charsets.ISO_8859_1)
      val out = StringBuilder()

      // 1. Decompress FlateDecode / PDF stream sections where present
      val streamRegex = Regex("stream\\r?\\n([\\s\\S]*?)\\r?\\n?endstream")
      val candidateBlocks = mutableListOf<String>()
      streamRegex.findAll(latinText).forEach { match ->
        val rawStream = match.groupValues[1].toByteArray(Charsets.ISO_8859_1)
        val inflated = tryInflateBytes(rawStream)
        if (inflated != null) {
          candidateBlocks.add(String(inflated, Charsets.ISO_8859_1))
        } else {
          candidateBlocks.add(match.groupValues[1])
        }
      }
      if (candidateBlocks.isEmpty()) {
        candidateBlocks.add(latinText)
      }

      // 2. Extract literal PDF strings inside BT ... ET text operators or (...) Tj / TJ arrays
      val literalRegex = Regex("\\(([^()\\\\]{2,})\\)\\s*(?:Tj|'|\"|\\])")
      candidateBlocks.forEach { block ->
        literalRegex.findAll(block).forEach { m ->
          val text =
            m.groupValues[1]
              .replace("\\n", "\n")
              .replace("\\r", " ")
              .replace("\\t", " ")
              .replace(Regex("[^\\x20-\\x7E\\n]"), " ")
              .trim()
          if (text.length >= 2) {
            out.append(text).append(' ')
          }
        }
        if (out.isNotEmpty()) out.append('\n')
      }

      val extracted = out.toString().replace(Regex("[ ]{2,}"), " ").trim()
      if (extracted.length >= 20) return extracted

      // Fallback readable ASCII extraction for simple PDFs
      return latinText
        .replace(Regex("[^\\x20-\\x7E\\n]"), " ")
        .lines()
        .map { it.trim() }
        .filter { it.length >= 12 && it.count { c -> c.isLetter() } >= 6 }
        .filterNot {
          it.startsWith("%PDF") ||
            it.contains("endobj") ||
            it.contains("/Type /") ||
            it.contains("xref")
        }
        .joinToString("\n")
        .take(MAX_STORED_CHARS_PER_DOC)
    }

    private fun tryInflateBytes(input: ByteArray): ByteArray? {
      return runCatching {
        val inflater = Inflater()
        inflater.setInput(input)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!inflater.finished() && out.size() < 512_000) {
          val count = inflater.inflate(buf)
          if (count == 0) {
            if (inflater.needsInput() || inflater.needsDictionary()) break
          } else {
            out.write(buf, 0, count)
          }
        }
        inflater.end()
        if (out.size() > 0) out.toByteArray() else null
      }.getOrNull()
    }

    private fun parseDocumentsJson(raw: String): List<KnowledgeDocument> {
      if (raw.isBlank()) return emptyList()
      return runCatching {
        val arr = JSONArray(raw)
        buildList {
          for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            val fileName = obj.optString("fileName")
            val contentText = obj.optString("contentText")
            if (id.isNotBlank() && fileName.isNotBlank() && contentText.isNotBlank()) {
              add(
                KnowledgeDocument(
                  id = id,
                  fileName = fileName,
                  extension = obj.optString("extension", "TXT"),
                  contentText = contentText,
                  sizeLabel = obj.optString("sizeLabel", "1 KB"),
                  addedTimestampMs = obj.optLong("addedTimestampMs", System.currentTimeMillis()),
                ),
              )
            }
          }
        }
      }.getOrDefault(emptyList())
    }

    private fun encodeDocumentsJson(docs: List<KnowledgeDocument>): String {
      val arr = JSONArray()
      docs.forEach { doc ->
        arr.put(
          JSONObject().apply {
            put("id", doc.id)
            put("fileName", doc.fileName)
            put("extension", doc.extension)
            put("contentText", doc.contentText)
            put("sizeLabel", doc.sizeLabel)
            put("addedTimestampMs", doc.addedTimestampMs)
          },
        )
      }
      return arr.toString()
    }

    private val STOP_WORDS =
      setOf(
        "the", "and", "for", "with", "that", "this", "from", "what", "when", "where", "which",
        "about", "into", "your", "have", "please", "make", "give", "quiz", "question", "questions",
        "using", "based", "docs", "document", "notes",
      )
  }
}
