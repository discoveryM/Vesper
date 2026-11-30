package com.example.ai

import android.util.Log
import androidx.compose.runtime.Immutable
import com.example.data.FreeAiKeys
import com.example.data.FreeAiKeysStore
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "MultiAiResearchEngine"
private const val MODEL_GEMINI_FLASH = "gemini-3.8-flash"
private const val MODEL_GEMINI_LITE = "gemini-3.5-flash-lite"
private const val AI_TIMEOUT_MS = 40_000L

class MissingAiConfigException(message: String) : IOException(message)

private class AiTimeoutException(message: String, cause: Throwable? = null) : IOException(message, cause)

private fun Throwable.isTimeoutError(): Boolean =
  this is TimeoutCancellationException ||
    this is AiTimeoutException ||
    this is java.net.SocketTimeoutException ||
    this is java.io.InterruptedIOException

enum class FreeAiModel(
  val pillLabel: String,
  val displayName: String,
  val subtitle: String,
) {
  GEMINI_2_5_FLASH(
    pillLabel = "Gemini 3.8 Flash",
    displayName = "Gemini 3.8 Flash",
    subtitle = "Fast everyday responses",
  ),
  GEMINI_2_5_PRO(
    pillLabel = "Gemini 3.8 Pro",
    displayName = "Gemini 3.8 Thinking",
    subtitle = "Deep reasoning & coding",
  ),
  WEB_SEARCH(
    pillLabel = "Web Search",
    displayName = "Live Web Search",
    subtitle = "Real-time Google Search answers",
  ),
  DEEPSEEK_R1(
    pillLabel = "DeepSeek R1",
    displayName = "DeepSeek R1 Reasoning",
    subtitle = "Step-by-step logic & math",
  ),
  LLAMA_3_3_70B(
    pillLabel = "Llama 4 / Lite",
    displayName = "Fast Lite / Llama 4",
    subtitle = "Instant lightweight replies",
  ),
  CLOUDFLARE_AI(
    pillLabel = "Cloudflare AI",
    displayName = "Cloudflare Workers AI",
    subtitle = "Edge AI via Cloudflare",
  ),
  BEAST_MODE(
    pillLabel = "Beast Research",
    displayName = "Beast All-in-One Research",
    subtitle = "Multi-angle deep research",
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

@Immutable
data class SearchCitation(
  val title: String,
  val url: String,
)

data class GeminiApiResult(
  val text: String,
  val citations: List<SearchCitation>,
)

data class ResearchResult(
  val text: String,
  val isBeastReport: Boolean,
  val attributionTags: List<String>,
  val rawPerspectives: BeastPerspectives? = null,
  val citations: List<SearchCitation> = emptyList(),
)

/**
 * Multi-Provider AI Router & 4-Angle Beast Deep Research Engine.
 * Uses Firebase AI Logic (Gemini 3.8 Flash & 3.5 Flash-Lite) with zero API key when Firebase is
 * configured in the APK, and seamlessly supports free-tier build-time API keys (Gemini /
 * OpenRouter / Groq) when google-services.json is absent.
 * Strict Privacy Firewall: sends ONLY plain-text questions (never local URIs, apps, or passwords).
 */
class MultiAiResearchEngine(
  private val keysStore: FreeAiKeysStore,
) {
  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(12, TimeUnit.SECONDS)
      .readTimeout(35, TimeUnit.SECONDS)
      .writeTimeout(15, TimeUnit.SECONDS)
      .build()

  private val defaultFlashModel by lazy {
    Firebase.ai.generativeModel(modelName = MODEL_GEMINI_FLASH)
  }

  private val defaultLiteModel by lazy {
    Firebase.ai.generativeModel(modelName = MODEL_GEMINI_LITE)
  }

  private val defaultAssistantFlashModel by lazy {
    Firebase.ai.generativeModel(
      modelName = MODEL_GEMINI_FLASH,
      systemInstruction = content { text(VESPER_ASSISTANT_SYSTEM_PROMPT) },
    )
  }

  private val defaultAssistantLiteModel by lazy {
    Firebase.ai.generativeModel(
      modelName = MODEL_GEMINI_LITE,
      systemInstruction = content { text(VESPER_ASSISTANT_SYSTEM_PROMPT) },
    )
  }

  private fun isFirebaseAvailable(): Boolean {
    return runCatching { FirebaseApp.getInstance() }.isSuccess
  }

  suspend fun ask(
    plainTextQuestion: String,
    model: FreeAiModel,
    onLiveStatus: (String) -> Unit,
    onBeastProgress: (BeastStepProgress) -> Unit = {},
    personalContext: String = "",
    isVoiceMode: Boolean = false,
    voiceLanguageHint: String? = null,
    onStreamText: (String) -> Unit = {},
  ): ResearchResult {
    val sanitizedQuestion = sanitizePlainTextQuestion(plainTextQuestion)
    val keys = keysStore.getKeys()
    val effectiveSystem =
      buildEffectiveSystemPrompt(
        personalContext = personalContext,
        isVoiceMode = isVoiceMode,
        voiceLanguageHint = voiceLanguageHint,
      )

    return when (model) {
      FreeAiModel.GEMINI_2_5_FLASH ->
        queryGeminiFlash(keys, sanitizedQuestion, effectiveSystem, onLiveStatus, onStreamText)

      FreeAiModel.GEMINI_2_5_PRO ->
        queryGeminiThinking(keys, sanitizedQuestion, effectiveSystem, onLiveStatus, onStreamText)

      FreeAiModel.WEB_SEARCH ->
        queryWebSearch(keys, sanitizedQuestion, effectiveSystem, onLiveStatus, onStreamText)

      FreeAiModel.DEEPSEEK_R1 ->
        queryDeepSeekR1(keys, sanitizedQuestion, effectiveSystem, onLiveStatus, onStreamText)

      FreeAiModel.LLAMA_3_3_70B ->
        queryLlamaOrLite(keys, sanitizedQuestion, effectiveSystem, onLiveStatus, onStreamText)

      FreeAiModel.CLOUDFLARE_AI ->
        queryCloudflareWorkersAi(keys, sanitizedQuestion, effectiveSystem, onLiveStatus, onStreamText)

      FreeAiModel.BEAST_MODE ->
        askBeastFourAngle(
          plainTextQuestion = sanitizedQuestion,
          onProgress = onBeastProgress,
          personalContext = personalContext,
          isVoiceMode = isVoiceMode,
          voiceLanguageHint = voiceLanguageHint,
          onStreamText = onStreamText,
        )
    }
  }

  /**
   * 4-Angle Parallel Deep Research + 5th Master Synthesis Call.
   */
  suspend fun askBeastFourAngle(
    plainTextQuestion: String,
    onProgress: (BeastStepProgress) -> Unit,
    personalContext: String = "",
    isVoiceMode: Boolean = false,
    voiceLanguageHint: String? = null,
    onStreamText: (String) -> Unit = {},
  ): ResearchResult = coroutineScope {
    val question = sanitizePlainTextQuestion(plainTextQuestion)
    val keys = keysStore.getKeys()
    if (!isFirebaseAvailable() && !keys.hasAnyKey) {
      throw MissingAiConfigException(
        "Cloud AI config is not bundled in this GitHub APK build.\n\n" +
          "Generate/download the APK directly from AI Studio (Gemini 3.8 Flash runs there with zero API keys or Firebase account), or add GOOGLE_SERVICES_JSON_B64 / GEMINI_API_KEY in your GitHub Repository Secrets.",
      )
    }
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

    val overviewDeferred = async(Dispatchers.IO) {
      val result =
        try {
          queryBestAvailableAi(
            keys = keys,
            primaryFirebaseModel = MODEL_GEMINI_FLASH,
            systemInstruction =
              "You are Vesper (Overview Research Engine). Provide a comprehensive structural overview of the topic: core concepts, key components, historical or domain context, and primary takeaways.",
            prompt = question,
          )
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Beast overview angle failed", e)
          "Overview unavailable: ${e.localizedMessage ?: "request failed"}"
        }
      markStep { copy(overviewDone = true) }
      result
    }

    val liveWebDeferred = async(Dispatchers.IO) {
      val result =
        try {
          queryBestAvailableAi(
            keys = keys,
            primaryFirebaseModel = MODEL_GEMINI_FLASH,
            systemInstruction =
              "You are Vesper (Live Web Research Engine). Provide verified facts, recent developments, concrete details, and practical references.",
            prompt = question,
            useGoogleSearchIfKey = true,
          )
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Beast live web angle failed", e)
          "Live Web unavailable: ${e.localizedMessage ?: "request failed"}"
        }
      markStep { copy(liveWebDone = true) }
      result
    }

    val deepLogicDeferred = async(Dispatchers.IO) {
      val result =
        try {
          if (keys.hasOpenRouterOrGroqKey) {
            try {
              callOpenAiCompatible(
                endpoint =
                  if (keys.isGroqKey) "https://api.groq.com/openai/v1/chat/completions"
                  else "https://openrouter.ai/api/v1/chat/completions",
                apiKey = keys.openRouterOrGroqKey,
                isOpenRouter = !keys.isGroqKey,
                modelId =
                  if (keys.isGroqKey) "qwen/qwen3-32b"
                  else "deepseek/deepseek-r1:free",
                systemInstruction =
                  "You are Vesper (Technical Reasoning Engine). Explain step-by-step technical mechanics, underlying logic or quantitative details, causal chains, and edge cases.",
                prompt = question,
              )
            } catch (e: CancellationException) {
              throw e
            } catch (_: Exception) {
              queryBestAvailableAi(
                keys = keys,
                primaryFirebaseModel = MODEL_GEMINI_FLASH,
                systemInstruction =
                  "You are Vesper (Technical Reasoning Engine). Break down step-by-step technical mechanics, underlying architecture or math, rigorous reasoning, and edge cases.",
                prompt = question,
              )
            }
          } else if (keys.hasCloudflareKey) {
            try {
              tryCloudflareModels(
                keys = keys,
                models = listOf("@cf/deepseek-ai/deepseek-r1-distill-qwen-32b", "@cf/meta/llama-3.3-70b-instruct-fp8-fast"),
                systemInstruction =
                  "You are Vesper (Technical Reasoning Engine). Explain step-by-step technical mechanics, underlying logic or quantitative details, causal chains, and edge cases.",
                prompt = question,
              ) ?: throw IOException("Cloudflare AI returned empty output")
            } catch (e: CancellationException) {
              throw e
            } catch (_: Exception) {
              queryBestAvailableAi(
                keys = keys,
                primaryFirebaseModel = MODEL_GEMINI_FLASH,
                systemInstruction =
                  "You are Vesper (Technical Reasoning Engine). Break down step-by-step technical mechanics, underlying architecture or math, rigorous reasoning, and edge cases.",
                prompt = question,
              )
            }
          } else {
            queryBestAvailableAi(
              keys = keys,
              primaryFirebaseModel = MODEL_GEMINI_FLASH,
              systemInstruction =
                "You are Vesper (Technical Reasoning Engine). Break down step-by-step technical mechanics, underlying architecture or math, rigorous reasoning, and edge cases.",
              prompt = question,
            )
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Beast deep logic angle failed", e)
          "Deep Logic unavailable: ${e.localizedMessage ?: "request failed"}"
        }
      markStep { copy(deepLogicDone = true) }
      result
    }

    val critiqueDeferred = async(Dispatchers.IO) {
      val result =
        try {
          queryBestAvailableAi(
            keys = keys,
            primaryFirebaseModel = MODEL_GEMINI_LITE,
            systemInstruction =
              "You are Vesper (Critical Perspectives Engine). Identify strong counterarguments, hidden limitations, failure modes, trade-offs, and credible alternative perspectives.",
            prompt = question,
          )
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Beast critique angle failed", e)
          "Critique unavailable: ${e.localizedMessage ?: "request failed"}"
        }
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
      try {
        queryBestAvailableAi(
          keys = keys,
          primaryFirebaseModel = MODEL_GEMINI_FLASH,
          systemInstruction = synthesisSystem,
          prompt = synthesisInput,
          onStreamText = onStreamText,
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Beast synthesis failed", e)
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
      attributionTags = listOf("BEAST DEEP RESEARCH", "GEMINI 3.8 FLASH"),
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
    return when (sourceIndex) {
      0 ->
        queryBestAvailableAi(keys, MODEL_GEMINI_FLASH, systemInstruction, prompt, useGoogleSearchIfKey = true)

      1 -> queryBestAvailableAi(keys, MODEL_GEMINI_FLASH, systemInstruction, prompt)

      2 ->
        if (keys.hasOpenRouterOrGroqKey) {
          try {
            callOpenAiCompatible(
              endpoint =
                if (keys.isGroqKey) "https://api.groq.com/openai/v1/chat/completions"
                else "https://openrouter.ai/api/v1/chat/completions",
              apiKey = keys.openRouterOrGroqKey,
              isOpenRouter = !keys.isGroqKey,
              modelId =
                if (keys.isGroqKey) "meta-llama/llama-4-scout-17b-16e-instruct"
                else "meta-llama/llama-3.3-70b-instruct:free",
              systemInstruction = systemInstruction,
              prompt = prompt,
            )
          } catch (e: CancellationException) {
            throw e
          } catch (_: Exception) {
            queryBestAvailableAi(keys, MODEL_GEMINI_LITE, systemInstruction, prompt)
          }
        } else {
          queryBestAvailableAi(keys, MODEL_GEMINI_LITE, systemInstruction, prompt)
        }

      else ->
        if (keys.hasOpenRouterOrGroqKey) {
          try {
            callOpenAiCompatible(
              endpoint =
                if (keys.isGroqKey) "https://api.groq.com/openai/v1/chat/completions"
                else "https://openrouter.ai/api/v1/chat/completions",
              apiKey = keys.openRouterOrGroqKey,
              isOpenRouter = !keys.isGroqKey,
              modelId =
                if (keys.isGroqKey) "qwen/qwen3-32b"
                else "deepseek/deepseek-r1:free",
              systemInstruction = systemInstruction,
              prompt = prompt,
            )
          } catch (e: CancellationException) {
            throw e
          } catch (_: Exception) {
            queryBestAvailableAi(keys, MODEL_GEMINI_FLASH, systemInstruction, prompt)
          }
        } else {
          queryBestAvailableAi(keys, MODEL_GEMINI_FLASH, systemInstruction, prompt)
        }
    }
  }

  internal suspend fun querySecurityGrounded(
    systemInstruction: String,
    prompt: String,
    useGoogleSearch: Boolean = true,
  ): String {
    val keys = keysStore.getKeys()
    return queryBestAvailableAi(
      keys = keys,
      primaryFirebaseModel = MODEL_GEMINI_FLASH,
      systemInstruction = systemInstruction,
      prompt = prompt,
      useGoogleSearchIfKey = useGoogleSearch,
    )
  }

  internal suspend fun translateLiveSpeech(
    utterance: String,
    targetLanguageLabel: String,
  ): String {
    val cleanUtterance = sanitizePlainTextQuestion(utterance)
    if (cleanUtterance.isBlank()) return ""
    val keys = keysStore.getKeys()
    val systemPrompt =
      "You are a real-time speech translator. Translate the user's spoken phrase accurately into $targetLanguageLabel. Output ONLY the natural translated text with zero explanations, notes, or quotation marks."
    return try {
      queryBestAvailableAi(
        keys = keys,
        primaryFirebaseModel = MODEL_GEMINI_LITE,
        systemInstruction = systemPrompt,
        prompt = cleanUtterance,
      ).trim()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Live speech translation failed", e)
      cleanUtterance
    }
  }

  internal suspend fun structureReceiptForExcel(rawReceiptText: String): String? {
    val clean = sanitizePlainTextQuestion(rawReceiptText)
    if (clean.isBlank()) return null
    val keys = keysStore.getKeys()
    val systemPrompt =
      "Extract expense line items from the receipt text. Output one line per expense using exact pipe format: Date | Merchant | Category | Amount | Notes. Use plain text only with no markdown or headers."
    return try {
      queryBestAvailableAi(
        keys = keys,
        primaryFirebaseModel = MODEL_GEMINI_FLASH,
        systemInstruction = systemPrompt,
        prompt = clean,
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Receipt structuring failed", e)
      null
    }
  }

  private suspend fun queryWebSearch(
    keys: FreeAiKeys,
    question: String,
    systemInstruction: String,
    onLiveStatus: (String) -> Unit,
    onStreamText: (String) -> Unit,
  ): ResearchResult {
    onLiveStatus("Searching the web with Google Grounding…")
    val apiKey =
      when {
        keys.hasGeminiKey -> keys.geminiKey.trim()
        isFirebaseAvailable() ->
          runCatching { FirebaseApp.getInstance().options.apiKey }.getOrNull().orEmpty()
        else -> ""
      }
    if (apiKey.isBlank()) {
      throw MissingAiConfigException(
        "No Gemini API key or Firebase config is available for Live Web Search.\n\n" +
          "Add GEMINI_API_KEY in GitHub Secrets, or select Cloudflare Workers AI / Llama / DeepSeek R1.",
      )
    }

    var lastError: Throwable? = null
    val geminiModels = listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash")
    for (modelId in geminiModels) {
      val result =
        try {
          callGeminiUserKeyApiWithGrounding(
            apiKey = apiKey,
            modelId = modelId,
            systemInstruction = systemInstruction,
            prompt = question,
            useGoogleSearch = true,
            onStreamText = onStreamText,
          )
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          lastError = e
          Log.w(TAG, "Web search grounding failed for $modelId", e)
          if (e.isTimeoutError()) break
          null
        }
      if (result != null) {
        return ResearchResult(
          text = result.text,
          isBeastReport = false,
          attributionTags = listOf("LIVE WEB SEARCH", "GOOGLE GROUNDING"),
          citations = result.citations,
        )
      }
    }

    throw lastError ?: IOException("Live Web Search failed. Please check your Gemini API key.")
  }

  private suspend fun queryGeminiFlash(
    keys: FreeAiKeys,
    question: String,
    systemInstruction: String,
    onLiveStatus: (String) -> Unit,
    onStreamText: (String) -> Unit,
  ): ResearchResult {
    onLiveStatus("Querying Gemini 3.8 Flash…")
    val answer =
      queryBestAvailableAi(
        keys = keys,
        primaryFirebaseModel = MODEL_GEMINI_FLASH,
        systemInstruction = systemInstruction,
        prompt = question,
        allowOtherProvidersFallback = false,
        onStreamText = onStreamText,
      )
    return ResearchResult(
      text = answer,
      isBeastReport = false,
      attributionTags = listOf("GEMINI 3.8 FLASH"),
    )
  }

  private suspend fun queryGeminiThinking(
    keys: FreeAiKeys,
    question: String,
    systemInstruction: String,
    onLiveStatus: (String) -> Unit,
    onStreamText: (String) -> Unit,
  ): ResearchResult {
    onLiveStatus("Reasoning with Gemini 3.8 Thinking…")
    val reasoningSystem =
      "$systemInstruction\n\nThink step by step, verify logic and edge cases thoroughly, and give a clear, structured, accurate answer."
    val answer =
      queryBestAvailableAi(
        keys = keys,
        primaryFirebaseModel = MODEL_GEMINI_FLASH,
        systemInstruction = reasoningSystem,
        prompt = question,
        allowOtherProvidersFallback = false,
        onStreamText = onStreamText,
      )
    return ResearchResult(
      text = answer,
      isBeastReport = false,
      attributionTags = listOf("GEMINI 3.8 • THINKING"),
    )
  }

  private suspend fun queryDeepSeekR1(
    keys: FreeAiKeys,
    question: String,
    systemInstruction: String,
    onLiveStatus: (String) -> Unit,
    onStreamText: (String) -> Unit,
  ): ResearchResult {
    if (keys.hasOpenRouterOrGroqKey) {
      onLiveStatus("Reasoning step-by-step with DeepSeek R1…")
      val direct =
        try {
          callOpenAiCompatible(
            endpoint =
              if (keys.isGroqKey) "https://api.groq.com/openai/v1/chat/completions"
              else "https://openrouter.ai/api/v1/chat/completions",
            apiKey = keys.openRouterOrGroqKey,
            isOpenRouter = !keys.isGroqKey,
            modelId =
              if (keys.isGroqKey) "qwen/qwen3-32b"
              else "deepseek/deepseek-r1:free",
            systemInstruction = systemInstruction,
            prompt = question,
          )
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.w(TAG, "OpenRouter/Groq DeepSeek failed, falling back", e)
          null
        }
      if (!direct.isNullOrBlank()) {
        return ResearchResult(
          text = direct,
          isBeastReport = false,
          attributionTags = listOf("DEEPSEEK R1 • CHAIN OF THOUGHT"),
        )
      }
    }

    if (keys.hasCloudflareKey) {
      onLiveStatus("Reasoning step-by-step with Cloudflare DeepSeek R1…")
      val cfOut =
        runCatching {
          tryCloudflareModels(
            keys = keys,
            models = listOf("@cf/deepseek-ai/deepseek-r1-distill-qwen-32b", "@cf/meta/llama-3.3-70b-instruct-fp8-fast"),
            systemInstruction = systemInstruction,
            prompt = question,
          )
        }.onFailure {
          if (it is CancellationException) throw it
          Log.w(TAG, "Cloudflare DeepSeek failed, falling back", it)
        }.getOrNull()
      if (!cfOut.isNullOrBlank()) {
        return ResearchResult(
          text = cfOut,
          isBeastReport = false,
          attributionTags = listOf("DEEPSEEK R1 • CLOUDFLARE"),
        )
      }
    }

    onLiveStatus("Reasoning step-by-step with Gemini 3.8…")
    val answer =
      queryBestAvailableAi(
        keys = keys,
        primaryFirebaseModel = MODEL_GEMINI_FLASH,
        systemInstruction =
          "$systemInstruction\n\nProvide careful step-by-step logical and mathematical reasoning.",
        prompt = question,
        onStreamText = onStreamText,
      )
    return ResearchResult(
      text = answer,
      isBeastReport = false,
      attributionTags = listOf("GEMINI 3.8 • REASONING"),
    )
  }

  private suspend fun queryLlamaOrLite(
    keys: FreeAiKeys,
    question: String,
    systemInstruction: String,
    onLiveStatus: (String) -> Unit,
    onStreamText: (String) -> Unit,
  ): ResearchResult {
    if (keys.hasOpenRouterOrGroqKey) {
      onLiveStatus("Running Llama 4…")
      val direct =
        try {
          callOpenAiCompatible(
            endpoint =
              if (keys.isGroqKey) "https://api.groq.com/openai/v1/chat/completions"
              else "https://openrouter.ai/api/v1/chat/completions",
            apiKey = keys.openRouterOrGroqKey,
            isOpenRouter = !keys.isGroqKey,
            modelId =
              if (keys.isGroqKey) "meta-llama/llama-4-scout-17b-16e-instruct"
              else "meta-llama/llama-3.3-70b-instruct:free",
            systemInstruction = systemInstruction,
            prompt = question,
          )
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.w(TAG, "OpenRouter/Groq Llama failed, falling back", e)
          null
        }
      if (!direct.isNullOrBlank()) {
        return ResearchResult(
          text = direct,
          isBeastReport = false,
          attributionTags =
            listOf(if (keys.isGroqKey) "LLAMA 4 SCOUT • GROQ" else "LLAMA • OPENROUTER"),
        )
      }
    }

    if (keys.hasCloudflareKey) {
      onLiveStatus("Running Llama 3.3 70B on Cloudflare Workers AI…")
      val cfOut =
        runCatching {
          tryCloudflareModels(
            keys = keys,
            models = listOf("@cf/meta/llama-3.3-70b-instruct-fp8-fast", "@cf/meta/llama-3.1-8b-instruct-fast"),
            systemInstruction = systemInstruction,
            prompt = question,
          )
        }.onFailure {
          if (it is CancellationException) throw it
          Log.w(TAG, "Cloudflare Llama failed, falling back", it)
        }.getOrNull()
      if (!cfOut.isNullOrBlank()) {
        return ResearchResult(
          text = cfOut,
          isBeastReport = false,
          attributionTags = listOf("LLAMA 3.3 70B • CLOUDFLARE"),
        )
      }
    }

    onLiveStatus("Running Gemini 3.5 Flash-Lite…")
    val answer =
      queryBestAvailableAi(
        keys = keys,
        primaryFirebaseModel = MODEL_GEMINI_LITE,
        systemInstruction = systemInstruction,
        prompt = question,
        onStreamText = onStreamText,
      )
    return ResearchResult(
      text = answer,
      isBeastReport = false,
      attributionTags = listOf("GEMINI 3.5 FLASH-LITE"),
    )
  }

  private suspend fun queryCloudflareWorkersAi(
    keys: FreeAiKeys,
    question: String,
    systemInstruction: String,
    onLiveStatus: (String) -> Unit,
    onStreamText: (String) -> Unit,
  ): ResearchResult {
    if (keys.hasCloudflareKey) {
      onLiveStatus("Querying Cloudflare Workers AI…")
      var lastCfError: Throwable? = null
      val models =
        listOf(
          "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
          "@cf/qwen/qwen2.5-72b-instruct",
          "@cf/meta/llama-3.1-8b-instruct-fast",
        )
      for (modelId in models) {
        val result =
          try {
            callCloudflareWorkersAi(
              accountId = keys.cloudflareAccountId,
              apiToken = keys.cloudflareApiToken,
              modelId = modelId,
              systemInstruction = systemInstruction,
              prompt = question,
            )
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            lastCfError = e
            Log.w(TAG, "Cloudflare Workers AI failed for $modelId", e)
            if (e.isTimeoutError()) break
            null
          }
        if (!result.isNullOrBlank()) {
          return ResearchResult(
            text = result,
            isBeastReport = false,
            attributionTags = listOf("CLOUDFLARE WORKERS AI"),
          )
        }
      }
      if (!keys.hasGeminiKey && !keys.hasOpenRouterOrGroqKey && !isFirebaseAvailable()) {
        throw lastCfError ?: IOException("Cloudflare Workers AI request failed.")
      }
    }

    onLiveStatus("Routing to available AI provider…")
    val fallback =
      queryBestAvailableAi(
        keys = keys,
        primaryFirebaseModel = MODEL_GEMINI_FLASH,
        systemInstruction = systemInstruction,
        prompt = question,
        onStreamText = onStreamText,
      )
    return ResearchResult(
      text = fallback,
      isBeastReport = false,
      attributionTags = listOf("CLOUDFLARE FALLBACK"),
    )
  }

  /**
   * Routes AI calls intelligently:
   * 1. If FirebaseApp is initialized (google-services.json packaged), uses streaming Firebase AI Logic (`Firebase.ai`).
   * 2. If build-time or saved keys (Gemini / OpenRouter / Groq) are present,
   *    routes via streaming Gemini SSE or direct REST APIs.
   * 3. If neither FirebaseApp nor an API key is configured in a standalone GitHub build, gives
   *    clear instructions without throwing a raw FirebaseApp initialization crash.
   */
  private suspend fun queryBestAvailableAi(
    keys: FreeAiKeys,
    primaryFirebaseModel: String,
    systemInstruction: String,
    prompt: String,
    useGoogleSearchIfKey: Boolean = false,
    allowOtherProvidersFallback: Boolean = true,
    onStreamText: (String) -> Unit = {},
  ): String {
    if (isFirebaseAvailable()) {
      return try {
        queryFirebaseWithFallback(
          primaryModel = primaryFirebaseModel,
          systemInstruction = systemInstruction,
          prompt = prompt,
          onStreamText = onStreamText,
        )
      } catch (e: CancellationException) {
        throw e
      } catch (firebaseErr: Exception) {
        if (firebaseErr.isTimeoutError() && !keys.hasAnyKey) {
          throw firebaseErr
        }
        tryOptionalUserKeys(
          keys = keys,
          systemInstruction = systemInstruction,
          prompt = prompt,
          useGoogleSearchIfKey = useGoogleSearchIfKey,
          allowOtherProvidersFallback = allowOtherProvidersFallback,
          onStreamText = onStreamText,
        ).getOrNull() ?: throw firebaseErr
      }
    }

    // FirebaseApp is not initialized (e.g. APK built on GitHub without app/google-services.json).
    val userKeyAttempt =
      tryOptionalUserKeys(
        keys = keys,
        systemInstruction = systemInstruction,
        prompt = prompt,
        useGoogleSearchIfKey = useGoogleSearchIfKey,
        allowOtherProvidersFallback = allowOtherProvidersFallback,
        onStreamText = onStreamText,
      )
    userKeyAttempt.getOrNull()?.let { return it }

    userKeyAttempt.exceptionOrNull()?.let { realProviderError ->
      throw realProviderError
    }

    throw MissingAiConfigException(
      if (!allowOtherProvidersFallback) {
        "Gemini API key is not bundled in this GitHub APK build.\n\n" +
          "Add GEMINI_API_KEY to your GitHub Repository Secrets, or select Llama 4 / DeepSeek R1 / Cloudflare Workers AI."
      } else {
        "Cloud AI config is not bundled in this GitHub APK build.\n\n" +
          "Add GEMINI_API_KEY, GROQ_API_KEY, OPENROUTER_API_KEY, or CLOUDFLARE_ACCOUNT_ID + CLOUDFLARE_API_TOKEN to your GitHub Repository Secrets and rebuild the APK."
      },
    )
  }

  private suspend fun tryOptionalUserKeys(
    keys: FreeAiKeys,
    systemInstruction: String,
    prompt: String,
    useGoogleSearchIfKey: Boolean,
    allowOtherProvidersFallback: Boolean = true,
    onStreamText: (String) -> Unit = {},
  ): Result<String?> {
    var lastError: Throwable? = null

    if (keys.hasGeminiKey) {
      val geminiModels = listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash")
      for (modelId in geminiModels) {
        val direct =
          try {
            callGeminiUserKeyApi(
              apiKey = keys.geminiKey.trim(),
              modelId = modelId,
              systemInstruction = systemInstruction,
              prompt = prompt,
              useGoogleSearch = useGoogleSearchIfKey,
              onStreamText = onStreamText,
            )
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            lastError = e
            Log.w(TAG, "Optional Gemini key call failed for $modelId", e)
            if (e.isTimeoutError()) break
            null
          }
        if (!direct.isNullOrBlank()) return Result.success(direct)
      }
    }

    if (!allowOtherProvidersFallback) {
      return if (lastError != null) Result.failure(lastError) else Result.success(null)
    }

    if (keys.hasOpenRouterOrGroqKey) {
      val modelsToTry =
        if (keys.isGroqKey) {
          listOf("meta-llama/llama-4-scout-17b-16e-instruct", "qwen/qwen3-32b")
        } else {
          listOf("meta-llama/llama-3.3-70b-instruct:free", "openrouter/free")
        }
      for (modelId in modelsToTry) {
        val direct =
          try {
            callOpenAiCompatible(
              endpoint =
                if (keys.isGroqKey) "https://api.groq.com/openai/v1/chat/completions"
                else "https://openrouter.ai/api/v1/chat/completions",
              apiKey = keys.openRouterOrGroqKey.trim(),
              isOpenRouter = !keys.isGroqKey,
              modelId = modelId,
              systemInstruction = systemInstruction,
              prompt = prompt,
            )
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            lastError = e
            Log.w(TAG, "Optional OpenRouter/Groq key call failed for $modelId", e)
            if (e.isTimeoutError()) break
            null
          }
        if (!direct.isNullOrBlank()) return Result.success(direct)
      }
    }

    if (keys.hasCloudflareKey) {
      val cfModels =
        listOf(
          "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
          "@cf/meta/llama-3.1-8b-instruct-fast",
        )
      for (modelId in cfModels) {
        val direct =
          try {
            callCloudflareWorkersAi(
              accountId = keys.cloudflareAccountId,
              apiToken = keys.cloudflareApiToken,
              modelId = modelId,
              systemInstruction = systemInstruction,
              prompt = prompt,
            )
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            lastError = e
            Log.w(TAG, "Optional Cloudflare Workers AI call failed for $modelId", e)
            if (e.isTimeoutError()) break
            null
          }
        if (!direct.isNullOrBlank()) return Result.success(direct)
      }
    }

    return if (lastError != null) Result.failure(lastError) else Result.success(null)
  }

  private suspend fun queryFirebaseWithFallback(
    primaryModel: String,
    systemInstruction: String,
    prompt: String,
    onStreamText: (String) -> Unit = {},
  ): String {
    val secondaryModel =
      if (primaryModel == MODEL_GEMINI_FLASH) MODEL_GEMINI_LITE else MODEL_GEMINI_FLASH

    return try {
      callFirebaseAi(
        modelId = primaryModel,
        systemInstruction = systemInstruction,
        prompt = prompt,
        onStreamText = onStreamText,
      )
    } catch (e: CancellationException) {
      throw e
    } catch (primaryErr: Exception) {
      if (primaryErr.isTimeoutError()) {
        throw primaryErr
      }
      Log.e(TAG, "Firebase AI call failed for $primaryModel, retrying with $secondaryModel", primaryErr)
      try {
        callFirebaseAi(
          modelId = secondaryModel,
          systemInstruction = systemInstruction,
          prompt = prompt,
          onStreamText = onStreamText,
        )
      } catch (e: CancellationException) {
        throw e
      } catch (fallbackErr: Exception) {
        Log.e(TAG, "Firebase AI fallback failed for $secondaryModel", fallbackErr)
        throw fallbackErr
      }
    }
  }

  private suspend fun callFirebaseAi(
    modelId: String,
    systemInstruction: String,
    prompt: String,
    onStreamText: (String) -> Unit = {},
  ): String {
    val model =
      when {
        systemInstruction.isBlank() ->
          if (modelId == MODEL_GEMINI_LITE) defaultLiteModel else defaultFlashModel
        systemInstruction == VESPER_ASSISTANT_SYSTEM_PROMPT ->
          if (modelId == MODEL_GEMINI_LITE) defaultAssistantLiteModel else defaultAssistantFlashModel
        else ->
          Firebase.ai.generativeModel(
            modelName = modelId,
            systemInstruction = content { text(systemInstruction) },
          )
      }

    val accumulated = StringBuilder()
    return try {
      withTimeout(AI_TIMEOUT_MS) {
        model.generateContentStream(prompt).collect { chunk ->
          val piece = chunk.text.orEmpty()
          if (piece.isNotEmpty()) {
            accumulated.append(piece)
            onStreamText(accumulated.toString())
          }
        }
      }
      val streamed = accumulated.toString().trim()
      if (streamed.isNotEmpty()) {
        streamed
      } else {
        val unary =
          withTimeout(AI_TIMEOUT_MS) {
            model.generateContent(prompt)
          }
        val text = unary.text?.trim().orEmpty()
        if (text.isNotEmpty()) {
          onStreamText(text)
          text
        } else {
          throw IOException("Model returned an empty response.")
        }
      }
    } catch (e: TimeoutCancellationException) {
      val partial = accumulated.toString().trim()
      if (partial.isNotEmpty()) {
        Log.w(TAG, "Firebase AI stream hit ${AI_TIMEOUT_MS / 1000}s cap with partial output for $modelId")
        partial
      } else {
        Log.e(TAG, "Firebase AI timed out after ${AI_TIMEOUT_MS / 1000}s for $modelId", e)
        throw AiTimeoutException(
          "AI request timed out after ${AI_TIMEOUT_MS / 1000} seconds. Please check your connection and try again.",
          e,
        )
      }
    } catch (e: CancellationException) {
      throw e
    }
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

  private suspend fun callGeminiUserKeyApi(
    apiKey: String,
    modelId: String,
    systemInstruction: String,
    prompt: String,
    useGoogleSearch: Boolean,
    onStreamText: (String) -> Unit = {},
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
        "https://generativelanguage.googleapis.com/v1beta/models/$modelId:streamGenerateContent?alt=sse&key=$apiKey"
      val request =
        Request.Builder()
          .url(url)
          .post(payload.toString().toRequestBody("application/json".toMediaType()))
          .build()

      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          val raw = response.body?.string().orEmpty()
          throw IOException("Gemini HTTP ${response.code}: ${extractErrorMessage(raw)}")
        }
        val source = response.body?.source() ?: throw IOException("Empty Gemini stream")
        val textBuilder = StringBuilder()
        while (true) {
          val line = source.readUtf8Line() ?: break
          val trimmed = line.trim()
          if (!trimmed.startsWith("data:")) continue
          val dataJson = trimmed.removePrefix("data:").trim()
          if (dataJson.isEmpty() || dataJson == "[DONE]") continue
          val chunkJson = runCatching { JSONObject(dataJson) }.getOrNull() ?: continue
          val parts =
            chunkJson
              .optJSONArray("candidates")
              ?.optJSONObject(0)
              ?.optJSONObject("content")
              ?.optJSONArray("parts")
              ?: continue
          var added = false
          for (i in 0 until parts.length()) {
            val partText = parts.optJSONObject(i)?.optString("text").orEmpty()
            if (partText.isNotEmpty()) {
              textBuilder.append(partText)
              added = true
            }
          }
          if (added) {
            onStreamText(textBuilder.toString())
          }
        }
        textBuilder.toString().trim().ifEmpty { throw IOException("Blank Gemini output") }
      }
    }

  private suspend fun callGeminiUserKeyApiWithGrounding(
    apiKey: String,
    modelId: String,
    systemInstruction: String,
    prompt: String,
    useGoogleSearch: Boolean,
    onStreamText: (String) -> Unit = {},
  ): GeminiApiResult =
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
            put("tools", JSONArray().put(JSONObject().put("googleSearch", JSONObject())))
          }
        }

      val url =
        "https://generativelanguage.googleapis.com/v1beta/models/$modelId:streamGenerateContent?alt=sse&key=$apiKey"
      val request =
        Request.Builder()
          .url(url)
          .post(payload.toString().toRequestBody("application/json".toMediaType()))
          .build()

      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          val raw = response.body?.string().orEmpty()
          throw IOException("Gemini HTTP ${response.code}: ${extractErrorMessage(raw)}")
        }
        val source = response.body?.source() ?: throw IOException("Empty Gemini stream")
        val textBuilder = StringBuilder()
        val citationsList = mutableListOf<SearchCitation>()
        val seenUrls = mutableSetOf<String>()

        while (true) {
          val line = source.readUtf8Line() ?: break
          val trimmed = line.trim()
          if (!trimmed.startsWith("data:")) continue
          val dataJson = trimmed.removePrefix("data:").trim()
          if (dataJson.isEmpty() || dataJson == "[DONE]") continue
          val chunkJson = runCatching { JSONObject(dataJson) }.getOrNull() ?: continue

          val candidates = chunkJson.optJSONArray("candidates")
          val candidate = candidates?.optJSONObject(0)
          val parts = candidate?.optJSONObject("content")?.optJSONArray("parts")
          if (parts != null) {
            var added = false
            for (i in 0 until parts.length()) {
              val partText = parts.optJSONObject(i)?.optString("text").orEmpty()
              if (partText.isNotEmpty()) {
                textBuilder.append(partText)
                added = true
              }
            }
            if (added) {
              onStreamText(textBuilder.toString())
            }
          }

          val metadata = candidate?.optJSONObject("groundingMetadata")
          val chunks = metadata?.optJSONArray("groundingChunks")
          if (chunks != null) {
            for (c in 0 until chunks.length()) {
              val chunkObj = chunks.optJSONObject(c)
              val webObj = chunkObj?.optJSONObject("web")
              if (webObj != null) {
                val uri = webObj.optString("uri").trim()
                val title = webObj.optString("title").trim().ifEmpty { uri }
                if (uri.isNotEmpty() && seenUrls.add(uri)) {
                  citationsList.add(SearchCitation(title = title, url = uri))
                }
              }
            }
          }
        }

        val finalText = textBuilder.toString().trim()
        if (finalText.isEmpty() && citationsList.isEmpty()) {
          throw IOException("Blank Gemini output")
        }
        GeminiApiResult(text = finalText, citations = citationsList)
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

  private suspend fun tryCloudflareModels(
    keys: FreeAiKeys,
    models: List<String>,
    systemInstruction: String,
    prompt: String,
  ): String? {
    for (modelId in models) {
      val out =
        try {
          callCloudflareWorkersAi(
            accountId = keys.cloudflareAccountId,
            apiToken = keys.cloudflareApiToken,
            modelId = modelId,
            systemInstruction = systemInstruction,
            prompt = prompt,
          )
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.w(TAG, "Cloudflare Workers AI call failed for $modelId", e)
          if (e.isTimeoutError()) break
          null
        }
      if (!out.isNullOrBlank()) return out
    }
    return null
  }

  private suspend fun callCloudflareWorkersAi(
    accountId: String,
    apiToken: String,
    modelId: String,
    systemInstruction: String,
    prompt: String,
  ): String =
    withContext(Dispatchers.IO) {
      val cleanAccountId = accountId.trim()
      val cleanToken = apiToken.trim()
      val endpoint =
        "https://api.cloudflare.com/client/v4/accounts/$cleanAccountId/ai/v1/chat/completions"

      val messages = JSONArray()
      if (systemInstruction.isNotBlank()) {
        messages.put(JSONObject().put("role", "system").put("content", systemInstruction))
      }
      messages.put(JSONObject().put("role", "user").put("content", prompt))

      val payload =
        JSONObject().apply {
          put("model", modelId)
          put("messages", messages)
          put("stream", false)
        }

      val request =
        Request.Builder()
          .url(endpoint)
          .header("Authorization", "Bearer $cleanToken")
          .header("Content-Type", "application/json")
          .post(payload.toString().toRequestBody("application/json".toMediaType()))
          .build()

      client.newCall(request).execute().use { response ->
        val raw = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          throw IOException("Cloudflare HTTP ${response.code}: ${extractErrorMessage(raw)}")
        }
        val json = JSONObject(raw)
        val openAiStyle =
          json.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            .orEmpty()
            .trim()
        val nativeResultObj = json.optJSONObject("result")
        val nativeResponse =
          nativeResultObj?.optString("response").orEmpty().trim().ifEmpty {
            nativeResultObj
              ?.optJSONArray("choices")
              ?.optJSONObject(0)
              ?.optJSONObject("message")
              ?.optString("content")
              .orEmpty()
              .trim()
          }
        openAiStyle.ifEmpty { nativeResponse }.ifEmpty {
          throw IOException("Empty Cloudflare Workers AI response")
        }
      }
    }

  private fun extractErrorMessage(rawBody: String): String {
    return runCatching {
      val json = JSONObject(rawBody)
      val singleError = json.optJSONObject("error")?.optString("message").orEmpty()
      if (singleError.isNotBlank()) return@runCatching singleError
      json.optJSONArray("errors")?.optJSONObject(0)?.optString("message").orEmpty()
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
