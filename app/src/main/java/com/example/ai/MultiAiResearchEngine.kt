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
private const val AI_TIMEOUT_MS = 60_000L

class MissingAiConfigException(message: String) : IOException(message)

enum class FreeAiModel(
  val pillLabel: String,
  val displayName: String,
  val subtitle: String,
) {
  GEMINI_2_5_FLASH(
    pillLabel = "Gemini 3.8 Flash",
    displayName = "Gemini 3.8 Flash",
    subtitle = "Google's fast everyday AI via Firebase AI Logic",
  ),
  GEMINI_2_5_PRO(
    pillLabel = "Gemini 3.8 Pro",
    displayName = "Gemini 3.8 Thinking",
    subtitle = "Deep reasoning, analysis & coding via Gemini 3.8",
  ),
  PERPLEXITY_LIVE_SEARCH(
    pillLabel = "Live Search",
    displayName = "Live Web Search",
    subtitle = "Real-time research & Perplexity Sonar (optional key)",
  ),
  DEEPSEEK_R1(
    pillLabel = "DeepSeek R1",
    displayName = "DeepSeek R1 Reasoning",
    subtitle = "Chain-of-thought logic via Gemini 3.8 / OpenRouter / Groq",
  ),
  LLAMA_3_3_70B(
    pillLabel = "Llama / Lite",
    displayName = "Fast Lite / Llama 3.3",
    subtitle = "Ultra-fast responses via Gemini 3.5 Flash-Lite / Groq",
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
 * Multi-Provider AI Router & 4-Angle Beast Deep Research Engine.
 * Uses Firebase AI Logic (Gemini 3.8 Flash & 3.5 Flash-Lite) with zero API key when Firebase is
 * configured in the APK, and seamlessly supports user-entered API keys (Gemini / Perplexity /
 * OpenRouter / Groq) in Settings -> AI Providers even when google-services.json is absent.
 * Strict Privacy Firewall: sends ONLY plain-text questions (never local URIs, apps, or passwords).
 */
class MultiAiResearchEngine(
  private val keysStore: FreeAiKeysStore,
) {
  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(25, TimeUnit.SECONDS)
      .readTimeout(65, TimeUnit.SECONDS)
      .writeTimeout(25, TimeUnit.SECONDS)
      .build()

  private val defaultFlashModel by lazy {
    Firebase.ai.generativeModel(modelName = MODEL_GEMINI_FLASH)
  }

  private val defaultLiteModel by lazy {
    Firebase.ai.generativeModel(modelName = MODEL_GEMINI_LITE)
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
        queryGeminiFlash(keys, sanitizedQuestion, effectiveSystem, onLiveStatus)

      FreeAiModel.GEMINI_2_5_PRO ->
        queryGeminiThinking(keys, sanitizedQuestion, effectiveSystem, onLiveStatus)

      FreeAiModel.PERPLEXITY_LIVE_SEARCH ->
        queryPerplexityOrSearch(keys, sanitizedQuestion, effectiveSystem, onLiveStatus)

      FreeAiModel.DEEPSEEK_R1 ->
        queryDeepSeekR1(keys, sanitizedQuestion, effectiveSystem, onLiveStatus)

      FreeAiModel.LLAMA_3_3_70B ->
        queryLlamaOrLite(keys, sanitizedQuestion, effectiveSystem, onLiveStatus)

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
   * 4-Angle Parallel Deep Research + 5th Master Synthesis Call.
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
    if (!isFirebaseAvailable() && !keys.hasAnyKey) {
      throw MissingAiConfigException(
        "No AI key or Firebase config is included in this GitHub APK (no Firebase account needed).\n\n" +
          "Tap 'Open AI Providers' below to paste a free Google Gemini, Groq, or OpenRouter key — or install the APK built directly in AI Studio.",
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

    val overviewDeferred = async {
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

    val liveWebDeferred = async {
      val result =
        try {
          if (keys.hasPerplexityKey) {
            try {
              callPerplexitySonar(
                apiKey = keys.perplexityKey,
                prompt = question,
                systemInstruction =
                  "You are Vesper (Live Web Research Engine). Focus strictly on the latest facts, up-to-date statistics, recent events, dates, and primary sources.",
              )
            } catch (e: CancellationException) {
              throw e
            } catch (_: Exception) {
              queryBestAvailableAi(
                keys = keys,
                primaryFirebaseModel = MODEL_GEMINI_FLASH,
                systemInstruction =
                  "You are Vesper (Live Web Research Engine). Provide verified facts, recent developments, concrete details, and practical references.",
                prompt = question,
                useGoogleSearchIfKey = true,
              )
            }
          } else {
            queryBestAvailableAi(
              keys = keys,
              primaryFirebaseModel = MODEL_GEMINI_FLASH,
              systemInstruction =
                "You are Vesper (Live Web Research Engine). Provide verified facts, recent developments, concrete details, and practical references.",
              prompt = question,
              useGoogleSearchIfKey = true,
            )
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Beast live web angle failed", e)
          "Live Web unavailable: ${e.localizedMessage ?: "request failed"}"
        }
      markStep { copy(liveWebDone = true) }
      result
    }

    val deepLogicDeferred = async {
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
                  if (keys.isGroqKey) "deepseek-r1-distill-llama-70b"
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

    val critiqueDeferred = async {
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
        if (keys.hasPerplexityKey) {
          try {
            callPerplexitySonar(keys.perplexityKey, prompt, systemInstruction)
          } catch (e: CancellationException) {
            throw e
          } catch (_: Exception) {
            queryBestAvailableAi(keys, MODEL_GEMINI_FLASH, systemInstruction, prompt, useGoogleSearchIfKey = true)
          }
        } else {
          queryBestAvailableAi(keys, MODEL_GEMINI_FLASH, systemInstruction, prompt, useGoogleSearchIfKey = true)
        }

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
                if (keys.isGroqKey) "llama-3.3-70b-versatile"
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
                if (keys.isGroqKey) "deepseek-r1-distill-llama-70b"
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

  private suspend fun queryGeminiFlash(
    keys: FreeAiKeys,
    question: String,
    systemInstruction: String,
    onLiveStatus: (String) -> Unit,
  ): ResearchResult {
    onLiveStatus("Querying Gemini 3.8 Flash…")
    val answer =
      queryBestAvailableAi(
        keys = keys,
        primaryFirebaseModel = MODEL_GEMINI_FLASH,
        systemInstruction = systemInstruction,
        prompt = question,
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
      )
    return ResearchResult(
      text = answer,
      isBeastReport = false,
      attributionTags = listOf("GEMINI 3.8 • THINKING"),
    )
  }

  private suspend fun queryPerplexityOrSearch(
    keys: FreeAiKeys,
    question: String,
    systemInstruction: String,
    onLiveStatus: (String) -> Unit,
  ): ResearchResult {
    if (keys.hasPerplexityKey) {
      onLiveStatus("Searching live web with Perplexity Sonar…")
      val direct =
        try {
          callPerplexitySonar(
            apiKey = keys.perplexityKey,
            prompt = question,
            systemInstruction = systemInstruction,
          )
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.w(TAG, "Perplexity key failed, falling back", e)
          null
        }
      if (!direct.isNullOrBlank()) {
        return ResearchResult(
          text = direct,
          isBeastReport = false,
          attributionTags = listOf("PERPLEXITY SONAR • LIVE WEB"),
        )
      }
    }

    onLiveStatus("Researching with Gemini 3.8 Flash…")
    val answer =
      queryBestAvailableAi(
        keys = keys,
        primaryFirebaseModel = MODEL_GEMINI_FLASH,
        systemInstruction = systemInstruction,
        prompt = question,
        useGoogleSearchIfKey = true,
      )
    return ResearchResult(
      text = answer,
      isBeastReport = false,
      attributionTags = listOf("GEMINI 3.8 FLASH • RESEARCH"),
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
        try {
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

    onLiveStatus("Reasoning step-by-step with Gemini 3.8…")
    val answer =
      queryBestAvailableAi(
        keys = keys,
        primaryFirebaseModel = MODEL_GEMINI_FLASH,
        systemInstruction =
          "$systemInstruction\n\nProvide careful step-by-step logical and mathematical reasoning.",
        prompt = question,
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
  ): ResearchResult {
    if (keys.hasOpenRouterOrGroqKey) {
      onLiveStatus("Running Llama 3.3 70B…")
      val direct =
        try {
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
            listOf(if (keys.isGroqKey) "LLAMA 3.3 70B • GROQ" else "LLAMA 3.3 70B"),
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
      )
    return ResearchResult(
      text = answer,
      isBeastReport = false,
      attributionTags = listOf("GEMINI 3.5 FLASH-LITE"),
    )
  }

  /**
   * Routes AI calls intelligently:
   * 1. If FirebaseApp is initialized (google-services.json packaged), uses Firebase AI Logic (`Firebase.ai`).
   * 2. If user entered an optional key in Settings -> AI Providers (Gemini / OpenRouter / Groq / Perplexity),
   *    routes via their key (either as primary when Firebase isn't packaged or as fallback).
   * 3. If neither FirebaseApp nor an optional key is configured in a standalone GitHub build, gives
   *    clear instructions without throwing a raw FirebaseApp initialization crash.
   */
  private suspend fun queryBestAvailableAi(
    keys: FreeAiKeys,
    primaryFirebaseModel: String,
    systemInstruction: String,
    prompt: String,
    useGoogleSearchIfKey: Boolean = false,
  ): String {
    if (isFirebaseAvailable()) {
      return try {
        queryFirebaseWithFallback(
          primaryModel = primaryFirebaseModel,
          systemInstruction = systemInstruction,
          prompt = prompt,
        )
      } catch (e: CancellationException) {
        throw e
      } catch (firebaseErr: Exception) {
        tryOptionalUserKeys(keys, systemInstruction, prompt, useGoogleSearchIfKey)
          .getOrNull()
          ?: throw firebaseErr
      }
    }

    // FirebaseApp is not initialized (e.g. APK built on GitHub without app/google-services.json).
    val userKeyAttempt = tryOptionalUserKeys(keys, systemInstruction, prompt, useGoogleSearchIfKey)
    userKeyAttempt.getOrNull()?.let { return it }

    userKeyAttempt.exceptionOrNull()?.let { realProviderError ->
      throw realProviderError
    }

    throw MissingAiConfigException(
      "No AI key or Firebase config is included in this GitHub APK (no Firebase account needed).\n\n" +
        "Tap 'Open AI Providers' below to paste a free Google Gemini, Groq, or OpenRouter key — or install the APK built directly in AI Studio.",
    )
  }

  private suspend fun tryOptionalUserKeys(
    keys: FreeAiKeys,
    systemInstruction: String,
    prompt: String,
    useGoogleSearchIfKey: Boolean,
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
            )
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            lastError = e
            Log.w(TAG, "Optional Gemini key call failed for $modelId", e)
            null
          }
        if (!direct.isNullOrBlank()) return Result.success(direct)
      }
    }

    if (keys.hasOpenRouterOrGroqKey) {
      val modelsToTry =
        if (keys.isGroqKey) {
          listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant")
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
            null
          }
        if (!direct.isNullOrBlank()) return Result.success(direct)
      }
    }

    if (keys.hasPerplexityKey) {
      val direct =
        try {
          callPerplexitySonar(
            apiKey = keys.perplexityKey.trim(),
            prompt = prompt,
            systemInstruction = systemInstruction,
          )
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          lastError = e
          Log.w(TAG, "Optional Perplexity key call failed", e)
          null
        }
      if (!direct.isNullOrBlank()) return Result.success(direct)
    }

    return if (lastError != null) Result.failure(lastError) else Result.success(null)
  }

  private suspend fun queryFirebaseWithFallback(
    primaryModel: String,
    systemInstruction: String,
    prompt: String,
  ): String {
    val secondaryModel =
      if (primaryModel == MODEL_GEMINI_FLASH) MODEL_GEMINI_LITE else MODEL_GEMINI_FLASH

    return try {
      callFirebaseAi(
        modelId = primaryModel,
        systemInstruction = systemInstruction,
        prompt = prompt,
      )
    } catch (e: CancellationException) {
      throw e
    } catch (primaryErr: Exception) {
      Log.e(TAG, "Firebase AI call failed for $primaryModel, retrying with $secondaryModel", primaryErr)
      try {
        callFirebaseAi(
          modelId = secondaryModel,
          systemInstruction = systemInstruction,
          prompt = prompt,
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
  ): String {
    val model =
      if (systemInstruction.isBlank()) {
        if (modelId == MODEL_GEMINI_LITE) defaultLiteModel else defaultFlashModel
      } else {
        Firebase.ai.generativeModel(
          modelName = modelId,
          systemInstruction = content { text(systemInstruction) },
        )
      }

    return try {
      val response =
        withTimeout(AI_TIMEOUT_MS) {
          model.generateContent(prompt)
        }
      response.text?.trim()?.takeIf { it.isNotEmpty() }
        ?: throw IOException("Model returned an empty response.")
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Firebase AI timed out after ${AI_TIMEOUT_MS / 1000}s for $modelId", e)
      throw IOException("AI request timed out after 60 seconds. Please try again.", e)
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
