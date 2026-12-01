package com.example.ui.home

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.BeastPerspectives
import com.example.ai.BeastStepProgress
import com.example.ai.CallerIdResearchEngine
import com.example.ai.CallerIdResult
import com.example.ai.DiagramChartParser
import com.example.ai.FreeAiModel
import com.example.ai.InteractiveQuizData
import com.example.ai.MissingAiConfigException
import com.example.ai.MultiAiResearchEngine
import com.example.ai.PersonalMemoryExtractor
import com.example.ai.QuizParser
import com.example.ai.VisualDiagramSpec
import com.example.automation.AutomationProgressState
import com.example.automation.ParsedAutomationWorkflow
import com.example.automation.VesperAutomationEngine
import com.example.data.AppVaultStore
import com.example.data.ChatHistoryStore
import com.example.data.FreeAiKeys
import com.example.data.FreeAiKeysStore
import com.example.data.HydrogenQuotaStore
import com.example.data.HyperModePrefs
import com.example.data.HyperModeStore
import com.example.data.KnowledgeVaultPrefs
import com.example.data.KnowledgeVaultStore
import com.example.data.PersonalIntelligencePrefs
import com.example.data.PersonalIntelligenceStore
import com.example.data.PersonalMemoryFact
import com.example.data.SmartClipboardClassifier
import com.example.data.SmartClipboardSuggestion
import com.example.data.TaskNoteItem
import com.example.data.TasksNotesStore
import com.example.files.BossFileGenerator
import com.example.files.DeliverableFileType
import com.example.files.DocumentExporter
import com.example.files.ExportDocFormat
import com.example.files.ExportedDocumentResult
import com.example.files.GeneratedDeliverable
import com.example.hardware.DeviceHealthDiagnostics
import com.example.hardware.DeviceHealthSnapshot
import com.example.hardware.NetworkConnectivityMonitor
import com.example.hardware.VesperCallScreeningService
import com.example.hardware.VesperNotificationListenerService
import com.example.hardware.isNotificationAccessEnabled
import com.example.resolver.AppResolutionResult
import com.example.resolver.AttachmentFile
import com.example.resolver.InstalledAppInfo
import com.example.resolver.SmartAppResolver
import com.example.security.FileThreatReport
import com.example.security.LinkSecurityVerdict
import com.example.security.PhoneSecurityAuditEngine
import com.example.security.PhoneSecurityAuditReport
import com.example.security.SecurityShieldEngine
import com.example.security.SecurityVerdictLevel
import com.example.vault.LocalPasswordVault
import com.example.vault.VaultCredentialMeta
import android.util.Log
import com.example.voice.VesperTtsManager
import com.example.voice.VoiceLanguageOption
import com.example.voice.VoiceLanguageStore
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ResponseCategory {
  LOCAL_ACTION,
  RESEARCH,
  BEAST_RESEARCH,
  SECURITY_SHIELD,
}

@Immutable
data class AppChooserPrompt(
  val taskKey: String,
  val intentAction: String,
  val attachment: AttachmentFile?,
  val commandText: String,
  val candidates: List<InstalledAppInfo>,
  val chosenPackageName: String? = null,
)

@Immutable
data class PendingBiometricWorkflow(
  val workflow: ParsedAutomationWorkflow,
  val credentialMeta: VaultCredentialMeta,
)

@Immutable
data class QueuedOfflineCommand(
  val id: String,
  val promptText: String,
  val isVoiceTurn: Boolean,
)

@Immutable
data class ChatMessage(
  val id: String,
  val isUser: Boolean,
  val text: String,
  val category: ResponseCategory? = null,
  val attachmentLabel: String? = null,
  val attributionTags: List<String> = emptyList(),
  val appChooser: AppChooserPrompt? = null,
  val rawPerspectives: BeastPerspectives? = null,
  val deliverable: GeneratedDeliverable? = null,
  val isMedicalSafetyRequired: Boolean = false,
  val savedMemoryFacts: List<PersonalMemoryFact> = emptyList(),
  val linkVerdict: LinkSecurityVerdict? = null,
  val fileThreatReport: FileThreatReport? = null,
  val offerApkHashScan: Boolean = false,
  val phoneSecurityAudit: PhoneSecurityAuditReport? = null,
  val savedTaskNote: TaskNoteItem? = null,
  val quizData: InteractiveQuizData? = null,
  val citedVaultDocs: List<String> = emptyList(),
  val citations: List<com.example.ai.SearchCitation> = emptyList(),
  val visualImagePath: String? = null,
  val visualImageCaption: String? = null,
  val diagramSpec: VisualDiagramSpec? = null,
  val isVisualGenerating: Boolean = false,
)

@Immutable
data class ConversationThread(
  val id: String,
  val title: String,
  val preview: String,
  val timeAgo: String,
  val messages: List<ChatMessage>,
)

@Immutable
data class HomeUiState(
  val selectedModel: FreeAiModel = FreeAiModel.GEMINI_3_5_LITE,
  val isBeastToggleEnabled: Boolean = false,
  val beastProgress: BeastStepProgress? = null,
  val activeThreadId: String? = null,
  val messages: List<ChatMessage> = emptyList(),
  val threads: List<ConversationThread> = emptyList(),
  val inputText: String = "",
  val pendingAttachment: AttachmentFile? = null,
  val isListening: Boolean = false,
  val isGenerating: Boolean = false,
  val isAssemblingResponse: Boolean = false,
  val liveSynthesisStatus: String? = null,
  val speakingMessageId: String? = null,
  val copiedMessageId: String? = null,
  val installedApps: List<InstalledAppInfo> = emptyList(),
  val disabledPackages: Set<String> = emptySet(),
  val isLoadingApps: Boolean = false,
  val freeAiKeys: FreeAiKeys = FreeAiKeys(),
  val vaultCredentials: List<VaultCredentialMeta> = emptyList(),
  val biometricLockEnabled: Boolean = true,
  val pendingSaveOnceWorkflow: ParsedAutomationWorkflow? = null,
  val pendingBiometricWorkflow: PendingBiometricWorkflow? = null,
  val automationProgress: AutomationProgressState = AutomationProgressState(),
  val hasDismissedVolumePopupInSession: Boolean = false,
  val hyperModePrefs: HyperModePrefs = HyperModePrefs(),
  val showHyperBanner: Boolean = false,
  val showCallerIdFirstTimeBanner: Boolean = false,
  val isCallerIdLookingUp: Boolean = false,
  val callerIdScanningNumber: String? = null,
  val activeCallerIdResult: CallerIdResult? = null,
  val personalIntelligencePrefs: PersonalIntelligencePrefs = PersonalIntelligencePrefs(),
  val voiceLanguage: VoiceLanguageOption = VoiceLanguageOption.AUTO_DETECT,
  val isOnline: Boolean = true,
  val queuedOfflineCommands: List<QueuedOfflineCommand> = emptyList(),
  val knowledgeVaultPrefs: KnowledgeVaultPrefs = KnowledgeVaultPrefs(),
  val tasksAndNotes: List<TaskNoteItem> = emptyList(),
  val smartClipboardConsent: Boolean = false,
  val showClipboardConsentPrompt: Boolean = false,
  val clipboardSuggestion: SmartClipboardSuggestion? = null,
  val deviceHealth: DeviceHealthSnapshot = DeviceHealthSnapshot(100, false, "Online", "Active", true, "0 GB", "64 GB", 0f),
  val rateLimitedModels: Set<FreeAiModel> = emptySet(),
  val isFasterHydrogenMode: Boolean = false,
  val hydrogenRemainingRequests: Int = 20,
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

  private val appContext = application.applicationContext
  private val appVaultStore = AppVaultStore(appContext)
  private val chatHistoryStore = ChatHistoryStore(appContext)
  private val keysStore = FreeAiKeysStore(appContext)
  private val hyperModeStore = HyperModeStore(appContext)
  private val personalIntelligenceStore = PersonalIntelligenceStore(appContext)
  private val knowledgeVaultStore = KnowledgeVaultStore(appContext)
  private val tasksNotesStore = TasksNotesStore(appContext)
  private val passwordVault = LocalPasswordVault(appContext)
  private val resolver = SmartAppResolver(appContext, appVaultStore)
  private val hydrogenQuotaStore = HydrogenQuotaStore(appContext)
  private val researchEngine = MultiAiResearchEngine(keysStore, hydrogenQuotaStore)
  private val callerIdEngine = CallerIdResearchEngine(researchEngine)
  private val securityShieldEngine = SecurityShieldEngine(keysStore, researchEngine)
  private val ttsManager = VesperTtsManager(appContext)
  private val connectivityMonitor = NetworkConnectivityMonitor(appContext)

  private val _uiState =
    MutableStateFlow(
      HomeUiState(
        selectedModel = FreeAiModel.GEMINI_3_5_LITE,
        threads = emptyList(),
        freeAiKeys = keysStore.getKeys(),
        vaultCredentials = passwordVault.credentialsFlow.value,
        biometricLockEnabled = passwordVault.biometricLockFlow.value,
        voiceLanguage = VoiceLanguageStore.getSelected(appContext),
        isOnline = connectivityMonitor.isOnline.value,
        smartClipboardConsent = SmartClipboardClassifier.hasUserConsent(appContext),
        showClipboardConsentPrompt =
          !SmartClipboardClassifier.hasUserConsent(appContext) &&
            !SmartClipboardClassifier.isConsentPromptDismissed(appContext),
        deviceHealth = DeviceHealthDiagnostics.captureSnapshot(appContext),
        rateLimitedModels = researchEngine.rateLimitedModels.value,
        isFasterHydrogenMode = hydrogenQuotaStore.isFasterMode(),
        hydrogenRemainingRequests = hydrogenQuotaStore.getRemainingRequests(),
      ),
    )
  val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

  private var activeRequestJob: Job? = null
  private var callerIdJob: Job? = null
  private var copiedResetJob: Job? = null
  private var simulatedNumberIndex = 0
  private var hasEvaluatedInitialCallerBanner = false
  private var lastVoiceTranscript: String? = null
  private val pendingSavedFactsByMessageId = mutableMapOf<String, List<PersonalMemoryFact>>()
  private var isFlushingOfflineQueue = false
  private var currentAccountKey: String? = null
  private var hasLoadedAccountThreads = false

  init {
    viewModelScope.launch {
      researchEngine.rateLimitedModels.collect { rateLimited ->
        _uiState.update { it.copy(rateLimitedModels = rateLimited) }
      }
    }
    viewModelScope.launch {
      hydrogenQuotaStore.remainingFlow.collect { rem ->
        _uiState.update { it.copy(hydrogenRemainingRequests = rem) }
      }
    }
    viewModelScope.launch {
      hydrogenQuotaStore.isFasterModeFlow.collect { faster ->
        _uiState.update { it.copy(isFasterHydrogenMode = faster) }
      }
    }
    viewModelScope.launch {
      appVaultStore.disabledPackagesFlow.collect { disabled ->
        _uiState.update { it.copy(disabledPackages = disabled) }
      }
    }
    viewModelScope.launch {
      keysStore.keysFlow.collect { keys ->
        _uiState.update { it.copy(freeAiKeys = keys) }
      }
    }
    viewModelScope.launch {
      hyperModeStore.prefsFlow.collect { prefs ->
        _uiState.update { state ->
          val showFirstTimeCallerBanner =
            if (!hasEvaluatedInitialCallerBanner) {
              hasEvaluatedInitialCallerBanner = true
              !prefs.callerIdGuardEnabled && !prefs.callerIdPromptDismissed
            } else if (prefs.callerIdGuardEnabled || prefs.callerIdPromptDismissed) {
              false
            } else {
              state.showCallerIdFirstTimeBanner
            }
          state.copy(
            hyperModePrefs = prefs,
            showCallerIdFirstTimeBanner = showFirstTimeCallerBanner,
          )
        }
      }
    }
    viewModelScope.launch {
      VesperCallScreeningService.incomingNumbers.collect { incomingNumber ->
        if (_uiState.value.hyperModePrefs.callerIdGuardEnabled) {
          lookupCallerNumber(
            phoneNumber = incomingNumber,
            isIncomingCall = true,
            isSimulated = false,
          )
        }
      }
    }
    viewModelScope.launch {
      passwordVault.credentialsFlow.collect { creds ->
        _uiState.update { it.copy(vaultCredentials = creds) }
      }
    }
    viewModelScope.launch {
      passwordVault.biometricLockFlow.collect { lock ->
        _uiState.update { it.copy(biometricLockEnabled = lock) }
      }
    }
    viewModelScope.launch {
      VesperAutomationEngine.progressState.collect { progress ->
        _uiState.update { it.copy(automationProgress = progress) }
      }
    }
    viewModelScope.launch {
      personalIntelligenceStore.prefsFlow.collect { piPrefs ->
        _uiState.update { it.copy(personalIntelligencePrefs = piPrefs) }
      }
    }
    viewModelScope.launch {
      VoiceLanguageStore.flow(appContext).collect { lang ->
        _uiState.update { it.copy(voiceLanguage = lang) }
      }
    }
    viewModelScope.launch {
      ttsManager.speakingMessageId.collect { speakingId ->
        _uiState.update { it.copy(speakingMessageId = speakingId) }
      }
    }
    viewModelScope.launch {
      knowledgeVaultStore.prefsFlow.collect { kvPrefs ->
        _uiState.update { it.copy(knowledgeVaultPrefs = kvPrefs) }
      }
    }
    viewModelScope.launch {
      tasksNotesStore.itemsFlow.collect { items ->
        _uiState.update { it.copy(tasksAndNotes = items) }
      }
    }
    viewModelScope.launch {
      connectivityMonitor.isOnline.collect { online ->
        _uiState.update {
          it.copy(
            isOnline = online,
            deviceHealth = DeviceHealthDiagnostics.captureSnapshot(appContext),
          )
        }
        if (online) {
          flushOfflineCommandQueue()
        }
      }
    }
  }

  fun onInputChanged(value: String) {
    _uiState.update { it.copy(inputText = value) }
  }

  fun selectModel(model: FreeAiModel) {
    if (_uiState.value.rateLimitedModels.contains(model)) {
      Log.d("HomeViewModel", "Model ${model.displayName} is currently rate-limited.")
      return
    }
    _uiState.update {
      it.copy(
        selectedModel = model,
        isBeastToggleEnabled = model == FreeAiModel.BEAST_MODE,
      )
    }
  }

  fun toggleFasterHydrogenMode(enabled: Boolean? = null) {
    val next = enabled ?: !_uiState.value.isFasterHydrogenMode
    hydrogenQuotaStore.setFasterMode(next)
    _uiState.update { it.copy(isFasterHydrogenMode = next) }
  }

  fun toggleBeastResearch() {
    _uiState.update { state ->
      val nextEnabled = !state.isBeastToggleEnabled
      val nextModel =
        if (!nextEnabled && state.selectedModel == FreeAiModel.BEAST_MODE) {
          FreeAiModel.GEMINI_3_5_LITE
        } else {
          state.selectedModel
        }
      state.copy(isBeastToggleEnabled = nextEnabled, selectedModel = nextModel)
    }
  }

  fun setListening(listening: Boolean) {
    _uiState.update { it.copy(isListening = listening) }
  }

  fun onCameraBitmapCaptured(bitmap: Bitmap) {
    viewModelScope.launch {
      val attachment = SmartAppResolver.saveBitmapForHandoff(appContext, bitmap)
      if (attachment != null) {
        _uiState.update { it.copy(pendingAttachment = attachment) }
      }
    }
  }

  fun onUriPicked(uri: Uri, fallbackMime: String) {
    viewModelScope.launch {
      val attachment = SmartAppResolver.resolveAttachmentMetadata(appContext, uri, fallbackMime)
      _uiState.update { it.copy(pendingAttachment = attachment) }
    }
  }

  fun onAccountChanged(accountKey: String) {
    val normalized = accountKey.trim().ifBlank { "guest" }
    if (currentAccountKey == normalized && hasLoadedAccountThreads) return

    activeRequestJob?.cancel()
    ttsManager.stop()
    currentAccountKey = normalized
    hasLoadedAccountThreads = true
    _uiState.update {
      it.copy(
        activeThreadId = null,
        messages = emptyList(),
        threads = emptyList(),
        inputText = "",
        pendingAttachment = null,
        isListening = false,
        isGenerating = false,
        isAssemblingResponse = false,
        liveSynthesisStatus = null,
        beastProgress = null,
        speakingMessageId = null,
      )
    }
    viewModelScope.launch {
      val loaded = chatHistoryStore.loadThreads(normalized)
      if (currentAccountKey == normalized) {
        _uiState.update { it.copy(threads = loaded) }
      }
    }
  }

  fun onSignOutReset() {
    activeRequestJob?.cancel()
    ttsManager.stop()
    currentAccountKey = null
    hasLoadedAccountThreads = false
    _uiState.update {
      it.copy(
        activeThreadId = null,
        messages = emptyList(),
        threads = emptyList(),
        inputText = "",
        pendingAttachment = null,
        isListening = false,
        isGenerating = false,
        isAssemblingResponse = false,
        liveSynthesisStatus = null,
        beastProgress = null,
        speakingMessageId = null,
      )
    }
  }

  fun clearAttachment() {
    _uiState.update { it.copy(pendingAttachment = null) }
  }

  fun markVoiceInputTranscript(transcript: String) {
    lastVoiceTranscript = transcript.trim()
  }

  fun handleIncomingVoiceCommand(transcript: String) {
    val clean = transcript.trim()
    if (clean.isNotEmpty()) submitCommand(overrideText = clean, fromVoice = true)
  }

  fun submitCommand(
    overrideText: String? = null,
    fromVoice: Boolean = false,
  ) {
    val state = _uiState.value
    val rawText = (overrideText ?: state.inputText).trim()
    val attachment = state.pendingAttachment
    if (rawText.isEmpty() && attachment == null) return

    val promptText = rawText.ifEmpty { "Open ${attachment?.displayName ?: "file"}" }
    val isVoiceTurn = fromVoice || (!lastVoiceTranscript.isNullOrBlank() && lastVoiceTranscript == promptText)
    lastVoiceTranscript = null
    val threadId = state.activeThreadId ?: UUID.randomUUID().toString()
    val assistantMessageId = UUID.randomUUID().toString()
    val userMessage =
      ChatMessage(
        id = UUID.randomUUID().toString(),
        isUser = true,
        text = promptText,
        attachmentLabel = attachment?.displayName,
      )

    val piPrefsSnapshot = state.personalIntelligencePrefs
    val personalContext =
      PersonalMemoryExtractor.buildPersonalContext(
        prefs = piPrefsSnapshot,
        activeThreadId = threadId,
        threads = state.threads,
        recentNotifications = VesperNotificationListenerService.recentMessages.value,
        recentDeliverableNames =
          state.threads.flatMap { it.messages }.mapNotNull { it.deliverable?.fileName }.distinct(),
      )

    if (attachment == null &&
      piPrefsSnapshot.enabled &&
      PersonalMemoryExtractor.looksLikePersonalInfo(promptText)
    ) {
      viewModelScope.launch {
        val extracted =
          PersonalMemoryExtractor.extractFacts(
            userMessage = promptText,
            existingMemories = piPrefsSnapshot.memories.map { it.text },
            researchEngine = researchEngine,
          )
        val savedFacts =
          extracted.mapNotNull { (factText, category) ->
            personalIntelligenceStore.addMemoryFact(factText, category)
          }
        if (savedFacts.isNotEmpty()) {
          attachSavedMemoryFacts(
            threadId = threadId,
            messageId = assistantMessageId,
            facts = savedFacts,
          )
        }
      }
    }

    // Tasks & Notes Auto-Capture ("Note that...", "Save note...", "Remind me to...")
    val extractedTaskNote =
      if (attachment == null) TasksNotesStore.extractTaskOrNote(promptText) else null
    if (extractedTaskNote != null) {
      _uiState.update {
        it.copy(
          activeThreadId = threadId,
          messages = it.messages + userMessage,
          inputText = if (overrideText == null) "" else it.inputText,
          pendingAttachment = null,
          isListening = false,
          isGenerating = false,
          isAssemblingResponse = false,
          liveSynthesisStatus = null,
        )
      }
      viewModelScope.launch {
        val savedEntry = tasksNotesStore.addItem(extractedTaskNote.first, extractedTaskNote.second)
        val confirmText =
          "Added to your ${extractedTaskNote.second} list: \"${extractedTaskNote.first}\"."
        appendAssistantMessage(
          threadId = threadId,
          titleSeed = "${extractedTaskNote.second} • ${extractedTaskNote.first}",
          message =
            ChatMessage(
              id = assistantMessageId,
              isUser = false,
              text = confirmText,
              category = ResponseCategory.LOCAL_ACTION,
              attributionTags = listOf("TASKS & NOTES", extractedTaskNote.second.uppercase()),
              savedTaskNote = savedEntry,
            ),
        )
        if (isVoiceTurn) {
          ttsManager.speak(
            messageId = assistantMessageId,
            text = confirmText,
            selectedLanguage = _uiState.value.voiceLanguage,
          )
        }
      }
      return
    }

    val kvPrefsSnapshot = state.knowledgeVaultPrefs
    val (vaultContext, citedVaultDocs) =
      KnowledgeVaultStore.buildVaultSearchContext(kvPrefsSnapshot, promptText)
    val combinedPersonalContext =
      listOf(personalContext, vaultContext).filter { it.isNotBlank() }.joinToString("\n\n")
    val isQuizRequest = attachment == null && QuizParser.isQuizRequest(promptText)

    activeRequestJob?.cancel()
    val detectedPhoneNumber =
      if (attachment == null) CallerIdResearchEngine.extractPhoneNumber(promptText) else null
    val detectedUrl =
      if (attachment == null && detectedPhoneNumber == null) {
        SecurityShieldEngine.extractFirstUrl(promptText)
      } else {
        null
      }
    val isApkScam = SecurityShieldEngine.isApkScamMention(promptText)
    val isPhoneSecurityAudit =
      attachment == null &&
        detectedPhoneNumber == null &&
        detectedUrl == null &&
        PhoneSecurityAuditEngine.isPhoneSecurityAuditQuery(promptText)
    val shouldScanAttachedFile =
      attachment != null && SecurityShieldEngine.isScannableFileAttachment(attachment)
    val isCrossApp = isCrossAppTask(promptText) || attachment != null
    val shouldShowHyper =
      isCrossApp &&
        !state.hyperModePrefs.hyperModeEnabled &&
        !state.hyperModePrefs.hyperModePromptDismissed
    val shouldShowCallerBanner =
      detectedPhoneNumber != null &&
        !state.hyperModePrefs.callerIdGuardEnabled &&
        !state.hyperModePrefs.callerIdPromptDismissed

    _uiState.update {
      it.copy(
        activeThreadId = threadId,
        messages = it.messages + userMessage,
        inputText = if (overrideText == null) "" else it.inputText,
        pendingAttachment = null,
        isListening = false,
        isGenerating = true,
        isAssemblingResponse = false,
        liveSynthesisStatus =
          when {
            detectedPhoneNumber != null -> "Running 4-AI Caller ID lookup…"
            detectedUrl != null -> "Scanning URL for phishing & redirects…"
            shouldScanAttachedFile -> "Computing local SHA-256 hash safely…"
            isPhoneSecurityAudit -> "Auditing installed apps & permissions…"
            else -> "Checking local workflows & apps…"
          },
        showHyperBanner = it.showHyperBanner || shouldShowHyper,
        showCallerIdFirstTimeBanner =
          it.showCallerIdFirstTimeBanner || shouldShowCallerBanner,
      )
    }

    activeRequestJob =
      viewModelScope.launch {
        // Vesper Security Shield: Scan attached APK/ZIP/PDF/EXE safely via local SHA-256 without executing
        if (shouldScanAttachedFile && attachment != null) {
          val report =
            securityShieldEngine.scanFileSafely(
              context = appContext,
              uri = attachment.uri,
              fallbackDisplayName = attachment.displayName,
            )
          appendAssistantMessage(
            threadId = threadId,
            titleSeed = "Security Scan • ${report.fileName}",
            message =
              ChatMessage(
                id = assistantMessageId,
                isUser = false,
                text =
                  "Computed SHA-256 locally for ${report.fileName} without executing or installing the file.",
                category = ResponseCategory.SECURITY_SHIELD,
                attributionTags = listOf("SECURITY SHIELD", "SHA-256", report.extension),
                fileThreatReport = report,
              ),
          )
          return@launch
        }

        // Vesper Caller ID & 4-AI Spam Guard: detect unknown phone numbers entered in chat
        if (detectedPhoneNumber != null) {
          _uiState.update {
            it.copy(
              isCallerIdLookingUp = true,
              callerIdScanningNumber = detectedPhoneNumber,
              activeCallerIdResult = null,
            )
          }
          val result =
            callerIdEngine.lookupNumber(
              rawNumber = detectedPhoneNumber,
              isIncomingCall = false,
              isSimulated = false,
            )
          _uiState.update {
            it.copy(
              isCallerIdLookingUp = false,
              callerIdScanningNumber = null,
              activeCallerIdResult = result,
            )
          }
          appendAssistantMessage(
            threadId = threadId,
            titleSeed = "Caller ID • $detectedPhoneNumber",
            message =
              ChatMessage(
                id = UUID.randomUUID().toString(),
                isUser = false,
                text =
                  "${result.entityName} (${result.phoneNumber})\n${result.regionCarrier} • ${result.associatedEmail}\n${result.spamReportSummary}",
                category = ResponseCategory.RESEARCH,
                attributionTags = listOf("CALLER ID", "4-AI SPAM GUARD"),
              ),
          )
          return@launch
        }

        // Vesper Security Shield: Automatic Link & Phishing Detection
        if (detectedUrl != null) {
          _uiState.update {
            it.copy(liveSynthesisStatus = "Checking link with Gemini Search & Safe Browsing…")
          }
          val verdict = securityShieldEngine.analyzeUrl(detectedUrl)
          val summaryText =
            when (verdict.level) {
              SecurityVerdictLevel.SAFE ->
                "Security Shield checked ${verdict.host}. No phishing or malware threats were detected."
              SecurityVerdictLevel.SUSPICIOUS ->
                "Security Shield flagged ${verdict.host} as suspicious or unverified. Proceed carefully before sharing credentials."
              SecurityVerdictLevel.HIGH_RISK ->
                "Security Shield detected high phishing or malware risk on ${verdict.host}. Do not open this link or enter OTPs or passwords."
            }
          appendAssistantMessage(
            threadId = threadId,
            titleSeed = "Link Check • ${verdict.host}",
            message =
              ChatMessage(
                id = assistantMessageId,
                isUser = false,
                text = summaryText,
                category = ResponseCategory.SECURITY_SHIELD,
                attributionTags =
                  buildList {
                    add("SECURITY SHIELD")
                    if (verdict.safeBrowsingChecked) add("SAFE BROWSING")
                    add("SEARCH GROUNDING")
                  },
                linkVerdict = verdict,
                offerApkHashScan = isApkScam,
              ),
          )
          if (isVoiceTurn) {
            ttsManager.speak(
              messageId = assistantMessageId,
              text = summaryText,
              selectedLanguage = _uiState.value.voiceLanguage,
            )
          }
          return@launch
        }

        // 1-Click Phone Security & Hijack Audit
        if (isPhoneSecurityAudit) {
          _uiState.update {
            it.copy(liveSynthesisStatus = "Running 4-step on-device security audit…")
          }
          val auditReport = PhoneSecurityAuditEngine.runOnDeviceAudit(appContext)
          val auditSummaryText =
            "Completed 4-step security & hijack audit across ${auditReport.auditedAppCount} installed apps: ${auditReport.headline}."
          appendAssistantMessage(
            threadId = threadId,
            titleSeed = "Phone Security Audit",
            message =
              ChatMessage(
                id = assistantMessageId,
                isUser = false,
                text = auditSummaryText,
                category = ResponseCategory.SECURITY_SHIELD,
                attributionTags = listOf("SECURITY SHIELD", "4-STEP AUDIT", "ON-DEVICE"),
                phoneSecurityAudit = auditReport,
              ),
          )
          if (isVoiceTurn) {
            ttsManager.speak(
              messageId = assistantMessageId,
              text = auditSummaryText,
              selectedLanguage = _uiState.value.voiceLanguage,
            )
          }
          return@launch
        }

        // Smart Boss Task & Native OOXML Deliverable Generator (.pptx / .xlsx)
        val bossTask =
          BossFileGenerator.detectBossTask(
            promptText = promptText,
            hasImageAttachment = attachment?.mimeType?.startsWith("image/") == true,
          )
        if (bossTask != null) {
          _uiState.update {
            it.copy(
              liveSynthesisStatus =
                "Building ${bossTask.type.badgeLabel} deliverable locally…",
            )
          }
          val structuredOutline =
            if (_uiState.value.isOnline) {
              runCatching {
                val outlinePrompt =
                  when (bossTask.type) {
                    DeliverableFileType.PPTX ->
                      "Create 6 concise bullet points (1 line each, no markdown headers) for a presentation about: $promptText"
                    DeliverableFileType.XLSX ->
                      "Create 5 concise spreadsheet line items (1 line each, plain text) for: $promptText"
                  }
                researchEngine.ask(
                  plainTextQuestion = outlinePrompt,
                  model = _uiState.value.selectedModel,
                  onLiveStatus = {},
                  personalContext = combinedPersonalContext,
                ).text
              }.getOrNull()
            } else {
              null
            }

          val deliverable =
            BossFileGenerator.generateDeliverable(
              context = appContext,
              task = bossTask,
              structuredBody = structuredOutline,
            )
          appendAssistantMessage(
            threadId = threadId,
            titleSeed = promptText,
            message =
              ChatMessage(
                id = assistantMessageId,
                isUser = false,
                text =
                  "Prepared ${deliverable.fileName} (${deliverable.sizeLabel}) locally via App & File Bridge. Tap Open to preview or share directly via Email or WhatsApp.",
                category = ResponseCategory.LOCAL_ACTION,
                attributionTags =
                  listOf("SMART DELIVERABLE", deliverable.type.badgeLabel, "FILE BRIDGE"),
                deliverable = deliverable,
              ),
          )
          return@launch
        }

        // Local Notification Message Reader (WhatsApp / Instagram / Gmail)
        if (attachment == null && isLocalNotificationReadRequest(promptText)) {
          if (!isNotificationAccessEnabled(appContext)) {
            appendAssistantMessage(
              threadId = threadId,
              titleSeed = promptText,
              message =
                ChatMessage(
                  id = assistantMessageId,
                  isUser = false,
                  text =
                    "Notification Access is not enabled yet. Open Menu → Settings → Advanced Features → Message Reader to read incoming WhatsApp, Instagram, and Gmail messages locally.",
                  category = ResponseCategory.LOCAL_ACTION,
                  attributionTags = listOf("LOCAL MESSAGE READER", "SETUP NEEDED"),
                ),
            )
          } else {
            val recent = VesperNotificationListenerService.recentMessages.value
            val summary =
              if (recent.isEmpty()) {
                "Message Reader is active, and no new WhatsApp, Instagram, or Gmail notifications have arrived since Vesper started."
              } else {
                buildString {
                  appendLine("Recent local notifications (stored in RAM only):")
                  recent.take(6).forEach { msg ->
                    appendLine("• [${msg.appName}] ${msg.sender}: ${msg.body}")
                  }
                }.trim()
              }
            appendAssistantMessage(
              threadId = assistantMessageId,
              titleSeed = promptText,
              message =
                ChatMessage(
                  id = assistantMessageId,
                  isUser = false,
                  text = summary,
                  category = ResponseCategory.LOCAL_ACTION,
                  attributionTags = listOf("LOCAL MESSAGE READER", "ON-DEVICE RAM"),
                ),
            )
          }
          return@launch
        }

        // Phase 5: Multi-step UI automation & Save-Once Password Vault check (100% local)
        if (attachment == null) {
          val workflow =
            withContext(Dispatchers.Default) {
              VesperAutomationEngine.parseWorkflowLocally(appContext, promptText)
            }
          if (workflow != null && workflow.requiresLoginSwitch) {
            val savedCred =
              passwordVault.findCredentialForApp(
                packageName = workflow.targetApp.packageName,
                accountHint = workflow.accountIdentifier,
              )
            if (savedCred == null) {
              _uiState.update {
                it.copy(
                  isGenerating = false,
                  liveSynthesisStatus = null,
                  pendingSaveOnceWorkflow = workflow,
                )
              }
              return@launch
            } else if (_uiState.value.biometricLockEnabled) {
              _uiState.update {
                it.copy(
                  isGenerating = false,
                  liveSynthesisStatus = null,
                  pendingBiometricWorkflow = PendingBiometricWorkflow(workflow, savedCred),
                )
              }
              return@launch
            } else {
              runWorkflowNow(threadId, promptText, workflow, savedCred)
              return@launch
            }
          }
        }

        // Phase 2: 100% local SmartAppResolver
        val resolution =
          withContext(Dispatchers.Default) {
            resolver.resolveAndExecute(promptText, attachment)
          }
        when (resolution) {
          is AppResolutionResult.Launched -> {
            appendAssistantMessage(
              threadId = threadId,
              titleSeed = promptText,
              message =
                ChatMessage(
                  id = UUID.randomUUID().toString(),
                  isUser = false,
                  text = resolution.summary,
                  category = ResponseCategory.LOCAL_ACTION,
                  attributionTags = listOf("LOCAL HANDOFF", resolution.app.label.uppercase()),
                ),
            )
          }

          is AppResolutionResult.ChooseApp -> {
            appendAssistantMessage(
              threadId = threadId,
              titleSeed = promptText,
              message =
                ChatMessage(
                  id = UUID.randomUUID().toString(),
                  isUser = false,
                  text = "Choose an installed app to handle this locally:",
                  category = ResponseCategory.LOCAL_ACTION,
                  appChooser =
                    AppChooserPrompt(
                      taskKey = resolution.taskKey,
                      intentAction = resolution.intentAction,
                      attachment = resolution.attachment,
                      commandText = resolution.commandText,
                      candidates = resolution.candidates,
                    ),
                ),
            )
          }

          AppResolutionResult.NotAnAppIntent -> {
            if (attachment != null) {
              appendAssistantMessage(
                threadId = threadId,
                titleSeed = promptText,
                message =
                  ChatMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = false,
                    text =
                      "Kept ${attachment.displayName} strictly on-device. Mention an installed app or ask to edit, view, or send this file locally.",
                    category = ResponseCategory.LOCAL_ACTION,
                    attributionTags = listOf("PRIVACY FIREWALL"),
                  ),
              )
              return@launch
            }

            // Offline Mode Handling: Serve local Knowledge Vault excerpts directly OR Queue AI prompt
            if (!_uiState.value.isOnline) {
              if (citedVaultDocs.isNotEmpty() && !isQuizRequest) {
                appendAssistantMessage(
                  threadId = threadId,
                  titleSeed = promptText,
                  message =
                    ChatMessage(
                      id = assistantMessageId,
                      isUser = false,
                      text = "Offline Knowledge Vault match (${citedVaultDocs.joinToString(", ")}):\n\n$vaultContext",
                      category = ResponseCategory.LOCAL_ACTION,
                      attributionTags = listOf("OFFLINE MODE", "KNOWLEDGE VAULT"),
                      citedVaultDocs = citedVaultDocs,
                    ),
                )
              } else {
                val queued =
                  QueuedOfflineCommand(
                    id = UUID.randomUUID().toString(),
                    promptText = promptText,
                    isVoiceTurn = isVoiceTurn,
                  )
                _uiState.update {
                  it.copy(queuedOfflineCommands = it.queuedOfflineCommands + queued)
                }
                appendAssistantMessage(
                  threadId = threadId,
                  titleSeed = promptText,
                  message =
                    ChatMessage(
                      id = assistantMessageId,
                      isUser = false,
                      text =
                        "Offline Mode is active. Queued this prompt (${_uiState.value.queuedOfflineCommands.size} pending) and will execute it automatically as soon as your network reconnects.",
                      category = ResponseCategory.LOCAL_ACTION,
                      attributionTags = listOf("OFFLINE QUEUE"),
                    ),
                )
              }
              return@launch
            }

            // Phase 4 & Beast Deep Research: True Multi-Provider Router + 4-Angle Synthesis
            val effectiveQuestion =
              if (isQuizRequest) QuizParser.buildQuizPrompt(promptText, citedVaultDocs)
              else promptText
            val useBeastMode =
              !isQuizRequest &&
                (_uiState.value.isBeastToggleEnabled ||
                  _uiState.value.selectedModel == FreeAiModel.BEAST_MODE)
            val voiceLangHint = _uiState.value.voiceLanguage.displayLabel
            var lastStreamEmitMs = 0L
            val onStreamChunk: (String) -> Unit =
              if (isQuizRequest) {
                {}
              } else {
                { partialText ->
                  val now = System.currentTimeMillis()
                  if (lastStreamEmitMs == 0L || now - lastStreamEmitMs >= 45L) {
                    lastStreamEmitMs = now
                    updateStreamingAssistantMessage(
                      threadId = threadId,
                      partialMessage =
                        ChatMessage(
                          id = assistantMessageId,
                          isUser = false,
                          text = partialText,
                          category =
                            if (isApkScam) ResponseCategory.SECURITY_SHIELD
                            else if (useBeastMode) ResponseCategory.BEAST_RESEARCH
                            else ResponseCategory.RESEARCH,
                          attributionTags = listOf("STREAMING"),
                        ),
                    )
                  }
                }
              }
            val targetModel =
              if (useBeastMode) FreeAiModel.BEAST_MODE else _uiState.value.selectedModel
            if (useBeastMode) {
              _uiState.update {
                it.copy(
                  beastProgress = BeastStepProgress(),
                  isAssemblingResponse = false,
                )
              }
            }
            val researchResult =
              try {
                researchEngine.ask(
                  plainTextQuestion = effectiveQuestion,
                  model = targetModel,
                  onLiveStatus = { status ->
                    _uiState.update { it.copy(liveSynthesisStatus = status) }
                  },
                  onBeastProgress = { progress ->
                    _uiState.update {
                      it.copy(
                        beastProgress = progress,
                        isAssemblingResponse = progress.isSynthesizing,
                      )
                    }
                  },
                  personalContext = combinedPersonalContext,
                  isVoiceMode = isVoiceTurn,
                  voiceLanguageHint = voiceLangHint,
                  onStreamText = onStreamChunk,
                  isFasterHydrogenMode = _uiState.value.isFasterHydrogenMode,
                )
              } catch (e: MissingAiConfigException) {
                Log.w("HomeViewModel", "Missing AI key or Firebase config", e)
                appendAssistantMessage(
                  threadId = threadId,
                  titleSeed = promptText,
                  message =
                    ChatMessage(
                      id = assistantMessageId,
                      isUser = false,
                      text = e.localizedMessage ?: "Cloud AI is not bundled in this GitHub APK build.",
                      category = ResponseCategory.RESEARCH,
                      attributionTags = listOf("AI SETUP"),
                    ),
                )
                return@launch
              } catch (e: TimeoutCancellationException) {
                Log.e("HomeViewModel", "AI inference timed out", e)
                appendAssistantMessage(
                  threadId = threadId,
                  titleSeed = promptText,
                  message =
                    ChatMessage(
                      id = assistantMessageId,
                      isUser = false,
                      text = "AI request timed out. Please check your connection and try again.",
                      category = ResponseCategory.RESEARCH,
                      attributionTags = listOf("ERROR"),
                    ),
                )
                return@launch
              } catch (e: CancellationException) {
                throw e
              } catch (e: Exception) {
                Log.e("HomeViewModel", "AI inference failed", e)
                appendAssistantMessage(
                  threadId = threadId,
                  titleSeed = promptText,
                  message =
                    ChatMessage(
                      id = assistantMessageId,
                      isUser = false,
                      text = e.localizedMessage ?: "AI request failed. Please check your connection and try again.",
                      category = ResponseCategory.RESEARCH,
                      attributionTags = listOf("ERROR"),
                    ),
                )
                return@launch
              }

            if (researchResult.resolvedModel != null && researchResult.resolvedModel != _uiState.value.selectedModel) {
              _uiState.update { it.copy(selectedModel = researchResult.resolvedModel) }
            }

            val rawResponseText =
              if (isApkScam && !researchResult.text.contains("SMS", ignoreCase = true)) {
                "Security Warning: Do NOT install unknown .apk files received on WhatsApp, Telegram, or SMS (such as wedding cards, courier updates, bank KYC, or modded apps). They frequently contain Android malware designed to steal SMS OTPs and hijack banking or messaging accounts.\n\n${researchResult.text}"
              } else {
                researchResult.text
              }

            val (quizFreeText, parsedQuiz) =
              if (isQuizRequest) {
                QuizParser.parseQuizFromResponse(
                  rawResponse = rawResponseText,
                  fallbackTitle = "Practice Quiz",
                  defaultCitation = citedVaultDocs.firstOrNull(),
                )
              } else {
                rawResponseText to null
              }

            val (visibleText, parsedDiagram) =
              if (!isQuizRequest &&
                (quizFreeText.contains("[DIAGRAM_SPEC]", ignoreCase = true) ||
                  quizFreeText.contains("```mermaid", ignoreCase = true))
              ) {
                DiagramChartParser.parseFromResponse(
                  rawResponse = quizFreeText,
                  fallbackTitle = promptText.take(36),
                )
              } else {
                quizFreeText to null
              }

            val shouldGenerateVisual =
              parsedDiagram == null &&
                !isQuizRequest &&
                MultiAiResearchEngine.shouldExplainVisually(
                  userPrompt = promptText,
                  answerText = visibleText,
                  isBeastReport = researchResult.isBeastReport,
                )

            appendAssistantMessage(
              threadId = threadId,
              titleSeed = promptText,
              message =
                ChatMessage(
                  id = assistantMessageId,
                  isUser = false,
                  text = visibleText,
                  category =
                    if (isApkScam) ResponseCategory.SECURITY_SHIELD
                    else if (researchResult.isBeastReport) ResponseCategory.BEAST_RESEARCH
                    else ResponseCategory.RESEARCH,
                  attributionTags =
                    buildList {
                      if (isApkScam) addAll(listOf("SECURITY SHIELD", "APK SCAM GUARD"))
                      if (citedVaultDocs.isNotEmpty()) add("KNOWLEDGE VAULT")
                      if (parsedQuiz != null) add("INTERACTIVE QUIZ")
                      if (parsedDiagram != null) add(parsedDiagram.type.badgeLabel)
                      addAll(researchResult.attributionTags)
                    }.distinct(),
                  rawPerspectives = researchResult.rawPerspectives,
                  isMedicalSafetyRequired =
                    MultiAiResearchEngine.isMedicalHealthTopic(promptText),
                  offerApkHashScan = isApkScam,
                  quizData = parsedQuiz,
                  citedVaultDocs = citedVaultDocs,
                  citations = researchResult.citations,
                  diagramSpec = parsedDiagram,
                  isVisualGenerating = shouldGenerateVisual,
                ),
            )
            if (shouldGenerateVisual) {
              launchVisualExplanation(
                threadId = threadId,
                messageId = assistantMessageId,
                promptText = promptText,
                answerText = visibleText,
              )
            }
            if (isVoiceTurn) {
              ttsManager.speak(
                messageId = assistantMessageId,
                text = visibleText,
                selectedLanguage = _uiState.value.voiceLanguage,
              )
            }
          }
        }
      }
  }

  private fun launchVisualExplanation(
    threadId: String,
    messageId: String,
    promptText: String,
    answerText: String,
  ) {
    viewModelScope.launch {
      val visual =
        runCatching {
          researchEngine.generateVisualExplanation(
            context = appContext,
            question = promptText,
            answerText = answerText,
          )
        }.getOrNull()

      var persistedThreads: List<ConversationThread>? = null
      var persistedThread: ConversationThread? = null
      _uiState.update { state ->
        val updateMsg: (ChatMessage) -> ChatMessage = { item ->
          if (item.id == messageId) {
            item.copy(
              isVisualGenerating = false,
              visualImagePath = visual?.imagePath ?: item.visualImagePath,
              visualImageCaption = visual?.caption ?: item.visualImageCaption,
              diagramSpec = visual?.diagramSpec ?: item.diagramSpec,
              attributionTags =
                if (visual != null) (item.attributionTags + "VISUAL EXPLAINER").distinct()
                else item.attributionTags,
            )
          } else {
            item
          }
        }
        val updatedMessages =
          if (state.activeThreadId == threadId) state.messages.map(updateMsg) else state.messages
        val updatedThreads =
          state.threads.map { thread ->
            if (thread.id == threadId) {
              thread.copy(messages = thread.messages.map(updateMsg)).also { persistedThread = it }
            } else {
              thread
            }
          }
        persistedThreads = updatedThreads
        state.copy(messages = updatedMessages, threads = updatedThreads)
      }

      val acctKey = currentAccountKey
      val changed = persistedThread
      val allThreads = persistedThreads
      if (visual != null && acctKey != null && changed != null && allThreads != null) {
        chatHistoryStore.saveThread(acctKey, allThreads, changed)
      }
    }
  }

  fun onSaveOnceConfirmed(username: String, passwordChars: CharArray) {
    val workflow = _uiState.value.pendingSaveOnceWorkflow ?: run {
      passwordChars.fill('\u0000')
      return
    }
    val threadId = _uiState.value.activeThreadId ?: UUID.randomUUID().toString()
    val savedMeta =
      passwordVault.saveCredential(
        packageName = workflow.targetApp.packageName,
        appLabel = workflow.targetApp.label,
        username = username,
        passwordChars = passwordChars,
      )
    _uiState.update { it.copy(pendingSaveOnceWorkflow = null) }
    runWorkflowNow(threadId, workflow.originalCommand, workflow, savedMeta)
  }

  fun dismissSaveOnce() {
    _uiState.update { it.copy(pendingSaveOnceWorkflow = null) }
  }

  fun onBiometricWorkflowApproved() {
    val pending = _uiState.value.pendingBiometricWorkflow ?: return
    val threadId = _uiState.value.activeThreadId ?: UUID.randomUUID().toString()
    _uiState.update { it.copy(pendingBiometricWorkflow = null) }
    runWorkflowNow(threadId, pending.workflow.originalCommand, pending.workflow, pending.credentialMeta)
  }

  fun dismissBiometricWorkflow() {
    _uiState.update { it.copy(pendingBiometricWorkflow = null) }
  }

  private fun runWorkflowNow(
    threadId: String,
    titleSeed: String,
    workflow: ParsedAutomationWorkflow,
    credentialMeta: VaultCredentialMeta?,
  ) {
    VesperAutomationEngine.executeWorkflow(
      context = appContext,
      workflow = workflow,
      credentialMeta = credentialMeta,
      vault = passwordVault,
      onResultMessage = { resultText ->
        appendAssistantMessage(
          threadId = threadId,
          titleSeed = titleSeed,
          message =
            ChatMessage(
              id = UUID.randomUUID().toString(),
              isUser = false,
              text = resultText,
              category = ResponseCategory.LOCAL_ACTION,
              attributionTags =
                listOf("ON-DEVICE AUTOMATION", workflow.targetApp.label.uppercase()),
            ),
        )
      },
    )
  }

  fun onAppChosenFromCard(messageId: String, app: InstalledAppInfo) {
    val msg = _uiState.value.messages.firstOrNull { it.id == messageId } ?: return
    val chooser = msg.appChooser ?: return

    viewModelScope.launch {
      val launched =
        resolver.launchChosenApp(
          app = app,
          taskKey = chooser.taskKey,
          intentAction = chooser.intentAction,
          attachment = chooser.attachment,
          commandText = chooser.commandText,
        )
      var persistedThreads: List<ConversationThread>? = null
      var persistedThread: ConversationThread? = null
      _uiState.update { state ->
        val updatedMessages =
          state.messages.map { item ->
            if (item.id == messageId) {
              item.copy(
                text =
                  if (launched) "Launched ${app.label} and saved your preference for this task."
                  else "Unable to open ${app.label}.",
                appChooser = chooser.copy(chosenPackageName = app.packageName),
                attributionTags = listOf("LOCAL HANDOFF", app.label.uppercase()),
              )
            } else {
              item
            }
          }
        val activeId = state.activeThreadId
        val updatedThreads =
          if (activeId == null) {
            state.threads
          } else {
            state.threads.map { thread ->
              if (thread.id == activeId) {
                thread.copy(messages = updatedMessages).also { persistedThread = it }
              } else {
                thread
              }
            }
          }
        persistedThreads = updatedThreads
        state.copy(messages = updatedMessages, threads = updatedThreads)
      }
      val acctKey = currentAccountKey
      val changed = persistedThread
      val allThreads = persistedThreads
      if (acctKey != null && changed != null && allThreads != null) {
        chatHistoryStore.saveThread(acctKey, allThreads, changed)
      }
    }
  }

  fun startNewChat() {
    activeRequestJob?.cancel()
    _uiState.update {
      it.copy(
        activeThreadId = null,
        messages = emptyList(),
        inputText = "",
        pendingAttachment = null,
        isListening = false,
        isGenerating = false,
        isAssemblingResponse = false,
        liveSynthesisStatus = null,
        beastProgress = null,
        speakingMessageId = null,
      )
    }
  }

  fun selectThread(thread: ConversationThread) {
    activeRequestJob?.cancel()
    _uiState.update {
      it.copy(
        activeThreadId = thread.id,
        messages = thread.messages,
        inputText = "",
        pendingAttachment = null,
        isListening = false,
        isGenerating = false,
        isAssemblingResponse = false,
        liveSynthesisStatus = null,
        beastProgress = null,
        speakingMessageId = null,
      )
    }
  }

  fun markMessageCopied(messageId: String) {
    copiedResetJob?.cancel()
    _uiState.update { it.copy(copiedMessageId = messageId) }
    copiedResetJob =
      viewModelScope.launch {
        delay(1600L)
        _uiState.update {
          if (it.copiedMessageId == messageId) it.copy(copiedMessageId = null) else it
        }
      }
  }

  fun toggleSpeakMessage(messageId: String) {
    val alreadySpeaking = _uiState.value.speakingMessageId == messageId
    if (alreadySpeaking) {
      ttsManager.stop()
      return
    }
    val msg =
      _uiState.value.messages.firstOrNull { it.id == messageId }
        ?: _uiState.value.threads.flatMap { it.messages }.firstOrNull { it.id == messageId }
        ?: return
    ttsManager.speak(
      messageId = messageId,
      text = msg.text,
      selectedLanguage = _uiState.value.voiceLanguage,
    )
  }

  override fun onCleared() {
    super.onCleared()
    ttsManager.shutdown()
    connectivityMonitor.release()
  }

  fun loadInstalledAppsForVault() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingApps = true) }
      val apps = resolver.loadAllLaunchableAppsForVault()
      _uiState.update { it.copy(installedApps = apps, isLoadingApps = false) }
    }
  }

  fun toggleAppVaultPermission(packageName: String, enabled: Boolean) {
    viewModelScope.launch { appVaultStore.setAppEnabled(packageName, enabled) }
  }

  fun saveVaultCredential(app: InstalledAppInfo, username: String, passwordChars: CharArray) {
    passwordVault.saveCredential(app.packageName, app.label, username, passwordChars)
  }

  fun deleteVaultCredential(credentialId: String) {
    passwordVault.deleteCredential(credentialId)
  }

  fun readVaultPasswordTemp(credentialId: String): CharArray? =
    passwordVault.readPasswordIntoTempRam(credentialId)

  fun toggleBiometricLock(enabled: Boolean) {
    passwordVault.setBiometricLockEnabled(enabled)
  }

  fun dismissVolumePopupForSession() {
    _uiState.update { it.copy(hasDismissedVolumePopupInSession = true) }
  }

  fun toggleHyperMode(enabled: Boolean) {
    viewModelScope.launch {
      hyperModeStore.setHyperModeEnabled(enabled)
      if (enabled) {
        _uiState.update { it.copy(showHyperBanner = false) }
      }
    }
  }

  fun toggleCallerIdGuard(enabled: Boolean) {
    viewModelScope.launch {
      hyperModeStore.setCallerIdGuardEnabled(enabled)
      if (enabled) {
        _uiState.update { it.copy(showCallerIdFirstTimeBanner = false) }
      }
    }
  }

  fun dismissCallerIdBannerForNow() {
    _uiState.update { it.copy(showCallerIdFirstTimeBanner = false) }
  }

  fun dismissCallerIdBannerForever() {
    _uiState.update { it.copy(showCallerIdFirstTimeBanner = false) }
    viewModelScope.launch {
      hyperModeStore.setCallerIdPromptDismissed(true)
    }
  }

  fun dismissCallerIdCard() {
    callerIdJob?.cancel()
    _uiState.update {
      it.copy(
        isCallerIdLookingUp = false,
        callerIdScanningNumber = null,
        activeCallerIdResult = null,
      )
    }
  }

  fun simulateIncomingUnknownCall() {
    val testNumbers = CallerIdResearchEngine.SIMULATED_TEST_NUMBERS
    val number = testNumbers[simulatedNumberIndex % testNumbers.size]
    simulatedNumberIndex += 1
    lookupCallerNumber(phoneNumber = number, isIncomingCall = true, isSimulated = true)
  }

  private fun lookupCallerNumber(
    phoneNumber: String,
    isIncomingCall: Boolean,
    isSimulated: Boolean,
  ) {
    callerIdJob?.cancel()
    callerIdJob =
      viewModelScope.launch {
        _uiState.update {
          it.copy(
            isCallerIdLookingUp = true,
            callerIdScanningNumber = phoneNumber,
            activeCallerIdResult = null,
          )
        }
        val result =
          callerIdEngine.lookupNumber(
            rawNumber = phoneNumber,
            isIncomingCall = isIncomingCall,
            isSimulated = isSimulated,
          )
        _uiState.update {
          it.copy(
            isCallerIdLookingUp = false,
            callerIdScanningNumber = null,
            activeCallerIdResult = result,
          )
        }
      }
  }

  fun enableAppFileBridge() {
    viewModelScope.launch {
      hyperModeStore.setAppFileBridgeEnabled(true)
    }
  }

  fun dismissHyperBannerForNow() {
    _uiState.update { it.copy(showHyperBanner = false) }
  }

  fun dismissHyperBannerForever() {
    _uiState.update { it.copy(showHyperBanner = false) }
    viewModelScope.launch {
      hyperModeStore.setHyperPromptDismissed(true)
    }
  }

  fun onDeliverableActionTriggered() {
    val prefs = _uiState.value.hyperModePrefs
    if (!prefs.hyperModeEnabled && !prefs.hyperModePromptDismissed) {
      _uiState.update { it.copy(showHyperBanner = true) }
    }
  }

  private fun isCrossAppTask(promptText: String): Boolean {
    val lower = promptText.lowercase()
    val cues =
      listOf(
        "whatsapp",
        "instagram",
        "gmail",
        "dm",
        "message",
        "messages",
        "notification",
        "notifications",
        "email",
        "send ",
        "share ",
        "switch account",
        "login",
        "log in",
        "boss",
        "powerpoint",
        "excel",
        "pptx",
        "xlsx",
        "portfolio",
      )
    return cues.any { lower.contains(it) }
  }

  private fun isLocalNotificationReadRequest(promptText: String): Boolean {
    val lower = promptText.lowercase()
    val asksToRead =
      lower.contains("read") ||
        lower.contains("check") ||
        lower.contains("show") ||
        lower.contains("summarize") ||
        lower.contains("any new") ||
        lower.contains("unread")
    val mentionsSource =
      lower.contains("notification") ||
        lower.contains("messages") ||
        lower.contains("dm") ||
        lower.contains("dms") ||
        lower.contains("inbox")
    return asksToRead && mentionsSource
  }

  fun togglePersonalIntelligence(enabled: Boolean) {
    viewModelScope.launch { personalIntelligenceStore.setEnabled(enabled) }
  }

  fun toggleUsePastChatHistory(enabled: Boolean) {
    viewModelScope.launch { personalIntelligenceStore.setUsePastChatHistory(enabled) }
  }

  fun toggleUseGmailAndFilesContext(enabled: Boolean) {
    viewModelScope.launch { personalIntelligenceStore.setUseGmailAndFilesContext(enabled) }
  }

  fun addCustomMemoryFact(factText: String) {
    viewModelScope.launch { personalIntelligenceStore.addMemoryFact(factText, "Custom") }
  }

  fun deleteMemoryFact(id: String) {
    viewModelScope.launch { personalIntelligenceStore.deleteMemoryFact(id) }
  }

  fun clearAllMemories() {
    viewModelScope.launch { personalIntelligenceStore.clearAllMemories() }
  }

  fun undoSavedMemoriesForMessage(messageId: String) {
    val msg =
      _uiState.value.messages.firstOrNull { it.id == messageId }
        ?: _uiState.value.threads.flatMap { it.messages }.firstOrNull { it.id == messageId }
        ?: return
    val idsToDelete = msg.savedMemoryFacts.map { it.id }.toSet()
    viewModelScope.launch {
      personalIntelligenceStore.deleteMemoryFacts(idsToDelete)
    }
    _uiState.update { state ->
      val updatedMessages =
        state.messages.map { item ->
          if (item.id == messageId) item.copy(savedMemoryFacts = emptyList()) else item
        }
      val updatedThreads =
        state.threads.map { thread ->
          thread.copy(
            messages =
              thread.messages.map { item ->
                if (item.id == messageId) item.copy(savedMemoryFacts = emptyList()) else item
              },
          )
        }
      state.copy(messages = updatedMessages, threads = updatedThreads)
    }
  }

  private fun attachSavedMemoryFacts(
    threadId: String,
    messageId: String,
    facts: List<PersonalMemoryFact>,
  ) {
    _uiState.update { state ->
      val existsInMessages = state.messages.any { it.id == messageId }
      val existsInThreads = state.threads.any { t -> t.messages.any { it.id == messageId } }
      if (!existsInMessages && !existsInThreads) {
        pendingSavedFactsByMessageId[messageId] = facts
        return@update state
      }
      val updatedMessages =
        state.messages.map { item ->
          if (item.id == messageId) item.copy(savedMemoryFacts = (item.savedMemoryFacts + facts).distinctBy { it.id })
          else item
        }
      val updatedThreads =
        state.threads.map { thread ->
          if (thread.id != threadId) thread
          else {
            thread.copy(
              messages =
                thread.messages.map { item ->
                  if (item.id == messageId) {
                    item.copy(savedMemoryFacts = (item.savedMemoryFacts + facts).distinctBy { it.id })
                  } else {
                    item
                  }
                },
            )
          }
        }
      state.copy(messages = updatedMessages, threads = updatedThreads)
    }
  }

  fun scanAttachedFileSafely(uri: Uri) {
    activeRequestJob?.cancel()
    val state = _uiState.value
    val threadId = state.activeThreadId ?: UUID.randomUUID().toString()
    val assistantMessageId = UUID.randomUUID().toString()

    activeRequestJob =
      viewModelScope.launch {
        val meta = SmartAppResolver.resolveAttachmentMetadata(appContext, uri, "*/*")
        val userMessage =
          ChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = "Scan ${meta.displayName} safely with SHA-256",
            attachmentLabel = meta.displayName,
          )
        _uiState.update {
          it.copy(
            activeThreadId = threadId,
            messages = it.messages + userMessage,
            pendingAttachment = null,
            isGenerating = true,
            liveSynthesisStatus = "Computing SHA-256 locally without executing file…",
          )
        }
        val report =
          securityShieldEngine.scanFileSafely(
            context = appContext,
            uri = uri,
            fallbackDisplayName = meta.displayName,
          )
        appendAssistantMessage(
          threadId = threadId,
          titleSeed = "Security Scan • ${report.fileName}",
          message =
            ChatMessage(
              id = assistantMessageId,
              isUser = false,
              text =
                "Computed SHA-256 locally for ${report.fileName} without executing or installing the file.",
              category = ResponseCategory.SECURITY_SHIELD,
              attributionTags = listOf("SECURITY SHIELD", "SHA-256", report.extension),
              fileThreatReport = report,
            ),
        )
      }
  }

  fun saveFreeAiKeys(
    geminiKey: String,
    openRouterOrGroqKey: String,
    safeBrowsingKey: String = _uiState.value.freeAiKeys.safeBrowsingKey,
  ) {
    keysStore.saveKeys(
      geminiKey = geminiKey,
      openRouterOrGroqKey = openRouterOrGroqKey,
      safeBrowsingKey = safeBrowsingKey,
    )
  }

  fun saveVirusTotalKey(virusTotalKey: String) {
    keysStore.saveVirusTotalKey(virusTotalKey)
  }

  fun clearFreeAiKeys() {
    keysStore.clearKeys()
  }

  suspend fun translateCaptionLine(
    text: String,
    targetLanguage: VoiceLanguageOption,
  ): String {
    val label =
      if (targetLanguage == VoiceLanguageOption.AUTO_DETECT) "English (en-IN)"
      else targetLanguage.displayLabel
    return researchEngine.translateLiveSpeech(text, label)
  }

  fun speakTranslatedCaption(
    text: String,
    targetLanguage: VoiceLanguageOption,
  ) {
    val effectiveLang =
      if (targetLanguage == VoiceLanguageOption.AUTO_DETECT) VoiceLanguageOption.ENGLISH_IN
      else targetLanguage
    ttsManager.speak(
      messageId = "live_caption_${System.currentTimeMillis()}",
      text = text,
      selectedLanguage = effectiveLang,
    )
  }

  fun stopCaptionSpeech() {
    ttsManager.stop()
  }

  fun saveCaptionsTranscriptToChat(
    transcriptLines: List<String>,
    modeLabel: String,
  ) {
    val cleanLines = transcriptLines.map { it.trim() }.filter { it.isNotEmpty() }
    if (cleanLines.isEmpty()) return

    val state = _uiState.value
    val threadId = state.activeThreadId ?: UUID.randomUUID().toString()
    val formattedBody = cleanLines.joinToString("\n")
    val userMsg =
      ChatMessage(
        id = UUID.randomUUID().toString(),
        isUser = true,
        text = "Save $modeLabel transcript (${cleanLines.size} lines)",
      )
    val assistantMsg =
      ChatMessage(
        id = UUID.randomUUID().toString(),
        isUser = false,
        text = formattedBody,
        category = ResponseCategory.LOCAL_ACTION,
        attributionTags = listOf("LIVE CAPTIONS", modeLabel.uppercase()),
      )

    _uiState.update {
      it.copy(
        activeThreadId = threadId,
        messages = it.messages + userMsg,
      )
    }
    appendAssistantMessage(
      threadId = threadId,
      titleSeed = "Transcript • $modeLabel",
      message = assistantMsg,
    )
  }

  fun logReceiptToExcel(
    rawReceiptText: String,
    receiptImageUri: Uri?,
  ) {
    val trimmed = rawReceiptText.trim()
    if (trimmed.isEmpty() && receiptImageUri == null) return

    activeRequestJob?.cancel()
    val state = _uiState.value
    val threadId = state.activeThreadId ?: UUID.randomUUID().toString()
    val assistantMessageId = UUID.randomUUID().toString()

    activeRequestJob =
      viewModelScope.launch {
        val attachmentMeta =
          receiptImageUri?.let { SmartAppResolver.resolveAttachmentMetadata(appContext, it, "image/*") }
        val userMessage =
          ChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text =
              if (trimmed.isNotEmpty()) "Log receipt to Excel: ${trimmed.take(120)}"
              else "Log receipt photo to Excel (${attachmentMeta?.displayName ?: "receipt"})",
            attachmentLabel = attachmentMeta?.displayName,
          )
        _uiState.update {
          it.copy(
            activeThreadId = threadId,
            messages = it.messages + userMessage,
            isGenerating = true,
            liveSynthesisStatus = "Formatting receipt entries into Excel (.xlsx)…",
          )
        }

        val structuredLines =
          if (trimmed.isNotEmpty() && _uiState.value.isOnline) {
            researchEngine.structureReceiptForExcel(trimmed)
          } else {
            null
          }
        val deliverable =
          BossFileGenerator.generateReceiptWorkbook(
            context = appContext,
            rawReceiptText = trimmed,
            attachmentName = attachmentMeta?.displayName,
            aiStructuredLines = structuredLines,
          )
        appendAssistantMessage(
          threadId = threadId,
          titleSeed = "Expense Log • ${deliverable.fileName}",
          message =
            ChatMessage(
              id = assistantMessageId,
              isUser = false,
              text =
                "Logged receipt entries into ${deliverable.fileName} (${deliverable.sizeLabel}). Tap Open to view in Sheets/Excel or share directly.",
              category = ResponseCategory.LOCAL_ACTION,
              attributionTags = listOf("RECEIPT LOGGER", "XLSX", "VESPER INTELLIGENCE"),
              deliverable = deliverable,
            ),
        )
      }
  }

  fun toggleUseKnowledgeVault(enabled: Boolean) {
    viewModelScope.launch { knowledgeVaultStore.setUseInChat(enabled) }
  }

  fun importKnowledgeDocument(
    uri: Uri,
    onResult: (String) -> Unit,
  ) {
    viewModelScope.launch {
      val imported = knowledgeVaultStore.importDocument(uri)
      if (imported != null) {
        onResult("Added ${imported.fileName} to Knowledge Vault.")
      } else {
        onResult("Supported formats: .txt, .md, and text .pdf files.")
      }
    }
  }

  fun deleteKnowledgeDocument(docId: String) {
    viewModelScope.launch { knowledgeVaultStore.deleteDocument(docId) }
  }

  fun addTaskOrNote(text: String) {
    viewModelScope.launch { tasksNotesStore.addItem(text, "Task") }
  }

  fun toggleTaskCompleted(id: String) {
    viewModelScope.launch { tasksNotesStore.toggleCompleted(id) }
  }

  fun deleteTaskItem(id: String) {
    viewModelScope.launch { tasksNotesStore.deleteItem(id) }
  }

  fun clearCompletedTasks() {
    viewModelScope.launch { tasksNotesStore.clearCompleted() }
  }

  fun refreshClipboardAndDeviceHealth() {
    val suggestion = SmartClipboardClassifier.readAndClassifyClipboard(appContext)
    val health = DeviceHealthDiagnostics.captureSnapshot(appContext)
    _uiState.update { state ->
      state.copy(
        deviceHealth = health,
        clipboardSuggestion = suggestion,
        smartClipboardConsent = SmartClipboardClassifier.hasUserConsent(appContext),
      )
    }
  }

  fun setSmartClipboardConsent(granted: Boolean) {
    SmartClipboardClassifier.setUserConsent(appContext, granted)
    val suggestion =
      if (granted) SmartClipboardClassifier.readAndClassifyClipboard(appContext) else null
    _uiState.update {
      it.copy(
        smartClipboardConsent = granted,
        showClipboardConsentPrompt = false,
        clipboardSuggestion = suggestion,
      )
    }
  }

  fun dismissClipboardConsentPrompt() {
    SmartClipboardClassifier.dismissConsentPrompt(appContext)
    _uiState.update { it.copy(showClipboardConsentPrompt = false) }
  }

  fun dismissClipboardSuggestion() {
    _uiState.update { it.copy(clipboardSuggestion = null) }
  }

  fun runClipboardSuggestion(suggestion: SmartClipboardSuggestion) {
    _uiState.update { it.copy(clipboardSuggestion = null) }
    submitCommand(overrideText = suggestion.commandToRun)
  }

  fun exportMessageToFile(
    message: ChatMessage,
    format: ExportDocFormat,
    onExported: (ExportedDocumentResult?) -> Unit,
  ) {
    viewModelScope.launch {
      val result =
        runCatching {
          DocumentExporter.exportResponse(
            context = appContext,
            title =
              if (message.category == ResponseCategory.BEAST_RESEARCH) "Vesper Deep Research"
              else "Vesper Response",
            bodyText = message.text,
            format = format,
          )
        }.getOrNull()
      onExported(result)
    }
  }

  private fun flushOfflineCommandQueue() {
    if (isFlushingOfflineQueue) return
    val pending = _uiState.value.queuedOfflineCommands
    if (pending.isEmpty()) return

    isFlushingOfflineQueue = true
    _uiState.update { it.copy(queuedOfflineCommands = emptyList()) }
    viewModelScope.launch {
      try {
        pending.forEach { queued ->
          val res =
            runCatching {
              researchEngine.ask(
                plainTextQuestion = queued.promptText,
                model = _uiState.value.selectedModel,
                onLiveStatus = {},
                isVoiceMode = queued.isVoiceTurn,
                voiceLanguageHint = _uiState.value.voiceLanguage.displayLabel,
              )
            }.getOrNull()
          if (res != null) {
            val threadId = _uiState.value.activeThreadId ?: UUID.randomUUID().toString()
            appendAssistantMessage(
              threadId = threadId,
              titleSeed = "Queued • ${queued.promptText}",
              message =
                ChatMessage(
                  id = UUID.randomUUID().toString(),
                  isUser = false,
                  text = res.text,
                  category = ResponseCategory.RESEARCH,
                  attributionTags = (listOf("OFFLINE QUEUE EXECUTED") + res.attributionTags).distinct(),
                ),
            )
          }
        }
      } finally {
        isFlushingOfflineQueue = false
      }
    }
  }

  private fun updateStreamingAssistantMessage(
    threadId: String,
    partialMessage: ChatMessage,
  ) {
    _uiState.update { state ->
      if (state.activeThreadId != threadId) return@update state
      val exists = state.messages.any { it.id == partialMessage.id }
      val nextMessages =
        if (exists) {
          state.messages.map { if (it.id == partialMessage.id) partialMessage else it }
        } else {
          state.messages + partialMessage
        }
      state.copy(
        messages = nextMessages,
        isAssemblingResponse = true,
        liveSynthesisStatus = "Assembling response…",
        beastProgress = null,
      )
    }
  }

  private fun appendAssistantMessage(
    threadId: String,
    titleSeed: String,
    message: ChatMessage,
  ) {
    var persistedThreads: List<ConversationThread>? = null
    var persistedThread: ConversationThread? = null
    _uiState.update { state ->
      val pendingFacts = pendingSavedFactsByMessageId.remove(message.id).orEmpty()
      val finalMessage =
        if (pendingFacts.isNotEmpty()) {
          message.copy(savedMemoryFacts = (message.savedMemoryFacts + pendingFacts).distinctBy { it.id })
        } else {
          message
        }
      val nextMessages =
        if (state.messages.any { it.id == finalMessage.id }) {
          state.messages.map { if (it.id == finalMessage.id) finalMessage else it }
        } else {
          state.messages + finalMessage
        }
      val existing = state.threads.find { it.id == threadId }
      val isNewThread = existing == null
      val updatedThread =
        ConversationThread(
          id = threadId,
          title = existing?.title ?: titleSeed.take(36),
          preview = finalMessage.text.take(60),
          timeAgo = "Just now",
          messages = nextMessages,
        )
      val nextThreads = listOf(updatedThread) + state.threads.filterNot { it.id == threadId }
      persistedThread = updatedThread
      persistedThreads = nextThreads
      state.copy(
        messages = nextMessages,
        isGenerating = false,
        isAssemblingResponse = false,
        liveSynthesisStatus = null,
        beastProgress = null,
        threads = nextThreads,
      )
    }
    val acctKey = currentAccountKey
    val changed = persistedThread
    val allThreads = persistedThreads
    if (acctKey != null && changed != null && allThreads != null) {
      viewModelScope.launch {
        chatHistoryStore.saveThread(acctKey, allThreads, changed)
      }
    }
    if (_uiState.value.threads.find { it.id == threadId }?.title == titleSeed.take(36) && _uiState.value.isOnline) {
      viewModelScope.launch {
        val aiTitle = researchEngine.generateChatTitle(titleSeed)
        if (!aiTitle.isNullOrBlank()) {
          _uiState.update { st ->
            val updated = st.threads.map { t ->
              if (t.id == threadId) t.copy(title = aiTitle) else t
            }
            st.copy(threads = updated)
          }
          if (acctKey != null) {
            val updated = _uiState.value.threads.find { it.id == threadId }
            if (updated != null) {
              chatHistoryStore.saveThread(acctKey, _uiState.value.threads, updated)
            }
          }
        }
      }
    }
  }
}
