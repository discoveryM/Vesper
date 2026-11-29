package com.example.ui.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Assistant
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.hardware.DeviceHealthDiagnostics
import com.example.hardware.DeviceHealthSnapshot
import com.example.ui.theme.VesperTokens
import com.example.ui.theme.capsuleHairlineBorder
import com.example.ui.theme.hairlineBorder

/**
 * Unified "Vesper Intelligence" Hub combining:
 * 1. Personal Intelligence (Memory Vault & Context)
 * 2. Knowledge Vault ("Ask My Docs")
 * 3. Tasks & Notes Drawer
 * 4. Long-Press Home Screen Assist
 * 5. Live Closed Captions & Translator
 * 6. Smart Routines & Receipt-to-Excel Logger
 * 7. Device Health & Performance Diagnostics
 * 8. Smart Clipboard Action Pill consent toggle
 * Clean minimalist dark UI with zero decorative emojis.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VesperIntelligenceHubSheet(
  personalIntelligenceEnabled: Boolean,
  savedMemoriesCount: Int,
  knowledgeVaultEnabled: Boolean,
  knowledgeDocsCount: Int,
  tasksCount: Int,
  isDefaultAssistantActive: Boolean,
  smartClipboardConsent: Boolean,
  deviceHealth: DeviceHealthSnapshot,
  onOpenPersonalIntelligence: () -> Unit,
  onOpenKnowledgeVault: () -> Unit,
  onOpenTasksNotes: () -> Unit,
  onOpenQuickScreenAssist: () -> Unit,
  onOpenLiveCaptions: () -> Unit,
  onToggleSmartClipboard: (Boolean) -> Unit,
  onLogReceiptToExcel: (String, Uri?) -> Unit,
  onRunRoutineCommand: (String) -> Unit,
  onRunQuickOptimization: () -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val tokens = VesperTokens.colors
  var showReceiptRoutinesPanel by remember { mutableStateOf(false) }
  var receiptText by remember { mutableStateOf("") }
  var pickedReceiptUri by remember { mutableStateOf<Uri?>(null) }

  val receiptPhotoLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        pickedReceiptUri = uri
      }
    }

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
          .testTag("vesper_intelligence_hub_sheet"),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.AutoAwesome,
          contentDescription = null,
          tint = tokens.accentSilverBlue,
          modifier = Modifier.size(20.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = stringResource(R.string.vesper_hub_title),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.textPrimary,
          )
          Text(
            text = stringResource(R.string.vesper_hub_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
          )
        }
      }

      HorizontalDivider(color = tokens.hairlineBorder)

      HubFeatureCard(
        icon = Icons.Outlined.Psychology,
        title = stringResource(R.string.hub_personal_intelligence_title),
        subtitle = stringResource(R.string.hub_personal_intelligence_subtitle),
        badge =
          when {
            !personalIntelligenceEnabled -> "OFF"
            savedMemoriesCount > 0 -> "$savedMemoriesCount SAVED"
            else -> "ACTIVE"
          },
        badgePositive = personalIntelligenceEnabled,
        testTag = "hub_personal_intelligence_card",
        onClick = {
          onDismiss()
          onOpenPersonalIntelligence()
        },
      )

      HubFeatureCard(
        icon = Icons.Outlined.MenuBook,
        title = stringResource(R.string.knowledge_vault_title),
        subtitle = stringResource(R.string.knowledge_vault_subtitle),
        badge =
          when {
            knowledgeDocsCount > 0 && knowledgeVaultEnabled -> "$knowledgeDocsCount DOCS"
            knowledgeDocsCount > 0 -> "PAUSED"
            else -> "ASK DOCS"
          },
        badgePositive = knowledgeVaultEnabled && knowledgeDocsCount > 0,
        testTag = "hub_knowledge_vault_card",
        onClick = {
          onDismiss()
          onOpenKnowledgeVault()
        },
      )

      HubFeatureCard(
        icon = Icons.Outlined.Checklist,
        title = stringResource(R.string.tasks_notes_title),
        subtitle = stringResource(R.string.tasks_notes_subtitle),
        badge = if (tasksCount > 0) "$tasksCount OPEN" else "LIST",
        badgePositive = tasksCount > 0,
        testTag = "hub_tasks_notes_card",
        onClick = {
          onDismiss()
          onOpenTasksNotes()
        },
      )

      HubFeatureCard(
        icon = Icons.Outlined.Assistant,
        title = stringResource(R.string.hub_screen_assist_title),
        subtitle = stringResource(R.string.hub_screen_assist_subtitle),
        badge = if (isDefaultAssistantActive) "DEFAULT" else "ASSIST",
        badgePositive = isDefaultAssistantActive,
        testTag = "hub_screen_assist_card",
        onClick = {
          onDismiss()
          onOpenQuickScreenAssist()
        },
      )

      HubFeatureCard(
        icon = Icons.Outlined.ClosedCaption,
        title = stringResource(R.string.hub_live_captions_title),
        subtitle = stringResource(R.string.hub_live_captions_subtitle),
        badge = "REAL-TIME",
        badgePositive = true,
        testTag = "hub_live_captions_card",
        onClick = {
          onDismiss()
          onOpenLiveCaptions()
        },
      )

      HubFeatureCard(
        icon = Icons.Outlined.ReceiptLong,
        title = stringResource(R.string.hub_routines_receipt_title),
        subtitle = stringResource(R.string.hub_routines_receipt_subtitle),
        badge = if (showReceiptRoutinesPanel) "OPEN" else "XLSX",
        badgePositive = showReceiptRoutinesPanel,
        testTag = "hub_routines_receipt_card",
        onClick = { showReceiptRoutinesPanel = !showReceiptRoutinesPanel },
      )

      AnimatedVisibility(visible = showReceiptRoutinesPanel) {
        val panelShape = RoundedCornerShape(18.dp)
        Surface(
          color = tokens.canvasBackground.copy(alpha = 0.7f),
          shape = panelShape,
          modifier =
            Modifier
              .fillMaxWidth()
              .hairlineBorder(panelShape, tokens.capsuleBorder)
              .testTag("hub_receipt_routines_panel"),
        ) {
          Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().padding(16.dp),
          ) {
            Text(
              text = stringResource(R.string.hub_receipt_logger_header),
              style = MaterialTheme.typography.labelLarge,
              color = tokens.textPrimary,
            )

            val fieldShape = RoundedCornerShape(14.dp)
            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(fieldShape)
                  .background(tokens.elevatedSurface)
                  .capsuleHairlineBorder(fieldShape, isFocused = receiptText.isNotEmpty())
                  .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
              if (receiptText.isEmpty()) {
                Text(
                  text = stringResource(R.string.hub_receipt_input_hint),
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.textMuted,
                )
              }
              BasicTextField(
                value = receiptText,
                onValueChange = { receiptText = it },
                minLines = 2,
                maxLines = 5,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
                cursorBrush = SolidColor(tokens.accentSilverBlue),
                modifier = Modifier.fillMaxWidth().testTag("hub_receipt_text_input"),
              )
            }

            Row(
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier =
                  Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(tokens.userBubble)
                    .hairlineBorder(
                      CircleShape,
                      if (pickedReceiptUri != null) tokens.focusedBorder else tokens.capsuleBorder,
                    )
                    .clickable(role = Role.Button) {
                      receiptPhotoLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                      )
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("hub_attach_receipt_photo"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.PhotoLibrary,
                  contentDescription = null,
                  tint =
                    if (pickedReceiptUri != null) tokens.statusGreen else tokens.accentSilverBlue,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text =
                    if (pickedReceiptUri != null) stringResource(R.string.hub_receipt_photo_attached)
                    else stringResource(R.string.hub_receipt_photo_cta),
                  style = MaterialTheme.typography.labelMedium,
                  color = tokens.textPrimary,
                )
              }

              Button(
                onClick = {
                  onLogReceiptToExcel(receiptText, pickedReceiptUri)
                  onDismiss()
                },
                enabled = receiptText.isNotBlank() || pickedReceiptUri != null,
                shape = CircleShape,
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = tokens.textPrimary,
                    contentColor = tokens.canvasBackground,
                    disabledContainerColor = tokens.userBubble,
                    disabledContentColor = tokens.textMuted,
                  ),
                modifier = Modifier.weight(1f).height(48.dp).testTag("hub_generate_excel_button"),
              ) {
                Text(
                  text = stringResource(R.string.hub_generate_excel_cta),
                  style = MaterialTheme.typography.labelLarge,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }

            HorizontalDivider(color = tokens.hairlineBorder)

            Text(
              text = stringResource(R.string.hub_smart_routines_header),
              style = MaterialTheme.typography.labelLarge,
              color = tokens.textPrimary,
            )

            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              RoutineQuickChip(
                icon = Icons.Outlined.WbSunny,
                label = stringResource(R.string.hub_routine_briefing),
                testTag = "hub_routine_briefing",
                modifier = Modifier.weight(1f),
                onClick = {
                  onDismiss()
                  onRunRoutineCommand(
                    "Give me a crisp Morning Briefing based on my Personal Intelligence context, priorities, and top focus items for today.",
                  )
                },
              )
              RoutineQuickChip(
                icon = Icons.Outlined.Bolt,
                label = stringResource(R.string.hub_routine_unread),
                testTag = "hub_routine_unread",
                modifier = Modifier.weight(1f),
                onClick = {
                  onDismiss()
                  onRunRoutineCommand("Check my unread notifications and summarize urgent messages")
                },
              )
              RoutineQuickChip(
                icon = Icons.Outlined.Shield,
                label = stringResource(R.string.hub_routine_audit),
                testTag = "hub_routine_audit",
                modifier = Modifier.weight(1f),
                onClick = {
                  onDismiss()
                  onRunRoutineCommand("Do a full security scan of my phone")
                },
              )
            }
          }
        }
      }

      // Smart Clipboard Action Pill Permission Card
      val clipShape = RoundedCornerShape(18.dp)
      Surface(
        color = tokens.canvasBackground.copy(alpha = 0.6f),
        shape = clipShape,
        modifier =
          Modifier
            .fillMaxWidth()
            .hairlineBorder(clipShape, if (smartClipboardConsent) tokens.focusedBorder else tokens.hairlineBorder)
            .testTag("hub_smart_clipboard_card"),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier =
            Modifier
              .fillMaxWidth()
              .clickable(role = Role.Switch) { onToggleSmartClipboard(!smartClipboardConsent) }
              .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(38.dp).clip(CircleShape).background(tokens.userBubble),
          ) {
            Icon(
              imageVector = Icons.Outlined.ContentPaste,
              contentDescription = null,
              tint = if (smartClipboardConsent) tokens.statusGreen else tokens.accentSilverBlue,
              modifier = Modifier.size(18.dp),
            )
          }
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(R.string.clipboard_setting_title),
              style = MaterialTheme.typography.bodyMedium,
              color = tokens.textPrimary,
            )
            Text(
              text = stringResource(R.string.clipboard_setting_desc),
              style = MaterialTheme.typography.bodySmall,
              color = tokens.textSecondary,
            )
          }
          Switch(
            checked = smartClipboardConsent,
            onCheckedChange = onToggleSmartClipboard,
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = tokens.canvasBackground,
                checkedTrackColor = tokens.accentSilverBlue,
                uncheckedThumbColor = tokens.textSecondary,
                uncheckedTrackColor = tokens.userBubble,
              ),
            modifier = Modifier.testTag("hub_smart_clipboard_switch"),
          )
        }
      }

      // Device Health & Performance Diagnostics Card
      val healthShape = RoundedCornerShape(18.dp)
      Surface(
        color = tokens.canvasBackground.copy(alpha = 0.72f),
        shape = healthShape,
        modifier =
          Modifier
            .fillMaxWidth()
            .hairlineBorder(healthShape, tokens.capsuleBorder)
            .testTag("device_health_card"),
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = stringResource(R.string.device_health_title),
              style = MaterialTheme.typography.titleSmall,
              color = tokens.textPrimary,
            )
            Text(
              text =
                if (deviceHealth.isOnline) "${deviceHealth.connectionType} • ${deviceHealth.connectionSpeedLabel}"
                else "Offline",
              style = MaterialTheme.typography.labelSmall,
              color = if (deviceHealth.isOnline) tokens.statusGreen else tokens.textSecondary,
            )
          }

          Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            DeviceMetricTile(
              icon = Icons.Outlined.BatteryChargingFull,
              label = "Battery",
              value =
                if (deviceHealth.isCharging) "${deviceHealth.batteryPercent}% • Charging"
                else "${deviceHealth.batteryPercent}% • On Battery",
              modifier = Modifier.weight(1f),
            )
            DeviceMetricTile(
              icon = Icons.Outlined.Speed,
              label = "Network Speed",
              value = deviceHealth.connectionSpeedLabel,
              modifier = Modifier.weight(1f),
            )
          }

          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Storage,
                  contentDescription = null,
                  tint = tokens.accentSilverBlue,
                  modifier = Modifier.size(15.dp),
                )
                Text(
                  text = stringResource(R.string.device_health_storage_label),
                  style = MaterialTheme.typography.labelMedium,
                  color = tokens.textSecondary,
                )
              }
              Text(
                text = "${deviceHealth.storageUsedLabel} / ${deviceHealth.storageTotalLabel}",
                style = MaterialTheme.typography.labelMedium,
                color = tokens.textPrimary,
              )
            }

            LinearProgressIndicator(
              progress = { deviceHealth.storageUsedFraction },
              color = tokens.accentSilverBlue,
              trackColor = tokens.userBubble,
              modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            )
          }

          Button(
            onClick = {
              onRunQuickOptimization()
              DeviceHealthDiagnostics.openStorageSettings(context)
            },
            shape = CircleShape,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = tokens.userBubble,
                contentColor = tokens.accentSilverBlue,
              ),
            modifier =
              Modifier
                .fillMaxWidth()
                .height(48.dp)
                .hairlineBorder(CircleShape, tokens.capsuleBorder)
                .testTag("device_health_optimize_button"),
          ) {
            Text(
              text = stringResource(R.string.device_health_optimize_cta),
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}

@Composable
private fun DeviceMetricTile(
  icon: ImageVector,
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  val tokens = VesperTokens.colors
  val tileShape = RoundedCornerShape(14.dp)
  Column(
    verticalArrangement = Arrangement.spacedBy(4.dp),
    modifier =
      modifier
        .clip(tileShape)
        .background(tokens.elevatedSurface)
        .hairlineBorder(tileShape, tokens.hairlineBorder)
        .padding(12.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tokens.accentSilverBlue,
        modifier = Modifier.size(14.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = tokens.textSecondary,
      )
    }
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium,
      color = tokens.textPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun HubFeatureCard(
  icon: ImageVector,
  title: String,
  subtitle: String,
  badge: String,
  badgePositive: Boolean,
  testTag: String,
  onClick: () -> Unit,
) {
  val tokens = VesperTokens.colors
  val cardShape = RoundedCornerShape(18.dp)
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier =
      Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clip(cardShape)
        .background(tokens.canvasBackground.copy(alpha = 0.6f))
        .hairlineBorder(cardShape, tokens.hairlineBorder)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 14.dp)
        .testTag(testTag),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier =
        Modifier
          .size(40.dp)
          .clip(CircleShape)
          .background(tokens.userBubble),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tokens.accentSilverBlue,
        modifier = Modifier.size(20.dp),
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
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Text(
      text = badge,
      style = MaterialTheme.typography.labelSmall,
      color = if (badgePositive) tokens.statusGreen else tokens.accentSilverBlue,
    )
    Icon(
      imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
      contentDescription = null,
      tint = tokens.textSecondary,
      modifier = Modifier.size(18.dp),
    )
  }
}

@Composable
private fun RoutineQuickChip(
  icon: ImageVector,
  label: String,
  testTag: String,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val tokens = VesperTokens.colors
  val chipShape = RoundedCornerShape(14.dp)
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(chipShape)
        .background(tokens.elevatedSurface)
        .hairlineBorder(chipShape, tokens.capsuleBorder)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 8.dp, vertical = 10.dp)
        .testTag(testTag),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = tokens.accentSilverBlue,
      modifier = Modifier.size(17.dp),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = tokens.textPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
