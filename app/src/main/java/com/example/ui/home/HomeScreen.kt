package com.example.ui.home

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.launch
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.ai.BeastPerspectives
import com.example.ai.BeastStepProgress
import com.example.ai.FreeAiModel
import com.example.ai.MultiAiResearchEngine
import com.example.automation.AutomationProgressState
import com.example.automation.VesperAutomationEngine
import com.example.files.BossFileGenerator
import com.example.files.GeneratedDeliverable
import com.example.hardware.isBatteryUnrestricted
import com.example.hardware.isNotificationAccessEnabled
import com.example.hardware.isVesperAccessibilityEnabled
import com.example.resolver.AttachmentFile
import com.example.resolver.InstalledAppInfo
import com.example.security.PhoneSecurityAuditEngine
import com.example.ui.auth.UserProfile
import com.example.ui.theme.VesperTokens
import com.example.ui.theme.capsuleHairlineBorder
import com.example.ui.theme.hairlineBorder
import com.example.vault.LocalPasswordVault
import com.example.vault.SaveOnceCredentialSheet
import com.example.vault.VaultHubBottomSheet
import com.example.voice.VesperVoiceLanguageDetector
import com.example.voice.VoiceLanguageOption
import java.io.File
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
  userProfile: UserProfile,
  incomingVoiceCommand: String?,
  onConsumeVoiceCommand: () -> Unit,
  onSignOut: () -> Unit,
  viewModel: HomeViewModel = viewModel(),
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val tokens = VesperTokens.colors
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
  val coroutineScope = rememberCoroutineScope()
  val listState = rememberLazyListState()
  val clipboardManager = LocalClipboardManager.current

  var showPrivacyCard by remember { mutableStateOf(false) }
  var showAttachmentSheet by remember { mutableStateOf(false) }
  var showVaultAppsSheet by remember { mutableStateOf(false) }
  var showSettingsSheet by remember { mutableStateOf(false) }
  var showPluginHubSheet by remember { mutableStateOf(false) }
  var showPersonalIntelligenceSheet by remember { mutableStateOf(false) }
  var showPersonalizationSheet by remember { mutableStateOf(false) }
  var inspectingSavedMemoryMessage by remember { mutableStateOf<ChatMessage?>(null) }
  var showAdvancedFeaturesSheet by remember { mutableStateOf(false) }
  var showHelpSupportSheet by remember { mutableStateOf(false) }
  var isAccessibilityActive by remember { mutableStateOf(isVesperAccessibilityEnabled(context)) }
  var isNotificationAccessActive by remember {
    mutableStateOf(isNotificationAccessEnabled(context))
  }
  var isBatteryUnrestrictedActive by remember {
    mutableStateOf(isBatteryUnrestricted(context))
  }
  var showVolumeShortcutPopup by remember {
    mutableStateOf(!isAccessibilityActive && !uiState.hasDismissedVolumePopupInSession)
  }
  val snackbarHostState = remember { SnackbarHostState() }
  var inlineRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

  // Instant live status detection in onResume() via AccessibilityManager, Notification, Battery & Call Screening
  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner, context) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        val nowEnabled = isVesperAccessibilityEnabled(context)
        val justEnabled = !isAccessibilityActive && nowEnabled
        isAccessibilityActive = nowEnabled
        isNotificationAccessActive = isNotificationAccessEnabled(context)
        isBatteryUnrestrictedActive = isBatteryUnrestricted(context)
        if (nowEnabled && (justEnabled || showVolumeShortcutPopup)) {
          showVolumeShortcutPopup = false
          coroutineScope.launch {
            snackbarHostState.showSnackbar(
              message = context.getString(R.string.volume_shortcut_active_banner),
              duration = SnackbarDuration.Short,
            )
          }
        }
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(userProfile.accountKey) {
    viewModel.onAccountChanged(userProfile.accountKey)
  }

  val handleSignOut: () -> Unit = {
    viewModel.onSignOutReset()
    onSignOut()
  }

  // Forward voice command transcribed by floating overlay
  LaunchedEffect(incomingVoiceCommand) {
    if (!incomingVoiceCommand.isNullOrBlank()) {
      viewModel.handleIncomingVoiceCommand(incomingVoiceCommand)
      onConsumeVoiceCommand()
    }
  }

  // Trigger BiometricPrompt when a saved-login automation requires verification
  val activity = LocalActivity.current as? FragmentActivity
  LaunchedEffect(uiState.pendingBiometricWorkflow) {
    val pending = uiState.pendingBiometricWorkflow ?: return@LaunchedEffect
    if (activity == null) {
      viewModel.onBiometricWorkflowApproved()
      return@LaunchedEffect
    }
    LocalPasswordVault.authenticateWithBiometrics(
      activity = activity,
      title = "Verify to Auto-Fill ${pending.workflow.targetApp.label}",
      subtitle = "Use fingerprint, face, or device PIN for ${pending.credentialMeta.username}",
      onSuccess = { viewModel.onBiometricWorkflowApproved() },
      onError = { viewModel.dismissBiometricWorkflow() },
    )
  }

  // Real Attachment Launchers (Camera, Photo Picker Gallery, Document)
  val cameraLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
      if (bitmap != null) viewModel.onCameraBitmapCaptured(bitmap)
    }
  val galleryLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) viewModel.onUriPicked(uri, "image/*")
    }
  val documentLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
      if (uri != null) viewModel.onUriPicked(uri, "*/*")
    }
  val securityScanPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) viewModel.scanAttachedFileSafely(uri)
    }

  fun releaseInlineMic() {
    inlineRecognizer?.let { r ->
      runCatching { r.stopListening() }
      runCatching { r.cancel() }
      runCatching { r.destroy() }
    }
    inlineRecognizer = null
    viewModel.setListening(false)
  }

  fun startInlineMicCapture(
    preferOffline: Boolean = true,
    languageOption: VoiceLanguageOption = uiState.voiceLanguage,
  ) {
    releaseInlineMic()
    if (!SpeechRecognizer.isRecognitionAvailable(context)) return
    val recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
    inlineRecognizer = recognizer
    viewModel.setListening(true)
    recognizer.setRecognitionListener(
      object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() {
          runCatching { recognizer.stopListening() }
        }
        override fun onError(error: Int) {
          releaseInlineMic()
          val languageUnavailable =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
              error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
          val offlineFault =
            preferOffline &&
              (languageUnavailable ||
                error == SpeechRecognizer.ERROR_SERVER ||
                error == SpeechRecognizer.ERROR_NETWORK ||
                error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT)
          if (offlineFault) {
            startInlineMicCapture(preferOffline = false, languageOption = languageOption)
          }
        }
        override fun onResults(results: Bundle?) {
          val text =
            results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
          releaseInlineMic()
          if (!text.isNullOrEmpty()) {
            viewModel.markVoiceInputTranscript(text)
            viewModel.handleIncomingVoiceCommand(text)
          }
        }
        override fun onPartialResults(partialResults: Bundle?) {
          val partial =
            partialResults
              ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
              ?.firstOrNull()
              ?.trim()
          if (!partial.isNullOrEmpty()) viewModel.onInputChanged(partial)
        }
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
      },
    )
    val intent =
      Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        VesperVoiceLanguageDetector.applyRecognizerLanguage(this, languageOption)
        if (preferOffline) {
          putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
      }
    runCatching { recognizer.startListening(intent) }.onFailure {
      releaseInlineMic()
      if (preferOffline) {
        startInlineMicCapture(preferOffline = false, languageOption = languageOption)
      }
    }
  }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) startInlineMicCapture()
    }

  DisposableEffect(Unit) {
    onDispose { releaseInlineMic() }
  }

  BackHandler(enabled = drawerState.isOpen) {
    coroutineScope.launch { drawerState.close() }
  }

  LaunchedEffect(showPrivacyCard) {
    if (showPrivacyCard) {
      delay(3000L)
      showPrivacyCard = false
    }
  }

  val streamingMessageLength =
    if (uiState.isGenerating) uiState.messages.lastOrNull()?.text?.length ?: 0 else 0
  LaunchedEffect(uiState.messages.size, uiState.isGenerating, streamingMessageLength / 120) {
    val target = (uiState.messages.size + if (uiState.isGenerating) 1 else 0) - 1
    if (target >= 0) {
      if (uiState.isGenerating && streamingMessageLength > 0) {
        listState.scrollToItem(target)
      } else {
        listState.animateScrollToItem(target)
      }
    }
  }

  ModalNavigationDrawer(
    drawerState = drawerState,
    scrimColor = tokens.canvasBackground.copy(alpha = 0.65f),
    drawerContent = {
      VesperDrawerContent(
        threads = uiState.threads,
        activeThreadId = uiState.activeThreadId,
        onNewChat = {
          viewModel.startNewChat()
          coroutineScope.launch { drawerState.close() }
        },
        onSelectThread = { thread ->
          viewModel.selectThread(thread)
          coroutineScope.launch { drawerState.close() }
        },
        onOpenVaultApps = {
          coroutineScope.launch { drawerState.close() }
          showVaultAppsSheet = true
        },
        onOpenSettings = {
          coroutineScope.launch { drawerState.close() }
          isAccessibilityActive = isVesperAccessibilityEnabled(context)
          showSettingsSheet = true
        },
        onSignOut = {
          coroutineScope.launch {
            drawerState.close()
            handleSignOut()
          }
        },
      )
    },
    modifier = modifier.fillMaxSize(),
  ) {
    Scaffold(
      containerColor = tokens.canvasBackground,
      contentColor = tokens.textPrimary,
      snackbarHost = {
        SnackbarHost(
          hostState = snackbarHostState,
          modifier = Modifier.navigationBarsPadding().padding(bottom = 136.dp),
        ) { data ->
          ObsidianSnackbarPill(message = data.visuals.message)
        }
      },
      topBar = {
        VesperTopBar(
          userProfile = userProfile,
          selectedModel = uiState.selectedModel,
          rateLimitedModels = uiState.rateLimitedModels,
          hydrogenRemainingRequests = uiState.hydrogenRemainingRequests,
          onOpenDrawer = { coroutineScope.launch { drawerState.open() } },
          onSelectModel = viewModel::selectModel,
          onPrivacyClick = { showPrivacyCard = !showPrivacyCard },
          onSignOut = handleSignOut,
        )
      },
    ) { innerPadding ->
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .background(tokens.canvasBackground)
            .drawBehind {
              drawRect(
                brush = Brush.radialGradient(
                  colors = listOf(
                    tokens.accentSilverBlueHalo.copy(alpha = 0.52f),
                    tokens.canvasBackground.copy(alpha = 0.16f),
                    Color.Transparent,
                  ),
                  center = Offset(size.width * 0.52f, size.height * 0.08f),
                  radius = size.maxDimension * 0.82f,
                ),
              )
            }
            .padding(top = innerPadding.calculateTopPadding()),
      ) {
        AnimatedContent(
          targetState = uiState.messages.isNotEmpty() || uiState.isGenerating,
          transitionSpec = {
            (fadeIn(tween(240)) + slideInVertically(initialOffsetY = { it / 16 }))
              .togetherWith(fadeOut(tween(160)))
          },
          label = "vesper_stage_transition",
          modifier = Modifier.fillMaxSize(),
        ) { hasConversation ->
          if (!hasConversation) {
            CenteredGreetingEmptyState(
              userFirstName = userProfile.firstName,
              onPromptSelected = { prompt ->
                viewModel.onInputChanged(prompt)
                viewModel.submitCommand()
              },
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()) {
              LazyColumn(
                state = listState,
                contentPadding =
                  PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 180.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
                modifier = Modifier.fillMaxSize().widthIn(max = 680.dp).testTag("chat_feed"),
              ) {
                items(uiState.messages, key = { it.id }) { msg ->
                  if (msg.isUser) {
                    UserPillBubble(msg)
                  } else {
                    AssistantResponseBlock(
                      message = msg,
                      isCopied = uiState.copiedMessageId == msg.id,
                      isSpeaking = uiState.speakingMessageId == msg.id,
                      onInspectSavedMemories = { inspectingSavedMemoryMessage = msg },
                      onSelectAppFromChooser = { app ->
                        viewModel.onAppChosenFromCard(msg.id, app)
                      },
                      onOpenDeliverable = { deliverable ->
                        if (!BossFileGenerator.openFile(context, deliverable)) {
                          coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                              message = context.getString(R.string.deliverable_open_failed),
                              duration = SnackbarDuration.Short,
                            )
                          }
                        }
                      },
                      onEmailDeliverable = { deliverable ->
                        viewModel.onDeliverableActionTriggered()
                        BossFileGenerator.shareViaEmail(context, deliverable)
                      },
                      onWhatsAppDeliverable = { deliverable ->
                        viewModel.onDeliverableActionTriggered()
                        BossFileGenerator.shareViaWhatsApp(context, deliverable)
                      },
                      onCopy = {
                        clipboardManager.setText(AnnotatedString(msg.text))
                        viewModel.markMessageCopied(msg.id)
                      },
                      onCopyHash = { hash ->
                        clipboardManager.setText(AnnotatedString(hash))
                        coroutineScope.launch {
                          snackbarHostState.showSnackbar(
                            message = "SHA-256 copied to clipboard",
                            duration = SnackbarDuration.Short,
                          )
                        }
                      },
                      onLaunchSafeFileScan = {
                        securityScanPickerLauncher.launch(arrayOf("*/*"))
                      },
                      onSpeak = { viewModel.toggleSpeakMessage(msg.id) },
                      onShowSnackbar = { snackMessage ->
                        coroutineScope.launch {
                          snackbarHostState.showSnackbar(
                            message = snackMessage,
                            duration = SnackbarDuration.Short,
                          )
                        }
                      },
                    )
                  }
                }
                if (uiState.isGenerating) {
                  item(key = "synthesizing_indicator") {
                    val beast = uiState.beastProgress
                    if (beast != null) {
                      BeastResearchProgressCard(
                        progress = beast,
                        remainingQuota = uiState.hydrogenRemainingRequests,
                        isFasterMode = uiState.isFasterHydrogenMode,
                      )
                    } else {
                      LiveSynthesisIndicator(
                        isAssembling = uiState.isAssemblingResponse,
                      )
                    }
                  }
                }
              }
            }
          }
        }

        PrivacyFloatingBanner(
          visible = showPrivacyCard,
          onDismiss = { showPrivacyCard = false },
          modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp),
        )

        // Top Slide-Down Hyper Mode Notification Banner
        HyperModeTopBanner(
          visible = uiState.showHyperBanner,
          onTryNow = {
            viewModel.dismissHyperBannerForNow()
            isAccessibilityActive = isVesperAccessibilityEnabled(context)
            isNotificationAccessActive = isNotificationAccessEnabled(context)
            isBatteryUnrestrictedActive = isBatteryUnrestricted(context)
            showAdvancedFeaturesSheet = true
          },
          onLater = {
            viewModel.dismissHyperBannerForever()
            coroutineScope.launch {
              snackbarHostState.showSnackbar(
                message = context.getString(R.string.hyper_banner_later_hint),
                duration = SnackbarDuration.Long,
              )
            }
          },
          modifier =
            Modifier
              .align(Alignment.TopCenter)
              .padding(top = if (showPrivacyCard) 54.dp else 8.dp),
        )

        // Phase 5: Minimalist Live Automation Progress Pill
        AutomationProgressPill(
          progress = uiState.automationProgress,
          onDismiss = { VesperAutomationEngine.dismissProgress() },
          modifier =
            Modifier
              .align(Alignment.TopCenter)
              .padding(
                top =
                  when {
                    uiState.showHyperBanner -> 124.dp
                    showPrivacyCard -> 54.dp
                    else -> 8.dp
                  },
              ),
        )

        Box(
          contentAlignment = Alignment.BottomCenter,
          modifier =
            Modifier
              .align(Alignment.BottomCenter)
              .fillMaxWidth()
              .background(
                Brush.verticalGradient(
                  listOf(
                    Color.Transparent,
                    tokens.canvasBackground.copy(alpha = 0.9f),
                    tokens.canvasBackground,
                  ),
                ),
              ),
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
          ) {
            AnimatedVisibility(
              visible = uiState.selectedModel == FreeAiModel.BEAST_MODE,
              enter = fadeIn() + expandVertically(),
              exit = fadeOut() + shrinkVertically(),
            ) {
              DeepResearchModeControlBar(
                remainingQuota = uiState.hydrogenRemainingRequests,
                isFasterMode = uiState.isFasterHydrogenMode,
                onToggleFasterMode = viewModel::toggleFasterHydrogenMode,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
              )
            }

            FloatingInputCapsule(
              inputText = uiState.inputText,
              pendingAttachment = uiState.pendingAttachment,
              isListening = uiState.isListening,
              onInputChanged = viewModel::onInputChanged,
              onOpenAttachments = { showAttachmentSheet = true },
              onClearAttachment = viewModel::clearAttachment,
              onToggleListening = {
                if (uiState.isListening) {
                  releaseInlineMic()
                } else {
                  val granted =
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                      PackageManager.PERMISSION_GRANTED
                  if (granted) startInlineMicCapture()
                  else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
              },
              onSend = { viewModel.submitCommand() },
            )
          }
        }
      }
    }
  }

  if (showAttachmentSheet) {
    AttachmentPickerSheet(
      onDismiss = { showAttachmentSheet = false },
      onCameraClick = { cameraLauncher.launch() },
      onGalleryClick = {
        galleryLauncher.launch(
          PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
      },
      onDocumentClick = { documentLauncher.launch("*/*") },
      onSecurityScanClick = { securityScanPickerLauncher.launch(arrayOf("*/*")) },
    )
  }

  if (showVaultAppsSheet) {
    VaultHubBottomSheet(
      apps = uiState.installedApps,
      disabledPackages = uiState.disabledPackages,
      isLoadingApps = uiState.isLoadingApps,
      credentials = uiState.vaultCredentials,
      biometricLockEnabled = uiState.biometricLockEnabled,
      onLoadApps = viewModel::loadInstalledAppsForVault,
      onToggleApp = viewModel::toggleAppVaultPermission,
      onSaveCredential = viewModel::saveVaultCredential,
      onDeleteCredential = viewModel::deleteVaultCredential,
      onReadPasswordTemp = viewModel::readVaultPasswordTemp,
      onToggleBiometricLock = viewModel::toggleBiometricLock,
      onDismiss = { showVaultAppsSheet = false },
    )
  }

  uiState.pendingSaveOnceWorkflow?.let { pendingWorkflow ->
    SaveOnceCredentialSheet(
      appLabel = pendingWorkflow.targetApp.label,
      initialUsername = pendingWorkflow.accountIdentifier.orEmpty(),
      onSaveAndContinue = viewModel::onSaveOnceConfirmed,
      onDismiss = viewModel::dismissSaveOnce,
    )
  }

  if (showSettingsSheet) {
    SettingsBottomSheet(
      isAccessibilityShortcutActive = isAccessibilityActive,
      personalIntelligenceEnabled = uiState.personalIntelligencePrefs.enabled,
      savedMemoriesCount = uiState.personalIntelligencePrefs.memories.size,
      hyperModeEnabled = uiState.hyperModePrefs.hyperModeEnabled,
      onOpenPersonalIntelligence = { showPersonalIntelligenceSheet = true },
      onOpenPersonalization = { showPersonalizationSheet = true },
      onOpenPluginHub = { showPluginHubSheet = true },
      onOpenAdvancedFeatures = {
        isAccessibilityActive = isVesperAccessibilityEnabled(context)
        isNotificationAccessActive = isNotificationAccessEnabled(context)
        isBatteryUnrestrictedActive = isBatteryUnrestricted(context)
        showAdvancedFeaturesSheet = true
      },
      onOpenVolumeShortcutPopup = { showVolumeShortcutPopup = true },
      onOpenVaultApps = { showVaultAppsSheet = true },
      onOpenHelpSupport = { showHelpSupportSheet = true },
      onDismiss = { showSettingsSheet = false },
    )
  }

  if (showPluginHubSheet) {
    PluginHubSheet(
      onDismiss = { showPluginHubSheet = false },
    )
  }

  if (showHelpSupportSheet) {
    HelpSupportSheet(
      onDismiss = { showHelpSupportSheet = false },
    )
  }

  if (showPersonalizationSheet) {
    PersonalizationSheet(
      prefs = uiState.personalizationPrefs,
      onUpdate = viewModel::updatePersonalization,
      onDismiss = { showPersonalizationSheet = false },
    )
  }

  if (showPersonalIntelligenceSheet) {
    PersonalIntelligenceSheet(
      prefs = uiState.personalIntelligencePrefs,
      onToggleEnabled = viewModel::togglePersonalIntelligence,
      onTogglePastChatHistory = viewModel::toggleUsePastChatHistory,
      onToggleGmailAndFiles = viewModel::toggleUseGmailAndFilesContext,
      onAddCustomFact = viewModel::addCustomMemoryFact,
      onDeleteFact = viewModel::deleteMemoryFact,
      onClearAllMemories = viewModel::clearAllMemories,
      onDismiss = { showPersonalIntelligenceSheet = false },
    )
  }

  inspectingSavedMemoryMessage?.let { savedMsg ->
    if (savedMsg.savedMemoryFacts.isNotEmpty()) {
      SavedMemoryQuickSheet(
        facts = savedMsg.savedMemoryFacts,
        onUndoAll = {
          viewModel.undoSavedMemoriesForMessage(savedMsg.id)
          inspectingSavedMemoryMessage = null
        },
        onManageAll = {
          inspectingSavedMemoryMessage = null
          showPersonalIntelligenceSheet = true
        },
        onDismiss = { inspectingSavedMemoryMessage = null },
      )
    }
  }

  if (showAdvancedFeaturesSheet) {
    AdvancedFeaturesSheet(
      hyperModeEnabled = uiState.hyperModePrefs.hyperModeEnabled,
      isAccessibilityActive = isAccessibilityActive,
      isNotificationAccessActive = isNotificationAccessActive,
      isBatteryUnrestrictedActive = isBatteryUnrestrictedActive,
      isAppFileBridgeActive = uiState.hyperModePrefs.appFileBridgeEnabled,
      virusTotalKey = uiState.freeAiKeys.virusTotalKey,
      onToggleHyperMode = viewModel::toggleHyperMode,
      onEnableAppFileBridge = viewModel::enableAppFileBridge,
      onSaveVirusTotalKey = viewModel::saveVirusTotalKey,
      onRunPhoneSecurityAudit = {
        viewModel.submitCommand(overrideText = "Do a full security scan of my phone")
      },
      onDismiss = { showAdvancedFeaturesSheet = false },
    )
  }

  if (showVolumeShortcutPopup) {
    VolumeShortcutPopup(
      onOpenDirectSetting = {
        showVolumeShortcutPopup = false
        viewModel.dismissVolumePopupForSession()
      },
      onDismissForSession = {
        showVolumeShortcutPopup = false
        viewModel.dismissVolumePopupForSession()
      },
    )
  }
}

@Composable
private fun VesperTopBar(
  userProfile: UserProfile,
  selectedModel: FreeAiModel,
  rateLimitedModels: Set<FreeAiModel> = emptySet(),
  hydrogenRemainingRequests: Int = 20,
  onOpenDrawer: () -> Unit,
  onSelectModel: (FreeAiModel) -> Unit,
  onPrivacyClick: () -> Unit,
  onSignOut: () -> Unit,
) {
  val tokens = VesperTokens.colors
  var modelMenuExpanded by remember { mutableStateOf(false) }
  var avatarMenuExpanded by remember { mutableStateOf(false) }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier =
      Modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(horizontal = 2.dp),
  ) {
    IconButton(
      onClick = onOpenDrawer,
      modifier = Modifier.size(48.dp).testTag("menu_button"),
    ) {
      Canvas(modifier = Modifier.size(20.dp)) {
        val stroke = 1.75.dp.toPx()
        drawLine(
          color = tokens.textPrimary,
          start = Offset(0f, size.height * 0.34f),
          end = Offset(size.width, size.height * 0.34f),
          strokeWidth = stroke,
          cap = StrokeCap.Round,
        )
        drawLine(
          color = tokens.textPrimary,
          start = Offset(0f, size.height * 0.66f),
          end = Offset(size.width * 0.72f, size.height * 0.66f),
          strokeWidth = stroke,
          cap = StrokeCap.Round,
        )
      }
    }

    // Center: Free Multi-LLM Selector Pill
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.weight(1f),
    ) {
      val isBeast = selectedModel == FreeAiModel.BEAST_MODE
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier =
          Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .background(tokens.elevatedSurface)
            .hairlineBorder(CircleShape, if (isBeast) tokens.focusedBorder else tokens.hairlineBorder)
            .clickable(role = Role.Button) { modelMenuExpanded = true }
            .padding(horizontal = 9.dp, vertical = 6.dp)
            .testTag("model_selector_pill"),
      ) {
        Box(
          modifier =
            Modifier
              .size(5.dp)
              .clip(CircleShape)
              .background(if (isBeast) tokens.accentSilverBlue else tokens.statusGreen),
        )
        Text(
          text = if (isBeast) "⚡ ${selectedModel.pillLabel} ($hydrogenRemainingRequests/20)" else selectedModel.pillLabel,
          style =
            if (isBeast) {
              MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp, letterSpacing = (-0.2).sp)
            } else {
              MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp)
            },
          color = tokens.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
        )
        Icon(
          imageVector = Icons.Outlined.KeyboardArrowDown,
          contentDescription = stringResource(R.string.cd_select_ai_model),
          tint = tokens.textSecondary,
          modifier = Modifier.size(14.dp),
        )
      }

      DropdownMenu(
        expanded = modelMenuExpanded,
        onDismissRequest = { modelMenuExpanded = false },
        offset = DpOffset((-64).dp, 8.dp),
        containerColor = tokens.elevatedSurface,
        shape = RoundedCornerShape(18.dp),
        modifier =
          Modifier
            .widthIn(min = 280.dp, max = 336.dp)
            .hairlineBorder(RoundedCornerShape(18.dp), tokens.capsuleBorder),
      ) {
        FreeAiModel.entries.forEach { model ->
          val active = model == selectedModel
          val isRateLimited = rateLimitedModels.contains(model)
          val isBeastModel = model == FreeAiModel.BEAST_MODE

          DropdownMenuItem(
            onClick = {
              if (!isRateLimited) {
                onSelectModel(model)
                modelMenuExpanded = false
              }
            },
            enabled = !isRateLimited,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            modifier = Modifier.testTag("model_option_${model.name.lowercase()}"),
            text = {
              Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text(
                    text = model.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = when {
                      isRateLimited -> tokens.textSecondary.copy(alpha = 0.45f)
                      active -> tokens.accentSilverBlue
                      else -> tokens.textPrimary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                  )
                  if (isRateLimited) {
                    Text(
                      text = "Limit Reached",
                      style = MaterialTheme.typography.labelSmall,
                      color = tokens.errorText,
                      maxLines = 1,
                      softWrap = false,
                      modifier =
                        Modifier
                          .clip(CircleShape)
                          .background(tokens.errorSurface)
                          .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                  } else if (isBeastModel) {
                    Text(
                      text = if (hydrogenRemainingRequests > 0) "⚡ $hydrogenRemainingRequests/20" else "⚡ 0/20 Limit",
                      style = MaterialTheme.typography.labelSmall,
                      color = if (hydrogenRemainingRequests > 0) tokens.accentSilverBlue else tokens.errorText,
                      maxLines = 1,
                      softWrap = false,
                      modifier =
                        Modifier
                          .clip(CircleShape)
                          .background(if (hydrogenRemainingRequests > 0) tokens.userBubble else tokens.errorSurface)
                          .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                  }
                }
                Text(
                  text = model.subtitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = if (isRateLimited) tokens.textSecondary.copy(alpha = 0.35f) else tokens.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            },
            trailingIcon = {
              if (active) {
                Icon(
                  imageVector = Icons.Rounded.Check,
                  contentDescription = null,
                  tint = tokens.accentSilverBlue,
                  modifier = Modifier.size(16.dp),
                )
              }
            },
          )
        }
      }
    }

    Row(
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(
        onClick = onPrivacyClick,
        modifier = Modifier.size(48.dp).testTag("privacy_shield_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Shield,
          contentDescription = stringResource(R.string.cd_privacy_sandbox_status),
          tint = tokens.textSecondary,
          modifier = Modifier.size(20.dp),
        )
      }

      Box {
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier
              .size(48.dp)
              .clip(CircleShape)
              .clickable(role = Role.Button) { avatarMenuExpanded = true }
              .testTag("user_avatar_button"),
        ) {
          UserProfileAvatar(userProfile.firstName, userProfile.profilePictureUri)
        }

        DropdownMenu(
          expanded = avatarMenuExpanded,
          onDismissRequest = { avatarMenuExpanded = false },
          containerColor = tokens.elevatedSurface,
          shape = RoundedCornerShape(16.dp),
          modifier =
            Modifier
              .width(210.dp)
              .hairlineBorder(RoundedCornerShape(16.dp), tokens.capsuleBorder),
        ) {
          DropdownMenuItem(
            onClick = {},
            enabled = false,
            text = {
              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = userProfile.firstName,
                  style = MaterialTheme.typography.bodyMedium,
                  color = tokens.textPrimary,
                )
                Text(
                  text = userProfile.email ?: "Guest Session",
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            },
          )
          HorizontalDivider(color = tokens.hairlineBorder)
          DropdownMenuItem(
            onClick = {
              avatarMenuExpanded = false
              onSignOut()
            },
            leadingIcon = {
              Icon(
                imageVector = Icons.AutoMirrored.Outlined.Logout,
                contentDescription = null,
                tint = tokens.textSecondary,
                modifier = Modifier.size(18.dp),
              )
            },
            text = {
              Text(
                text = stringResource(R.string.drawer_sign_out),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textPrimary,
              )
            },
          )
        }
      }
    }
  }
}

@Composable
private fun UserProfileAvatar(firstName: String, photoUri: String?) {
  val tokens = VesperTokens.colors
  val initial = firstName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "V"
  Box(
    contentAlignment = Alignment.Center,
    modifier =
      Modifier
        .size(32.dp)
        .clip(CircleShape)
        .background(tokens.userBubble)
        .hairlineBorder(CircleShape, tokens.capsuleBorder),
  ) {
    if (!photoUri.isNullOrBlank()) {
      SubcomposeAsyncImage(
        model = photoUri,
        contentDescription = stringResource(R.string.cd_user_avatar),
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().clip(CircleShape),
        loading = {
          Text(text = initial, style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
        },
        error = {
          Text(text = initial, style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
        },
      )
    } else {
      Text(text = initial, style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
    }
  }
}

@Composable
private fun CenteredGreetingEmptyState(
  userFirstName: String,
  onPromptSelected: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VesperTokens.colors
  var visible by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) { visible = true }

  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier.padding(horizontal = 22.dp, vertical = 18.dp).padding(bottom = 76.dp),
  ) {
    AnimatedVisibility(
      visible = visible,
      enter = fadeIn(tween(450, easing = FastOutSlowInEasing)) +
        slideInVertically(initialOffsetY = { it / 18 }, animationSpec = tween(450)),
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(58.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
              Brush.linearGradient(
                listOf(tokens.accentSilverBlue.copy(alpha = 0.22f), tokens.elevatedSurface),
              ),
            )
            .hairlineBorder(RoundedCornerShape(20.dp), tokens.focusedBorder),
        ) {
          Icon(
            imageVector = Icons.Outlined.Psychology,
            contentDescription = null,
            tint = tokens.accentSilverBlue,
            modifier = Modifier.size(29.dp),
          )
        }

        Text(
          text = "YOUR PERSONAL AI WORKSPACE",
          style = MaterialTheme.typography.labelSmall,
          color = tokens.accentSilverBlue,
          modifier = Modifier.padding(top = 17.dp),
        )
        Text(
          text = stringResource(R.string.empty_greeting_prefix, userFirstName),
          style = MaterialTheme.typography.displaySmall,
          color = tokens.textPrimary,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(top = 7.dp).testTag("empty_greeting"),
        )
        Text(
          text = "Think, create, learn and get things done.",
          style = MaterialTheme.typography.bodyMedium,
          color = tokens.textSecondary,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(top = 7.dp, bottom = 22.dp).testTag("empty_subtitle"),
        )

        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          QuickPromptCard(
            title = "Explain a topic",
            subtitle = "Learn it step by step",
            icon = Icons.Outlined.Psychology,
            modifier = Modifier.weight(1f),
            onClick = { onPromptSelected("Teach me a difficult topic step by step. Start with a simple explanation, use an example, then give me a short quiz.") },
          )
          QuickPromptCard(
            title = "Research deeply",
            subtitle = "Explore ideas and facts",
            icon = Icons.Outlined.Language,
            modifier = Modifier.weight(1f),
            onClick = { onPromptSelected("Give me a deep research overview of an interesting topic. Compare the main perspectives, explain the evidence, and summarize what is still uncertain.") },
          )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          QuickPromptCard(
            title = "Make a plan",
            subtitle = "Turn a goal into steps",
            icon = Icons.Outlined.Bolt,
            modifier = Modifier.weight(1f),
            onClick = { onPromptSelected("Help me turn my current goals into a realistic step-by-step plan, with priorities and a simple timeline.") },
          )
          QuickPromptCard(
            title = "Write something",
            subtitle = "Draft, refine or create",
            icon = Icons.Outlined.Description,
            modifier = Modifier.weight(1f),
            onClick = { onPromptSelected("Help me draft a clear, polished piece of writing. First ask what I am writing and who it is for.") },
          )
        }

        Text(
          text = "Or ask Vesper anything below",
          style = MaterialTheme.typography.labelMedium,
          color = tokens.textMuted,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(top = 19.dp),
        )
      }
    }
  }
}

@Composable
private fun QuickPromptCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val tokens = VesperTokens.colors
  val shape = RoundedCornerShape(17.dp)
  Column(
    verticalArrangement = Arrangement.spacedBy(7.dp),
    modifier = modifier
      .clip(shape)
      .background(tokens.elevatedSurface)
      .hairlineBorder(shape, tokens.hairlineBorder)
      .clickable(role = Role.Button, onClick = onClick)
      .padding(horizontal = 13.dp, vertical = 13.dp)
      .heightIn(min = 94.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = tokens.accentSilverBlue,
      modifier = Modifier.size(19.dp),
    )
    Text(
      text = title,
      style = MaterialTheme.typography.labelLarge,
      color = tokens.textPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodySmall,
      color = tokens.textSecondary,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun UserPillBubble(message: ChatMessage) {
  val tokens = VesperTokens.colors
  val shape = RoundedCornerShape(20.dp)
  Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.fillMaxWidth()) {
    Column(
      horizontalAlignment = Alignment.End,
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier =
        Modifier
          .widthIn(max = 310.dp)
          .clip(shape)
          .background(
            Brush.linearGradient(
              listOf(
                tokens.userBubble.copy(alpha = 0.98f),
                tokens.elevatedSurface.copy(alpha = 0.98f),
              ),
            ),
          )
          .hairlineBorder(shape, tokens.capsuleBorder)
          .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
      if (message.attachmentLabel != null) {
        Text(
          text = message.attachmentLabel.uppercase(),
          style = MaterialTheme.typography.labelSmall,
          color = tokens.accentSilverBlue,
        )
      }
      Text(text = message.text, style = MaterialTheme.typography.bodyLarge, color = tokens.textPrimary)
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantResponseBlock(
  message: ChatMessage,
  isCopied: Boolean,
  isSpeaking: Boolean,
  onInspectSavedMemories: () -> Unit,
  onSelectAppFromChooser: (InstalledAppInfo) -> Unit,
  onOpenDeliverable: (GeneratedDeliverable) -> Unit,
  onEmailDeliverable: (GeneratedDeliverable) -> Unit,
  onWhatsAppDeliverable: (GeneratedDeliverable) -> Unit,
  onCopy: () -> Unit,
  onCopyHash: (String) -> Unit,
  onLaunchSafeFileScan: () -> Unit,
  onSpeak: () -> Unit,
  onShowSnackbar: (String) -> Unit,
) {
  val context = LocalContext.current
  val tokens = VesperTokens.colors
  val tagLabel =
    when (message.category ?: ResponseCategory.LOCAL_ACTION) {
      ResponseCategory.LOCAL_ACTION -> stringResource(R.string.tag_local_action)
      ResponseCategory.RESEARCH -> stringResource(R.string.tag_research)
      ResponseCategory.BEAST_RESEARCH -> stringResource(R.string.tag_beast_research)
      ResponseCategory.SECURITY_SHIELD -> stringResource(R.string.tag_security_shield)
    }
  val dotColor =
    when (message.category) {
      ResponseCategory.LOCAL_ACTION -> tokens.statusGreen
      ResponseCategory.SECURITY_SHIELD -> Color(0xFFF59E0B)
      else -> tokens.accentSilverBlue
    }

  Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(25.dp)
          .clip(RoundedCornerShape(9.dp))
          .background(tokens.accentSilverBlueHalo.copy(alpha = 0.55f))
          .hairlineBorder(RoundedCornerShape(9.dp), tokens.hairlineBorder),
      ) {
        Icon(
          imageVector = Icons.Outlined.Psychology,
          contentDescription = null,
          tint = tokens.accentSilverBlue,
          modifier = Modifier.size(15.dp),
        )
      }
      Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(dotColor))
      Text(text = tagLabel, style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
    }

    if (message.savedMemoryFacts.isNotEmpty()) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
          Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .background(tokens.elevatedSurface)
            .hairlineBorder(CircleShape, tokens.capsuleBorder)
            .clickable(role = Role.Button, onClick = onInspectSavedMemories)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("saved_to_personal_intelligence_pill_${message.id}"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Psychology,
          contentDescription = null,
          tint = tokens.accentSilverBlue,
          modifier = Modifier.size(15.dp),
        )
        Text(
          text = stringResource(R.string.personal_intel_saved_pill),
          style = MaterialTheme.typography.labelMedium,
          color = tokens.accentSilverBlue,
        )
      }
    }

    StylishMarkdownText(
      text = message.text,
      baseStyle = MaterialTheme.typography.bodyLarge,
      baseColor = tokens.textPrimary,
      modifier = Modifier.testTag("assistant_markdown_body_${message.id}"),
    )

    VisualExplanationSection(
      message = message,
      onShowSnackbar = onShowSnackbar,
    )

    if (message.citations.isNotEmpty()) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "Sources & References",
          style = MaterialTheme.typography.labelMedium,
          color = tokens.textSecondary,
        )
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          message.citations.forEach { citation ->
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = tokens.elevatedSurface,
              modifier =
                Modifier
                  .hairlineBorder(RoundedCornerShape(8.dp), tokens.capsuleBorder)
                  .clickable(role = Role.Button) {
                    runCatching {
                      val intent =
                        android.content.Intent(
                          android.content.Intent.ACTION_VIEW,
                          android.net.Uri.parse(citation.url),
                        )
                      context.startActivity(intent)
                    }
                  }
                  .padding(horizontal = 10.dp, vertical = 6.dp)
                  .testTag("citation_chip_${citation.url.hashCode()}"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Language,
                  contentDescription = null,
                  tint = tokens.accentSilverBlue,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = citation.title.ifBlank { citation.url },
                  style = MaterialTheme.typography.labelSmall,
                  color = tokens.accentSilverBlue,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }

    // Vesper Security Shield: Link & Phishing Verdict Card
    message.linkVerdict?.let { verdict ->
      LinkSecurityVerdictCard(verdict = verdict)
    }

    // Vesper Security Shield: Client-Side SHA-256 + VirusTotal File Threat Report Card
    message.fileThreatReport?.let { threatReport ->
      FileThreatReportCard(
        report = threatReport,
        onCopyHash = onCopyHash,
      )
    }

    // 1-Click Phone Security & Hijack Audit Card (4 steps + honest security note)
    message.phoneSecurityAudit?.let { auditReport ->
      PhoneSecurityAuditCard(
        report = auditReport,
        onOpenAccessibilitySettings = {
          runCatching { context.startActivity(PhoneSecurityAuditEngine.openAccessibilitySettingsIntent()) }
        },
        onOpenNotificationSettings = {
          runCatching { context.startActivity(PhoneSecurityAuditEngine.openNotificationAccessSettingsIntent()) }
        },
        onOpenSecuritySettings = {
          runCatching { context.startActivity(PhoneSecurityAuditEngine.openSecuritySettingsIntent()) }
        },
        onSelectApkForScan = onLaunchSafeFileScan,
        onDialCallForwardingCheck = {
          runCatching { context.startActivity(PhoneSecurityAuditEngine.dialCallForwardingCheckIntent()) }
        },
        onOpenGoogleDevices = {
          runCatching { context.startActivity(PhoneSecurityAuditEngine.openGoogleAccountDevicesIntent()) }
        },
      )
    }

    // Instant WhatsApp/Telegram/SMS APK Scam Protection safe upload button
    if (message.offerApkHashScan) {
      ApkHashScanPromptButton(onClick = onLaunchSafeFileScan)
    }

    // Ready-to-Send Boss Deliverable Card (.pptx / .xlsx)
    message.deliverable?.let { deliverable ->
      DeliverableActionCard(
        deliverable = deliverable,
        onOpen = { onOpenDeliverable(deliverable) },
        onEmail = { onEmailDeliverable(deliverable) },
        onWhatsApp = { onWhatsAppDeliverable(deliverable) },
      )
    }

    // Phase 2 Step C: Inline Minimalist Multi-App Chooser Card
    message.appChooser?.let { chooser ->
      if (chooser.chosenPackageName == null) {
        InlineAppChooserCard(
          candidates = chooser.candidates,
          onSelectApp = onSelectAppFromChooser,
        )
      }
    }

    // Phase 4: Model Attribution Tags at the bottom
    if (message.attributionTags.isNotEmpty()) {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        message.attributionTags.forEach { tag ->
          Box(
            modifier =
              Modifier
                .clip(CircleShape)
                .background(tokens.elevatedSurface)
                .hairlineBorder(CircleShape, tokens.hairlineBorder)
                .padding(horizontal = 10.dp, vertical = 4.dp),
          ) {
            Text(
              text = tag,
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textSecondary,
            )
          }
        }
      }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
      SubtleIconAction(
        icon = if (isCopied) Icons.Rounded.Check else Icons.Outlined.ContentCopy,
        contentDescription = stringResource(R.string.cd_copy_response),
        active = isCopied,
        onClick = onCopy,
      )
      SubtleIconAction(
        icon = Icons.AutoMirrored.Outlined.VolumeUp,
        contentDescription = stringResource(R.string.cd_speak_response),
        active = isSpeaking,
        onClick = onSpeak,
      )
      AnimatedVisibility(visible = isSpeaking) {
        Text(
          text = stringResource(R.string.speaking_response),
          style = MaterialTheme.typography.bodySmall,
          color = tokens.accentSilverBlue,
          modifier = Modifier.padding(start = 4.dp),
        )
      }
    }

    // Collapsible Raw Perspectives Drawer (4 tabs)
    message.rawPerspectives?.let { perspectives ->
      RawPerspectivesDrawer(perspectives = perspectives)
    }

    // Automatic Medical Safety Notice only for actual medical/health questions
    if (message.isMedicalSafetyRequired) {
      MedicalSafetyNoticeBox()
    }

    // General AI Accuracy Footer on every AI response bubble (11sp muted gray)
    Text(
      text = stringResource(R.string.ai_accuracy_disclaimer),
      style =
        MaterialTheme.typography.bodySmall.copy(
          fontSize = 11.sp,
          lineHeight = 15.sp,
        ),
      color = tokens.textMuted,
      modifier = Modifier.padding(top = 2.dp).testTag("ai_accuracy_footer"),
    )
  }
}

@Composable
private fun MedicalSafetyNoticeBox() {
  val tokens = VesperTokens.colors
  val noticeShape = RoundedCornerShape(14.dp)
  val amberHighlight = Color(0xFFF59E0B)
  val blueHighlight = Color(0xFF3B82F6)

  Box(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(noticeShape)
        .background(
          Brush.horizontalGradient(
            colors =
              listOf(
                amberHighlight.copy(alpha = 0.14f),
                blueHighlight.copy(alpha = 0.12f),
              ),
          ),
        )
        .hairlineBorder(
          shape = noticeShape,
          color = amberHighlight.copy(alpha = 0.45f),
        )
        .padding(horizontal = 14.dp, vertical = 10.dp)
        .testTag("medical_safety_notice_box"),
  ) {
    Text(
      text = stringResource(R.string.medical_safety_notice),
      style = MaterialTheme.typography.bodySmall,
      color = tokens.textPrimary,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RawPerspectivesDrawer(perspectives: BeastPerspectives) {
  val tokens = VesperTokens.colors
  var expanded by remember { mutableStateOf(false) }
  var selectedTab by remember { mutableIntStateOf(0) }

  val tabLabels =
    listOf(
      stringResource(R.string.beast_step_overview),
      stringResource(R.string.beast_step_live_web),
      stringResource(R.string.beast_step_deep_logic),
      stringResource(R.string.beast_step_critique),
    )
  val tabContents =
    listOf(
      perspectives.overview,
      perspectives.liveWeb,
      perspectives.deepLogic,
      perspectives.critique,
    )

  Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier =
        Modifier
          .minimumInteractiveComponentSize()
          .clip(CircleShape)
          .background(tokens.elevatedSurface)
          .hairlineBorder(CircleShape, if (expanded) tokens.focusedBorder else tokens.hairlineBorder)
          .clickable(role = Role.Button) { expanded = !expanded }
          .padding(horizontal = 14.dp, vertical = 9.dp)
          .testTag("toggle_raw_perspectives"),
    ) {
      Text(
        text =
          if (expanded) stringResource(R.string.beast_hide_raw_perspectives)
          else stringResource(R.string.beast_view_raw_perspectives),
        style = MaterialTheme.typography.labelMedium,
        color = if (expanded) tokens.accentSilverBlue else tokens.textSecondary,
      )
    }

    AnimatedVisibility(visible = expanded) {
      val cardShape = RoundedCornerShape(16.dp)
      Surface(
        color = tokens.elevatedSurface,
        shape = cardShape,
        modifier =
          Modifier
            .fillMaxWidth()
            .hairlineBorder(cardShape, tokens.capsuleBorder)
            .testTag("raw_perspectives_drawer"),
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.fillMaxWidth().padding(14.dp),
        ) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            tabLabels.forEachIndexed { index, label ->
              val active = index == selectedTab
              Box(
                modifier =
                  Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(if (active) tokens.userBubble else Color.Transparent)
                    .hairlineBorder(
                      CircleShape,
                      if (active) tokens.focusedBorder else tokens.hairlineBorder,
                    )
                    .clickable(role = Role.Tab) { selectedTab = index }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("raw_perspective_tab_$index"),
              ) {
                Text(
                  text = label,
                  style = MaterialTheme.typography.labelSmall,
                  color = if (active) tokens.accentSilverBlue else tokens.textSecondary,
                )
              }
            }
          }

          HorizontalDivider(color = tokens.hairlineBorder)

          StylishMarkdownText(
            text = tabContents.getOrElse(selectedTab) { "" },
            baseStyle = MaterialTheme.typography.bodyMedium,
            baseColor = tokens.textPrimary,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InlineAppChooserCard(
  candidates: List<InstalledAppInfo>,
  onSelectApp: (InstalledAppInfo) -> Unit,
) {
  val tokens = VesperTokens.colors
  val cardShape = RoundedCornerShape(18.dp)

  Surface(
    color = tokens.elevatedSurface,
    shape = cardShape,
    modifier =
      Modifier
        .fillMaxWidth()
        .hairlineBorder(cardShape, tokens.capsuleBorder)
        .testTag("inline_app_chooser_card"),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.padding(16.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = stringResource(R.string.chooser_card_title),
          style = MaterialTheme.typography.bodyMedium,
          color = tokens.textPrimary,
        )
        Text(
          text = stringResource(R.string.chooser_card_subtitle),
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textSecondary,
        )
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        candidates.forEach { app ->
          val chipShape = RoundedCornerShape(14.dp)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .clip(chipShape)
                .background(tokens.userBubble)
                .hairlineBorder(chipShape, tokens.hairlineBorder)
                .clickable(role = Role.Button) { onSelectApp(app) }
                .padding(horizontal = 12.dp, vertical = 8.dp),
          ) {
            if (app.icon != null) {
              Image(
                bitmap = app.icon,
                contentDescription = app.label,
                modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)),
              )
            }
            Text(
              text = app.label,
              style = MaterialTheme.typography.labelMedium,
              color = tokens.textPrimary,
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SubtleIconAction(
  icon: ImageVector,
  contentDescription: String,
  active: Boolean,
  onClick: () -> Unit,
) {
  val tokens = VesperTokens.colors
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val alpha by
    animateFloatAsState(
      targetValue = if (active || pressed) 0.96f else 0.42f,
      animationSpec = tween(140),
      label = "action_alpha",
    )
  Box(
    contentAlignment = Alignment.Center,
    modifier =
      Modifier
        .size(48.dp)
        .clip(CircleShape)
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          role = Role.Button,
          onClick = onClick,
        ),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDescription,
      tint = if (active) tokens.accentSilverBlue else tokens.textPrimary,
      modifier = Modifier.size(16.dp).alpha(alpha),
    )
  }
}

private val FUNNY_SEARCH_STATUS_WORDS =
  listOf(
    "Cooking…",
    "Hacking…",
    "Illuminating…",
    "Frying…",
    "Brewing neural espresso…",
    "Foraging live sources…",
  )

private val FUNNY_BEAST_STATUS_WORDS =
  listOf(
    "Cooking 4-angle intel…",
    "Hacking parallel feeds…",
    "Illuminating blind spots…",
    "Frying cross-checks…",
  )

private val SERIOUS_ASSEMBLING_WORDS =
  listOf(
    "Assembling response…",
    "Synthesizing verified findings…",
    "Structuring final output…",
  )

@Composable
private fun ThreeDotOrbitIndicator(
  modifier: Modifier = Modifier,
  color: Color = VesperTokens.colors.accentSilverBlue,
) {
  val transition = rememberInfiniteTransition(label = "three_dot_orbit")
  val rotationDeg by
    transition.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec = infiniteRepeatable(tween(durationMillis = 1050, easing = LinearEasing)),
      label = "orbit_rotation",
    )

  Canvas(modifier = modifier.size(18.dp)) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val orbitRadius = size.minDimension * 0.34f
    val baseDotRadius = (size.minDimension * 0.145f).coerceAtLeast(1.8f)

    for (i in 0 until 3) {
      val angleRad = Math.toRadians((rotationDeg + i * 120f).toDouble())
      val dx = cx + (orbitRadius * cos(angleRad)).toFloat()
      val dy = cy + (orbitRadius * sin(angleRad)).toFloat()
      val alpha =
        when (i) {
          0 -> 1f
          1 -> 0.68f
          else -> 0.42f
        }
      val radiusScale =
        when (i) {
          0 -> 1.08f
          1 -> 0.94f
          else -> 0.82f
        }
      drawCircle(
        color = color.copy(alpha = alpha),
        radius = baseDotRadius * radiusScale,
        center = Offset(dx, dy),
      )
    }
  }
}

@Composable
private fun VisualExplanationSection(
  message: ChatMessage,
  onShowSnackbar: (String) -> Unit,
) {
  val context = LocalContext.current
  val tokens = VesperTokens.colors
  var showFullImageDialog by remember { mutableStateOf(false) }

  if (message.isVisualGenerating) {
    val pillShape = RoundedCornerShape(14.dp)
    Surface(
      color = tokens.elevatedSurface,
      shape = pillShape,
      modifier =
        Modifier
          .fillMaxWidth()
          .hairlineBorder(pillShape, tokens.hairlineBorder)
          .testTag("visual_explainer_loading_${message.id}"),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      ) {
        ThreeDotOrbitIndicator(color = tokens.accentSilverBlue)
        Text(
          text = stringResource(R.string.visual_explainer_generating),
          style = MaterialTheme.typography.labelMedium,
          color = tokens.accentSilverBlue,
        )
      }
    }
  }

  val imagePath = message.visualImagePath
  if (!imagePath.isNullOrBlank()) {
    val imageFile = remember(imagePath) { File(imagePath) }
    if (imageFile.exists()) {
      val cardShape = RoundedCornerShape(16.dp)
      Surface(
        color = tokens.elevatedSurface,
        shape = cardShape,
        modifier =
          Modifier
            .fillMaxWidth()
            .hairlineBorder(cardShape, tokens.capsuleBorder)
            .testTag("visual_image_card_${message.id}"),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { showFullImageDialog = true },
          ) {
            SubcomposeAsyncImage(
              model = imageFile,
              contentDescription = message.visualImageCaption ?: "Visual explanation",
              contentScale = ContentScale.FillWidth,
              modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
            )
            Box(
              contentAlignment = Alignment.Center,
              modifier =
                Modifier
                  .align(Alignment.TopEnd)
                  .padding(10.dp)
                  .size(32.dp)
                  .clip(CircleShape)
                  .background(tokens.canvasBackground.copy(alpha = 0.72f)),
            ) {
              Icon(
                imageVector = Icons.Outlined.ZoomIn,
                contentDescription = "Expand visual",
                tint = tokens.textPrimary,
                modifier = Modifier.size(16.dp),
              )
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
          ) {
            Text(
              text = message.visualImageCaption ?: "Visual breakdown",
              style = MaterialTheme.typography.bodySmall,
              color = tokens.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            IconButton(
              onClick = {
                runCatching {
                  val uri =
                    FileProvider.getUriForFile(
                      context,
                      "${context.packageName}.fileprovider",
                      imageFile,
                    )
                  val shareIntent =
                    Intent(Intent.ACTION_SEND).apply {
                      type = "image/png"
                      putExtra(Intent.EXTRA_STREAM, uri)
                      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                  context.startActivity(Intent.createChooser(shareIntent, "Share visual explanation"))
                }.onFailure {
                  onShowSnackbar("Unable to share image right now")
                }
              },
              modifier = Modifier.size(48.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.Share,
                contentDescription = "Share visual explanation",
                tint = tokens.accentSilverBlue,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }

      if (showFullImageDialog) {
        Dialog(
          onDismissRequest = { showFullImageDialog = false },
          properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .clickable { showFullImageDialog = false }
                .padding(16.dp),
          ) {
            SubcomposeAsyncImage(
              model = imageFile,
              contentDescription = message.visualImageCaption ?: "Visual explanation",
              contentScale = ContentScale.Fit,
              modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)),
            )
            IconButton(
              onClick = { showFullImageDialog = false },
              modifier =
                Modifier
                  .align(Alignment.TopEnd)
                  .statusBarsPadding()
                  .size(48.dp)
                  .clip(CircleShape)
                  .background(tokens.elevatedSurface),
            ) {
              Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "Close visual preview",
                tint = tokens.textPrimary,
              )
            }
          }
        }
      }
    }
  }

  message.diagramSpec?.let { spec ->
    InteractiveDiagramCard(
      spec = spec,
      onPngExported = { success, savedPath ->
        if (success) {
          onShowSnackbar("Visual diagram exported to ${savedPath?.substringAfterLast('/') ?: "PNG"}")
        } else {
          onShowSnackbar("Unable to export visual diagram")
        }
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BeastResearchProgressCard(
  progress: BeastStepProgress,
  remainingQuota: Int = 20,
  isFasterMode: Boolean = false,
) {
  val tokens = VesperTokens.colors
  val cardShape = RoundedCornerShape(18.dp)
  val pulse by
    rememberInfiniteTransition(label = "beast_pulse").animateFloat(
      initialValue = 0.35f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
      label = "beast_pulse_alpha",
    )

  var funnyWordIndex by remember { mutableIntStateOf(0) }
  LaunchedEffect(progress.isSynthesizing) {
    if (!progress.isSynthesizing) {
      while (true) {
        delay(1350L)
        funnyWordIndex = (funnyWordIndex + 1) % FUNNY_BEAST_STATUS_WORDS.size
      }
    }
  }

  Surface(
    color = tokens.elevatedSurface,
    shape = cardShape,
    modifier =
      Modifier
        .fillMaxWidth()
        .hairlineBorder(cardShape, tokens.focusedBorder)
        .testTag("beast_progress_card"),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.fillMaxWidth().padding(16.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(2.dp),
          modifier = Modifier.weight(1f),
        ) {
          Text(
            text = "Deep Research • Gemini 4 Hydrogen",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = if (isFasterMode) "Speed Mode • Thinking: Low" else "Deep Reasoning • Thinking: High",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.accentSilverBlue,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text = if (remainingQuota > 0) "⚡ $remainingQuota/20 left" else "⚡ 0/20 Limit",
          style = MaterialTheme.typography.labelSmall,
          color = if (remainingQuota > 0) tokens.accentSilverBlue else tokens.errorText,
          maxLines = 1,
          softWrap = false,
          modifier =
            Modifier
              .clip(CircleShape)
              .background(if (remainingQuota > 0) tokens.userBubble else tokens.errorSurface)
              .padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }

      val steps =
        listOf(
          stringResource(R.string.beast_step_overview) to progress.overviewDone,
          stringResource(R.string.beast_step_live_web) to progress.liveWebDone,
          stringResource(R.string.beast_step_deep_logic) to progress.deepLogicDone,
          stringResource(R.string.beast_step_critique) to progress.critiqueDone,
        )

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        steps.forEachIndexed { idx, (label, done) ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier =
              Modifier
                .clip(CircleShape)
                .background(if (done) tokens.userBubble else tokens.canvasBackground.copy(alpha = 0.55f))
                .hairlineBorder(
                  CircleShape,
                  if (done) tokens.focusedBorder else tokens.hairlineBorder,
                )
                .padding(horizontal = 11.dp, vertical = 6.dp)
                .testTag("beast_step_pill_$idx"),
          ) {
            Box(
              modifier =
                Modifier
                  .size(6.dp)
                  .clip(CircleShape)
                  .background(
                    if (done) tokens.statusGreen
                    else tokens.accentSilverBlue.copy(alpha = pulse * 0.6f),
                  ),
            )
            Text(
              text = label,
              style = MaterialTheme.typography.labelSmall,
              color = if (done) tokens.textPrimary else tokens.textSecondary,
            )
          }
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        ThreeDotOrbitIndicator(color = tokens.accentSilverBlue)
        val statusText =
          if (progress.isSynthesizing) stringResource(R.string.beast_synthesizing_report)
          else FUNNY_BEAST_STATUS_WORDS[funnyWordIndex]
        AnimatedContent(
          targetState = statusText,
          transitionSpec = { fadeIn(tween(180)).togetherWith(fadeOut(tween(140))) },
          label = "beast_status_word",
        ) { targetText ->
          Text(
            text = targetText,
            style = MaterialTheme.typography.bodySmall,
            color = if (progress.isSynthesizing) tokens.accentSilverBlue else tokens.textSecondary,
          )
        }
      }
    }
  }
}

@Composable
private fun DeepResearchModeControlBar(
  remainingQuota: Int,
  isFasterMode: Boolean,
  onToggleFasterMode: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VesperTokens.colors
  val cardShape = RoundedCornerShape(16.dp)

  Surface(
    color = tokens.elevatedSurface,
    shape = cardShape,
    modifier =
      modifier
        .fillMaxWidth()
        .hairlineBorder(cardShape, tokens.focusedBorder)
        .testTag("deep_research_control_bar"),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "Deep Research • Gemini 4 Hydrogen",
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
          color = tokens.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier =
            Modifier
              .clip(CircleShape)
              .background(if (remainingQuota > 0) tokens.userBubble else tokens.errorSurface)
              .hairlineBorder(
                CircleShape,
                if (remainingQuota > 0) tokens.hairlineBorder else tokens.errorBorder,
              )
              .padding(horizontal = 10.dp, vertical = 4.dp)
              .testTag("hydrogen_quota_badge"),
        ) {
          Box(
            modifier =
              Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (remainingQuota > 0) tokens.statusGreen else tokens.errorText),
          )
          Text(
            text = if (remainingQuota > 0) "⚡ $remainingQuota/20 left today" else "⚡ 0/20 left — Limit Reached",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = if (remainingQuota > 0) tokens.textPrimary else tokens.errorText,
            maxLines = 1,
            softWrap = false,
          )
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
          Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Switch) { onToggleFasterMode(!isFasterMode) }
            .padding(vertical = 2.dp)
            .testTag("faster_hydrogen_toggle_row"),
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(1.dp),
          modifier = Modifier.weight(1f),
        ) {
          Text(
            text = "Faster with Gemini 4 Hydrogen",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (isFasterMode) tokens.accentSilverBlue else tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = if (isFasterMode) "Thinking: Low (fast answers)" else "Thinking: High (deep reasoning)",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Switch(
          checked = isFasterMode,
          onCheckedChange = onToggleFasterMode,
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = tokens.accentSilverBlue,
              checkedTrackColor = tokens.accentSilverBlue.copy(alpha = 0.35f),
              uncheckedThumbColor = tokens.textSecondary,
              uncheckedTrackColor = tokens.canvasBackground,
            ),
          modifier = Modifier.testTag("faster_hydrogen_switch"),
        )
      }
    }
  }
}

@Composable
private fun LiveSynthesisIndicator(
  isAssembling: Boolean,
) {
  val tokens = VesperTokens.colors
  var funnyWordIndex by remember { mutableIntStateOf(0) }
  var seriousWordIndex by remember { mutableIntStateOf(0) }

  LaunchedEffect(isAssembling) {
    if (isAssembling) {
      seriousWordIndex = 0
      while (true) {
        delay(2200L)
        seriousWordIndex = (seriousWordIndex + 1) % SERIOUS_ASSEMBLING_WORDS.size
      }
    } else {
      funnyWordIndex = 0
      while (true) {
        delay(1300L)
        funnyWordIndex = (funnyWordIndex + 1) % FUNNY_SEARCH_STATUS_WORDS.size
      }
    }
  }

  val displayedStatus =
    if (isAssembling) {
      SERIOUS_ASSEMBLING_WORDS[seriousWordIndex]
    } else {
      FUNNY_SEARCH_STATUS_WORDS[funnyWordIndex]
    }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.testTag("live_synthesis_status"),
  ) {
    ThreeDotOrbitIndicator(color = tokens.accentSilverBlue)
    AnimatedContent(
      targetState = displayedStatus,
      transitionSpec = { fadeIn(tween(180)).togetherWith(fadeOut(tween(140))) },
      label = "live_status_word",
    ) { targetText ->
      Text(
        text = targetText,
        style = MaterialTheme.typography.bodySmall,
        color = if (isAssembling) tokens.textPrimary else tokens.accentSilverBlue,
      )
    }
  }
}

@Composable
private fun FloatingInputCapsule(
  inputText: String,
  pendingAttachment: AttachmentFile?,
  isListening: Boolean,
  onInputChanged: (String) -> Unit,
  onOpenAttachments: () -> Unit,
  onClearAttachment: () -> Unit,
  onToggleListening: () -> Unit,
  onSend: () -> Unit,
) {
  val tokens = VesperTokens.colors
  var isFocused by remember { mutableStateOf(false) }
  val canSend = inputText.isNotBlank() || pendingAttachment != null
  val capsuleShape = RoundedCornerShape(28.dp)

  val haloScale by
    rememberInfiniteTransition(label = "mic_halo").animateFloat(
      initialValue = 0.85f,
      targetValue = 1.38f,
      animationSpec =
        infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
      label = "halo_scale",
    )

  Column(
    horizontalAlignment = Alignment.Start,
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier =
      Modifier
        .fillMaxWidth()
        .widthIn(max = 680.dp)
        .navigationBarsPadding()
        .imePadding()
        .padding(horizontal = 16.dp, vertical = 12.dp),
  ) {
    Surface(
      color = tokens.elevatedSurface.copy(alpha = 0.98f),
      shape = capsuleShape,
      tonalElevation = 0.dp,
      shadowElevation = if (isFocused || isListening) 12.dp else 5.dp,
      modifier =
        Modifier
          .fillMaxWidth()
          .capsuleHairlineBorder(shape = capsuleShape, isFocused = isFocused || isListening),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
      AnimatedVisibility(visible = pendingAttachment != null) {
        pendingAttachment?.let { attachment ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
              Modifier
                .padding(start = 14.dp, end = 14.dp, top = 10.dp)
                .clip(CircleShape)
                .background(tokens.userBubble)
                .hairlineBorder(CircleShape, tokens.hairlineBorder)
                .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                .testTag("attachment_pill"),
          ) {
            Text(
              text = attachment.displayName,
              style = MaterialTheme.typography.labelMedium,
              color = tokens.accentSilverBlue,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.widthIn(max = 220.dp),
            )
            IconButton(onClick = onClearAttachment, modifier = Modifier.size(28.dp)) {
              Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.cd_remove_attachment),
                tint = tokens.textSecondary,
                modifier = Modifier.size(14.dp),
              )
            }
          }
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
      ) {
        IconButton(
          onClick = onOpenAttachments,
          modifier = Modifier.size(48.dp).testTag("attach_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = stringResource(R.string.cd_attach_media),
            tint = tokens.textSecondary,
            modifier = Modifier.size(22.dp),
          )
        }

        Box(
          contentAlignment = Alignment.CenterStart,
          modifier = Modifier.weight(1f).padding(horizontal = 4.dp, vertical = 10.dp),
        ) {
          if (inputText.isEmpty()) {
            Text(
              text =
                if (isListening) stringResource(R.string.input_listening_placeholder)
                else stringResource(R.string.input_placeholder),
              style = MaterialTheme.typography.bodyLarge,
              color = if (isListening) tokens.accentSilverBlue else tokens.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          BasicTextField(
            value = inputText,
            onValueChange = onInputChanged,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = tokens.textPrimary),
            cursorBrush = SolidColor(tokens.accentSilverBlue),
            maxLines = 4,
            keyboardOptions =
              KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Send,
              ),
            keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
            modifier =
              Modifier
                .fillMaxWidth()
                .onFocusChanged { isFocused = it.isFocused }
                .testTag("command_input"),
          )
        }

        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(48.dp)) {
          if (isListening) {
            Box(
              modifier =
                Modifier
                  .size((30f * haloScale).dp)
                  .clip(CircleShape)
                  .background(tokens.accentSilverBlueHalo),
            )
          }
          IconButton(
            onClick = onToggleListening,
            modifier = Modifier.size(48.dp).testTag("mic_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Mic,
              contentDescription = stringResource(R.string.cd_voice_input),
              tint = if (isListening) tokens.accentSilverBlue else tokens.textSecondary,
              modifier = Modifier.size(20.dp),
            )
          }
        }

        AnimatedVisibility(
          visible = canSend,
          enter =
            fadeIn(tween(140)) +
              scaleIn(
                initialScale = 0.72f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
              ),
          exit = fadeOut(tween(110)) + scaleOut(targetScale = 0.72f),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(
                  interactionSource = remember { MutableInteractionSource() },
                  indication = null,
                  role = Role.Button,
                ) { onSend() }
                .testTag("send_button"),
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.size(34.dp).clip(CircleShape).background(tokens.textPrimary),
            ) {
              Icon(
                imageVector = Icons.Rounded.ArrowUpward,
                contentDescription = stringResource(R.string.cd_send_message),
                tint = tokens.canvasBackground,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }
  }
}
}

@Composable
private fun VesperDrawerContent(
  threads: List<ConversationThread>,
  activeThreadId: String?,
  onNewChat: () -> Unit,
  onSelectThread: (ConversationThread) -> Unit,
  onOpenVaultApps: () -> Unit,
  onOpenSettings: () -> Unit,
  onSignOut: () -> Unit,
) {
  val tokens = VesperTokens.colors
  val drawerShape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)

  ModalDrawerSheet(
    drawerContainerColor = tokens.drawerSurface,
    drawerContentColor = tokens.textPrimary,
    drawerShape = drawerShape,
    modifier =
      Modifier
        .widthIn(max = 320.dp)
        .fillMaxHeight()
        .drawBehind {
          drawLine(
            color = tokens.hairlineBorder,
            start = Offset(size.width - 0.5.dp.toPx(), 0f),
            end = Offset(size.width - 0.5.dp.toPx(), size.height),
            strokeWidth = 1.dp.toPx(),
          )
        },
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxHeight()
          .statusBarsPadding()
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
      Text(
        text = stringResource(R.string.drawer_brand_title),
        style = MaterialTheme.typography.labelSmall,
        color = tokens.textSecondary,
      )

      Spacer(modifier = Modifier.height(14.dp))

      val newChatShape = RoundedCornerShape(14.dp)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier =
          Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(newChatShape)
            .background(tokens.userBubble)
            .hairlineBorder(newChatShape, tokens.capsuleBorder)
            .clickable(role = Role.Button, onClick = onNewChat)
            .padding(horizontal = 14.dp, vertical = 11.dp)
            .testTag("drawer_new_chat"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Add,
          contentDescription = null,
          tint = tokens.textPrimary,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = stringResource(R.string.drawer_new_chat),
          style = MaterialTheme.typography.bodyMedium,
          color = tokens.textPrimary,
        )
      }

      Spacer(modifier = Modifier.height(18.dp))

      Text(
        text = stringResource(R.string.drawer_recent_threads),
        style = MaterialTheme.typography.labelSmall,
        color = tokens.textMuted,
        modifier = Modifier.padding(horizontal = 4.dp),
      )

      Spacer(modifier = Modifier.height(8.dp))

      LazyColumn(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        items(threads, key = { it.id }) { thread ->
          val selected = thread.id == activeThreadId
          val itemShape = RoundedCornerShape(14.dp)
          Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier =
              Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(itemShape)
                .background(if (selected) tokens.userBubble else Color.Transparent)
                .then(
                  if (selected) Modifier.hairlineBorder(itemShape, tokens.hairlineBorder)
                  else Modifier,
                )
                .clickable(role = Role.Button) { onSelectThread(thread) }
                .padding(horizontal = 12.dp, vertical = 9.dp),
          ) {
            Text(
              text = thread.title,
              style = MaterialTheme.typography.bodyMedium,
              color = if (selected) tokens.accentSilverBlue else tokens.textPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${thread.timeAgo} • ${thread.preview}",
              style = MaterialTheme.typography.bodySmall,
              color = tokens.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      HorizontalDivider(thickness = 1.dp, color = tokens.hairlineBorder)
      Spacer(modifier = Modifier.height(6.dp))

      DrawerFooterRow(
        icon = Icons.Outlined.Apps,
        label = stringResource(R.string.drawer_vault_connected_apps),
        badge = null,
        tint = tokens.textPrimary,
        testTag = "drawer_vault_apps",
        onClick = onOpenVaultApps,
      )
      DrawerFooterRow(
        icon = Icons.Outlined.Settings,
        label = stringResource(R.string.drawer_settings),
        badge = null,
        tint = tokens.textPrimary,
        testTag = "drawer_settings",
        onClick = onOpenSettings,
      )
      DrawerFooterRow(
        icon = Icons.AutoMirrored.Outlined.Logout,
        label = stringResource(R.string.drawer_sign_out),
        badge = null,
        tint = tokens.textSecondary,
        testTag = "drawer_sign_out",
        onClick = onSignOut,
      )
    }
  }
}

@Composable
private fun DrawerFooterRow(
  icon: ImageVector,
  label: String,
  badge: String?,
  tint: Color,
  testTag: String,
  onClick: () -> Unit,
) {
  val tokens = VesperTokens.colors
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier =
      Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(14.dp))
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 10.dp)
        .testTag(testTag),
  ) {
    Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    Text(text = label, style = MaterialTheme.typography.bodyMedium, color = tint, modifier = Modifier.weight(1f))
    if (badge != null) {
      Text(
        text = badge,
        style = MaterialTheme.typography.labelSmall,
        color = if (badge == "READY") tokens.statusGreen else tokens.accentSilverBlue,
      )
    }
  }
}

@Composable
private fun PrivacyFloatingBanner(
  visible: Boolean,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VesperTokens.colors
  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.94f),
    exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.96f),
    modifier = modifier,
  ) {
    Surface(
      color = tokens.drawerSurface,
      shape = CircleShape,
      modifier =
        Modifier
          .hairlineBorder(CircleShape, tokens.capsuleBorder)
          .clickable { onDismiss() }
          .testTag("privacy_status_card"),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
      ) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(tokens.statusGreen))
        Text(
          text = stringResource(R.string.privacy_sandbox_banner),
          style = MaterialTheme.typography.labelLarge,
          color = tokens.textPrimary,
        )
      }
    }
  }
}

@Composable
private fun AutomationProgressPill(
  progress: AutomationProgressState,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VesperTokens.colors
  AnimatedVisibility(
    visible = !progress.statusText.isNullOrBlank(),
    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.94f),
    exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.96f),
    modifier = modifier,
  ) {
    Surface(
      color = tokens.drawerSurface,
      shape = CircleShape,
      modifier =
        Modifier
          .hairlineBorder(CircleShape, tokens.focusedBorder)
          .clickable { onDismiss() }
          .testTag("automation_progress_pill"),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
      ) {
        Box(
          modifier =
            Modifier
              .size(6.dp)
              .clip(CircleShape)
              .background(if (progress.isCompleted) tokens.statusGreen else tokens.accentSilverBlue),
        )
        Text(
          text = progress.statusText.orEmpty(),
          style = MaterialTheme.typography.labelLarge,
          color = tokens.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun DeliverableActionCard(
  deliverable: GeneratedDeliverable,
  onOpen: () -> Unit,
  onEmail: () -> Unit,
  onWhatsApp: () -> Unit,
) {
  val tokens = VesperTokens.colors
  val cardShape = RoundedCornerShape(18.dp)

  Surface(
    color = tokens.elevatedSurface,
    shape = cardShape,
    modifier =
      Modifier
        .fillMaxWidth()
        .hairlineBorder(cardShape, tokens.focusedBorder)
        .testTag("deliverable_action_card"),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.fillMaxWidth().padding(16.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier
              .size(40.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(tokens.userBubble)
              .hairlineBorder(RoundedCornerShape(12.dp), tokens.capsuleBorder),
        ) {
          Icon(
            imageVector = Icons.Outlined.Description,
            contentDescription = null,
            tint = tokens.accentSilverBlue,
            modifier = Modifier.size(20.dp),
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = deliverable.fileName,
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${deliverable.sizeLabel} • ${deliverable.previewSummary}",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Box(
          modifier =
            Modifier
              .clip(CircleShape)
              .background(tokens.userBubble)
              .padding(horizontal = 9.dp, vertical = 4.dp),
        ) {
          Text(
            text = deliverable.type.badgeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.statusGreen,
          )
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        DeliverableActionChip(
          icon = Icons.Outlined.OpenInNew,
          label = stringResource(R.string.deliverable_action_open),
          emphasized = true,
          testTag = "deliverable_open_button",
          modifier = Modifier.weight(1f),
          onClick = onOpen,
        )
        DeliverableActionChip(
          icon = Icons.Outlined.Email,
          label = stringResource(R.string.deliverable_action_email),
          emphasized = false,
          testTag = "deliverable_email_button",
          modifier = Modifier.weight(1f),
          onClick = onEmail,
        )
        DeliverableActionChip(
          icon = Icons.Outlined.ChatBubbleOutline,
          label = stringResource(R.string.deliverable_action_whatsapp),
          emphasized = false,
          testTag = "deliverable_whatsapp_button",
          modifier = Modifier.weight(1f),
          onClick = onWhatsApp,
        )
      }
    }
  }
}

@Composable
private fun DeliverableActionChip(
  icon: ImageVector,
  label: String,
  emphasized: Boolean,
  testTag: String,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val tokens = VesperTokens.colors
  val chipShape = RoundedCornerShape(14.dp)
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(chipShape)
        .background(if (emphasized) tokens.textPrimary else tokens.userBubble)
        .then(
          if (emphasized) Modifier else Modifier.hairlineBorder(chipShape, tokens.capsuleBorder),
        )
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 10.dp)
        .testTag(testTag),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (emphasized) tokens.canvasBackground else tokens.textPrimary,
      modifier = Modifier.size(16.dp),
    )
    Spacer(modifier = Modifier.width(6.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = if (emphasized) tokens.canvasBackground else tokens.textPrimary,
      maxLines = 1,
    )
  }
}

@Composable
private fun HyperModeTopBanner(
  visible: Boolean,
  onTryNow: () -> Unit,
  onLater: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VesperTokens.colors
  val bannerShape = RoundedCornerShape(20.dp)

  AnimatedVisibility(
    visible = visible,
    enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(tween(220)),
    exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(tween(180)),
    modifier = modifier.padding(horizontal = 16.dp).widthIn(max = 560.dp),
  ) {
    Surface(
      color = tokens.elevatedSurface,
      shape = bannerShape,
      modifier =
        Modifier
          .fillMaxWidth()
          .hairlineBorder(bannerShape, tokens.focusedBorder)
          .testTag("hyper_mode_top_banner"),
    ) {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
      ) {
        Row(
          verticalAlignment = Alignment.Top,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Bolt,
            contentDescription = null,
            tint = tokens.accentSilverBlue,
            modifier = Modifier.size(18.dp).padding(top = 2.dp),
          )
          Text(
            text = stringResource(R.string.hyper_banner_message),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textPrimary,
            modifier = Modifier.weight(1f),
          )
        }

        Row(
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onLater)
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .testTag("hyper_banner_later_button"),
          ) {
            Text(
              text = stringResource(R.string.hyper_banner_later),
              style = MaterialTheme.typography.labelLarge,
              color = tokens.textSecondary,
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(tokens.textPrimary)
                .clickable(role = Role.Button, onClick = onTryNow)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("hyper_banner_try_now_button"),
          ) {
            Text(
              text = stringResource(R.string.hyper_banner_try_now),
              style = MaterialTheme.typography.labelLarge,
              color = tokens.canvasBackground,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ObsidianSnackbarPill(message: String) {
  val tokens = VesperTokens.colors
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
  ) {
    Surface(
      color = tokens.elevatedSurface,
      shape = CircleShape,
      modifier =
        Modifier
          .hairlineBorder(CircleShape, tokens.capsuleBorder)
          .testTag("vesper_snackbar_pill"),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
      ) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(tokens.statusGreen))
        Text(
          text = message,
          style = MaterialTheme.typography.labelLarge,
          color = tokens.textPrimary,
        )
      }
    }
  }
}
