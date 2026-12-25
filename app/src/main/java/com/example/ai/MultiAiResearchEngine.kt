package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import androidx.compose.runtime.Immutable
import com.example.data.FreeAiKeys
import com.example.data.FreeAiKeysStore
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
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
import com.example.data.HydrogenQuotaStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "MultiAiResearchEngine"
private const val MODEL_GEMINI_HYDROGEN = "gemini-4-hydrogen"
private const val MODEL_GEMINI_3_8_FLASH = "gemini-3.8-flash"
private const val MODEL_GEMINI_3_5_LITE = "gemini-3.5-flash-lite"
private const val MODEL_GEMINI_3_1_LITE = "gemini-3.1-flash-lite"
private const val MODEL_GEMINI_2_5_FLASH = "gemini-2.5-flash"
private const val MODEL_GEMINI_2_5_LITE = "gemini-2.5-flash-lite"
private const val MODEL_GEMINI_FLASH = "gemini-3.8-flash"
private const val MODEL_GEMINI_LITE = "gemini-3.5-flash-lite"
private const val MODEL_GEMINI_IMAGE = "gemini-nano-banana-2.1"
private const val AI_TIMEOUT_MS = 45_000L
private const val FIREBASE_TIMEOUT_MS = 18_000L
private const val FAST_CHAT_TIMEOUT_MS = 10_000L
private const val FAST_CHAT_TOTAL_BUDGET_MS = 22_000L
private const val BACKGROUND_AI_TIMEOUT_MS = 10_000L
private const val BEAST_WORKER_TIMEOUT_MS = 45_000L
private const val IMAGE_TIMEOUT_MS = 45_000L

class MissingAiConfigException(message: String) : IOException(message)

private class AiTimeoutException(message: String, cause: Throwable? = null) : IOException(message, cause)

private fun Throwable.isTimeoutError(): Boolean =
  this is TimeoutCancellationException ||
    this is AiTimeoutException ||
    this is java.net.SocketTimeoutException ||
    this is java.io.InterruptedIOException

internal fun isRateLimitOrQuotaErrorMessage(message: String?): Boolean {
  val msg = message.orEmpty().lowercase()
  return msg.contains("429") ||
    msg.contains("quota") ||
    msg.contains("resource_exhausted") ||
    msg.contains("rate limit") ||
    msg.contains("exhausted") ||
    msg.contains("exceeded")
}

internal fun isFatalAuthOrConfigErrorMessage(message: String?): Boolean {
  if (isRateLimitOrQuotaErrorMessage(message)) return false
  val msg = message.orEmpty().lowercase()
  return msg.contains("http 401") ||
    msg.contains("http 403") ||
    msg.contains("api key") ||
    msg.contains("api_key_invalid") ||
    msg.contains("app check") ||
    msg.contains("permission_denied") ||
    msg.contains("permission") ||
    msg.contains("unauthenticated")
}

private fun Throwable.isRateLimitOrQuotaError(): Boolean =
  isRateLimitOrQuotaErrorMessage(message)

private fun Throwable.isFatalAuthOrConfigError(): Boolean =
  isFatalAuthOrConfigErrorMessage(message)

enum class FreeAiModel(
  val pillLabel: String,
  val displayName: String,
  val subtitle: String,
  val geminiModelId: String? = null,
) {
  GEMINI_3_8_FLASH(
    pillLabel = "Gemini 3.8 Flash",
    displayName = "Gemini 3.8 Flash",
    subtitle = "Fast everyday responses",
    geminiModelId = "gemini-3.8-flash",
  ),
  GEMINI_3_5_LITE(
    pillLabel = "Gemini 3.5 Flash-Lite",
    displayName = "Gemini 3.5 Flash-Lite",
    subtitle = "Lightweight everyday replies",
    geminiModelId = "gemini-3.5-flash-lite",
  ),
  GEMINI_3_1_LITE(
    pillLabel = "Gemini 3.1 Flash-Lite",
    displayName = "Gemini 3.1 Flash-Lite",
    subtitle = "Instant backup response",
    geminiModelId = "gemini-3.1-flash-lite",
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
    pillLabel = "Deep Research",
    displayName = "Advanced Deep Research",
    subtitle = "Gemini 4 Hydrogen with Search grounding",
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
  val resolvedModel: FreeAiModel? = null,
)

@Immutable
data class VisualExplanationResult(
  val imagePath: String? = null,
  val caption: String? = null,
  val diagramSpec: VisualDiagramSpec? = null,
)

/**
 * Multi-Provider AI Router & Deep Research Engine with Gemini 4 Hydrogen integration.
 * Automatically fails over across Gemini models and backup providers when rate limits are hit.
 */
class MultiAiResearchEngine(
  private val keysStore: FreeAiKeysStore,
  private val hydrogenQuotaStore: HydrogenQuotaStore? = null,
) {
  private val _rateLimitedModels = MutableStateFlow<Set<FreeAiModel>>(emptySet())
  val rateLimitedModels: StateFlow<Set<FreeAiModel>> = _rateLimitedModels.asStateFlow()

  fun markModelRateLimited(model: FreeAiModel) {
    _rateLimitedModels.update { it + model }
    Log.w(TAG, "Temporarily disabled rate-limited model: ${model.displayName}")
  }

  fun isModelRateLimited(model: FreeAiModel): Boolean = _rateLimitedModels.value.contains(model)

  fun resetRateLimits() {
    _rateLimitedModels.value = emptySet()
  }

  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(6, TimeUnit.SECONDS)
      .readTimeout(18, TimeUnit.SECONDS)
      .writeTimeout(10, TimeUnit.SECONDS)
      .callTimeout(22, TimeUnit.SECONDS)
      .build()

  private val fastChatClient: OkHttpClient =
    client.newBuilder()
      .connectTimeout(5, TimeUnit.SECONDS)
      .readTimeout(8, TimeUnit.SECONDS)
      .writeTimeout(6, TimeUnit.SECONDS)
      .callTimeout(10, TimeUnit.SECONDS)
      .build()

  private val streamingClient: OkHttpClient =
    client.newBuilder()
      .readTimeout(20, TimeUnit.SECONDS)
      .callTimeout(35, TimeUnit.SECONDS)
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
    isFasterHydrogenMode: Boolean = false,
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
      FreeAiModel.GEMINI_3_8_FLASH,
      FreeAiModel.GEMINI_3_5_LITE,
      FreeAiModel.GEMINI_3_1_LITE ->
        askGeminiWithFailover(
          selectedModel = model,
          keys = keys,
          question = sanitizedQuestion,
          systemInstruction = effectiveSystem,
          onLiveStatus = onLiveStatus,
          onStreamText = onStreamText,
        )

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
          onLiveStatus = onLiveStatus,
          personalContext = personalContext,
          isVoiceMode = isVoiceMode,
          voiceLanguageHint = voiceLanguageHint,
          onStreamText = onStreamText,
          isFasterHydrogenMode = isFasterHydrogenMode,
        )
    }
  }

  /**
   * 4-Angle Parallel Deep Research + 5th Master Synthesis Call.
   */
  suspend fun askBeastFourAngle(
    plainTextQuestion: String,
    onProgress: (BeastStepProgress) -> Unit,
    onLiveStatus: (String) -> Unit = {},
    personalContext: String = "",
    isVoiceMode: Boolean = false,
    voiceLanguageHint: String? = null,
    onStreamText: (String) -> Unit = {},
    isFasterHydrogenMode: Boolean = false,
  ): ResearchResult = coroutineScope {
    val question = sanitizePlainTextQuestion(plainTextQuestion)
    val keys = keysStore.getKeys()
    if (!isFirebaseAvailable() && !keys.hasAnyAiProvider) {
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
          withTimeout(BEAST_WORKER_TIMEOUT_MS) {
            queryBestAvailableAi(
              keys = keys,
              primaryFirebaseModel = MODEL_GEMINI_FLASH,
              systemInstruction =
                "You are Vesper's Intent & Solution Planner. Identify the user's actual goal, constraints, success criteria, and the best structure for the requested output. Be concise and concrete; do not assume the task is only a research report.",
              prompt = question,
            )
          }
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
          withTimeout(BEAST_WORKER_TIMEOUT_MS) {
            queryBestAvailableAi(
              keys = keys,
              primaryFirebaseModel = MODEL_GEMINI_FLASH,
              systemInstruction =
                "You are Vesper's Evidence Researcher. Find relevant, current, verifiable facts and references for the user's task. Separate established facts from uncertainty and never invent sources.",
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

    val deepLogicDeferred = async(Dispatchers.IO) {
      val result =
        try {
          withTimeout(BEAST_WORKER_TIMEOUT_MS) {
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
                    "You are Vesper's Builder & Reasoning Engine. Develop the practical solution, detailed structure, calculations, or implementation needed for the requested task. Preserve requested formats and be concise but specific.",
                  prompt = question,
                )
              } catch (e: CancellationException) {
                throw e
              } catch (_: Exception) {
                queryBestAvailableAi(
                  keys = keys,
                  primaryFirebaseModel = MODEL_GEMINI_FLASH,
                  systemInstruction =
                    "You are Vesper's Builder & Reasoning Engine. Develop the practical solution, detailed structure, calculations, or implementation needed for the requested task. Preserve requested formats and be concise but specific.",
                  prompt = question,
                )
              }
            } else if (keys.hasCloudflareKey) {
              try {
                tryCloudflareModels(
                  keys = keys,
                  models = listOf("@cf/meta/llama-3.3-70b-instruct-fp8-fast", "@cf/meta/llama-3.1-8b-instruct-fast"),
                  systemInstruction =
                    "You are Vesper's Builder & Reasoning Engine. Develop the practical solution, detailed structure, calculations, or implementation needed for the requested task. Preserve requested formats and be concise but specific.",
                  prompt = question,
                ) ?: throw IOException("Cloudflare AI returned empty output")
              } catch (e: CancellationException) {
                throw e
              } catch (_: Exception) {
                queryBestAvailableAi(
                  keys = keys,
                  primaryFirebaseModel = MODEL_GEMINI_FLASH,
                  systemInstruction =
                    "You are Vesper's Builder & Reasoning Engine. Develop the practical solution, detailed structure, calculations, or implementation needed for the requested task. Preserve requested formats and be concise but specific.",
                  prompt = question,
                )
              }
            } else {
              queryBestAvailableAi(
                keys = keys,
                primaryFirebaseModel = MODEL_GEMINI_FLASH,
                systemInstruction =
                  "You are Vesper's Builder & Reasoning Engine. Develop the practical solution, detailed structure, calculations, or implementation needed for the requested task. Preserve requested formats and be concise but specific.",
                prompt = question,
              )
            }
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
          withTimeout(BEAST_WORKER_TIMEOUT_MS) {
            if (keys.hasCloudflareKey) {
              tryCloudflareModels(
                keys = keys,
                models = listOf("@cf/meta/llama-3.3-70b-instruct-fp8-fast", "@cf/meta/llama-3.1-8b-instruct-fast"),
                systemInstruction =
                  "You are Vesper's Quality & Risk Reviewer. Critique the proposed answer or deliverable for factual gaps, missing requirements, weak assumptions, safety issues, and practical failure points. Suggest specific corrections.",
                prompt = question,
              ) ?: queryBestAvailableAi(
                keys = keys,
                primaryFirebaseModel = MODEL_GEMINI_LITE,
                systemInstruction = "You are Vesper's Quality & Risk Reviewer. Critique the proposed answer or deliverable for factual gaps, missing requirements, weak assumptions, safety issues, and practical failure points. Suggest specific corrections.",
                prompt = question,
              )
            } else {
              queryBestAvailableAi(
                keys = keys,
                primaryFirebaseModel = MODEL_GEMINI_LITE,
                systemInstruction =
                  "You are Vesper's Quality & Risk Reviewer. Critique the proposed answer or deliverable for factual gaps, missing requirements, weak assumptions, safety issues, and practical failure points. Suggest specific corrections.",
                prompt = question,
              )
            }
          }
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
      You are Vesper, the master orchestrator in Deep Research & Task Execution Mode.
      Synthesize the four independent engines into one high-quality final result.
      - Resolve contradictions where possible; explicitly flag any disagreement or missing evidence.
      - Remove repetition and check factual consistency, calculations, and internal logic.
      - Follow the user's requested output type instead of forcing a generic research-report template.
      - If the user requests a presentation or slide deck, produce clearly numbered slide headings with a title and 3–5 useful bullet points per slide.
      - If the user requests a spreadsheet, produce a clean table with meaningful column headings and rows.
      - If the user requests a Word/PDF document or report, produce a complete polished document with a title, sections, and actionable conclusions.
      - If the user requests code, provide complete code in the requested language plus concise usage notes.
      - If the user requests a flowchart, mind map, system diagram, or chart, include exactly one valid [DIAGRAM_SPEC] JSON block at the end.
      - For ordinary chat questions, answer naturally and directly; use research-report sections only when they genuinely improve clarity.
      - Never invent citations, sources, measurements, or certainty. Distinguish verified facts from assumptions.
      - For medical questions, provide educational context only; do not diagnose or prescribe; encourage appropriate professional care.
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

    val hydrogenApiKey =
      when {
        keys.hasGeminiKey -> keys.geminiKey.trim()
        isFirebaseAvailable() ->
          runCatching { FirebaseApp.getInstance().options.apiKey }.getOrNull().orEmpty()
        else -> ""
      }
    val hydrogenRemaining = hydrogenQuotaStore?.getRemainingRequests() ?: HydrogenQuotaStore.DAILY_CAP
    var synthesisCitations = emptyList<SearchCitation>()
    var usedHydrogenSynthesis = false
    val masterReport =
      try {
        val hydrogenSynthesis =
          if (hydrogenApiKey.isNotBlank() && hydrogenRemaining > 0) {
            runCatching {
              onLiveStatus("Cross-checking all research with Gemini Hydrogen synthesis…")
              executeGeminiHydrogenRequest(
                apiKey = hydrogenApiKey,
                systemInstruction = synthesisSystem,
                prompt = synthesisInput,
                isFasterMode = isFasterHydrogenMode,
                onStreamText = onStreamText,
                onStreamCitations = { synthesisCitations = it },
              ).also {
                usedHydrogenSynthesis = true
                hydrogenQuotaStore?.recordRequestCompleted()
              }.text
            }.onFailure { error ->
              if (error is CancellationException) throw error
              if (error.isRateLimitOrQuotaError()) hydrogenQuotaStore?.recordQuotaExceeded()
              Log.w(TAG, "Hydrogen master synthesis unavailable; using Gemini fallback: ${error.message}")
            }.getOrNull()?.takeIf { it.isNotBlank() }
          } else {
            null
          }
        hydrogenSynthesis ?: queryBestAvailableAi(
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
      attributionTags =
        buildList {
          add("BEAST DEEP RESEARCH")
          add("4-ANGLE SYNTHESIS")
          add(if (usedHydrogenSynthesis) "GEMINI HYDROGEN SYNTHESIS" else "GEMINI SYNTHESIS")
          if (keys.hasOpenRouterOrGroqKey) add(if (keys.isGroqKey) "GROQ REASONING" else "OPENROUTER REASONING")
          if (keys.hasCloudflareKey) add("CLOUDFLARE REVIEW")
          add("LIVE WEB CHECK")
        }.distinct(),
      citations = synthesisCitations,
      resolvedModel = FreeAiModel.BEAST_MODE,
      rawPerspectives =
        BeastPerspectives(
          overview = overviewOut,
          liveWeb = liveWebOut,
          deepLogic = deepLogicOut,
          critique = critiqueOut,
        ),
    )
  }

  suspend fun askDeepResearch(
    plainTextQuestion: String,
    isFasterHydrogenMode: Boolean,
    onLiveStatus: (String) -> Unit,
    onBeastProgress: (BeastStepProgress) -> Unit = {},
    personalContext: String = "",
    isVoiceMode: Boolean = false,
    voiceLanguageHint: String? = null,
    onStreamText: (String) -> Unit = {},
  ): ResearchResult {
    val question = sanitizePlainTextQuestion(plainTextQuestion)
    val keys = keysStore.getKeys()
    val apiKey =
      when {
        keys.hasGeminiKey -> keys.geminiKey.trim()
        isFirebaseAvailable() ->
          runCatching { FirebaseApp.getInstance().options.apiKey }.getOrNull().orEmpty()
        else -> ""
      }

    val deepSystemPrompt =
      buildString {
        appendLine("You are Vesper, an expert research intelligence system in Deep Research Mode.")
        appendLine("Provide an exhaustive, high-depth analysis synthesizing real-time facts with comprehensive multi-step reasoning.")
        appendLine("Structure your report cleanly:")
        appendLine("1. Executive Summary")
        appendLine("2. Deep Dive Analysis & Findings")
        appendLine("3. Technical Breakdown & Evidence")
        appendLine("4. Limitations, Caveats & Strategic Next Steps")
        appendLine("Avoid unnecessary pleasantries. Never hallucinate sources. Rely on grounded Google Search for live external facts.")
        if (personalContext.isNotBlank()) {
          appendLine("\nUser Personal Intelligence Context (use naturally if relevant):")
          appendLine(personalContext.take(1800))
        }
      }

    val remaining = hydrogenQuotaStore?.getRemainingRequests() ?: HydrogenQuotaStore.DAILY_CAP
    var lastError: Throwable? = null

    // 1. Try gemini-4-hydrogen if remaining quota > 0 and apiKey is present
    if (remaining > 0 && apiKey.isNotBlank()) {
      val speedLabel = if (isFasterHydrogenMode) "Faster Mode (thinking: low)" else "Deep Reasoning (thinking: high)"
      onLiveStatus("Deep Researching with Gemini 4 Hydrogen ($speedLabel)…")
      try {
        val result =
          executeGeminiHydrogenRequest(
            apiKey = apiKey,
            systemInstruction = deepSystemPrompt,
            prompt = question,
            isFasterMode = isFasterHydrogenMode,
            onStreamText = onStreamText,
          )
        if (result.text.isNotBlank()) {
          hydrogenQuotaStore?.recordRequestCompleted()
          return ResearchResult(
            text = result.text,
            isBeastReport = true,
            attributionTags =
              listOf(
                "GEMINI 4 HYDROGEN",
                "DEEP RESEARCH",
                if (isFasterHydrogenMode) "SPEED MODE" else "DEEP REASONING",
                "GOOGLE SEARCH GROUNDED",
              ),
            citations = result.citations,
            resolvedModel = FreeAiModel.BEAST_MODE,
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        lastError = e
        Log.w(TAG, "Gemini 4 Hydrogen call failed: ${e.message}", e)
        if (e.isRateLimitOrQuotaError()) {
          hydrogenQuotaStore?.recordQuotaExceeded()
          Log.w(TAG, "Gemini 4 Hydrogen quota exhausted (429). Locked to 0/20.")
        }
      }
    } else if (remaining <= 0) {
      Log.i(TAG, "Gemini 4 Hydrogen daily quota is 0/20. Automatically failing over Deep Research...")
    }

    // 2. Fallback Step A: Failover to gemini-3.8-flash with Google Search Grounding
    if (apiKey.isNotBlank() && !isModelRateLimited(FreeAiModel.GEMINI_3_8_FLASH)) {
      onLiveStatus("Failing over Deep Research to Gemini 3.8 Flash (Search Grounded)…")
      try {
        val result =
          callGeminiUserKeyApiWithGrounding(
            apiKey = apiKey,
            modelId = MODEL_GEMINI_3_8_FLASH,
            systemInstruction = deepSystemPrompt,
            prompt = question,
            useGoogleSearch = true,
            disableThinking = false,
            onStreamText = onStreamText,
          )
        if (result.text.isNotBlank()) {
          return ResearchResult(
            text = result.text,
            isBeastReport = true,
            attributionTags = listOf("GEMINI 3.8 FLASH", "DEEP RESEARCH FALLBACK", "GOOGLE SEARCH GROUNDED"),
            citations = result.citations,
            resolvedModel = FreeAiModel.GEMINI_3_8_FLASH,
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        lastError = e
        if (e.isRateLimitOrQuotaError()) {
          markModelRateLimited(FreeAiModel.GEMINI_3_8_FLASH)
        }
        Log.w(TAG, "Deep research fallback to Gemini 3.8 Flash failed: ${e.message}", e)
      }
    }

    // 3. Fallback Step B: Failover to gemini-3.5-flash-lite with Google Search Grounding
    if (apiKey.isNotBlank() && !isModelRateLimited(FreeAiModel.GEMINI_3_5_LITE)) {
      onLiveStatus("Failing over Deep Research to Gemini 3.5 Flash-Lite (Search Grounded)…")
      try {
        val result =
          callGeminiUserKeyApiWithGrounding(
            apiKey = apiKey,
            modelId = MODEL_GEMINI_3_5_LITE,
            systemInstruction = deepSystemPrompt,
            prompt = question,
            useGoogleSearch = true,
            disableThinking = true,
            onStreamText = onStreamText,
          )
        if (result.text.isNotBlank()) {
          return ResearchResult(
            text = result.text,
            isBeastReport = true,
            attributionTags = listOf("GEMINI 3.5 FLASH-LITE", "DEEP RESEARCH FALLBACK", "GOOGLE SEARCH GROUNDED"),
            citations = result.citations,
            resolvedModel = FreeAiModel.GEMINI_3_5_LITE,
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        lastError = e
        if (e.isRateLimitOrQuotaError()) {
          markModelRateLimited(FreeAiModel.GEMINI_3_5_LITE)
        }
        Log.w(TAG, "Deep research fallback to Gemini 3.5 Flash-Lite failed: ${e.message}", e)
      }
    }

    // 4. Fallback Step C: Backup providers (Groq/OpenRouter/Cloudflare) or Firebase Beast fallback
    if (keys.hasOpenRouterOrGroqKey || keys.hasCloudflareKey) {
      onLiveStatus("Failing over Deep Research to backup provider…")
      val backupAttempt = runCatching {
        tryOptionalUserKeys(
          keys = keys.copy(geminiKey = ""),
          systemInstruction = deepSystemPrompt,
          prompt = question,
          useGoogleSearchIfKey = false,
          allowOtherProvidersFallback = true,
          disableThinking = false,
          onStreamText = onStreamText,
        )
      }
      val backupText = backupAttempt.getOrNull()?.getOrNull()
      if (!backupText.isNullOrBlank()) {
        val resolvedBackup =
          if (keys.hasOpenRouterOrGroqKey) FreeAiModel.LLAMA_3_3_70B else FreeAiModel.CLOUDFLARE_AI
        return ResearchResult(
          text = backupText,
          isBeastReport = true,
          attributionTags = listOf("BACKUP PROVIDER", "DEEP RESEARCH FALLBACK"),
          resolvedModel = resolvedBackup,
        )
      }
      backupAttempt.exceptionOrNull()?.let { err ->
        if (err is CancellationException) throw err
        lastError = err
      }
    }

    if (isFirebaseAvailable()) {
      onLiveStatus("Running multi-angle Deep Research fallback…")
      try {
        return askBeastFourAngle(
          plainTextQuestion = question,
          onProgress = onBeastProgress,
          onLiveStatus = onLiveStatus,
          personalContext = personalContext,
          isVoiceMode = isVoiceMode,
          voiceLanguageHint = voiceLanguageHint,
          onStreamText = onStreamText,
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        lastError = e
        Log.e(TAG, "Beast four-angle fallback failed", e)
      }
    }

    throw lastError ?: IOException("Deep Research failed on all available providers.")
  }

  private suspend fun executeGeminiHydrogenRequest(
    apiKey: String,
    systemInstruction: String,
    prompt: String,
    isFasterMode: Boolean,
    onStreamText: (String) -> Unit,
    onStreamCitations: (List<SearchCitation>) -> Unit = {},
  ): GeminiApiResult = withContext(Dispatchers.IO) {
    fun buildPayload(includeThinkingLevel: Boolean, includeThinkingBudget: Boolean): JSONObject {
      return JSONObject().apply {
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
        if (includeThinkingLevel || includeThinkingBudget) {
          val thinkingObj = JSONObject().apply {
            if (includeThinkingLevel) {
              put("thinkingLevel", if (isFasterMode) "low" else "high")
            }
            if (includeThinkingBudget) {
              put("thinkingBudget", if (isFasterMode) 1024 else 8192)
            }
          }
          put("generationConfig", JSONObject().put("thinkingConfig", thinkingObj))
        }
        put("tools", JSONArray().put(JSONObject().put("googleSearch", JSONObject())))
      }
    }

    val url =
      "https://generativelanguage.googleapis.com/v1beta/models/$MODEL_GEMINI_HYDROGEN:streamGenerateContent?alt=sse&key=$apiKey"

    fun sendRequest(payload: JSONObject): GeminiApiResult {
      val request =
        Request.Builder()
          .url(url)
          .header("Accept", "text/event-stream")
          .header("Accept-Encoding", "identity")
          .header("Cache-Control", "no-cache")
          .header("Content-Type", "application/json")
          .post(payload.toString().toRequestBody("application/json".toMediaType()))
          .build()

      streamingClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          val raw = response.body?.string().orEmpty()
          throw IOException("Gemini HTTP ${response.code}: ${extractErrorMessage(raw)}")
        }
        val contentType = response.header("Content-Type").orEmpty().lowercase()
        if (contentType.contains("application/json") && !contentType.contains("text/event-stream")) {
          val rawBody = response.body?.string().orEmpty()
          return GeminiSseStreamParser.parseNonSseJsonResponse(
            rawBody = rawBody,
            onChunkText = onStreamText,
            onCitations = onStreamCitations,
          )
        }
        val source = response.body?.source() ?: throw IOException("Empty Gemini stream")
        return GeminiSseStreamParser.parseBufferedSource(
          source = source,
          onChunkText = onStreamText,
          onCitations = onStreamCitations,
        )
      }
    }

    try {
      sendRequest(buildPayload(includeThinkingLevel = true, includeThinkingBudget = false))
    } catch (e: IOException) {
      val msg = e.message.orEmpty().lowercase()
      if (msg.contains("http 400")) {
        try {
          sendRequest(buildPayload(includeThinkingLevel = false, includeThinkingBudget = true))
        } catch (e2: IOException) {
          sendRequest(buildPayload(includeThinkingLevel = false, includeThinkingBudget = false))
        }
      } else {
        throw e
      }
    }
  }

  suspend fun queryBackgroundAi(
    prompt: String,
    systemInstruction: String = "",
  ): String {
    val cleanPrompt = sanitizePlainTextQuestion(prompt)
    val keys = keysStore.getKeys()
    val apiKey =
      when {
        keys.hasGeminiKey -> keys.geminiKey.trim()
        isFirebaseAvailable() ->
          runCatching { FirebaseApp.getInstance().options.apiKey }.getOrNull().orEmpty()
        else -> ""
      }

    // Priority for background tasks: Strictly gemini-3.5-flash-lite -> gemini-3.1-flash-lite -> backup
    // NEVER gemini-3.8-flash and NEVER gemini-4-hydrogen!
    val backgroundModels = listOf(MODEL_GEMINI_3_5_LITE, MODEL_GEMINI_3_1_LITE)
    var lastError: Throwable? = null

    if (apiKey.isNotBlank()) {
      for (modelId in backgroundModels) {
        try {
          val result =
            withTimeout(BACKGROUND_AI_TIMEOUT_MS) {
              callGeminiUserKeyApi(
                apiKey = apiKey,
                modelId = modelId,
                systemInstruction = systemInstruction,
                prompt = cleanPrompt,
                useGoogleSearch = false,
                disableThinking = true,
                useFastClient = true,
              )
            }
          if (result.isNotBlank()) return result
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          lastError = e
          Log.w(TAG, "Background call failed for $modelId: ${e.message}")
          if (e.isTimeoutError() || e.isFatalAuthOrConfigError()) break
        }
      }
    }

    if (isFirebaseAvailable()) {
      try {
        return callFirebaseAi(
          modelId = MODEL_GEMINI_3_5_LITE,
          systemInstruction = systemInstruction,
          prompt = cleanPrompt,
          timeoutMs = BACKGROUND_AI_TIMEOUT_MS,
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        lastError = e
        Log.w(TAG, "Background Firebase call failed: ${e.message}")
      }
    }

    if (keys.hasOpenRouterOrGroqKey) {
      try {
        val out =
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
            prompt = cleanPrompt,
          )
        if (out.isNotBlank()) return out
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        lastError = e
      }
    }

    if (keys.hasCloudflareKey) {
      try {
        val out =
          callCloudflareWorkersAi(
            accountId = keys.cloudflareAccountId,
            apiToken = keys.cloudflareApiToken,
            modelId = "@cf/meta/llama-3.1-8b-instruct-fast",
            systemInstruction = systemInstruction,
            prompt = cleanPrompt,
          )
        if (out.isNotBlank()) return out
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        lastError = e
      }
    }

    throw lastError ?: IOException("Background AI request failed on all available models.")
  }

  suspend fun generateChatTitle(firstMessage: String): String? {
    val clean = sanitizePlainTextQuestion(firstMessage)
    if (clean.isBlank()) return null
    val systemPrompt =
      "You generate very short, clean conversation titles. Output ONLY 2 to 5 words summarizing the user's inquiry. No punctuation, no quotes, no markdown, no emojis."
    return try {
      val title = queryBackgroundAi(clean.take(200), systemPrompt).trim().replace("\"", "").replace("\n", " ")
      if (title.isNotBlank()) title.take(36) else null
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Chat title generation failed: ${e.message}")
      null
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
    val systemPrompt =
      "You are a real-time speech translator. Translate the user's spoken phrase accurately into $targetLanguageLabel. Output ONLY the natural translated text with zero explanations, notes, or quotation marks."
    return try {
      queryBackgroundAi(
        prompt = cleanUtterance,
        systemInstruction = systemPrompt,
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
    val systemPrompt =
      "Extract expense line items from the receipt text. Output one line per expense using exact pipe format: Date | Merchant | Category | Amount | Notes. Use plain text only with no markdown or headers."
    return try {
      queryBackgroundAi(
        prompt = clean,
        systemInstruction = systemPrompt,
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
    val geminiModels =
      listOf(
        MODEL_GEMINI_3_5_LITE,
        MODEL_GEMINI_3_1_LITE,
        MODEL_GEMINI_3_8_FLASH,
        MODEL_GEMINI_2_5_FLASH,
        MODEL_GEMINI_2_5_LITE,
      )
    for (modelId in geminiModels) {
      val freeAiEntry = FreeAiModel.entries.firstOrNull { it.geminiModelId == modelId }
      if (freeAiEntry != null && isModelRateLimited(freeAiEntry)) continue
      val result =
        try {
          callGeminiUserKeyApiWithGrounding(
            apiKey = apiKey,
            modelId = modelId,
            systemInstruction = systemInstruction,
            prompt = question,
            useGoogleSearch = true,
            disableThinking = true,
            useFastClient = false,
            onStreamText = onStreamText,
          )
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          lastError = e
          Log.w(TAG, "Web search grounding failed for $modelId", e)
          if (e.isRateLimitOrQuotaError() && freeAiEntry != null) {
            markModelRateLimited(freeAiEntry)
          }
          if (e.isFatalAuthOrConfigError()) break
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

  private suspend fun askGeminiWithFailover(
    selectedModel: FreeAiModel,
    keys: FreeAiKeys,
    question: String,
    systemInstruction: String,
    onLiveStatus: (String) -> Unit,
    onStreamText: (String) -> Unit,
  ): ResearchResult {
    val chain =
      when (selectedModel) {
        FreeAiModel.GEMINI_3_8_FLASH ->
          listOf(FreeAiModel.GEMINI_3_8_FLASH, FreeAiModel.GEMINI_3_5_LITE, FreeAiModel.GEMINI_3_1_LITE)
        FreeAiModel.GEMINI_3_5_LITE ->
          listOf(FreeAiModel.GEMINI_3_5_LITE, FreeAiModel.GEMINI_3_1_LITE, FreeAiModel.GEMINI_3_8_FLASH)
        FreeAiModel.GEMINI_3_1_LITE ->
          listOf(FreeAiModel.GEMINI_3_1_LITE, FreeAiModel.GEMINI_3_5_LITE, FreeAiModel.GEMINI_3_8_FLASH)
        else ->
          listOf(FreeAiModel.GEMINI_3_5_LITE, FreeAiModel.GEMINI_3_1_LITE, FreeAiModel.GEMINI_3_8_FLASH)
      }

    val startMs = System.currentTimeMillis()
    var lastError: Throwable? = null
    var fatalAuthError = false

    for (candidate in chain) {
      if (isModelRateLimited(candidate)) {
        Log.d(TAG, "Skipping rate-limited model: ${candidate.displayName}")
        continue
      }
      val elapsedMs = System.currentTimeMillis() - startMs
      val remainingBudgetMs = FAST_CHAT_TOTAL_BUDGET_MS - elapsedMs
      if (remainingBudgetMs < 3_000L && lastError != null) {
        Log.w(TAG, "Fast-chat budget exhausted before ${candidate.displayName}; exiting primary loop.")
        break
      }

      onLiveStatus("Thinking with ${candidate.displayName}…")
      val candidateModelId = candidate.geminiModelId ?: MODEL_GEMINI_3_5_LITE
      val attemptTimeoutMs = remainingBudgetMs.coerceIn(4_000L, FAST_CHAT_TIMEOUT_MS)

      val attempt = runCatching {
        executeSingleGeminiModel(
          keys = keys,
          modelId = candidateModelId,
          systemInstruction = systemInstruction,
          prompt = question,
          timeoutMs = attemptTimeoutMs,
          onStreamText = onStreamText,
        )
      }

      if (attempt.isSuccess) {
        val text = attempt.getOrThrow()
        if (text.isNotBlank()) {
          return ResearchResult(
            text = text,
            isBeastReport = false,
            attributionTags = listOf(candidate.displayName.uppercase()),
            resolvedModel = candidate,
          )
        }
      } else {
        val err = attempt.exceptionOrNull()!!
        if (err is CancellationException) throw err
        lastError = err
        Log.w(TAG, "Gemini attempt for ${candidate.displayName} failed: ${err.message}", err)
        if (err.isRateLimitOrQuotaError()) {
          markModelRateLimited(candidate)
          Log.w(TAG, "Marked ${candidate.displayName} as rate-limited, silently failing over...")
          continue
        }
        if (err.isFatalAuthOrConfigError()) {
          fatalAuthError = true
          Log.w(TAG, "Fatal auth/config error on ${candidate.displayName}; skipping remaining Gemini models.")
          break
        }
        if (!keys.hasGeminiKey && err.isTimeoutError()) {
          Log.w(TAG, "Firebase AI timed out on ${candidate.displayName}; skipping remaining Firebase retries.")
          break
        }
      }
    }

    // Secondary silent Gemini 2.5 failover when 3.x models experience 503 high demand or 429 limits
    if (!fatalAuthError && keys.hasGeminiKey) {
      val secondaryIds = listOf(MODEL_GEMINI_2_5_FLASH, MODEL_GEMINI_2_5_LITE)
      for (fallbackId in secondaryIds) {
        onLiveStatus("Switching to stable Gemini backup…")
        val fallbackAttempt = runCatching {
          executeSingleGeminiModel(
            keys = keys,
            modelId = fallbackId,
            systemInstruction = systemInstruction,
            prompt = question,
            timeoutMs = FAST_CHAT_TIMEOUT_MS,
            onStreamText = onStreamText,
          )
        }
        if (fallbackAttempt.isSuccess) {
          val text = fallbackAttempt.getOrThrow()
          if (text.isNotBlank()) {
            return ResearchResult(
              text = text,
              isBeastReport = false,
              attributionTags = listOf(fallbackId.uppercase()),
              resolvedModel = null,
            )
          }
        } else {
          val err = fallbackAttempt.exceptionOrNull()!!
          if (err is CancellationException) throw err
          lastError = err
          Log.w(TAG, "Secondary Gemini backup $fallbackId failed: ${err.message}")
          if (err.isFatalAuthOrConfigError()) break
        }
      }
    }

    // Backup provider failover only if backup provider keys are actually configured
    if (keys.hasOpenRouterOrGroqKey || keys.hasCloudflareKey) {
      onLiveStatus("Routing to available backup provider…")
      val backupAttempt = runCatching {
        withTimeout(FAST_CHAT_TIMEOUT_MS) {
          tryOptionalUserKeys(
            keys = keys.copy(geminiKey = ""),
            systemInstruction = systemInstruction,
            prompt = question,
            useGoogleSearchIfKey = false,
            allowOtherProvidersFallback = true,
            disableThinking = true,
            onStreamText = onStreamText,
          )
        }
      }

      val backupResult = backupAttempt.getOrNull()?.getOrNull()
      if (!backupResult.isNullOrBlank()) {
        val backupResolvedModel =
          if (keys.hasOpenRouterOrGroqKey) FreeAiModel.LLAMA_3_3_70B else FreeAiModel.CLOUDFLARE_AI
        return ResearchResult(
          text = backupResult,
          isBeastReport = false,
          attributionTags = listOf("BACKUP PROVIDER"),
          resolvedModel = backupResolvedModel,
        )
      }
      backupAttempt.exceptionOrNull()?.let { err ->
        if (err is CancellationException) throw err
      }
    }

    throw lastError ?: IOException("All Gemini models and backup providers are currently unavailable or rate-limited.")
  }

  private suspend fun executeSingleGeminiModel(
    keys: FreeAiKeys,
    modelId: String,
    systemInstruction: String,
    prompt: String,
    timeoutMs: Long = FAST_CHAT_TIMEOUT_MS,
    onStreamText: (String) -> Unit = {},
  ): String {
    if (keys.hasGeminiKey) {
      return withTimeout(timeoutMs) {
        callGeminiUserKeyApi(
          apiKey = keys.geminiKey.trim(),
          modelId = modelId,
          systemInstruction = systemInstruction,
          prompt = prompt,
          useGoogleSearch = false,
          disableThinking = true,
          useFastClient = true,
          onStreamText = onStreamText,
        )
      }
    }

    if (isFirebaseAvailable()) {
      return callFirebaseAi(
        modelId = modelId,
        systemInstruction = systemInstruction,
        prompt = prompt,
        timeoutMs = minOf(timeoutMs, FIREBASE_TIMEOUT_MS),
        onStreamText = onStreamText,
      )
    }

    throw MissingAiConfigException("No Gemini API key or Firebase configuration available.")
  }

  private suspend fun queryDeepSeekR1(
    keys: FreeAiKeys,
    question: String,
    systemInstruction: String,
    onLiveStatus: (String) -> Unit,
    onStreamText: (String) -> Unit,
  ): ResearchResult {
    if (keys.hasOpenRouterOrGroqKey) {
      onLiveStatus("Running DeepSeek R1 reasoning…")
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
            onStreamText = onStreamText,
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
      onLiveStatus("Running Cloudflare reasoning…")
      val cfOut =
        runCatching {
          tryCloudflareModels(
            keys = keys,
            models = listOf("@cf/deepseek-ai/deepseek-r1-distill-qwen-32b", "@cf/meta/llama-3.3-70b-instruct-fp8-fast"),
            systemInstruction = systemInstruction,
            prompt = question,
            onStreamText = onStreamText,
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

    onLiveStatus("Routing to Gemini 3.8…")
    val answer =
      queryBestAvailableAi(
        keys = keys,
        primaryFirebaseModel = MODEL_GEMINI_FLASH,
        systemInstruction =
          "$systemInstruction\n\nProvide careful step-by-step logical and mathematical reasoning.",
        prompt = question,
        disableThinking = false,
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
            onStreamText = onStreamText,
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
      onLiveStatus("Running Cloudflare Llama…")
      val cfOut =
        runCatching {
          tryCloudflareModels(
            keys = keys,
            models = listOf("@cf/meta/llama-3.3-70b-instruct-fp8-fast", "@cf/meta/llama-3.1-8b-instruct-fast"),
            systemInstruction = systemInstruction,
            prompt = question,
            onStreamText = onStreamText,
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
          "@cf/meta/llama-3.1-8b-instruct-fast",
          "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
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
              onStreamText = onStreamText,
            )
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            lastCfError = e
            Log.w(TAG, "Cloudflare Workers AI failed for $modelId", e)
            if (e.isTimeoutError() || e.isFatalAuthOrConfigError()) break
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

  private suspend fun queryBestAvailableAi(
    keys: FreeAiKeys,
    primaryFirebaseModel: String,
    systemInstruction: String,
    prompt: String,
    useGoogleSearchIfKey: Boolean = false,
    allowOtherProvidersFallback: Boolean = true,
    disableThinking: Boolean = true,
    onStreamText: (String) -> Unit = {},
  ): String {
    // Fast path: if the user bundled their own Gemini API key (e.g. GitHub Secrets APK),
    // call direct Gemini SSE first so App Check delays/403s never slow down chat responses.
    if (keys.hasGeminiKey) {
      val directAttempt =
        tryGeminiUserKeyModels(
          apiKey = keys.geminiKey.trim(),
          systemInstruction = systemInstruction,
          prompt = prompt,
          useGoogleSearch = useGoogleSearchIfKey,
          disableThinking = disableThinking,
          onStreamText = onStreamText,
        )
      directAttempt.getOrNull()?.let { return it }

      if (allowOtherProvidersFallback && (keys.hasOpenRouterOrGroqKey || keys.hasCloudflareKey)) {
        tryOptionalUserKeys(
          keys = keys.copy(geminiKey = ""),
          systemInstruction = systemInstruction,
          prompt = prompt,
          useGoogleSearchIfKey = useGoogleSearchIfKey,
          allowOtherProvidersFallback = true,
          disableThinking = disableThinking,
          onStreamText = onStreamText,
        ).getOrNull()?.let { return it }
      }

      if (isFirebaseAvailable()) {
        runCatching {
          withTimeout(12_000L) {
            queryFirebaseWithFallback(
              primaryModel = primaryFirebaseModel,
              systemInstruction = systemInstruction,
              prompt = prompt,
              allowSecondaryRetry = false,
              onStreamText = onStreamText,
            )
          }
        }.onFailure {
          if (it is CancellationException) throw it
        }.getOrNull()?.let { return it }
      }

      directAttempt.exceptionOrNull()?.let { throw it }
    }

    if (isFirebaseAvailable()) {
      return try {
        queryFirebaseWithFallback(
          primaryModel = primaryFirebaseModel,
          systemInstruction = systemInstruction,
          prompt = prompt,
          allowSecondaryRetry = !keys.hasAnyAiProvider,
          onStreamText = onStreamText,
        )
      } catch (e: CancellationException) {
        throw e
      } catch (firebaseErr: Exception) {
        if (firebaseErr.isTimeoutError() && !keys.hasAnyAiProvider) {
          throw firebaseErr
        }
        tryOptionalUserKeys(
          keys = keys,
          systemInstruction = systemInstruction,
          prompt = prompt,
          useGoogleSearchIfKey = useGoogleSearchIfKey,
          allowOtherProvidersFallback = allowOtherProvidersFallback,
          disableThinking = disableThinking,
          onStreamText = onStreamText,
        ).getOrNull() ?: throw firebaseErr
      }
    }

    val userKeyAttempt =
      tryOptionalUserKeys(
        keys = keys,
        systemInstruction = systemInstruction,
        prompt = prompt,
        useGoogleSearchIfKey = useGoogleSearchIfKey,
        allowOtherProvidersFallback = allowOtherProvidersFallback,
        disableThinking = disableThinking,
        onStreamText = onStreamText,
      )
    userKeyAttempt.getOrNull()?.let { return it }

    userKeyAttempt.exceptionOrNull()?.let { realProviderError ->
      if (realProviderError.isRateLimitOrQuotaError()) {
        throw IOException(
          "Gemini Free Tier quota exceeded (limit: 20 requests/day). Please select 'Fast Lite / Llama 4', 'DeepSeek R1 Reasoning', or 'Cloudflare Workers AI' from the top model menu.",
          realProviderError,
        )
      }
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

  private suspend fun tryGeminiUserKeyModels(
    apiKey: String,
    systemInstruction: String,
    prompt: String,
    useGoogleSearch: Boolean,
    disableThinking: Boolean,
    onStreamText: (String) -> Unit = {},
  ): Result<String?> {
    var lastError: Throwable? = null
    val geminiModels =
      listOf(
        MODEL_GEMINI_3_5_LITE,
        MODEL_GEMINI_3_1_LITE,
        MODEL_GEMINI_3_8_FLASH,
        MODEL_GEMINI_2_5_FLASH,
        MODEL_GEMINI_2_5_LITE,
      )
    for (modelId in geminiModels) {
      val freeAiEntry = FreeAiModel.entries.firstOrNull { it.geminiModelId == modelId }
      if (freeAiEntry != null && isModelRateLimited(freeAiEntry)) continue
      val direct =
        try {
          withTimeout(if (disableThinking) FAST_CHAT_TIMEOUT_MS else 22_000L) {
            callGeminiUserKeyApi(
              apiKey = apiKey,
              modelId = modelId,
              systemInstruction = systemInstruction,
              prompt = prompt,
              useGoogleSearch = useGoogleSearch,
              disableThinking = disableThinking,
              useFastClient = disableThinking,
              onStreamText = onStreamText,
            )
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          lastError = e
          Log.w(TAG, "Gemini user key call failed for $modelId: ${e.message}", e)
          if (e.isRateLimitOrQuotaError()) {
            if (freeAiEntry != null) markModelRateLimited(freeAiEntry)
            continue
          }
          if (e.isFatalAuthOrConfigError()) break
          null
        }
      if (!direct.isNullOrBlank()) return Result.success(direct)
    }
    return if (lastError != null) Result.failure(lastError) else Result.success(null)
  }

  private suspend fun tryOptionalUserKeys(
    keys: FreeAiKeys,
    systemInstruction: String,
    prompt: String,
    useGoogleSearchIfKey: Boolean,
    allowOtherProvidersFallback: Boolean = true,
    disableThinking: Boolean = true,
    onStreamText: (String) -> Unit = {},
  ): Result<String?> {
    var lastError: Throwable? = null

    if (keys.hasGeminiKey) {
      val geminiAttempt =
        tryGeminiUserKeyModels(
          apiKey = keys.geminiKey.trim(),
          systemInstruction = systemInstruction,
          prompt = prompt,
          useGoogleSearch = useGoogleSearchIfKey,
          disableThinking = disableThinking,
          onStreamText = onStreamText,
        )
      geminiAttempt.getOrNull()?.let { return Result.success(it) }
      lastError = geminiAttempt.exceptionOrNull()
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
              onStreamText = onStreamText,
            )
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            lastError = e
            Log.w(TAG, "Optional OpenRouter/Groq key call failed for $modelId", e)
            if (e.isTimeoutError() || e.isFatalAuthOrConfigError()) break
            null
          }
        if (!direct.isNullOrBlank()) return Result.success(direct)
      }
    }

    if (keys.hasCloudflareKey) {
      val cfModels =
        listOf(
          "@cf/meta/llama-3.1-8b-instruct-fast",
          "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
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
              onStreamText = onStreamText,
            )
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            lastError = e
            Log.w(TAG, "Optional Cloudflare Workers AI call failed for $modelId", e)
            if (e.isTimeoutError() || e.isFatalAuthOrConfigError()) break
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
    allowSecondaryRetry: Boolean = true,
    onStreamText: (String) -> Unit = {},
  ): String {
    val secondaryModel =
      if (primaryModel == MODEL_GEMINI_FLASH) MODEL_GEMINI_LITE else MODEL_GEMINI_FLASH

    return try {
      callFirebaseAi(
        modelId = primaryModel,
        systemInstruction = systemInstruction,
        prompt = prompt,
        timeoutMs = if (allowSecondaryRetry) AI_TIMEOUT_MS else FIREBASE_TIMEOUT_MS,
        onStreamText = onStreamText,
      )
    } catch (e: CancellationException) {
      throw e
    } catch (primaryErr: Exception) {
      if (!allowSecondaryRetry || primaryErr.isTimeoutError() || primaryErr.isFatalAuthOrConfigError()) {
        throw primaryErr
      }
      Log.e(TAG, "Firebase AI call failed for $primaryModel, retrying with $secondaryModel", primaryErr)
      try {
        callFirebaseAi(
          modelId = secondaryModel,
          systemInstruction = systemInstruction,
          prompt = prompt,
          timeoutMs = AI_TIMEOUT_MS,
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
    timeoutMs: Long = AI_TIMEOUT_MS,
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
      withTimeout(timeoutMs) {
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
          withTimeout(timeoutMs) {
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
        Log.w(TAG, "Firebase AI stream hit ${timeoutMs / 1000}s cap with partial output for $modelId")
        partial
      } else {
        Log.e(TAG, "Firebase AI timed out after ${timeoutMs / 1000}s for $modelId", e)
        throw AiTimeoutException(
          "AI request timed out after ${timeoutMs / 1000} seconds. Please check your connection and try again.",
          e,
        )
      }
    } catch (e: CancellationException) {
      throw e
    }
  }

  /**
   * Generates a real AI illustration (saved to app-private storage) or structured diagram
   * whenever an answer is deep, long, or hard to explain purely in words.
   */
  suspend fun generateVisualExplanation(
    context: Context,
    question: String,
    answerText: String,
  ): VisualExplanationResult? =
    withContext(Dispatchers.IO) {
      val cleanQuestion = sanitizePlainTextQuestion(question)
      val keys = keysStore.getKeys()

      // If user explicitly asked for a flowchart/mindmap/chart, build crisp native diagram first.
      if (DiagramChartParser.isDiagramOrChartRequest(cleanQuestion)) {
        val spec = generateStructuredDiagram(keys, cleanQuestion, answerText)
        if (spec != null) {
          return@withContext VisualExplanationResult(
            caption = spec.title,
            diagramSpec = spec,
          )
        }
      }

      val imagePrompt =
        buildString {
          append("Create a clean, modern educational visual diagram / illustration explaining: ")
          append(cleanQuestion.take(180))
          append(". Visual focus: ")
          append(answerText.replace(Regex("[#*`]+"), " ").replace(Regex("\\s+"), " ").take(260))
          append(". Dark minimalist obsidian aesthetic, crisp high-contrast shapes, clear visual storytelling, no cluttered tiny text.")
        }

      val generatedBitmap =
        tryGenerateCloudflareImage(keys, imagePrompt)
          ?: tryGenerateFirebaseImage(imagePrompt)
          ?: tryGenerateGeminiKeyImage(keys, imagePrompt)

      if (generatedBitmap != null) {
        val savedPath = saveVisualBitmap(context, generatedBitmap)
        generatedBitmap.recycle()
        if (savedPath != null) {
          return@withContext VisualExplanationResult(
            imagePath = savedPath,
            caption = "Visual breakdown: ${cleanQuestion.take(64)}",
          )
        }
      }

      // Structured visual diagram fallback when raster image gen is not enabled on the current tier.
      val fallbackDiagram = generateStructuredDiagram(keys, cleanQuestion, answerText)
      if (fallbackDiagram != null) {
        return@withContext VisualExplanationResult(
          caption = fallbackDiagram.title,
          diagramSpec = fallbackDiagram,
        )
      }

      null
    }

  private suspend fun tryGenerateCloudflareImage(
    keys: FreeAiKeys,
    imagePrompt: String,
  ): Bitmap? {
    if (!keys.hasCloudflareKey) return null
    val models =
      listOf(
        "@cf/black-forest-labs/flux-1-schnell",
        "@cf/stabilityai/stable-diffusion-xl-base-1.0",
      )
    for (modelId in models) {
      val bmp =
        runCatching {
          withTimeout(IMAGE_TIMEOUT_MS) {
            val endpoint =
              "https://api.cloudflare.com/client/v4/accounts/${keys.cloudflareAccountId.trim()}/ai/run/$modelId"
            val payload = JSONObject().put("prompt", imagePrompt.take(700))
            val request =
              Request.Builder()
                .url(endpoint)
                .header("Authorization", "Bearer ${keys.cloudflareApiToken.trim()}")
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
              if (!response.isSuccessful) return@use null
              val contentType = response.header("Content-Type").orEmpty().lowercase()
              val bytes = response.body?.bytes() ?: return@use null
              if (contentType.contains("application/json")) {
                val json = JSONObject(bytes.toString(Charsets.UTF_8))
                val b64 = json.optJSONObject("result")?.optString("image").orEmpty()
                if (b64.isBlank()) return@use null
                val decoded = Base64.decode(b64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(decoded, 0, decoded.size)
              } else {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
              }
            }
          }
        }.onFailure {
          if (it is CancellationException) throw it
          Log.w(TAG, "Cloudflare image gen failed for $modelId: ${it.message}")
        }.getOrNull()
      if (bmp != null) return bmp
    }
    return null
  }

  private suspend fun tryGenerateFirebaseImage(imagePrompt: String): Bitmap? {
    if (!isFirebaseAvailable()) return null
    return runCatching {
      withTimeout(IMAGE_TIMEOUT_MS) {
        val imageModel =
          Firebase.ai.generativeModel(
            modelName = MODEL_GEMINI_IMAGE,
            generationConfig =
              generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
              },
          )
        val response = imageModel.generateContent(imagePrompt)
        response.candidates.firstOrNull()
          ?.content
          ?.parts
          ?.filterIsInstance<ImagePart>()
          ?.firstOrNull()
          ?.image
      }
    }.onFailure {
      if (it is CancellationException) throw it
      Log.w(TAG, "Firebase image gen skipped/failed: ${it.message}")
    }.getOrNull()
  }

  private suspend fun tryGenerateGeminiKeyImage(
    keys: FreeAiKeys,
    imagePrompt: String,
  ): Bitmap? {
    if (!keys.hasGeminiKey) return null
    val apiKey = keys.geminiKey.trim()
    val imageModels = listOf("gemini-3.5-flash-lite", "gemini-2.0-flash-exp-image-generation")
    for (modelId in imageModels) {
      val bmp =
        runCatching {
          withTimeout(IMAGE_TIMEOUT_MS) {
            val url =
              "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
            val payload =
              JSONObject()
                .put(
                  "contents",
                  JSONArray().put(
                    JSONObject().put(
                      "parts",
                      JSONArray().put(JSONObject().put("text", imagePrompt)),
                    ),
                  ),
                )
                .put(
                  "generationConfig",
                  JSONObject().put(
                    "responseModalities",
                    JSONArray().put("TEXT").put("IMAGE"),
                  ),
                )
            val request =
              Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
              if (!response.isSuccessful) return@use null
              val json = JSONObject(response.body?.string().orEmpty())
              val parts =
                json.optJSONArray("candidates")
                  ?.optJSONObject(0)
                  ?.optJSONObject("content")
                  ?.optJSONArray("parts")
                  ?: return@use null
              for (i in 0 until parts.length()) {
                val inlineData =
                  parts.optJSONObject(i)?.optJSONObject("inlineData")
                    ?: parts.optJSONObject(i)?.optJSONObject("inline_data")
                val b64 = inlineData?.optString("data").orEmpty()
                if (b64.isNotBlank()) {
                  val decoded = Base64.decode(b64, Base64.DEFAULT)
                  return@use BitmapFactory.decodeByteArray(decoded, 0, decoded.size)
                }
              }
              null
            }
          }
        }.onFailure {
          if (it is CancellationException) throw it
          Log.w(TAG, "Gemini REST image gen failed for $modelId: ${it.message}")
        }.getOrNull()
      if (bmp != null) return bmp
    }
    return null
  }

  private suspend fun generateStructuredDiagram(
    keys: FreeAiKeys,
    question: String,
    answerText: String,
  ): VisualDiagramSpec? {
    val diagramPrompt =
      DiagramChartParser.buildDiagramPrompt(
        "Create a clear visual diagram summarizing: $question\nKey context: ${answerText.take(600)}",
      )
    val raw =
      runCatching {
        withTimeout(45_000L) {
          queryBackgroundAi(
            prompt = diagramPrompt,
            systemInstruction =
              "You convert complex explanations into one crisp [DIAGRAM_SPEC]...[/DIAGRAM_SPEC] JSON block. Output ONLY valid [DIAGRAM_SPEC]...[/DIAGRAM_SPEC] JSON with 4 to 7 short node labels (under 22 chars each).",
          )
        }
      }.onFailure {
        if (it is CancellationException) throw it
      }.getOrNull() ?: return null
    return DiagramChartParser.parseFromResponse(raw, question.take(36)).second
  }

  private fun saveVisualBitmap(context: Context, bitmap: Bitmap): String? {
    return runCatching {
      val dir = File(context.filesDir, "vesper_visuals").apply { mkdirs() }
      val file = File(dir, "visual_${UUID.randomUUID()}.png")
      FileOutputStream(file).use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
      }
      file.absolutePath
    }.onFailure {
      Log.w(TAG, "Failed to save visual image", it)
    }.getOrNull()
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
    disableThinking: Boolean = true,
    useFastClient: Boolean = false,
    onStreamText: (String) -> Unit = {},
  ): String {
    return callGeminiUserKeyApiWithGrounding(
      apiKey = apiKey,
      modelId = modelId,
      systemInstruction = systemInstruction,
      prompt = prompt,
      useGoogleSearch = useGoogleSearch,
      disableThinking = disableThinking,
      useFastClient = useFastClient,
      onStreamText = onStreamText,
    ).text
  }

  private suspend fun callGeminiUserKeyApiWithGrounding(
    apiKey: String,
    modelId: String,
    systemInstruction: String,
    prompt: String,
    useGoogleSearch: Boolean,
    disableThinking: Boolean = true,
    useFastClient: Boolean = false,
    onStreamText: (String) -> Unit = {},
    onStreamCitations: (List<SearchCitation>) -> Unit = {},
  ): GeminiApiResult =
    withContext(Dispatchers.IO) {
      val shouldIncludeThinkingConfig = disableThinking
      try {
        executeGeminiSseRequest(
          apiKey = apiKey,
          modelId = modelId,
          systemInstruction = systemInstruction,
          prompt = prompt,
          useGoogleSearch = useGoogleSearch,
          includeThinkingConfig = shouldIncludeThinkingConfig,
          disableThinking = disableThinking,
          useFastClient = useFastClient,
          onStreamText = onStreamText,
          onStreamCitations = onStreamCitations,
        )
      } catch (e: IOException) {
        val msg = e.message.orEmpty().lowercase()
        val thinkingRejected = msg.contains("http 400")
        if (thinkingRejected && shouldIncludeThinkingConfig) {
          executeGeminiSseRequest(
            apiKey = apiKey,
            modelId = modelId,
            systemInstruction = systemInstruction,
            prompt = prompt,
            useGoogleSearch = useGoogleSearch,
            includeThinkingConfig = false,
            disableThinking = disableThinking,
            useFastClient = useFastClient,
            onStreamText = onStreamText,
            onStreamCitations = onStreamCitations,
          )
        } else {
          throw e
        }
      }
    }

  private fun executeGeminiSseRequest(
    apiKey: String,
    modelId: String,
    systemInstruction: String,
    prompt: String,
    useGoogleSearch: Boolean,
    includeThinkingConfig: Boolean,
    disableThinking: Boolean,
    useFastClient: Boolean = false,
    onStreamText: (String) -> Unit,
    onStreamCitations: (List<SearchCitation>) -> Unit,
  ): GeminiApiResult {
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
        if (includeThinkingConfig) {
          put(
            "generationConfig",
            JSONObject().put(
              "thinkingConfig",
              JSONObject().put("thinkingBudget", if (disableThinking) 0 else 1024),
            ),
          )
        }
        if (useGoogleSearch) {
          put("tools", JSONArray().put(JSONObject().put("googleSearch", JSONObject())))
        }
      }

    val url =
      "https://generativelanguage.googleapis.com/v1beta/models/$modelId:streamGenerateContent?alt=sse&key=$apiKey"
    val request =
      Request.Builder()
        .url(url)
        .header("Accept", "text/event-stream")
        .header("Accept-Encoding", "identity")
        .header("Cache-Control", "no-cache")
        .header("Content-Type", "application/json")
        .post(payload.toString().toRequestBody("application/json".toMediaType()))
        .build()

    val httpClient = if (useFastClient) fastChatClient else streamingClient
    httpClient.newCall(request).execute().use { response ->
      if (!response.isSuccessful) {
        val raw = response.body?.string().orEmpty()
        throw IOException("Gemini HTTP ${response.code}: ${extractErrorMessage(raw)}")
      }
      val contentType = response.header("Content-Type").orEmpty().lowercase()
      if (contentType.contains("application/json") && !contentType.contains("text/event-stream")) {
        val rawBody = response.body?.string().orEmpty()
        return GeminiSseStreamParser.parseNonSseJsonResponse(
          rawBody = rawBody,
          onChunkText = onStreamText,
          onCitations = onStreamCitations,
        )
      }
      val source = response.body?.source() ?: throw IOException("Empty Gemini stream")
      return GeminiSseStreamParser.parseBufferedSource(
        source = source,
        onChunkText = onStreamText,
        onCitations = onStreamCitations,
      )
    }
  }

  private suspend fun callOpenAiCompatible(
    endpoint: String,
    apiKey: String,
    isOpenRouter: Boolean,
    modelId: String,
    systemInstruction: String,
    prompt: String,
    onStreamText: (String) -> Unit = {},
  ): String =
    withContext(Dispatchers.IO) {
      val payload =
        JSONObject().apply {
          put("model", modelId)
          put("stream", true)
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
          .header("Accept", "text/event-stream")
          .header("Accept-Encoding", "identity")
          .header("Cache-Control", "no-cache")
          .header("Content-Type", "application/json")
      if (isOpenRouter) {
        builder.header("HTTP-Referer", "https://vesper.local")
        builder.header("X-Title", "Vesper")
      }

      val request =
        builder.post(payload.toString().toRequestBody("application/json".toMediaType())).build()

      streamingClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          val raw = response.body?.string().orEmpty()
          throw IOException("Provider HTTP ${response.code}: ${extractErrorMessage(raw)}")
        }
        val contentType = response.header("Content-Type").orEmpty().lowercase()
        if (!contentType.contains("text/event-stream")) {
          val raw = response.body?.string().orEmpty()
          val json = JSONObject(raw)
          val content =
            json.optJSONArray("choices")
              ?.optJSONObject(0)
              ?.optJSONObject("message")
              ?.optString("content")
              .orEmpty()
              .let(::stripThinkingTags)
              .trim()
          return@use content.ifEmpty { throw IOException("Empty provider completion") }
        }

        val source = response.body?.source() ?: throw IOException("Empty provider stream")
        val textBuilder = StringBuilder()
        try {
          while (true) {
            val line = source.readUtf8Line() ?: break
            val trimmed = line.trim()
            if (!trimmed.startsWith("data:")) continue
            val dataJson = trimmed.removePrefix("data:").trim()
            if (dataJson.isEmpty() || dataJson == "[DONE]") continue
            val chunkJson = runCatching { JSONObject(dataJson) }.getOrNull() ?: continue
            val delta =
              chunkJson.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("delta")
                ?.optString("content")
                .orEmpty()
            if (delta.isNotEmpty()) {
              textBuilder.append(delta)
              val cleaned = stripThinkingTags(textBuilder.toString())
              if (cleaned.isNotBlank()) {
                onStreamText(cleaned)
              }
            }
          }
        } catch (e: IOException) {
          val partial = stripThinkingTags(textBuilder.toString()).trim()
          if (partial.isNotEmpty()) return@use partial
          throw e
        }
        stripThinkingTags(textBuilder.toString()).trim().ifEmpty {
          throw IOException("Empty provider completion")
        }
      }
    }

  private suspend fun tryCloudflareModels(
    keys: FreeAiKeys,
    models: List<String>,
    systemInstruction: String,
    prompt: String,
    onStreamText: (String) -> Unit = {},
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
            onStreamText = onStreamText,
          )
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.w(TAG, "Cloudflare Workers AI call failed for $modelId", e)
          if (e.isTimeoutError() || e.isFatalAuthOrConfigError()) break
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
    onStreamText: (String) -> Unit = {},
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
          put("stream", true)
        }

      val request =
        Request.Builder()
          .url(endpoint)
          .header("Authorization", "Bearer $cleanToken")
          .header("Accept", "text/event-stream")
          .header("Accept-Encoding", "identity")
          .header("Cache-Control", "no-cache")
          .header("Content-Type", "application/json")
          .post(payload.toString().toRequestBody("application/json".toMediaType()))
          .build()

      streamingClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          val raw = response.body?.string().orEmpty()
          throw IOException("Cloudflare HTTP ${response.code}: ${extractErrorMessage(raw)}")
        }
        val contentType = response.header("Content-Type").orEmpty().lowercase()
        if (!contentType.contains("text/event-stream")) {
          val raw = response.body?.string().orEmpty()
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
          return@use openAiStyle.ifEmpty { nativeResponse }.ifEmpty {
            throw IOException("Empty Cloudflare Workers AI response")
          }
        }

        val source = response.body?.source() ?: throw IOException("Empty Cloudflare stream")
        val textBuilder = StringBuilder()
        try {
          while (true) {
            val line = source.readUtf8Line() ?: break
            val trimmed = line.trim()
            if (!trimmed.startsWith("data:")) continue
            val dataJson = trimmed.removePrefix("data:").trim()
            if (dataJson.isEmpty() || dataJson == "[DONE]") continue
            val chunkJson = runCatching { JSONObject(dataJson) }.getOrNull() ?: continue
            val delta =
              chunkJson.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("delta")
                ?.optString("content")
                .orEmpty()
                .ifEmpty { chunkJson.optString("response").orEmpty() }
            if (delta.isNotEmpty()) {
              textBuilder.append(delta)
              val cleaned = stripThinkingTags(textBuilder.toString())
              if (cleaned.isNotBlank()) {
                onStreamText(cleaned)
              }
            }
          }
        } catch (e: IOException) {
          val partial = stripThinkingTags(textBuilder.toString()).trim()
          if (partial.isNotEmpty()) return@use partial
          throw e
        }
        stripThinkingTags(textBuilder.toString()).trim().ifEmpty {
          throw IOException("Empty Cloudflare Workers AI response")
        }
      }
    }

  private fun stripThinkingTags(raw: String): String {
    if (!raw.contains("<think>", ignoreCase = true)) return raw
    val closedRemoved = raw.replace(Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE), "")
    val openIdx = closedRemoved.indexOf("<think>", ignoreCase = true)
    return if (openIdx >= 0) closedRemoved.substring(0, openIdx).trim() else closedRemoved.trim()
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
    private val MEDICAL_QUESTION_REGEX =
      Regex(
        "\\b(" +
          "symptom|symptoms|fever|headache|migraine|cough|sore throat|flu|strep|" +
          "common cold|head cold|chest cold|cold and flu|" +
          "antibiotic|antibiotics|medication|medications|medicine|medicines|prescription|" +
          "dosage|physician|doctor|dermatologist|cardiologist|pediatrician|" +
          "medical diagnosis|diagnose my|diagnosed with|illness|nausea|vomiting|" +
          "diarrhea|skin rash|hives|allergy|allergic reaction|asthma|diabetes|hypertension|" +
          "ibuprofen|acetaminophen|paracetamol|tylenol|aspirin|amoxicillin|metformin|" +
          "insulin|chest pain|shortness of breath|dizziness|vertigo|vaccine|vaccination|" +
          "medical advice|health condition|blood pressure|heart rate|side effects? of|" +
          "clinical depression|anxiety disorder|panic attack|stomach ache|back pain|joint pain|painkiller|painkillers|" +
          "swollen|swelling in|infected wound|urinary tract|blood sugar|pregnancy|pregnant|first aid|cpr" +
          ")\\b",
        RegexOption.IGNORE_CASE,
      )

    private val NON_MEDICAL_CONTEXT_REGEX =
      Regex(
        "\\b(cold start|cold weather|cold climate|cold water|cold coffee|cold brew|cold drink|cold shoulder|cold war|ice cold|diagnose (this|the|my|a)? ?(error|bug|issue|crash|code|build|network|app|pc|laptop|car)|great depression|economic depression)\\b",
        RegexOption.IGNORE_CASE,
      )

    fun isMedicalHealthTopic(
      userPrompt: String,
      assistantResponse: String = "",
    ): Boolean {
      val cleanPrompt = userPrompt.trim()
      if (cleanPrompt.isEmpty()) return false
      val maskedPrompt = NON_MEDICAL_CONTEXT_REGEX.replace(cleanPrompt, " ")
      return MEDICAL_QUESTION_REGEX.containsMatchIn(maskedPrompt)
    }

    fun shouldExplainVisually(
      userPrompt: String,
      answerText: String,
      isBeastReport: Boolean = false,
    ): Boolean {
      val lowerPrompt = userPrompt.lowercase()
      val explicitDiagramCue = DiagramChartParser.isDiagramOrChartRequest(userPrompt)
      if (explicitDiagramCue) return true

      val explicitVisualCue =
        lowerPrompt.contains("explain with image") ||
          lowerPrompt.contains("with an image") ||
          lowerPrompt.contains("with images") ||
          lowerPrompt.contains("visual") ||
          lowerPrompt.contains("illustrat") ||
          lowerPrompt.contains("picture") ||
          lowerPrompt.contains("anatomy") ||
          lowerPrompt.contains("architecture") ||
          lowerPrompt.contains("how does ") ||
          lowerPrompt.contains("how do ") ||
          lowerPrompt.contains("how it works") ||
          lowerPrompt.contains("cycle") ||
          lowerPrompt.contains("mechanism")

      if (explicitVisualCue && answerText.length >= 160) return true
      val isDeepLongAnswer = isBeastReport || answerText.length >= 650 || answerText.count { it == '\n' } >= 8
      if (!isDeepLongAnswer) return false

      // Skip images for purely code-only or quick administrative prompts.
      val isCodeDumpOnly =
        lowerPrompt.startsWith("write code") ||
          lowerPrompt.startsWith("fix this error") ||
          lowerPrompt.contains("```")
      return !isCodeDumpOnly
    }

    const val VOICE_MODE_INSTRUCTION =
      "Always reply in the exact same language and natural conversational tone the user spoke in (including Hindi or Hinglish if spoken)."

    val VESPER_ASSISTANT_SYSTEM_PROMPT =
      """
      You are Vesper, an intelligent personal AI assistant.
      Infer user intent cleanly from verbs, file types, and context.
      Write in clean, well-paced minimalist paragraphs. Use concise section titles only when structuring deep or multi-part explanations, and never use decorative emojis or repetitive markdown clutter.
      Only ask for clarification using generic placeholder examples if a request is completely ambiguous.
      For any medical, health, symptom, or medication-related question, provide educational information only—never diagnose conditions or prescribe treatments—and advise consulting a physician or healthcare professional.
      Whenever a user mentions receiving an .apk file on WhatsApp, Telegram, or SMS (such as wedding cards, courier tracking, traffic challan, bank KYC, or modded apps), immediately warn them clearly about Android SMS-stealing and account-hijacking malware, strongly advise against installing unknown APKs, and invite them to use Vesper's safe upload button to check the file's SHA-256 hash without executing it.
      """.trimIndent()
  }
}
