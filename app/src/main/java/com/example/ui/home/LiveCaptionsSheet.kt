package com.example.ui.home

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ui.theme.VesperTokens
import com.example.ui.theme.hairlineBorder
import com.example.voice.VesperVoiceLanguageDetector
import com.example.voice.VoiceLanguageOption
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Immutable
data class CaptionEntry(
  val id: String,
  val sourceText: String,
  val translatedText: String? = null,
)

enum class CaptionFontSize(val label: String, val sizeSp: Int) {
  SMALL("16sp", 16),
  MEDIUM("22sp", 22),
  LARGE("28sp", 28),
  ;

  fun next(): CaptionFontSize =
    when (this) {
      SMALL -> MEDIUM
      MEDIUM -> LARGE
      LARGE -> SMALL
    }
}

object LiveCaptionsUtils {
  fun formatTranscriptForChat(
    entries: List<CaptionEntry>,
    liveTranslateEnabled: Boolean,
    targetLanguageLabel: String,
  ): List<String> {
    return entries.mapNotNull { entry ->
      val source = entry.sourceText.trim()
      if (source.isEmpty()) return@mapNotNull null
      val translated = entry.translatedText?.trim().orEmpty()
      if (liveTranslateEnabled && translated.isNotEmpty() && translated != source) {
        "$source\n-> [$targetLanguageLabel] $translated"
      } else {
        source
      }
    }
  }
}

/**
 * Live Closed Captions & Live Speech Translator Sheet:
 * - Continuous SpeechRecognizer loop displaying crisp, high-contrast scrolling subtitles.
 * - Mode switch: "Captions Only" vs "Live Translate".
 * - Font size toggle (16sp / 22sp / 28sp), Speak Translation toggle, 180-degree split-screen option,
 *   and "Save Transcript to Chat" action.
 * - Clean dark obsidian UI with zero decorative emojis.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveCaptionsSheet(
  initialSourceLanguage: VoiceLanguageOption,
  onTranslateLine: suspend (String, VoiceLanguageOption) -> String,
  onSpeakTranslation: (String, VoiceLanguageOption) -> Unit,
  onStopSpeech: () -> Unit,
  onSaveTranscript: (List<String>, String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val tokens = VesperTokens.colors
  val scope = rememberCoroutineScope()
  val listState = rememberLazyListState()

  var isCapturing by remember { mutableStateOf(false) }
  var liveTranslateMode by remember { mutableStateOf(false) }
  var speakTranslations by remember { mutableStateOf(false) }
  var splitScreen180 by remember { mutableStateOf(false) }
  var fontSize by remember { mutableStateOf(CaptionFontSize.MEDIUM) }
  var sourceLanguage by remember { mutableStateOf(initialSourceLanguage) }
  var targetLanguage by remember { mutableStateOf(VoiceLanguageOption.HINDI) }
  var sourceMenuExpanded by remember { mutableStateOf(false) }
  var targetMenuExpanded by remember { mutableStateOf(false) }
  var partialLine by remember { mutableStateOf("") }
  var statusMessage by remember { mutableStateOf<String?>(null) }

  val entries = remember { mutableStateListOf<CaptionEntry>() }
  var recognizerRef by remember { mutableStateOf<SpeechRecognizer?>(null) }
  var cycleGeneration by remember { mutableIntStateOf(0) }

  fun stopRecognizerInstance() {
    recognizerRef?.let { r ->
      runCatching { r.stopListening() }
      runCatching { r.cancel() }
      runCatching { r.destroy() }
    }
    recognizerRef = null
  }

  fun startContinuousCycle(preferOffline: Boolean = false) {
    if (!isCapturing) return
    stopRecognizerInstance()
    if (!SpeechRecognizer.isRecognitionAvailable(context)) {
      isCapturing = false
      statusMessage = "Speech recognition unavailable on this device."
      return
    }

    val recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
    recognizerRef = recognizer
    statusMessage = "Listening live…"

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
          stopRecognizerInstance()
          if (!isCapturing) return
          if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            isCapturing = false
            statusMessage = "Microphone permission required."
            return
          }
          scope.launch {
            delay(220L)
            if (isCapturing) {
              cycleGeneration++
            }
          }
        }

        override fun onResults(results: Bundle?) {
          stopRecognizerInstance()
          val spoken =
            results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
          partialLine = ""
          if (!spoken.isNullOrEmpty()) {
            val entryId = "cap_${System.currentTimeMillis()}_${entries.size}"
            entries.add(CaptionEntry(id = entryId, sourceText = spoken))
            if (liveTranslateMode) {
              val targetSnapshot = targetLanguage
              val shouldSpeak = speakTranslations
              scope.launch {
                val translated = onTranslateLine(spoken, targetSnapshot)
                val idx = entries.indexOfFirst { it.id == entryId }
                if (idx >= 0) {
                  entries[idx] = entries[idx].copy(translatedText = translated)
                }
                if (shouldSpeak && translated.isNotBlank()) {
                  onSpeakTranslation(translated, targetSnapshot)
                }
              }
            }
          }
          if (isCapturing) {
            scope.launch {
              delay(120L)
              if (isCapturing) cycleGeneration++
            }
          }
        }

        override fun onPartialResults(partialResults: Bundle?) {
          val partial =
            partialResults
              ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
              ?.firstOrNull()
              ?.trim()
          if (!partial.isNullOrEmpty()) {
            partialLine = partial
          }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
      },
    )

    val intent =
      Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        VesperVoiceLanguageDetector.applyRecognizerLanguage(this, sourceLanguage)
        if (preferOffline) {
          putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
      }

    runCatching { recognizer.startListening(intent) }.onFailure {
      stopRecognizerInstance()
      isCapturing = false
      statusMessage = "Unable to access microphone right now."
    }
  }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        isCapturing = true
        cycleGeneration++
      } else {
        isCapturing = false
        statusMessage = "Microphone permission is required for Live Captions."
      }
    }

  LaunchedEffect(isCapturing, cycleGeneration, sourceLanguage) {
    if (isCapturing) {
      startContinuousCycle()
    } else {
      stopRecognizerInstance()
      partialLine = ""
    }
  }

  LaunchedEffect(entries.size, partialLine) {
    val targetIdx = entries.size - 1
    if (targetIdx >= 0) {
      listState.animateScrollToItem(targetIdx)
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      isCapturing = false
      stopRecognizerInstance()
      onStopSpeech()
    }
  }

  val subtitleColor = tokens.textPrimary
  val translationColor = tokens.accentSilverBlue
  val captionTextStyle =
    MaterialTheme.typography.titleMedium.copy(
      fontSize = fontSize.sizeSp.sp,
      lineHeight = (fontSize.sizeSp + 8).sp,
      fontWeight = FontWeight.Medium,
    )

  ModalBottomSheet(
    onDismissRequest = {
      isCapturing = false
      stopRecognizerInstance()
      onStopSpeech()
      onDismiss()
    },
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = tokens.elevatedSurface,
    contentColor = tokens.textPrimary,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 12.dp)
          .testTag("live_captions_sheet"),
    ) {
      // Header + Mode Switch
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.ClosedCaption,
            contentDescription = null,
            tint = tokens.accentSilverBlue,
            modifier = Modifier.size(20.dp),
          )
          Text(
            text = stringResource(R.string.captions_title),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.textPrimary,
          )
        }

        // Captions Only vs Live Translate toggle pills
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier =
            Modifier
              .clip(CircleShape)
              .background(tokens.canvasBackground)
              .hairlineBorder(CircleShape, tokens.hairlineBorder)
              .padding(4.dp),
        ) {
          ModeTogglePill(
            label = stringResource(R.string.captions_mode_only),
            selected = !liveTranslateMode,
            testTag = "captions_mode_only_tab",
            onClick = { liveTranslateMode = false },
          )
          ModeTogglePill(
            label = stringResource(R.string.captions_mode_translate),
            selected = liveTranslateMode,
            testTag = "captions_mode_translate_tab",
            onClick = { liveTranslateMode = true },
          )
        }
      }

      // Utility Control Row: Languages, Font Size, Speak Translation, 180 Split-Screen
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      ) {
        // Source language selector
        Box {
          CaptionControlPill(
            icon = Icons.Outlined.Mic,
            label = sourceLanguage.displayLabel,
            active = true,
            testTag = "captions_source_lang_pill",
            trailingChevron = true,
            onClick = { sourceMenuExpanded = true },
          )
          DropdownMenu(
            expanded = sourceMenuExpanded,
            onDismissRequest = { sourceMenuExpanded = false },
            offset = DpOffset(0.dp, 6.dp),
            containerColor = tokens.elevatedSurface,
            shape = RoundedCornerShape(16.dp),
          ) {
            VoiceLanguageOption.entries.forEach { opt ->
              DropdownMenuItem(
                onClick = {
                  sourceMenuExpanded = false
                  sourceLanguage = opt
                },
                text = {
                  Text(
                    text = opt.displayLabel,
                    color = if (opt == sourceLanguage) tokens.accentSilverBlue else tokens.textPrimary,
                  )
                },
                trailingIcon = {
                  if (opt == sourceLanguage) {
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

        if (liveTranslateMode) {
          // Target language selector (exclude Auto-Detect)
          Box {
            CaptionControlPill(
              icon = Icons.Outlined.Translate,
              label = "To: ${targetLanguage.displayLabel}",
              active = true,
              testTag = "captions_target_lang_pill",
              trailingChevron = true,
              onClick = { targetMenuExpanded = true },
            )
            DropdownMenu(
              expanded = targetMenuExpanded,
              onDismissRequest = { targetMenuExpanded = false },
              offset = DpOffset(0.dp, 6.dp),
              containerColor = tokens.elevatedSurface,
              shape = RoundedCornerShape(16.dp),
            ) {
              VoiceLanguageOption.entries
                .filter { it != VoiceLanguageOption.AUTO_DETECT }
                .forEach { opt ->
                  DropdownMenuItem(
                    onClick = {
                      targetMenuExpanded = false
                      targetLanguage = opt
                    },
                    text = {
                      Text(
                        text = opt.displayLabel,
                        color = if (opt == targetLanguage) tokens.accentSilverBlue else tokens.textPrimary,
                      )
                    },
                    trailingIcon = {
                      if (opt == targetLanguage) {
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

          CaptionControlPill(
            icon = Icons.AutoMirrored.Outlined.VolumeUp,
            label = stringResource(R.string.captions_speak_toggle),
            active = speakTranslations,
            testTag = "captions_speak_toggle",
            onClick = {
              speakTranslations = !speakTranslations
              if (!speakTranslations) onStopSpeech()
            },
          )

          CaptionControlPill(
            icon = Icons.Outlined.ScreenRotation,
            label = stringResource(R.string.captions_split_180_toggle),
            active = splitScreen180,
            testTag = "captions_split_180_toggle",
            onClick = { splitScreen180 = !splitScreen180 },
          )
        }

        CaptionControlPill(
          icon = Icons.Outlined.FormatSize,
          label = fontSize.label,
          active = false,
          testTag = "captions_font_size_toggle",
          onClick = { fontSize = fontSize.next() },
        )
      }

      // High-Contrast Subtitle Display Stage (Normal or 180-degree Split-Screen)
      val stageShape = RoundedCornerShape(20.dp)
      Surface(
        color = tokens.canvasBackground,
        shape = stageShape,
        modifier =
          Modifier
            .fillMaxWidth()
            .height(290.dp)
            .hairlineBorder(stageShape, if (isCapturing) tokens.focusedBorder else tokens.capsuleBorder),
      ) {
        if (liveTranslateMode && splitScreen180) {
          val latestTranslated =
            entries.lastOrNull()?.translatedText?.ifBlank { null }
              ?: entries.lastOrNull()?.sourceText
              ?: stringResource(R.string.captions_split_top_waiting)
          val latestSource =
            partialLine.ifBlank {
              entries.lastOrNull()?.sourceText ?: stringResource(R.string.captions_empty_prompt)
            }

          Column(modifier = Modifier.fillMaxSize()) {
            // Top half rotated 180 degrees for face-to-face listener
            Box(
              contentAlignment = Alignment.Center,
              modifier =
                Modifier
                  .weight(1f)
                  .fillMaxWidth()
                  .graphicsLayer { rotationZ = 180f }
                  .padding(16.dp)
                  .testTag("captions_split_top_pane"),
            ) {
              Text(
                text = latestTranslated,
                style = captionTextStyle,
                color = translationColor,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
              )
            }

            HorizontalDivider(color = tokens.capsuleBorder)

            // Bottom half upright for the speaker
            Column(
              verticalArrangement = Arrangement.Center,
              modifier =
                Modifier
                  .weight(1f)
                  .fillMaxWidth()
                  .padding(16.dp)
                  .testTag("captions_split_bottom_pane"),
            ) {
              Text(
                text = targetLanguage.displayLabel,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textMuted,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = latestSource,
                style = captionTextStyle,
                color = subtitleColor,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        } else {
          if (entries.isEmpty() && partialLine.isBlank()) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.fillMaxSize().padding(24.dp),
            ) {
              Text(
                text = statusMessage ?: stringResource(R.string.captions_empty_prompt),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary,
              )
            }
          } else {
            LazyColumn(
              state = listState,
              verticalArrangement = Arrangement.spacedBy(12.dp),
              modifier = Modifier.fillMaxSize().padding(16.dp).testTag("captions_scroll_list"),
            ) {
              items(entries, key = { it.id }) { item ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(
                    text = item.sourceText,
                    style = captionTextStyle,
                    color = subtitleColor,
                  )
                  if (liveTranslateMode && !item.translatedText.isNullOrBlank()) {
                    Text(
                      text = item.translatedText,
                      style = captionTextStyle,
                      color = translationColor,
                    )
                  }
                }
              }
              if (partialLine.isNotBlank()) {
                item(key = "live_partial_caption") {
                  Text(
                    text = partialLine,
                    style = captionTextStyle,
                    color = tokens.textSecondary,
                  )
                }
              }
            }
          }
        }
      }

      // Bottom Action Row: Start/Stop Live Mic + Save Transcript to Chat
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Button(
          onClick = {
            if (isCapturing) {
              isCapturing = false
              statusMessage = "Captions paused."
            } else {
              val granted =
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                  PackageManager.PERMISSION_GRANTED
              if (granted) {
                isCapturing = true
                cycleGeneration++
              } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
              }
            }
          },
          shape = CircleShape,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = if (isCapturing) tokens.userBubble else tokens.textPrimary,
              contentColor = if (isCapturing) tokens.textPrimary else tokens.canvasBackground,
            ),
          modifier =
            Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("captions_mic_toggle_button"),
        ) {
          Icon(
            imageVector = if (isCapturing) Icons.Outlined.MicOff else Icons.Outlined.Mic,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text =
              if (isCapturing) stringResource(R.string.captions_stop_listening)
              else stringResource(R.string.captions_start_listening),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        val hasTranscript = entries.isNotEmpty()
        Button(
          onClick = {
            val formatted =
              LiveCaptionsUtils.formatTranscriptForChat(
                entries = entries,
                liveTranslateEnabled = liveTranslateMode,
                targetLanguageLabel = targetLanguage.displayLabel,
              )
            if (formatted.isNotEmpty()) {
              isCapturing = false
              stopRecognizerInstance()
              onStopSpeech()
              val modeLabel =
                if (liveTranslateMode) "Live Translation (${targetLanguage.displayLabel})"
                else "Live Captions"
              onSaveTranscript(formatted, modeLabel)
              onDismiss()
            }
          },
          enabled = hasTranscript,
          shape = CircleShape,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = tokens.userBubble,
              contentColor = tokens.accentSilverBlue,
              disabledContainerColor = tokens.userBubble.copy(alpha = 0.45f),
              disabledContentColor = tokens.textMuted,
            ),
          modifier =
            Modifier
              .height(48.dp)
              .testTag("captions_save_transcript_button"),
        ) {
          Text(
            text = stringResource(R.string.captions_save_to_chat),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}

@Composable
private fun ModeTogglePill(
  label: String,
  selected: Boolean,
  testTag: String,
  onClick: () -> Unit,
) {
  val tokens = VesperTokens.colors
  Box(
    contentAlignment = Alignment.Center,
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .clip(CircleShape)
        .background(if (selected) tokens.userBubble else tokens.canvasBackground)
        .clickable(role = Role.Tab, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 6.dp)
        .testTag(testTag),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = if (selected) tokens.accentSilverBlue else tokens.textSecondary,
      maxLines = 1,
    )
  }
}

@Composable
private fun CaptionControlPill(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  active: Boolean,
  testTag: String,
  trailingChevron: Boolean = false,
  onClick: () -> Unit,
) {
  val tokens = VesperTokens.colors
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .clip(CircleShape)
        .background(if (active) tokens.userBubble else tokens.canvasBackground.copy(alpha = 0.7f))
        .hairlineBorder(CircleShape, if (active) tokens.focusedBorder else tokens.hairlineBorder)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 7.dp)
        .testTag(testTag),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (active) tokens.accentSilverBlue else tokens.textSecondary,
      modifier = Modifier.size(15.dp),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = if (active) tokens.textPrimary else tokens.textSecondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (trailingChevron) {
      Icon(
        imageVector = Icons.Outlined.KeyboardArrowDown,
        contentDescription = null,
        tint = tokens.textMuted,
        modifier = Modifier.size(14.dp),
      )
    }
  }
}
