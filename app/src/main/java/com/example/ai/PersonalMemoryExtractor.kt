package com.example.ai

import com.example.data.PersonalIntelligencePrefs
import com.example.hardware.LocalNotificationMessage
import com.example.ui.home.ConversationThread
import org.json.JSONArray

/**
 * Lightweight Personal Memory Extraction & System Context Builder for Vesper Personal Intelligence.
 * Never extracts passwords, credentials, or sensitive tokens.
 */
object PersonalMemoryExtractor {

  private val PERSONAL_SIGNAL_PATTERNS =
    listOf(
      "i am ",
      "i'm ",
      "my name is",
      "call me ",
      "i work ",
      "i'm working on",
      "i live in",
      "i'm based in",
      "i use ",
      "my phone",
      "my device",
      "my laptop",
      "my setup",
      "my project",
      "my app",
      "my business",
      "my company",
      "my role",
      "my job",
      "my goal",
      "i prefer",
      "i like ",
      "i love ",
      "i dislike",
      "i hate ",
      "my favorite",
      "i usually",
      "every morning",
      "every day",
      "remember that",
      "keep in mind",
      "note that i",
    )

  private val SENSITIVE_EXCLUSION_PATTERNS =
    listOf(
      "password",
      "passcode",
      "pin is",
      "otp",
      "cvv",
      "credit card",
      "social security",
      "secret key",
      "api key",
    )

  fun looksLikePersonalInfo(userMessage: String): Boolean {
    val lower = userMessage.trim().lowercase()
    if (lower.length < 8) return false
    if (SENSITIVE_EXCLUSION_PATTERNS.any { lower.contains(it) }) return false
    return PERSONAL_SIGNAL_PATTERNS.any { lower.contains(it) }
  }

  suspend fun extractFacts(
    userMessage: String,
    existingMemories: List<String>,
    researchEngine: MultiAiResearchEngine,
  ): List<Pair<String, String>> {
    if (!looksLikePersonalInfo(userMessage)) return emptyList()

    val aiExtracted =
      runCatching {
        val existingBlock =
          if (existingMemories.isEmpty()) "None"
          else existingMemories.take(15).joinToString("; ")
        val prompt =
          """
          User message: "${userMessage.take(600)}"
          Already remembered facts: $existingBlock
          
          Extract 0 to 2 concise, durable personal facts (preferences, projects, devices, goals, habits, name/role) stated by the user that are NOT already remembered.
          Never extract passwords, secrets, or transient greetings.
          Return ONLY a JSON array like:
          [{"fact": "Prefers concise dark-mode UI designs", "category": "Preference"}]
          If nothing durable should be saved, return [].
          """.trimIndent()

        val raw =
          researchEngine.queryCallerIdSource(
            sourceIndex = 1,
            systemInstruction =
              "You are Vesper Personal Memory Extractor. Output strictly valid JSON arrays of durable personal facts and categories (Preference, Project, Device, Goal, Habit, Personal).",
            prompt = prompt,
          )
        parseAiFactsJson(raw)
      }.getOrNull()

    if (!aiExtracted.isNullOrEmpty()) return aiExtracted
    return extractFactsLocally(userMessage)
  }

  internal fun parseAiFactsJson(raw: String): List<Pair<String, String>> {
    val start = raw.indexOf('[')
    val end = raw.lastIndexOf(']')
    if (start < 0 || end <= start) return emptyList()
    return runCatching {
      val array = JSONArray(raw.substring(start, end + 1))
      buildList {
        for (i in 0 until minOf(array.length(), 2)) {
          val obj = array.optJSONObject(i) ?: continue
          val fact = obj.optString("fact").trim()
          val category = obj.optString("category").trim().ifBlank { "Personal" }
          if (fact.length >= 6 && SENSITIVE_EXCLUSION_PATTERNS.none { fact.lowercase().contains(it) }) {
            add(fact to category)
          }
        }
      }
    }.getOrDefault(emptyList())
  }

  fun extractFactsLocally(userMessage: String): List<Pair<String, String>> {
    val clean = userMessage.trim().replace(Regex("\\s+"), " ")
    if (!looksLikePersonalInfo(clean)) return emptyList()

    val sentences =
      clean
        .split(Regex("[.!?\n]+"))
        .map { it.trim() }
        .filter { looksLikePersonalInfo(it) }
        .take(2)

    return sentences.mapNotNull { sentence ->
      val trimmed =
        sentence
          .removePrefix("Remember that ")
          .removePrefix("remember that ")
          .removePrefix("Keep in mind ")
          .removePrefix("keep in mind ")
          .trim()
          .take(120)
      if (trimmed.length < 6) {
        null
      } else {
        val lower = trimmed.lowercase()
        val category =
          when {
            lower.contains("prefer") || lower.contains("like") || lower.contains("favorite") || lower.contains("love") ->
              "Preference"
            lower.contains("project") || lower.contains("building") || lower.contains("working on") || lower.contains("app") ->
              "Project"
            lower.contains("phone") || lower.contains("pixel") || lower.contains("iphone") || lower.contains("laptop") || lower.contains("use ") ->
              "Device"
            lower.contains("goal") || lower.contains("want to") || lower.contains("aim") ->
              "Goal"
            lower.contains("usually") || lower.contains("every ") ->
              "Habit"
            else -> "Personal"
          }
        val normalized =
          trimmed.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
        normalized to category
      }
    }
  }

  fun buildPersonalContext(
    prefs: PersonalIntelligencePrefs,
    activeThreadId: String?,
    threads: List<ConversationThread>,
    recentNotifications: List<LocalNotificationMessage>,
    recentDeliverableNames: List<String>,
  ): String {
    if (!prefs.enabled) return ""

    return buildString {
      if (prefs.memories.isNotEmpty()) {
        appendLine("Saved Personal Intelligence Memories about the user:")
        prefs.memories.take(20).forEach { fact ->
          appendLine("- [${fact.category}] ${fact.text}")
        }
      }

      if (prefs.usePastChatHistory) {
        val otherThreads = threads.filterNot { it.id == activeThreadId }.take(4)
        val activeMessages =
          threads.firstOrNull { it.id == activeThreadId }?.messages?.takeLast(4).orEmpty()

        if (activeMessages.isNotEmpty()) {
          appendLine()
          appendLine("Current Conversation Context:")
          activeMessages.forEach { msg ->
            val role = if (msg.isUser) "User" else "Vesper"
            appendLine("- $role: ${msg.text.replace('\n', ' ').take(180)}")
          }
        }
        if (otherThreads.isNotEmpty()) {
          appendLine()
          appendLine("Recent Past Chat Topics:")
          otherThreads.forEach { thread ->
            appendLine("- ${thread.title}: ${thread.preview}")
          }
        }
      }

      if (prefs.useGmailAndFilesContext) {
        val gmailNotes =
          recentNotifications.filter { it.appName.equals("Gmail", ignoreCase = true) }.take(4)
        if (gmailNotes.isNotEmpty() || recentDeliverableNames.isNotEmpty()) {
          appendLine()
          appendLine("Connected Gmail & Files Context:")
          recentDeliverableNames.take(4).forEach { fileName ->
            appendLine("- Generated Deliverable File: $fileName")
          }
          gmailNotes.forEach { mail ->
            appendLine("- Gmail (${mail.sender}): ${mail.body.take(120)}")
          }
        }
      }
    }.trim()
  }
}
