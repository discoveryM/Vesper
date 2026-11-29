package com.example.ui.home

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Surface
import com.example.R
import com.example.data.FreeAiKeys
import com.example.ui.theme.VesperTokens
import com.example.ui.theme.capsuleHairlineBorder
import com.example.ui.theme.hairlineBorder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachmentPickerSheet(
  onDismiss: () -> Unit,
  onCameraClick: () -> Unit,
  onGalleryClick: () -> Unit,
  onDocumentClick: () -> Unit,
  onSecurityScanClick: () -> Unit,
) {
  val tokens = VesperTokens.colors
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = tokens.elevatedSurface,
    contentColor = tokens.textPrimary,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
      Text(
        text = stringResource(R.string.sheet_attach_title),
        style = MaterialTheme.typography.titleMedium,
        color = tokens.textPrimary,
      )
      Spacer(modifier = Modifier.height(24.dp))
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        SheetCircleOption(
          icon = Icons.Outlined.CameraAlt,
          label = stringResource(R.string.attach_camera),
          testTag = "attach_camera_option",
          onClick = {
            onDismiss()
            onCameraClick()
          },
        )
        SheetCircleOption(
          icon = Icons.Outlined.PhotoLibrary,
          label = stringResource(R.string.attach_gallery),
          testTag = "attach_gallery_option",
          onClick = {
            onDismiss()
            onGalleryClick()
          },
        )
        SheetCircleOption(
          icon = Icons.Outlined.Description,
          label = stringResource(R.string.attach_document),
          testTag = "attach_document_option",
          onClick = {
            onDismiss()
            onDocumentClick()
          },
        )
        SheetCircleOption(
          icon = Icons.Outlined.Shield,
          label = stringResource(R.string.attach_security_scan),
          testTag = "attach_security_scan_option",
          onClick = {
            onDismiss()
            onSecurityScanClick()
          },
        )
      }
      Spacer(modifier = Modifier.height(20.dp))
    }
  }
}

@Composable
private fun SheetCircleOption(
  icon: ImageVector,
  label: String,
  testTag: String,
  onClick: () -> Unit,
) {
  val tokens = VesperTokens.colors
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier =
      Modifier
        .clip(RoundedCornerShape(16.dp))
        .clickable(role = Role.Button, onClick = onClick)
        .padding(8.dp)
        .testTag(testTag),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier =
        Modifier
          .size(60.dp)
          .clip(CircleShape)
          .background(tokens.userBubble)
          .hairlineBorder(CircleShape, tokens.capsuleBorder),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = tokens.textPrimary,
        modifier = Modifier.size(22.dp),
      )
    }
    Text(text = label, style = MaterialTheme.typography.labelMedium, color = tokens.textSecondary)
  }
}

/**
 * Clean Obsidian Settings Sheet housing:
 * - Volume Button Shortcut (opens VolumeShortcutPopup anytime)
 * - AI Providers (optional API keys; zero-key routing active by default)
 * - Vault & Connected Apps
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
  isAccessibilityShortcutActive: Boolean,
  personalIntelligenceEnabled: Boolean,
  savedMemoriesCount: Int,
  hyperModeEnabled: Boolean,
  configuredKeysCount: Int,
  onOpenPersonalIntelligence: () -> Unit,
  onOpenAdvancedFeatures: () -> Unit,
  onOpenVolumeShortcutPopup: () -> Unit,
  onOpenAiProviders: () -> Unit,
  onOpenVaultApps: () -> Unit,
  onOpenHelpSupport: () -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VesperTokens.colors
  ModalBottomSheet(
    onDismissRequest = onDismiss,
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
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 24.dp, vertical = 14.dp)
          .testTag("settings_bottom_sheet"),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Settings,
          contentDescription = null,
          tint = tokens.accentSilverBlue,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = stringResource(R.string.settings_title),
          style = MaterialTheme.typography.titleMedium,
          color = tokens.textPrimary,
        )
      }

      HorizontalDivider(color = tokens.hairlineBorder)

      SettingsActionRow(
        icon = Icons.Outlined.Psychology,
        title = stringResource(R.string.settings_personal_intelligence_title),
        subtitle = stringResource(R.string.settings_personal_intelligence_subtitle),
        statusBadge =
          when {
            !personalIntelligenceEnabled -> "OFF"
            savedMemoriesCount > 0 -> "$savedMemoriesCount SAVED"
            else -> "ON"
          },
        statusActive = personalIntelligenceEnabled,
        testTag = "settings_personal_intelligence_row",
        onClick = {
          onDismiss()
          onOpenPersonalIntelligence()
        },
      )

      SettingsActionRow(
        icon = Icons.Outlined.Bolt,
        title = stringResource(R.string.settings_advanced_features_title),
        subtitle = stringResource(R.string.settings_advanced_features_subtitle),
        statusBadge = if (hyperModeEnabled) "ON" else "OFF",
        statusActive = hyperModeEnabled,
        testTag = "settings_advanced_features_row",
        onClick = {
          onDismiss()
          onOpenAdvancedFeatures()
        },
      )

      SettingsActionRow(
        icon = Icons.AutoMirrored.Outlined.VolumeUp,
        title = stringResource(R.string.settings_volume_shortcut_title),
        subtitle = stringResource(R.string.settings_volume_shortcut_subtitle),
        statusBadge = if (isAccessibilityShortcutActive) "ACTIVE" else "SETUP",
        statusActive = isAccessibilityShortcutActive,
        testTag = "settings_volume_shortcut_row",
        onClick = {
          onDismiss()
          onOpenVolumeShortcutPopup()
        },
      )

      SettingsActionRow(
        icon = Icons.Outlined.Key,
        title = stringResource(R.string.settings_ai_providers_title),
        subtitle = stringResource(R.string.settings_ai_providers_subtitle),
        statusBadge = if (configuredKeysCount > 0) "$configuredKeysCount KEYED" else "AUTO",
        statusActive = true,
        testTag = "settings_ai_providers_row",
        onClick = {
          onDismiss()
          onOpenAiProviders()
        },
      )

      SettingsActionRow(
        icon = Icons.Outlined.Apps,
        title = stringResource(R.string.settings_vault_title),
        subtitle = stringResource(R.string.settings_vault_subtitle),
        statusBadge = null,
        statusActive = false,
        testTag = "settings_vault_row",
        onClick = {
          onDismiss()
          onOpenVaultApps()
        },
      )

      SettingsActionRow(
        icon = Icons.Outlined.ErrorOutline,
        title = stringResource(R.string.settings_help_title),
        subtitle = stringResource(R.string.settings_help_subtitle),
        statusBadge = null,
        statusActive = false,
        testTag = "settings_help_row",
        onClick = {
          onDismiss()
          onOpenHelpSupport()
        },
      )

      HorizontalDivider(
        color = tokens.hairlineBorder,
        modifier = Modifier.padding(top = 4.dp),
      )

      // Clean, Centered "About Vesper" Card
      AboutVesperCard()

      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}

@Composable
private fun AboutVesperCard() {
  val tokens = VesperTokens.colors
  val cardShape = RoundedCornerShape(18.dp)
  val logoShape = RoundedCornerShape(16.dp)

  Surface(
    color = tokens.canvasBackground.copy(alpha = 0.6f),
    shape = cardShape,
    modifier =
      Modifier
        .fillMaxWidth()
        .hairlineBorder(cardShape, tokens.hairlineBorder)
        .testTag("settings_about_vesper_card"),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier
            .size(52.dp)
            .clip(logoShape)
            .background(tokens.elevatedSurface)
            .hairlineBorder(logoShape, tokens.capsuleBorder),
      ) {
        Canvas(modifier = Modifier.size(24.dp)) {
          val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
          drawCircle(
            color = tokens.textPrimary.copy(alpha = 0.22f),
            radius = size.minDimension * 0.45f,
            style = Stroke(width = 1.1.dp.toPx()),
          )
          val path =
            Path().apply {
              moveTo(size.width * 0.22f, size.height * 0.28f)
              lineTo(size.width * 0.50f, size.height * 0.76f)
              lineTo(size.width * 0.78f, size.height * 0.28f)
            }
          drawPath(path = path, color = tokens.textPrimary, style = stroke)
          drawCircle(
            color = tokens.accentSilverBlue,
            radius = 2.1.dp.toPx(),
            center = Offset(size.width * 0.50f, size.height * 0.28f),
          )
        }
      }

      Text(
        text = stringResource(R.string.settings_about_title),
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        color = tokens.textPrimary,
        textAlign = TextAlign.Center,
      )

      Box(
        modifier =
          Modifier
            .clip(CircleShape)
            .background(tokens.userBubble)
            .hairlineBorder(CircleShape, tokens.capsuleBorder)
            .padding(horizontal = 12.dp, vertical = 4.dp),
      ) {
        Text(
          text = stringResource(R.string.settings_about_version),
          style = MaterialTheme.typography.labelSmall,
          color = tokens.accentSilverBlue,
        )
      }

      Text(
        text = stringResource(R.string.settings_about_tagline),
        style = MaterialTheme.typography.bodySmall,
        color = tokens.textSecondary,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun SettingsActionRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  statusBadge: String?,
  statusActive: Boolean,
  testTag: String,
  onClick: () -> Unit,
) {
  val tokens = VesperTokens.colors
  val shape = RoundedCornerShape(16.dp)
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier =
      Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clip(shape)
        .background(tokens.canvasBackground.copy(alpha = 0.55f))
        .hairlineBorder(shape, tokens.hairlineBorder)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 12.dp)
        .testTag(testTag),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier =
        Modifier
          .size(38.dp)
          .clip(CircleShape)
          .background(tokens.userBubble),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tokens.textPrimary,
        modifier = Modifier.size(18.dp),
      )
    }
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        color = tokens.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = tokens.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (statusBadge != null) {
      Text(
        text = statusBadge,
        style = MaterialTheme.typography.labelSmall,
        color = if (statusActive) tokens.statusGreen else tokens.accentSilverBlue,
      )
    }
    Icon(
      imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
      contentDescription = null,
      tint = tokens.textSecondary,
      modifier = Modifier.size(18.dp),
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FreeAiKeysSheet(
  currentKeys: FreeAiKeys,
  onSave: (String, String, String, String) -> Unit,
  onClear: () -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VesperTokens.colors
  var geminiInput by remember(currentKeys) { mutableStateOf(currentKeys.geminiKey) }
  var perplexityInput by remember(currentKeys) { mutableStateOf(currentKeys.perplexityKey) }
  var openRouterInput by remember(currentKeys) { mutableStateOf(currentKeys.openRouterOrGroqKey) }
  var safeBrowsingInput by remember(currentKeys) { mutableStateOf(currentKeys.safeBrowsingKey) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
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
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 24.dp, vertical = 14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Key,
            contentDescription = null,
            tint = tokens.accentSilverBlue,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = stringResource(R.string.keys_title),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.textPrimary,
          )
        }
        if (currentKeys.hasAnyKey) {
          Box(
            modifier =
              Modifier
                .clip(CircleShape)
                .background(tokens.userBubble)
                .hairlineBorder(CircleShape, tokens.hairlineBorder)
                .padding(horizontal = 10.dp, vertical = 4.dp),
          ) {
            Text(
              text = stringResource(R.string.keys_saved_badge),
              style = MaterialTheme.typography.bodySmall,
              color = tokens.statusGreen,
            )
          }
        }
      }

      Text(
        text = stringResource(R.string.keys_subtitle),
        style = MaterialTheme.typography.bodySmall,
        color = tokens.textSecondary,
      )

      HorizontalDivider(color = tokens.hairlineBorder)

      EncryptedKeyInputField(
        label = stringResource(R.string.keys_gemini_label),
        placeholder = stringResource(R.string.keys_gemini_hint),
        value = geminiInput,
        onValueChange = { geminiInput = it },
        testTag = "gemini_key_input",
      )

      EncryptedKeyInputField(
        label = stringResource(R.string.keys_perplexity_label),
        placeholder = stringResource(R.string.keys_perplexity_hint),
        value = perplexityInput,
        onValueChange = { perplexityInput = it },
        testTag = "perplexity_key_input",
      )

      EncryptedKeyInputField(
        label = stringResource(R.string.keys_openrouter_label),
        placeholder = stringResource(R.string.keys_openrouter_hint),
        value = openRouterInput,
        onValueChange = { openRouterInput = it },
        testTag = "openrouter_key_input",
      )

      EncryptedKeyInputField(
        label = stringResource(R.string.keys_safebrowsing_label),
        placeholder = stringResource(R.string.keys_safebrowsing_hint),
        value = safeBrowsingInput,
        onValueChange = { safeBrowsingInput = it },
        testTag = "safebrowsing_key_input",
      )

      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        if (currentKeys.hasAnyKey) {
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(tokens.userBubble)
                .hairlineBorder(CircleShape, tokens.capsuleBorder)
                .clickable(role = Role.Button) {
                  geminiInput = ""
                  perplexityInput = ""
                  openRouterInput = ""
                  safeBrowsingInput = ""
                  onClear()
                  onDismiss()
                }
                .padding(horizontal = 18.dp, vertical = 12.dp)
                .testTag("clear_keys_button"),
          ) {
            Text(
              text = stringResource(R.string.keys_clear),
              style = MaterialTheme.typography.labelLarge,
              color = tokens.textSecondary,
            )
          }
        }

        Button(
          onClick = {
            onSave(geminiInput, perplexityInput, openRouterInput, safeBrowsingInput)
            onDismiss()
          },
          shape = CircleShape,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = tokens.textPrimary,
              contentColor = tokens.canvasBackground,
            ),
          modifier = Modifier.weight(1f).height(48.dp).testTag("save_keys_button"),
        ) {
          Text(
            text = stringResource(R.string.keys_save),
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
    }
  }
}

@Composable
internal fun EncryptedKeyInputField(
  label: String,
  placeholder: String,
  value: String,
  onValueChange: (String) -> Unit,
  testTag: String,
) {
  val tokens = VesperTokens.colors
  var reveal by remember { mutableStateOf(false) }
  val shape = RoundedCornerShape(14.dp)

  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(text = label, style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(shape)
          .background(tokens.userBubble)
          .capsuleHairlineBorder(shape, isFocused = value.isNotEmpty())
          .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
    ) {
      Box(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
        if (value.isEmpty()) {
          Text(
            text = placeholder,
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.textMuted,
          )
        }
        BasicTextField(
          value = value,
          onValueChange = onValueChange,
          singleLine = true,
          visualTransformation =
            if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
          textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
          cursorBrush = SolidColor(tokens.accentSilverBlue),
          modifier = Modifier.fillMaxWidth().testTag(testTag),
        )
      }
      IconButton(onClick = { reveal = !reveal }, modifier = Modifier.size(48.dp)) {
        Icon(
          imageVector = if (reveal) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
          contentDescription = stringResource(R.string.vault_toggle_password_visibility),
          tint = tokens.textSecondary,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}
