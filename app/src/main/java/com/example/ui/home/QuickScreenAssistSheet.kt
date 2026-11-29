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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assistant
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ui.theme.VesperTokens
import com.example.ui.theme.capsuleHairlineBorder
import com.example.ui.theme.hairlineBorder
import com.example.voice.VesperVoiceLanguageDetector
import com.example.voice.VoiceLanguageOption

/**
 * Sleek bottom-sheet Quick Screen Assist Overlay (triggered via Long-Press Home ACTION_ASSIST
 * or Preview in Advanced Features / Vesper Intelligence). Clean dark UI with zero decorative emojis.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickScreenAssistSheet(
  isDefaultAssistantActive: Boolean,
  selectedVoiceLanguage: VoiceLanguageOption,
  onSelectVoiceLanguage: (VoiceLanguageOption) -> Unit,
  onAskAboutScreen: (String) -> Unit,
  onTranslateScreen: (String, VoiceLanguageOption) -> Unit,
  onVoiceAssistSubmit: (String) -> Unit,
  onOpenDefaultAssistSettings: () -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val tokens = VesperTokens.colors

  var queryText by remember { mutableStateOf("") }
  var isListening by remember { mutableStateOf(false) }
  var voiceStatus by remember { mutableStateOf<String?>(null) }
  var langMenuExpanded by remember { mutableStateOf(false) }
  var recognizerRef by remember { mutableStateOf<SpeechRecognizer?>(null) }

  fun releaseMic() {
    recognizerRef?.let { r ->
      runCatching { r.stopListening() }
      runCatching { r.cancel() }
      runCatching { r.destroy() }
    }
    recognizerRef = null
    isListening = false
  }

  fun startMic(preferOffline: Boolean = true) {
    releaseMic()
    if (!SpeechRecognizer.isRecognitionAvailable(context)) {
      voiceStatus = "Speech recognition unavailable on this device."
      return
    }
    isListening = true
    voiceStatus = "Listening…"
    val recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
    recognizerRef = recognizer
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
          releaseMic()
          val languageUnavailable =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
              error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
          if (preferOffline && (languageUnavailable || error == SpeechRecognizer.ERROR_NETWORK)) {
            startMic(preferOffline = false)
          } else {
            voiceStatus = "Tap microphone to speak again."
          }
        }
        override fun onResults(results: Bundle?) {
          val text =
            results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
          releaseMic()
          if (!text.isNullOrEmpty()) {
            onDismiss()
            onVoiceAssistSubmit(text)
          } else {
            voiceStatus = "No speech detected."
          }
        }
        override fun onPartialResults(partialResults: Bundle?) {
          val partial =
            partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
          if (!partial.isNullOrEmpty()) {
            queryText = partial
          }
        }
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
      },
    )

    val intent =
      Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        VesperVoiceLanguageDetector.applyRecognizerLanguage(this, selectedVoiceLanguage)
        if (preferOffline) {
          putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
      }
    runCatching { recognizer.startListening(intent) }.onFailure {
      releaseMic()
      if (preferOffline) startMic(preferOffline = false)
    }
  }

  val micPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) startMic() else voiceStatus = "Microphone permission is required for voice input."
    }

  DisposableEffect(Unit) {
    onDispose { releaseMic() }
  }

  ModalBottomSheet(
    onDismissRequest = {
      releaseMic()
      onDismiss()
    },
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = tokens.elevatedSurface,
    contentColor = tokens.textPrimary,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(14.dp),
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 24.dp, vertical = 14.dp)
          .testTag("quick_screen_assist_sheet"),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(tokens.userBubble)
                .hairlineBorder(CircleShape, tokens.capsuleBorder),
          ) {
            Icon(
              imageVector = Icons.Outlined.Assistant,
              contentDescription = null,
              tint = tokens.accentSilverBlue,
              modifier = Modifier.size(19.dp),
            )
          }
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(R.string.assist_overlay_title),
              style = MaterialTheme.typography.titleMedium,
              color = tokens.textPrimary,
            )
            Text(
              text =
                if (isDefaultAssistantActive) stringResource(R.string.assist_status_default_active)
                else stringResource(R.string.assist_status_setup_needed),
              style = MaterialTheme.typography.bodySmall,
              color = if (isDefaultAssistantActive) tokens.statusGreen else tokens.textSecondary,
            )
          }
        }

        if (!isDefaultAssistantActive) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(tokens.userBubble)
                .hairlineBorder(CircleShape, tokens.capsuleBorder)
                .clickable(role = Role.Button) {
                  releaseMic()
                  onDismiss()
                  onOpenDefaultAssistSettings()
                }
                .padding(horizontal = 12.dp, vertical = 7.dp)
                .testTag("assist_overlay_setup_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Settings,
              contentDescription = null,
              tint = tokens.accentSilverBlue,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = stringResource(R.string.assist_set_default_short),
              style = MaterialTheme.typography.labelSmall,
              color = tokens.accentSilverBlue,
            )
          }
        }
      }

      HorizontalDivider(color = tokens.hairlineBorder)

      // Language selector pill
      Box {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier =
            Modifier
              .minimumInteractiveComponentSize()
              .clip(CircleShape)
              .background(tokens.canvasBackground.copy(alpha = 0.65f))
              .hairlineBorder(CircleShape, tokens.capsuleBorder)
              .clickable(role = Role.Button) { langMenuExpanded = true }
              .padding(horizontal = 12.dp, vertical = 7.dp)
              .testTag("assist_language_pill"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Language,
            contentDescription = stringResource(R.string.cd_select_voice_language),
            tint = tokens.accentSilverBlue,
            modifier = Modifier.size(15.dp),
          )
          Text(
            text = selectedVoiceLanguage.displayLabel,
            style = MaterialTheme.typography.labelMedium,
            color = tokens.textPrimary,
          )
          Icon(
            imageVector = Icons.Outlined.KeyboardArrowDown,
            contentDescription = null,
            tint = tokens.textSecondary,
            modifier = Modifier.size(15.dp),
          )
        }

        DropdownMenu(
          expanded = langMenuExpanded,
          onDismissRequest = { langMenuExpanded = false },
          offset = DpOffset(0.dp, 6.dp),
          containerColor = tokens.elevatedSurface,
          shape = RoundedCornerShape(16.dp),
          modifier =
            Modifier
              .width(210.dp)
              .hairlineBorder(RoundedCornerShape(16.dp), tokens.capsuleBorder),
        ) {
          VoiceLanguageOption.entries.forEach { option ->
            val active = option == selectedVoiceLanguage
            DropdownMenuItem(
              onClick = {
                langMenuExpanded = false
                onSelectVoiceLanguage(option)
              },
              text = {
                Text(
                  text = option.displayLabel,
                  style = MaterialTheme.typography.bodyMedium,
                  color = if (active) tokens.accentSilverBlue else tokens.textPrimary,
                )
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

      // Primary Quick Screen Assist Actions
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        AssistActionTile(
          icon = Icons.Outlined.Search,
          title = stringResource(R.string.assist_ask_about_screen),
          subtitle = stringResource(R.string.assist_ask_about_screen_desc),
          testTag = "assist_ask_about_screen_button",
          modifier = Modifier.weight(1f),
          onClick = {
            releaseMic()
            onDismiss()
            onAskAboutScreen(queryText.trim())
          },
        )
        AssistActionTile(
          icon = Icons.Outlined.Translate,
          title = stringResource(R.string.assist_translate_screen),
          subtitle = stringResource(R.string.assist_translate_screen_desc),
          testTag = "assist_translate_screen_button",
          modifier = Modifier.weight(1f),
          onClick = {
            releaseMic()
            onDismiss()
            onTranslateScreen(queryText.trim(), selectedVoiceLanguage)
          },
        )
      }

      if (!voiceStatus.isNullOrBlank()) {
        Text(
          text = voiceStatus.orEmpty(),
          style = MaterialTheme.typography.bodySmall,
          color = if (isListening) tokens.accentSilverBlue else tokens.textSecondary,
        )
      }

      // Input Capsule + Voice Input
      val inputShape = RoundedCornerShape(24.dp)
      Surface(
        color = tokens.canvasBackground.copy(alpha = 0.72f),
        shape = inputShape,
        modifier =
          Modifier
            .fillMaxWidth()
            .capsuleHairlineBorder(inputShape, isFocused = isListening || queryText.isNotEmpty()),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        ) {
          Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
          ) {
            if (queryText.isEmpty()) {
              Text(
                text = stringResource(R.string.assist_input_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            BasicTextField(
              value = queryText,
              onValueChange = { queryText = it },
              textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
              cursorBrush = SolidColor(tokens.accentSilverBlue),
              maxLines = 3,
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
              keyboardActions =
                KeyboardActions(
                  onSend = {
                    val trimmed = queryText.trim()
                    if (trimmed.isNotEmpty()) {
                      releaseMic()
                      onDismiss()
                      onVoiceAssistSubmit(trimmed)
                    }
                  },
                ),
              modifier = Modifier.fillMaxWidth().testTag("assist_query_input"),
            )
          }

          IconButton(
            onClick = {
              if (isListening) {
                releaseMic()
              } else {
                val granted =
                  ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                if (granted) startMic()
                else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
              }
            },
            modifier = Modifier.size(48.dp).testTag("assist_voice_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Mic,
              contentDescription = stringResource(R.string.cd_voice_input),
              tint = if (isListening) tokens.accentSilverBlue else tokens.textSecondary,
              modifier = Modifier.size(20.dp),
            )
          }

          if (queryText.isNotBlank()) {
            IconButton(
              onClick = {
                val trimmed = queryText.trim()
                if (trimmed.isNotEmpty()) {
                  releaseMic()
                  onDismiss()
                  onVoiceAssistSubmit(trimmed)
                }
              },
              modifier = Modifier.size(48.dp).testTag("assist_send_button"),
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(32.dp).clip(CircleShape).background(tokens.textPrimary),
              ) {
                Icon(
                  imageVector = Icons.Rounded.ArrowUpward,
                  contentDescription = stringResource(R.string.cd_send_message),
                  tint = tokens.canvasBackground,
                  modifier = Modifier.size(17.dp),
                )
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}

@Composable
private fun AssistActionTile(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  subtitle: String,
  testTag: String,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val tokens = VesperTokens.colors
  val cardShape = RoundedCornerShape(18.dp)
  Surface(
    color = tokens.canvasBackground.copy(alpha = 0.65f),
    shape = cardShape,
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(cardShape)
        .hairlineBorder(cardShape, tokens.capsuleBorder)
        .clickable(role = Role.Button, onClick = onClick)
        .testTag(testTag),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxWidth().padding(14.dp),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(tokens.userBubble),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = tokens.accentSilverBlue,
          modifier = Modifier.size(18.dp),
        )
      }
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
}
