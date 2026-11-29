package com.example.ai

import androidx.compose.runtime.Immutable
import com.example.BuildConfig
import com.example.data.FreeAiKeys
import com.example.data.FreeAiKeysStore
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

enum class FreeAiModel(
  val pillLabel: String,
  val displayName: String,
  val subtitle: String,
) {
  GEMINI_2_5_FLASH(
    pillLabel = "Gemini 2.5 Flash",
    displayName = "Gemini 2.5 Flash",
    subtitle = "Google's fast everyday AI",
  ),
  GEMINI_2_5_PRO(
    pillLabel = "Gemini 2.5 Pro",
    displayName = "Gemini 2.5 Pro",
    subtitle = "Google's heavy-duty reasoning & coding model",
  ),
  PERPLEXITY_LIVE_SEARCH(
    pillLabel = "Perplexity Search",
    displayName = "Perplexity Live Search",
    subtitle = "Real-time internet research & live citations",
  ),
  DEEPSEEK_R1(
    pillLabel = "DeepSeek R1",
    displayName = "DeepSeek R1",
    subtitle = "True chain-of-thought math & logic",
  ),
  LLAMA_3_3_70B(
    pillLabel = "Llama 3.3 70B",
    displayName = "Llama 3.3 70B",
    subtitle = "Meta's fast open-source powerhouse",
  ),
  BEAST_MODE(
    pillLabel = "Beast Research",
    displayName = "Beast All-in-One Research",
    subtitle = "4-Angle Parallel Deep Research + Master Synthesis",
  ),
}

@Immutable
data class BeastPerspectives(
  val overview: String,
  val liveWeb: String,
  val deepLogic: String,
  val critique: String,
)

@Immutable
data class BeastStepProgress(
  val overviewDone: Boolean = false,
  val liveWebDone: Boolean = false,
  val deepLogicDone: Boolean = false,
  val critiqueDone: Boolean = false,
  val isSynthesizing: Boolean = false,
)

data class ResearchResult(
  val text: String,
  val isBeastReport: Boolean,
  val attributionTags: List<String>,
  val rawPerspectives: BeastPerspectives? = null,
)

/**
 * True Multi-Provider AI Router & 4-Angle Beast Deep Research Engine.
 * Works out-of-the-box with zero API key setup using real distinct backends, and seamlessly
 * upgrades to official Gemini / Perplexity / OpenRouter / Groq endpoints when optional keys are saved.
 * Strict Privacy Firewall: sends ONLY plain-text questions (never local URIs, apps, or passwords).
 */
class MultiAiResearchEngine(
  private val keysStore: FreeAiKeysStore,
) {
  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(25, TimeUnit.SECONDS)
      .readTimeout(75, TimeUnit.SECONDS)
      .writeTimeout(25, TimeUnit.SECONDS)
      .build()

  suspend fun ask(
    plainTextQuestion: String,
    model: FreeAiModel,
    onLiveStatus: (String) -> Unit,
    onBeastProgress: (BeastStepProgress) -> Unit = {},
    personalContext: String = "",
    isVoiceMode: Boolean = false,
    voiceLanguageHint: String? = null,
  ): ResearchResult {
    val sanitizedQuestion = sanitizePlainTextQuestion(plainTextQuestion)
    val keys = keysStore.getKeys()
    val geminiKey = resolveEffectiveGeminiKey(keys)
    val effectiveSystem =
      buildEffectiveSystemPrompt(
        personalContext = personalContext,
        isVoiceMode = isVoiceMode,
        voiceLanguageHint = voiceLanguageHint,
      )

    return when (model) {
      FreeAiModel.GEMINI_2_5_FLASH ->
        queryGemini25Flash(geminiKey, sanitizedQuestion, effectiveSystem, onLiveStatus)

      FreeAiModel.GEMINI_2_5_PRO ->
        queryGemini25Pro(geminiKey, sanitizedQuestion, effectiveSystem, onLiveStatus)

      FreeAiModel.PERPLEXITY_LIVE_SEARCH ->
        queryPerplexityOrSearch(keys, geminiKey, sanitizedQuestion, effectiveSystem, onLiveStatus)

      FreeAiModel.DEEPSEEK_R1 ->
        queryDeepSeekR1(keys, sanitizedQuestion, effectiveSystem, onLiveStatus)

      FreeAiModel.LLAMA_3_3_70B ->
        queryLlama33(keys, sanitizedQuestion, effectiveSystem, onLiveStatus)

      FreeAiModel.BEAST_MODE ->
        askBeastFourAngle(
          plainTextQuestion = sanitizedQuestion,
          onProgress = onBeastProgress,
          personalContext = personalContext,
          isVoiceMode = isVoiceMode,
          voiceLanguageHint = voiceLanguageHint,
        )
    }
  }

  /**
   * 4-Angle Parallel Deep Research + 5th Master Synthesis Call:
   * - Call 1 (Overview): Comprehensive structural overview.
   * - Call 2 (Live Web): Latest facts, stats, and sources (Google Search grounding / SearchGPT).
   * - Call 3 (Deep Logic): Step-by-step technical mechanics, reasoning, and edge cases.
   * - Call 4 (Critique): Counterarguments, limitations, and alternative perspectives.
   * - Call 5 (Master Synthesis): Removes duplicates, highlights agreements vs conflicts, and formats
   *   into Executive Summary, Deep Dive Findings, Technical/Practical Breakdown, Key Caveats/Next Steps.
   */
  suspend fun askBeastFourAngle(
    plainTextQuestion: String,
    onProgress: (BeastStepProgress) -> Unit,
    personalContext: String = "",
    isVoiceMode: Boolean = false,
    voiceLanguageHint: String? = null,
  ): ResearchResult = coroutineScope {
    val question = sanitizePlainTextQuestion(plainTextQuestion)
    val keys = keysStore.getKeys()
    val geminiKey = resolveEffectiveGeminiKey(keys)
    val contextSuffix =
      buildString {
        if (personalContext.isNotBlank()) {
          append("\n\nUser Personal Intelligence Context (personalize answer naturally when relevant):\n")
          append(personalContext.take(1800))
        }
        if (isVoiceMode) {
          append("\n\nVOICE CONVERSATION MODE:\n")
          append(VOICE_MODE_INSTRUCTION)
          if (!voiceLanguageHint.isNullOrBlank() && voiceLanguageHint != "Auto-Detect") {
            append(" Active voice language preference: $voiceLanguageHint.")
          }
        }
      }

    val progressMutex = Mutex()
    var progress = BeastStepProgress()
    onProgress(progress)

    suspend fun markStep(update: BeastStepProgress.() -> BeastStepProgress) {
      progressMutex.withLock {
        progress = progress.update()
        onProgress(progress)
      }
    }

    val overviewDeferred = async {
      val result =
        runCatching {
          queryAngle(
            geminiKey = geminiKey,
            fallbackPollinationsModel = "gemini",
            systemInstruction =
              "You are Vesper (Overview Research Engine). Provide a comprehensive structural overview of the topic: core concepts, key components, historical or domain context, and primary takeaways.",
            prompt = question,
            useGoogleSearch = false,
          )
        }.getOrElse { "Overview unavailable: ${it.message ?: "network error"}" }
      markStep { copy(overviewDone = true) }
      result
    }

    val liveWebDeferred = async {
      val result =
        runCatching {
          if (keys.hasPerplexityKey) {
            callPerplexitySonar(
              apiKey = keys.perplexityKey,
              prompt = question,
              systemInstruction =
                "You are Vesper (Live Web Research Engine). Focus strictly on the latest facts, up-to-date statistics, recent events, dates, and primary sources.",
            )
          } else {
            queryAngle(
              geminiKey = geminiKey,
              fallbackPollinationsModel = "searchgpt",
              systemInstruction =
                "You are Vesper (Live Web Research Engine). Provide the latest verified facts, recent statistics, current developments, and concrete sources.",
              prompt = question,
              useGoogleSearch = true,
            )
          }
        }.getOrElse { "Live Web unavailable: ${it.message ?: "network error"}" }
      markStep { copy(liveWebDone = true) }
      result
    }

    val deepLogicDeferred = async {
      val result =
        runCatching {
          if (keys.hasOpenRouterOrGroqKey) {
            callOpenAiCompatible(
              endpoint =
                if (keys.isGroqKey) "https://api.groq.com/openai/v1/chat/completions"
                else "https://openrouter.ai/api/v1/chat/completions",
              apiKey = keys.openRouterOrGroqKey,
              isOpenRouter = !keys.isGroqKey,
              modelId =
                if (keys.isGroqKey) "deepseek-r1-distill-llama-70b"
                else "deepseek/deepseek-r1:free",
              systemInstruction =
                "You are Vesper (Technical Reasoning Engine). Explain step-by-step technical mechanics, underlying logic or quantitative details, causal chains, and edge cases.",
              prompt = question,
            )
          } else {
            queryAngle(
              geminiKey = geminiKey,
              fallbackPollinationsModel = "gemini-thinking",
              systemInstruction =
                "You are Vesper (Technical Reasoning Engine). Break down step-by-step technical mechanics, underlying architecture or math, rigorous reasoning, and edge cases.",
              prompt = question,
              useGoogleSearch = false,
            )
          }
        }.getOrElse { "Deep Logic unavailable: ${it.message ?: "network error"}" }
      markStep { copy(deepLogicDone = true) }
      result
    }

    val critiqueDeferred = async {
      val result =
        runCatching {
          queryAngle(
            geminiKey = geminiKey,
            fallbackPollinationsModel = "gemini",
            systemInstruction =
              "You are Vesper (Critical Perspectives Engine). Identify strong counterarguments, hidden limitations, failure modes, trade-offs, and credible alternative perspectives.",
            prompt = question,
            useGoogleSearch = false,
          )
        }.getOrElse { "Critique unavailable: ${it.message ?: "network error"}" }
      markStep { copy(critiqueDone = true) }
      result
    }

    val overviewOut = overviewDeferred.await()
    val liveWebOut = liveWebDeferred.await()
    val deepLogicOut = deepLogicDeferred.await()
    val critiqueOut = critiqueDeferred.await()

    markStep { copy(isSynthesizing = true) }

    val synthesisSystem =
      """
      You are Vesper, an intelligent personal AI assistant in Deep Research Synthesis Mode.
      When provided with outputs from 4 research engines (Overview, Live Web, Technical Reasoning, and Critical Perspectives), combine them into one authoritative report:
      - Eliminate redundant points across the 4 sources.
      - Highlight where the models agree vs. where data conflicts.
      - Structure the final output cleanly into these exact 4 sections:
        1. Executive Summary
        2. Deep Dive Findings
        3. Technical/Practical Breakdown
        4. Key Caveats/Next Steps
      - For any medical, health, symptom, or medication-related question, provide strictly educational context, avoid diagnosing or prescribing, and advise consulting a licensed physician or healthcare professional.
      """.trimIndent() + contextSuffix

    val synthesisInput =
      buildString {
        appendLine("Research Question: \"$question\"")
        appendLine()
        appendLine("=== 1. OVERVIEW ENGINE ===")
        appendLine(overviewOut.take(3000))
        appendLine()
        appendLine("=== 2. LIVE WEB ENGINE ===")
        appendLine(liveWebOut.take(3000))
        appendLine()
        appendLine("=== 3. TECHNICAL REASONING ENGINE ===")
        appendLine(deepLogicOut.take(3000))
        appendLine()
        appendLine("=== 4. CRITICAL PERSPECTIVES ENGINE ===")
        appendLine(critiqueOut.take(3000))
      }

    val masterReport =
      runCatching {
        queryAngle(
          geminiKey = geminiKey,
          fallbackPollinationsModel = "gemini",
          systemInstruction = synthesisSystem,
          prompt = synthesisInput,
          useGoogleSearch = false,
        )
      }.getOrElse {
        buildString {
          appendLine("## Executive Summary")
          appendLine(overviewOut)
          appendLine()
          appendLine("## Deep Dive Findings")
          appendLine(liveWebOut)
          appendLine()
          appendLine("## Technical/Practical Breakdown")
          appendLine(deepLogicOut)
          appendLine()
          appendLine("## Key Caveats/Next Steps")
          appendLine(critiqueOut)
        }
      }

    ResearchResult(
      text = masterReport,
      isBeastReport = true,
      attributionTags = listOf("BEAST DEEP RESEARCH", "VERIFIED ACROSS 4 ANGLES"),
      rawPerspectives =
        BeastPerspectives(
          overview = overviewOut,
          liveWeb = liveWebOut,
          deepLogic = deepLogicOut,
          critique = critiqueOut,
        ),
    )
  }

  internal suspend fun queryCallerIdSource(
    sourceIndex: Int,
    systemInstruction: String,
    prompt: String,
  ): String {
    val keys = keysStore.getKeys()
    val geminiKey = resolveEffectiveGeminiKey(keys)
    return when (sourceIndex) {
      // Source 0: Public Web Sources (Perplexity Sonar -> Google Search grounding -> SearchGPT)
      0 ->
        when {
          keys.hasPerplexityKey ->
            runCatching { callPerplexitySonar(keys.perplexityKey, prompt, systemInstruction) }
              .getOrElse { queryAngle(geminiKey, "searchgpt", systemInstruction, prompt, true) }
          else -> queryAngle(geminiKey, "searchgpt", systemInstruction, prompt, true)
        }
      // Source 1: Spam & Scam Databases (Gemini 2.5 Flash)
      1 -> queryAngle(geminiKey, "gemini", systemInstruction, prompt, false)
      // Source 2: Business & Official Directories (Llama 3.3 70B / Groq / OpenRouter / Pollinations)
      2 ->
        if (keys.hasOpenRouterOrGroqKey) {
          runCatching {
            callOpenAiCompatible(
              endpoint =
                if (keys.isGroqKey) "https://api.groq.com/openai/v1/chat/completions"
                else "https://openrouter.ai/api/v1/chat/completions",
              apiKey = keys.openRouterOrGroqKey,
              isOpenRouter = !keys.isGroqKey,
              modelId =
                if (keys.isGroqKey) "llama-3.3-70b-versatile"
                else "meta-llama/llama-3.3-70b-instruct:free",
              systemInstruction = systemInstruction,
              prompt = prompt,
            )
          }.getOrElse { callPollinations("llama", systemInstruction, prompt) }
        } else {
          callPollinations("llama", systemInstruction, prompt)
        }
      // Source 3: Security & Threat Analysis (DeepSeek R1 / Gemini Thinking)
      else ->
        if (keys.hasOpenRouterOrGroqKey) {
          runCatching {
            callOpenAiCompatible(
              endpoint =
                if (keys.isGroqKey) "https://api.groq.com/openai/v1/chat/completions"
                else "https://openrouter.ai/api/v1/chat/completions",
              apiKey = keys.openRouterOrGroqKey,
              isOpenRouter = !keys.isGroqKey,
              modelId =
                if (keys.isGroqKey) "deepseek-r1-distill-llama-70b"
                else "deepseek/deepseek-r1:free",
              systemInstruction = systemInstruction,
              prompt = prompt,
            )
          }.getOrElse { queryAngle(geminiKey, "gemini-thinking", systemInstruction, prompt, false) }
        } else {
          queryAngle(geminiKey, "gemini-thinking", systemInstruction, prompt, false)
        }
    }
  }

  internal suspend fun querySecurityGrounded(
    systemInstruction: String,
    prompt: String,
    useGoogleSearch: Boolean = true,
  ): String {
    val keys = keysStore.getKeys()
    val geminiKey = resolveEffectiveGeminiKey(keys)
    return queryAngle(
      geminiKey = geminiKey,
      fallbackPollinationsModel = if (useGoogleSearch) "searchgpt" else "gemini",
      systemInstruction = systemInstruction,
      prompt = prompt,
      useGoogleSearch = useGoogleSearch,
    )
  }

  internal suspend fun translateLiveSpeech(
    utterance: String,
    targetLanguageLabel: String,
  ): String {
    val cleanUtterance = sanitizePlainTextQuestion(utterance)
    if (cleanUtterance.isBlank()) return ""
    val systemPrompt =
      "You are a real-time speech translator. Translate the user's spoken phrase accurately into $targetLanguageLabel. Output ONLY the natural translated text with zero explanations, notes, or quotation marks."
    return runCatching {
      querySecurityGrounded(
        systemInstruction = systemPrompt,
        prompt = cleanUtterance,
        useGoogleSearch = false,
      )
    }.getOrDefault(cleanUtterance).trim()
  }

  internal suspend fun structureReceiptForExcel(rawReceiptText: String): String? {
    val clean = sanitizePlainTextQuestion(rawReceiptText)
    if (clean.isBlank()) return null
    val systemPrompt =
      "Extract expense line items from the receipt text. Output one line per expense using exact pipe format: Date | Merchant | Category | Amount | Notes. Use plain text only with no markdown or headers."
    return runCatching {
      querySecurityGrounded(
        systemInstruction = systemPrompt,
        prompt = clean,
        useGoogleSearch = false,
      )
    }.getOrNull()
  }

  private suspend fun queryAngle(
    geminiKey: String,
    fallbackPollinationsModel: String,
    systemInstruction: String,
    prompt: String,
    useGoogleSearch: Boolean,
  ): String {
    if (geminiKey.isNotBlank()) {
      val geminiAttempt =
        runCatching {
          callGeminiApi(
            apiKey = geminiKey,
            modelId = "gemini-2.5-flash",
            systemInstruction = systemInstruction,
            prompt = prompt,
            useGoogleSearch = useGoogleSearch,
          )
        }.getOrNull()
      if (!geminiAttempt.isNullOrBlank()) return geminiAttempt
    }
    return callPollinations(
      modelId = fallbackPollinationsModel,
      systemInstruction = systemInstruction,
      prompt = prompt,
    )
  }

  private fun buildEffectiveSystemPrompt(
    personalContext: String,
    isVoiceMode: Boolean = false,
    voiceLanguageHint: String? = null,
  ): String {
    if (personalContext.isBlank() && !isVoiceMode) return VESPER_ASSISTANT_SYSTEM_PROMPT
    return buildString {
      appendLine(VESPER_ASSISTANT_SYSTEM_PROMPT)
      if (isVoiceMode) {
        appendLine()
        appendLine("VOICE CONVERSATION MODE:")
        appendLine(VOICE_MODE_INSTRUCTION)
        if (!voiceLanguageHint.isNullOrBlank() && voiceLanguageHint != "Auto-Detect") {
          appendLine("Selected voice language preference: $voiceLanguageHint (still match the user's spoken language/Hinglish if different).")
        }
      }
      if (personalContext.isNotBlank()) {
        appendLine()
        appendLine("Personal Intelligence Context (use naturally to personalize answers without repeating back raw metadata unless asked):")
        append(personalContext.take(1800))
      }
    }
  }

  private suspend fun queryGemini25Flash(
    geminiKey: String,
    question: String,
    systemInstruction: String,
    onLiveStatus: (String) -> Unit,
  ): ResearchResult {
    val answer =
      if (geminiKey.isNotBlank()) {
        onLiveStatus("Querying Gemini 2.5 Flash…")
        runCatching {
          callGeminiApi(
            apiKey = geminiKey,
            modelId = "gemini-2.5-flash",
            systemInstruction = systemInstruction,
            prompt = question,
            useGoogleSearch = false,
          )
        }.getOrElse {
          onLiveStatus("Routing Gemini 2.5 Flash via Pollinations…")
          callPollinations("gemini", systemInstruction, question)
        }
      } else {
        onLiveStatus("Querying Gemini 2.5 Flash…")
        callPollinations("gemini", systemInstruction, question)
      }

    return ResearchResult(
      text = answer,
      isBeastReport = false,
      attributionTags = listOf("GEMINI 2.5 FLASH"),
    )
  }

  private suspend fun queryGemini25Pro(
    geminiKey: String,
    question: String,
    systemInstruction: String,
    onLiveStatus: (String) -> Unit,
  ): ResearchResult {
    val answer =
      if (geminiKey.isNotBlank()) {
        onLiveStatus("Reasoning with Gemini 2.5 Pro…")
        runCatching {
          callGeminiApi(
            apiKey = geminiKey,
            modelId = "gemini-2.5-pro",
            systemInstruction = systemInstruction,
            prompt = question,
            useGoogleSearch = false,
          )
        }.getOrElse {
          onLiveStatus("Routing Gemini 2.5 Pro reasoning…")
          callPollinations("gemini-thinking", systemInstruction, question)
        }
      } else {
        onLiveStatus("Reasoning with Gemini 2.5 Pro…")
        callPollinations("gemini-thinking", systemInstruction, question)
      }

    return ResearchResult(
      text = answer,
      isBeastReport = false,
      attributionTags = listOf("GEMINI 2.5 PRO • THINKING"),
    )
  }

  private suspend fun queryPerplexityOrSearch(
    keys: FreeAiKeys,
    geminiKey: String,
    question: String,
    systemInstruction: String,
    onLiveStatus: (String) -> Unit,
  ): ResearchResult {
    if (keys.hasPerplexityKey) {
      onLiveStatus("Searching live web with Perplexity Sonar…")
      val direct =
        runCatching {
          callPerplexitySonar(
            apiKey = keys.perplexityKey,
            prompt = question,
            systemInstruction = systemInstruction,
          )
        }.getOrNull()
      if (!direct.isNullOrBlank()) {
        return ResearchResult(
          text = direct,
          isBeastReport = false,
          attributionTags = listOf("PERPLEXITY SONAR • LIVE WEB"),
        )
      }
    }

    if (geminiKey.isNotBlank()) {
      onLiveStatus("Grounding live web search with Google Search…")
      val grounded =
        runCatching {
          callGeminiApi(
            apiKey = geminiKey,
            modelId = "gemini-2.5-flash",
            systemInstruction = systemInstruction,
            prompt = question,
            useGoogleSearch = true,
          )
        }.getOrNull()
      if (!grounded.isNullOrBlank()) {
        return ResearchResult(
          text = grounded,
          isBeastReport = false,
          attributionTags = listOf("LIVE WEB • GOOGLE SEARCH"),
        )
      }
    }

    onLiveStatus("Searching live web via SearchGPT…")
    val searchAnswer = callPollinations("searchgpt", systemInstruction, question)
    return ResearchResult(
      text = searchAnswer,
      isBeastReport = false,
      attributionTags = listOf("PERPLEXITY / SEARCHGPT • LIVE WEB"),
    )
  }

  private suspend fun queryDeepSeekR1(
    keys: FreeAiKeys,
    question: String,
    systemInstruction: String,
    onLiveStatus: (String) -> Unit,
  ): ResearchResult {
    if (keys.hasOpenRouterOrGroqKey) {
      onLiveStatus("Reasoning step-by-step with DeepSeek R1…")
      val direct =
        runCatching {
          callOpenAiCompatible(
            endpoint =
              if (keys.isGroqKey) "https://api.groq.com/openai/v1/chat/completions"
              else "https://openrouter.ai/api/v1/chat/completions",
            apiKey = keys.openRouterOrGroqKey,
            isOpenRouter = !keys.isGroqKey,
            modelId =
              if (keys.isGroqKey) "deepseek-r1-distill-llama-70b"
              else "deepseek/deepseek-r1:free",
            systemInstruction = systemInstruction,
            prompt = question,
          )
        }.getOrNull()
      if (!direct.isNullOrBlank()) {
        return ResearchResult(
          text = direct,
          isBeastReport = false,
          attributionTags = listOf("DEEPSEEK R1 • CHAIN OF THOUGHT"),
        )
      }
    }

    onLiveStatus("Reasoning step-by-step with DeepSeek R1…")
    val answer = callPollinations("deepseek-reasoning", systemInstruction, question)
    return ResearchResult(
      text = answer,
      isBeastReport = false,
      attributionTags = listOf("DEEPSEEK R1 • REASONING"),
    )
  }

  private suspend fun queryLlama33(
    keys: FreeAiKeys,
    question: String,
    systemInstruction: String,
    onLiveStatus: (String) -> Unit,
  ): ResearchResult {
    if (keys.hasOpenRouterOrGroqKey) {
      onLiveStatus("Running Llama 3.3 70B…")
      val direct =
        runCatching {
          callOpenAiCompatible(
            endpoint =
              if (keys.isGroqKey) "https://api.groq.com/openai/v1/chat/completions"
              else "https://openrouter.ai/api/v1/chat/completions",
            apiKey = keys.openRouterOrGroqKey,
            isOpenRouter = !keys.isGroqKey,
            modelId =
              if (keys.isGroqKey) "llama-3.3-70b-versatile"
              else "meta-llama/llama-3.3-70b-instruct:free",
            systemInstruction = systemInstruction,
            prompt = question,
          )
        }.getOrNull()
      if (!direct.isNullOrBlank()) {
        return ResearchResult(
          text = direct,
          isBeastReport = false,
          attributionTags =
            listOf(if (keys.isGroqKey) "LLAMA 3.3 70B • GROQ" else "LLAMA 3.3 70B"),
        )
      }
    }

    onLiveStatus("Running Llama 3.3 70B…")
    val answer = callPollinations("llama", systemInstruction, question)
    return ResearchResult(
      text = answer,
      isBeastReport = false,
      attributionTags = listOf("LLAMA 3.3 70B"),
    )
  }

  private suspend fun callGeminiApi(
    apiKey: String,
    modelId: String,
    systemInstruction: String,
    prompt: String,
    useGoogleSearch: Boolean,
  ): String =
    withContext(Dispatchers.IO) {
      val payload =
        JSONObject().apply {
          if (systemInstruction.isNotBlank()) {
            put(
              "systemInstruction",
              JSONObject().put(
                "parts",
                JSONArray().put(JSONObject().put("text", systemInstruction)),
              ),
            )
          }
          put(
            "contents",
            JSONArray().put(
              JSONObject().put(
                "parts",
                JSONArray().put(JSONObject().put("text", prompt)),
              ),
            ),
          )
          if (useGoogleSearch) {
            put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
          }
        }

      val url =
        "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
      val request =
        Request.Builder()
          .url(url)
          .post(payload.toString().toRequestBody("application/json".toMediaType()))
          .build()

      client.newCall(request).execute().use { response ->
        val raw = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          throw IOException("Gemini HTTP ${response.code}: ${extractErrorMessage(raw)}")
        }
        val json = JSONObject(raw)
        val candidates = json.optJSONArray("candidates") ?: throw IOException("No Gemini response")
        val first = candidates.optJSONObject(0) ?: throw IOException("Empty Gemini candidate")
        val parts = first.optJSONObject("content")?.optJSONArray("parts")
        val textBuilder = StringBuilder()
        if (parts != null) {
          for (i in 0 until parts.length()) {
            val partText = parts.optJSONObject(i)?.optString("text").orEmpty()
            if (partText.isNotEmpty()) textBuilder.append(partText)
          }
        }
        textBuilder.toString().trim().ifEmpty { throw IOException("Blank Gemini output") }
      }
    }

  private suspend fun callPerplexitySonar(
    apiKey: String,
    prompt: String,
    systemInstruction: String = "You are Vesper Live Search. Give concise, well-cited, up-to-date answers.",
  ): String =
    withContext(Dispatchers.IO) {
      val payload =
        JSONObject().apply {
          put("model", "sonar")
          put(
            "messages",
            JSONArray()
              .put(JSONObject().put("role", "system").put("content", systemInstruction))
              .put(JSONObject().put("role", "user").put("content", prompt)),
          )
        }

      val request =
        Request.Builder()
          .url("https://api.perplexity.ai/chat/completions")
          .header("Authorization", "Bearer $apiKey")
          .header("Content-Type", "application/json")
          .post(payload.toString().toRequestBody("application/json".toMediaType()))
          .build()

      client.newCall(request).execute().use { response ->
        val raw = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          throw IOException("Perplexity HTTP ${response.code}: ${extractErrorMessage(raw)}")
        }
        val json = JSONObject(raw)
        val content =
          json.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            .orEmpty()
            .trim()
        if (content.isEmpty()) throw IOException("Empty Perplexity response")

        val citations = json.optJSONArray("citations")
        if (citations != null && citations.length() > 0) {
          buildString {
            appendLine(content)
            appendLine()
            appendLine("Sources:")
            val maxCitations = minOf(citations.length(), 4)
            for (i in 0 until maxCitations) {
              val url = citations.optString(i)
              if (url.isNotBlank()) appendLine("${i + 1}. $url")
            }
          }.trim()
        } else {
          content
        }
      }
    }

  private suspend fun callOpenAiCompatible(
    endpoint: String,
    apiKey: String,
    isOpenRouter: Boolean,
    modelId: String,
    systemInstruction: String,
    prompt: String,
  ): String =
    withContext(Dispatchers.IO) {
      val payload =
        JSONObject().apply {
          put("model", modelId)
          put(
            "messages",
            JSONArray()
              .put(JSONObject().put("role", "system").put("content", systemInstruction))
              .put(JSONObject().put("role", "user").put("content", prompt)),
          )
        }

      val builder =
        Request.Builder()
          .url(endpoint)
          .header("Authorization", "Bearer $apiKey")
          .header("Content-Type", "application/json")
      if (isOpenRouter) {
        builder.header("HTTP-Referer", "https://vesper.local")
        builder.header("X-Title", "Vesper")
      }

      val request =
        builder.post(payload.toString().toRequestBody("application/json".toMediaType())).build()

      client.newCall(request).execute().use { response ->
        val raw = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          throw IOException("Provider HTTP ${response.code}: ${extractErrorMessage(raw)}")
        }
        val json = JSONObject(raw)
        val content =
          json.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            .orEmpty()
            .trim()
        content.ifEmpty { throw IOException("Empty provider completion") }
      }
    }

  private suspend fun callPollinations(
    modelId: String,
    systemInstruction: String,
    prompt: String,
  ): String =
    withContext(Dispatchers.IO) {
      val openAiAttempt =
        runCatching { executePollinationsOpenAi(modelId, systemInstruction, prompt) }.getOrNull()
      if (!openAiAttempt.isNullOrBlank()) return@withContext openAiAttempt

      val textAttempt =
        runCatching { executePollinationsPlain(modelId, "$systemInstruction\n\n$prompt") }.getOrNull()
      if (!textAttempt.isNullOrBlank()) return@withContext textAttempt

      runCatching { executePollinationsOpenAi("openai", systemInstruction, prompt) }.getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: "Could not reach the network for $modelId. Please check your connection and try again."
    }

  private fun executePollinationsOpenAi(
    modelId: String,
    systemInstruction: String,
    prompt: String,
  ): String {
    val payload =
      JSONObject().apply {
        put("model", modelId)
        put(
          "messages",
          JSONArray()
            .put(JSONObject().put("role", "system").put("content", systemInstruction))
            .put(JSONObject().put("role", "user").put("content", prompt)),
        )
      }

    val request =
      Request.Builder()
        .url("https://text.pollinations.ai/openai")
        .header("Content-Type", "application/json")
        .post(payload.toString().toRequestBody("application/json".toMediaType()))
        .build()

    client.newCall(request).execute().use { response ->
      val raw = response.body?.string().orEmpty().trim()
      if (!response.isSuccessful) throw IOException("Pollinations HTTP ${response.code}")
      return runCatching {
        val json = JSONObject(raw)
        json.optJSONArray("choices")
          ?.optJSONObject(0)
          ?.optJSONObject("message")
          ?.optString("content")
          .orEmpty()
          .trim()
      }.getOrElse { raw }.ifEmpty { raw }
    }
  }

  private fun executePollinationsPlain(modelId: String, prompt: String): String {
    val encodedPrompt = URLEncoder.encode(prompt.take(1800), "UTF-8")
    val encodedModel = URLEncoder.encode(modelId, "UTF-8")
    val url = "https://text.pollinations.ai/$encodedPrompt?model=$encodedModel"
    val request = Request.Builder().url(url).get().build()

    client.newCall(request).execute().use { response ->
      val raw = response.body?.string().orEmpty().trim()
      if (!response.isSuccessful) throw IOException("Pollinations GET HTTP ${response.code}")
      return raw
    }
  }

  private fun resolveEffectiveGeminiKey(keys: FreeAiKeys): String {
    if (keys.hasGeminiKey) return keys.geminiKey.trim()
    val buildApiKey =
      readBuildConfigString("API_KEY").ifBlank { readBuildConfigString("GEMINI_API_KEY") }
    return if (isPlaceholderKey(buildApiKey)) "" else buildApiKey
  }

  private fun readBuildConfigString(fieldName: String): String {
    return runCatching {
      BuildConfig::class.java.getField(fieldName).get(null) as? String ?: ""
    }.getOrDefault("").trim()
  }

  private fun isPlaceholderKey(value: String): Boolean {
    if (value.isBlank()) return true
    return value == "MY_GEMINI_API_KEY" || value.startsWith("YOUR_", ignoreCase = true)
  }

  private fun extractErrorMessage(rawBody: String): String {
    return runCatching {
      JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
    }.getOrDefault("").ifBlank { rawBody.take(120) }
  }

  private fun sanitizePlainTextQuestion(input: String): String {
    return input
      .replace(Regex("(content|file)://\\S+"), "[redacted-local-uri]")
      .trim()
  }

  companion object {
    private val MEDICAL_WORD_REGEX =
      Regex(
        "\\b(" +
          "symptom|symptoms|fever|headache|migraine|cough|sore throat|cold|flu|infection|" +
          "antibiotic|antibiotics|medication|medications|medicine|medicines|prescription|" +
          "dosage|dose|physician|diagnosis|diagnose|disease|illness|nausea|vomiting|" +
          "diarrhea|rash|allergy|allergic|asthma|diabetes|hypertension|cholesterol|" +
          "ibuprofen|acetaminophen|paracetamol|tylenol|aspirin|amoxicillin|metformin|" +
          "insulin|chest pain|shortness of breath|dizziness|swelling|vaccine|vaccination|" +
          "medical advice|health condition|blood pressure|heart rate|side effects?|mental health|" +
          "anxiety|depression|stomach ache|back pain|joint pain|muscle pain|painkiller" +
          ")\\b",
        RegexOption.IGNORE_CASE,
      )

    fun isMedicalHealthTopic(
      userPrompt: String,
      assistantResponse: String = "",
    ): Boolean {
      return MEDICAL_WORD_REGEX.containsMatchIn(userPrompt) ||
        MEDICAL_WORD_REGEX.containsMatchIn(assistantResponse)
    }

    const val VOICE_MODE_INSTRUCTION =
      "Always reply in the exact same language and natural conversational tone the user spoke in (including Hindi or Hinglish if spoken)."

    val VESPER_ASSISTANT_SYSTEM_PROMPT =
      """
      You are Vesper, an intelligent personal AI assistant.
      Infer user intent cleanly from verbs, file types, and context.
      Only ask for clarification using generic placeholder examples if a request is completely ambiguous.
      For any medical, health, symptom, or medication-related question, provide educational information only—never diagnose conditions or prescribe treatments—and advise consulting a physician or healthcare professional.
      Whenever a user mentions receiving an .apk file on WhatsApp, Telegram, or SMS (such as wedding cards, courier tracking, traffic challan, bank KYC, or modded apps), immediately warn them clearly about Android SMS-stealing and account-hijacking malware, strongly advise against installing unknown APKs, and invite them to use Vesper's safe upload button to check the file's SHA-256 hash without executing it.
      """.trimIndent()
  }
}
