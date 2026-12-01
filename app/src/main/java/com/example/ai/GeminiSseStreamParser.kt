package com.example.ai

import java.io.IOException
import okio.BufferedSource
import org.json.JSONArray
import org.json.JSONObject

/**
 * Incremental low-latency parser for Gemini REST `streamGenerateContent?alt=sse` responses
 * with graceful support for multi-line SSE frames, hidden thought-part filtering,
 * live Google Search grounding citations, and non-SSE JSON array/object fallbacks.
 */
object GeminiSseStreamParser {

  fun parseBufferedSource(
    source: BufferedSource,
    onChunkText: (String) -> Unit,
    onCitations: (List<SearchCitation>) -> Unit = {},
  ): GeminiApiResult {
    return parseSseLines(
      readLine = { source.readUtf8Line() },
      onChunkText = onChunkText,
      onCitations = onCitations,
    )
  }

  fun parseSseLines(
    readLine: () -> String?,
    onChunkText: (String) -> Unit,
    onCitations: (List<SearchCitation>) -> Unit = {},
  ): GeminiApiResult {
    val textBuilder = StringBuilder()
    val citationsList = mutableListOf<SearchCitation>()
    val seenUrls = mutableSetOf<String>()
    val eventDataBuffer = StringBuilder()

    fun flushBufferIfValidJson(forceOnBoundary: Boolean): Boolean {
      val raw = eventDataBuffer.toString().trim()
      if (raw.isEmpty()) {
        eventDataBuffer.clear()
        return true
      }
      if (raw == "[DONE]") {
        eventDataBuffer.clear()
        return false
      }
      val parsed = runCatching { JSONObject(raw) }.getOrNull()
      if (parsed != null) {
        eventDataBuffer.clear()
        processChunkObject(
          chunkJson = parsed,
          textBuilder = textBuilder,
          citationsList = citationsList,
          seenUrls = seenUrls,
          onChunkText = onChunkText,
          onCitations = onCitations,
        )
        return true
      }
      if (forceOnBoundary) {
        // Malformed or trailing bracket fragment on event boundary; reset so stream doesn't wedge.
        eventDataBuffer.clear()
      }
      return true
    }

    try {
      while (true) {
        val line = readLine() ?: break
        val trimmed = line.trim()

        if (trimmed.isEmpty()) {
          if (!flushBufferIfValidJson(forceOnBoundary = true)) break
          continue
        }

        if (trimmed.startsWith(":")) {
          // SSE keep-alive comment
          continue
        }

        if (trimmed.startsWith("data:")) {
          val payloadLine = trimmed.removePrefix("data:").trimStart()
          if (payloadLine == "[DONE]") {
            eventDataBuffer.clear()
            break
          }
          if (payloadLine.isEmpty()) continue
          if (eventDataBuffer.isNotEmpty()) {
            eventDataBuffer.append('\n')
          }
          eventDataBuffer.append(payloadLine)

          // Immediately parse and emit if this single SSE line is already complete JSON,
          // avoiding waiting for the trailing blank line.
          if (!flushBufferIfValidJson(forceOnBoundary = false)) break
        }
      }

      if (eventDataBuffer.isNotEmpty()) {
        flushBufferIfValidJson(forceOnBoundary = true)
      }
    } catch (e: IOException) {
      val partial = textBuilder.toString().trim()
      if (partial.isNotEmpty()) {
        return GeminiApiResult(text = partial, citations = citationsList.toList())
      }
      throw e
    }

    val finalText = textBuilder.toString().trim()
    if (finalText.isEmpty() && citationsList.isEmpty()) {
      throw IOException("Blank Gemini output")
    }
    return GeminiApiResult(text = finalText, citations = citationsList.toList())
  }

  fun parseNonSseJsonResponse(
    rawBody: String,
    onChunkText: (String) -> Unit,
    onCitations: (List<SearchCitation>) -> Unit = {},
  ): GeminiApiResult {
    val trimmed = rawBody.trim()
    if (trimmed.isEmpty()) throw IOException("Blank Gemini output")

    val textBuilder = StringBuilder()
    val citationsList = mutableListOf<SearchCitation>()
    val seenUrls = mutableSetOf<String>()

    if (trimmed.startsWith("[")) {
      val array = JSONArray(trimmed)
      for (i in 0 until array.length()) {
        val obj = array.optJSONObject(i) ?: continue
        processChunkObject(
          chunkJson = obj,
          textBuilder = textBuilder,
          citationsList = citationsList,
          seenUrls = seenUrls,
          onChunkText = onChunkText,
          onCitations = onCitations,
        )
      }
    } else {
      val obj = JSONObject(trimmed)
      processChunkObject(
        chunkJson = obj,
        textBuilder = textBuilder,
        citationsList = citationsList,
        seenUrls = seenUrls,
        onChunkText = onChunkText,
        onCitations = onCitations,
      )
    }

    val finalText = textBuilder.toString().trim()
    if (finalText.isEmpty() && citationsList.isEmpty()) {
      throw IOException("Blank Gemini output")
    }
    return GeminiApiResult(text = finalText, citations = citationsList.toList())
  }

  private fun processChunkObject(
    chunkJson: JSONObject,
    textBuilder: StringBuilder,
    citationsList: MutableList<SearchCitation>,
    seenUrls: MutableSet<String>,
    onChunkText: (String) -> Unit,
    onCitations: (List<SearchCitation>) -> Unit,
  ) {
    chunkJson.optJSONObject("error")?.let { errObj ->
      val msg = errObj.optString("message").ifBlank { "Gemini streaming error" }
      throw IOException(msg)
    }

    val candidate = chunkJson.optJSONArray("candidates")?.optJSONObject(0) ?: return
    val parts = candidate.optJSONObject("content")?.optJSONArray("parts")
    if (parts != null) {
      var textAdded = false
      for (i in 0 until parts.length()) {
        val partObj = parts.optJSONObject(i) ?: continue
        if (partObj.optBoolean("thought", false)) continue
        val partText = partObj.optString("text").orEmpty()
        if (partText.isNotEmpty()) {
          textBuilder.append(partText)
          textAdded = true
        }
      }
      if (textAdded) {
        onChunkText(textBuilder.toString())
      }
    }

    val chunks = candidate.optJSONObject("groundingMetadata")?.optJSONArray("groundingChunks")
    if (chunks != null) {
      var citationsAdded = false
      for (c in 0 until chunks.length()) {
        val webObj = chunks.optJSONObject(c)?.optJSONObject("web") ?: continue
        val uri = webObj.optString("uri").trim()
        val title = webObj.optString("title").trim().ifEmpty { uri }
        if (uri.isNotEmpty() && seenUrls.add(uri)) {
          citationsList.add(SearchCitation(title = title, url = uri))
          citationsAdded = true
        }
      }
      if (citationsAdded) {
        onCitations(citationsList.toList())
      }
    }
  }
}
