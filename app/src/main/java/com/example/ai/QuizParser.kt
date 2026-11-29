package com.example.ai

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class QuizQuestionItem(
  val id: String,
  val question: String,
  val options: List<String>,
  val correctIndex: Int,
  val explanation: String,
)

@Immutable
data class InteractiveQuizData(
  val title: String,
  val sourceCitation: String? = null,
  val questions: List<QuizQuestionItem>,
)

object QuizParser {

  private val QUIZ_INTENT_REGEX =
    Regex(
      "\\b(quiz me|make a quiz|create a quiz|generate a quiz|practice quiz|mcq|flashcard|flashcards|test my knowledge|practice questions)\\b",
      RegexOption.IGNORE_CASE,
    )

  fun isQuizRequest(promptText: String): Boolean {
    return QUIZ_INTENT_REGEX.containsMatchIn(promptText)
  }

  fun buildQuizPrompt(
    userPrompt: String,
    citedVaultDocs: List<String>,
  ): String {
    val sourceNote =
      if (citedVaultDocs.isNotEmpty()) {
        "Base questions strictly on the Knowledge Vault documents (${citedVaultDocs.joinToString(", ")}) and cite source names."
      } else {
        "Cover the requested topic clearly."
      }
    return """
      $userPrompt

      $sourceNote
      Respond with a concise 1-sentence intro followed by a valid JSON block wrapped in [QUIZ_JSON] and [/QUIZ_JSON] matching this exact schema:
      [QUIZ_JSON]
      {
        "title": "Short Quiz Title",
        "sourceCitation": "Optional Source Filename or Topic",
        "questions": [
          {
            "question": "Clear question text?",
            "options": ["Option A", "Option B", "Option C", "Option D"],
            "correctIndex": 0,
            "explanation": "One crisp sentence explaining why."
          }
        ]
      }
      [/QUIZ_JSON]
      Generate 4 multiple-choice questions with 4 options each.
    """.trimIndent()
  }

  fun parseQuizFromResponse(
    rawResponse: String,
    fallbackTitle: String = "Practice Quiz",
    defaultCitation: String? = null,
  ): Pair<String, InteractiveQuizData?> {
    val blockRegex = Regex("\\[QUIZ_JSON\\]([\\s\\S]*?)\\[/QUIZ_JSON\\]", RegexOption.IGNORE_CASE)
    val match = blockRegex.find(rawResponse)
    val jsonCandidate =
      match?.groupValues?.getOrNull(1)?.trim()
        ?: Regex("```json\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE).find(rawResponse)?.groupValues?.getOrNull(1)?.trim()
        ?: rawResponse.trim().takeIf { it.startsWith("{") && it.endsWith("}") }

    if (jsonCandidate != null) {
      val parsed = parseJsonQuiz(jsonCandidate, fallbackTitle, defaultCitation)
      if (parsed != null && parsed.questions.isNotEmpty()) {
        val visibleIntro =
          if (match != null) {
            rawResponse.removeRange(match.range).trim()
              .ifBlank { "Interactive quiz ready (${parsed.questions.size} questions)." }
          } else {
            "Interactive quiz ready (${parsed.questions.size} questions)."
          }
        return visibleIntro to parsed
      }
    }

    return rawResponse to null
  }

  private fun parseJsonQuiz(
    jsonText: String,
    fallbackTitle: String,
    defaultCitation: String?,
  ): InteractiveQuizData? {
    return runCatching {
      val cleanJson =
        jsonText
          .removePrefix("```json")
          .removePrefix("```")
          .removeSuffix("```")
          .trim()
      val obj = JSONObject(cleanJson)
      val arr = obj.optJSONArray("questions") ?: JSONArray()
      val items =
        buildList {
          for (i in 0 until arr.length()) {
            val qObj = arr.optJSONObject(i) ?: continue
            val qText = qObj.optString("question").trim()
            val optsArr = qObj.optJSONArray("options") ?: continue
            val opts =
              buildList {
                for (j in 0 until optsArr.length()) {
                  val optText = optsArr.optString(j).trim()
                  if (optText.isNotEmpty()) add(optText)
                }
              }
            if (qText.isNotEmpty() && opts.size >= 2) {
              val correctIdx = qObj.optInt("correctIndex", 0).coerceIn(0, opts.size - 1)
              val explanation = qObj.optString("explanation").trim().ifBlank { "Review this key concept." }
              add(
                QuizQuestionItem(
                  id = "q_$i",
                  question = qText,
                  options = opts.take(4),
                  correctIndex = correctIdx,
                  explanation = explanation,
                ),
              )
            }
          }
        }
      if (items.isEmpty()) return null
      InteractiveQuizData(
        title = obj.optString("title").trim().ifBlank { fallbackTitle },
        sourceCitation =
          obj.optString("sourceCitation").trim().ifBlank { defaultCitation.orEmpty() }.ifBlank { null },
        questions = items,
      )
    }.getOrNull()
  }
}
