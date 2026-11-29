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
import com.example.ai.FreeAiModel
import com.example.ai.MultiAiResearchEngine
import com.example.ai.PersonalMemoryExtractor
import com.example.automation.AutomationProgressState
import com.example.automation.ParsedAutomationWorkflow
import com.example.automation.VesperAutomationEngine
import com.example.data.AppVaultStore
import com.example.data.FreeAiKeys
import com.example.data.FreeAiKeysStore
import com.example.data.HyperModePrefs
import com.example.data.HyperModeStore
import com.example.data.PersonalIntelligencePrefs
import com.example.data.PersonalIntelligenceStore
import com.example.data.PersonalMemoryFact
import com.example.files.BossFileGenerator
import com.example.files.DeliverableFileType
import com.example.files.GeneratedDeliverable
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
import com.example.voice.VesperTtsManager
import com.example.voice.VoiceLanguageOption
import com.example.voice.VoiceLanguageStore
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
  val selectedModel: FreeAiModel = FreeAiModel.GEMINI_2_5_FLASH,
  val isBeastToggleEnabled: Boolean = false,
  val beastProgress: BeastStepProgress? = null,
  val activeThreadId: String? = null,
  val messages: List<ChatMessage> = emptyList(),
  val threads: List<ConversationThread> = emptyList(),
  val inputText: String = "",
  val pendingAttachment: AttachmentFile? = null,
  val isListening: Boolean = false,
  val isGenerating: Boolean = false,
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
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

  private val appContext = application.applicationContext
  private val appVaultStore = AppVaultStore(appContext)
  private val keysStore = FreeAiKeysStore(appContext)
  private val hyperModeStore = HyperModeStore(appContext)
  private val personalIntelligenceStore = PersonalIntelligenceStore(appContext)
  private val passwordVault = LocalPasswordVault(appContext)
  private val resolver = SmartAppResolver(appContext, appVaultStore)
  private val researchEngine = MultiAiResearchEngine(keysStore)
  private val callerIdEngine = CallerIdResearchEngine(researchEngine)
  private val securityShieldEngine = SecurityShieldEngine(keysStore, researchEngine)
  private val ttsManager = VesperTtsManager(appContext)

  private val _uiState =
    MutableStateFlow(
      HomeUiState(
        threads = defaultThreads(),
        freeAiKeys = keysStore.getKeys(),
        vaultCredentials = passwordVault.credentialsFlow.value,
        biometricLockEnabled = passwordVault.biometricLockFlow.value,
        voiceLanguage = VoiceLanguageStore.getSelected(appContext),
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

  init {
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
  }

  fun onInputChanged(value: String) {
    _uiState.update { it.copy(inputText = value) }
  }

  fun selectModel(model: FreeAiModel) {
    _uiState.update {
      it.copy(
        selectedModel = model,
        isBeastToggleEnabled = model == FreeAiModel.BEAST_MODE,
      )
    }
  }

  fun toggleBeastResearch() {
    _uiState.update { state ->
      val nextEnabled = !state.isBeastToggleEnabled
      val nextModel =
        if (!nextEnabled && state.selectedModel == FreeAiModel.BEAST_MODE) {
          FreeAiModel.GEMINI_2_5_FLASH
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

  fun clearAttachment() {
    _uiState.update { it.copy(pendingAttachment = null) }
  }

  fun selectVoiceLanguage(option: VoiceLanguageOption) {
    VoiceLanguageStore.setSelected(appContext, option)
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
                personalContext = personalContext,
              ).text
            }.getOrNull()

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
              threadId = threadId,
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
          val workflow = VesperAutomationEngine.parseWorkflowLocally(appContext, promptText)
          if (workflow != null && workflow.requiresLoginSwitch) {
            val savedCred =
              passwordVault.findCredentialForApp(
                packageName = workflow.targetApp.packageName,
                accountHint = workflow.accountIdentifier,
              )
            if (savedCred == null) {
              // Trigger first-time "Save [App Name] Login Once" capture sheet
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
        when (val resolution = resolver.resolveAndExecute(promptText, attachment)) {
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

            // Phase 4 & Beast Deep Research: True Multi-Provider Router + 4-Angle Synthesis
            val useBeastMode =
              _uiState.value.isBeastToggleEnabled ||
                _uiState.value.selectedModel == FreeAiModel.BEAST_MODE
            val voiceLangHint = _uiState.value.voiceLanguage.displayLabel
            val researchResult =
              if (useBeastMode) {
                _uiState.update { it.copy(beastProgress = BeastStepProgress()) }
                researchEngine.askBeastFourAngle(
                  plainTextQuestion = promptText,
                  onProgress = { progress ->
                    _uiState.update { it.copy(beastProgress = progress) }
                  },
                  personalContext = personalContext,
                  isVoiceMode = isVoiceTurn,
                  voiceLanguageHint = voiceLangHint,
                )
              } else {
                researchEngine.ask(
                  plainTextQuestion = promptText,
                  model = _uiState.value.selectedModel,
                  onLiveStatus = { status ->
                    _uiState.update { it.copy(liveSynthesisStatus = status) }
                  },
                  personalContext = personalContext,
                  isVoiceMode = isVoiceTurn,
                  voiceLanguageHint = voiceLangHint,
                )
              }

            val finalText =
              if (isApkScam && !researchResult.text.contains("SMS", ignoreCase = true)) {
                "Security Warning: Do NOT install unknown .apk files received on WhatsApp, Telegram, or SMS (such as wedding cards, courier updates, bank KYC, or modded apps). They frequently contain Android malware designed to steal SMS OTPs and hijack banking or messaging accounts.\n\n${researchResult.text}"
              } else {
                researchResult.text
              }

            appendAssistantMessage(
              threadId = threadId,
              titleSeed = promptText,
              message =
                ChatMessage(
                  id = assistantMessageId,
                  isUser = false,
                  text = finalText,
                  category =
                    if (isApkScam) ResponseCategory.SECURITY_SHIELD
                    else if (researchResult.isBeastReport) ResponseCategory.BEAST_RESEARCH
                    else ResponseCategory.RESEARCH,
                  attributionTags =
                    if (isApkScam) (listOf("SECURITY SHIELD", "APK SCAM GUARD") + researchResult.attributionTags).distinct()
                    else researchResult.attributionTags,
                  rawPerspectives = researchResult.rawPerspectives,
                  isMedicalSafetyRequired =
                    MultiAiResearchEngine.isMedicalHealthTopic(promptText, finalText),
                  offerApkHashScan = isApkScam,
                ),
            )
            if (isVoiceTurn) {
              ttsManager.speak(
                messageId = assistantMessageId,
                text = finalText,
                selectedLanguage = _uiState.value.voiceLanguage,
              )
            }
          }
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
        state.copy(messages = updatedMessages)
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
    perplexityKey: String,
    openRouterOrGroqKey: String,
    safeBrowsingKey: String = _uiState.value.freeAiKeys.safeBrowsingKey,
  ) {
    keysStore.saveKeys(
      geminiKey = geminiKey,
      perplexityKey = perplexityKey,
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

  private fun appendAssistantMessage(
    threadId: String,
    titleSeed: String,
    message: ChatMessage,
  ) {
    _uiState.update { state ->
      val pendingFacts = pendingSavedFactsByMessageId.remove(message.id).orEmpty()
      val finalMessage =
        if (pendingFacts.isNotEmpty()) {
          message.copy(savedMemoryFacts = (message.savedMemoryFacts + pendingFacts).distinctBy { it.id })
        } else {
          message
        }
      val nextMessages = state.messages + finalMessage
      val existing = state.threads.find { it.id == threadId }
      val updatedThread =
        ConversationThread(
          id = threadId,
          title = existing?.title ?: titleSeed.take(36),
          preview = finalMessage.text.take(60),
          timeAgo = "Just now",
          messages = nextMessages,
        )
      state.copy(
        messages = nextMessages,
        isGenerating = false,
        liveSynthesisStatus = null,
        beastProgress = null,
        threads = listOf(updatedThread) + state.threads.filterNot { it.id == threadId },
      )
    }
  }

  private fun defaultThreads(): List<ConversationThread> =
    listOf(
      ConversationThread(
        id = "thread_demo_1",
        title = "Beast Deep Research • Rust vs Zig",
        preview = "Cross-verified across Gemini + DeepSeek R1",
        timeAgo = "2h ago",
        messages =
          listOf(
            ChatMessage(
              id = "d1_u",
              isUser = true,
              text = "Compare memory safety models in Rust vs Zig",
            ),
            ChatMessage(
              id = "d1_a",
              isUser = false,
              category = ResponseCategory.BEAST_RESEARCH,
              text =
                "Rust enforces compile-time ownership and borrow checking to eliminate data races without a runtime GC, while Zig relies on explicit allocator control, compile-time comptime checks, and optional runtime safety assertions.",
              attributionTags = listOf("GEMINI 2.5 FLASH", "DEEPSEEK R1"),
            ),
          ),
      ),
    )
}
