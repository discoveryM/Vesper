package com.example.ui.home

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.hardware.HyperPermissionType
import com.example.hardware.openHyperPermissionSetting
import com.example.ui.theme.VesperTokens
import com.example.ui.theme.hairlineBorder

/**
 * Advanced Features Sheet inside Settings:
 * - Master Switch: "Enable Hyper Mode"
 * - Dedicated Toggle Card: "🛡️ Live Caller ID & Spam Guard" + Grant Permission + Simulate Incoming Unknown Call
 * - 4 Interactive Permission Cards (Phone Control, Message Reader, Background Execution, App & File Bridge)
 * - Restricted Settings Guide tip card with direct App Info launcher
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedFeaturesSheet(
  hyperModeEnabled: Boolean,
  callerIdGuardEnabled: Boolean,
  isCallScreeningPermissionActive: Boolean,
  isAccessibilityActive: Boolean,
  isNotificationAccessActive: Boolean,
  isBatteryUnrestrictedActive: Boolean,
  isAppFileBridgeActive: Boolean,
  virusTotalKey: String = "",
  focusCallerIdSection: Boolean = false,
  onToggleHyperMode: (Boolean) -> Unit,
  onToggleCallerIdGuard: (Boolean) -> Unit,
  onGrantCallerIdPermission: () -> Unit,
  onSimulateIncomingCall: () -> Unit,
  onEnableAppFileBridge: () -> Unit,
  onSaveVirusTotalKey: (String) -> Unit = {},
  onRunPhoneSecurityAudit: () -> Unit = {},
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val tokens = VesperTokens.colors
  val scrollState = rememberScrollState()
  var virusTotalInput by remember(virusTotalKey) { mutableStateOf(virusTotalKey) }
  var virusTotalSavedNotice by remember { mutableStateOf(false) }

  LaunchedEffect(focusCallerIdSection) {
    if (focusCallerIdSection) {
      scrollState.animateScrollTo(140)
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
      verticalArrangement = Arrangement.spacedBy(14.dp),
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(scrollState)
          .navigationBarsPadding()
          .padding(horizontal = 24.dp, vertical = 14.dp)
          .testTag("advanced_features_sheet"),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = stringResource(R.string.advanced_features_title),
          style = MaterialTheme.typography.titleMedium,
          color = tokens.textPrimary,
        )
        Text(
          text = stringResource(R.string.advanced_features_subtitle),
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textSecondary,
        )
      }

      HorizontalDivider(color = tokens.hairlineBorder)

      // Master Switch: Enable Hyper Mode
      val switchCardShape = RoundedCornerShape(18.dp)
      Surface(
        color = tokens.canvasBackground.copy(alpha = 0.65f),
        shape = switchCardShape,
        modifier =
          Modifier
            .fillMaxWidth()
            .hairlineBorder(
              switchCardShape,
              if (hyperModeEnabled) tokens.focusedBorder else tokens.capsuleBorder,
            )
            .testTag("hyper_mode_master_card"),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier =
            Modifier
              .fillMaxWidth()
              .clickable(role = Role.Switch) { onToggleHyperMode(!hyperModeEnabled) }
              .padding(horizontal = 16.dp, vertical = 14.dp),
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
              imageVector = Icons.Outlined.Bolt,
              contentDescription = null,
              tint = if (hyperModeEnabled) tokens.accentSilverBlue else tokens.textSecondary,
              modifier = Modifier.size(20.dp),
            )
          }
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(R.string.advanced_enable_hyper_mode),
              style = MaterialTheme.typography.bodyMedium,
              color = tokens.textPrimary,
            )
            Text(
              text = stringResource(R.string.advanced_enable_hyper_mode_desc),
              style = MaterialTheme.typography.bodySmall,
              color = tokens.textSecondary,
            )
          }
          Switch(
            checked = hyperModeEnabled,
            onCheckedChange = onToggleHyperMode,
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = tokens.canvasBackground,
                checkedTrackColor = tokens.accentSilverBlue,
                uncheckedThumbColor = tokens.textSecondary,
                uncheckedTrackColor = tokens.userBubble,
              ),
            modifier = Modifier.testTag("hyper_mode_master_switch"),
          )
        }
      }

      // Dedicated Toggle Card: 🛡️ Live Caller ID & Spam Guard
      val callerIdEffectiveActive = callerIdGuardEnabled || isCallScreeningPermissionActive
      val callerCardShape = RoundedCornerShape(18.dp)
      Surface(
        color = tokens.canvasBackground.copy(alpha = 0.65f),
        shape = callerCardShape,
        modifier =
          Modifier
            .fillMaxWidth()
            .hairlineBorder(
              callerCardShape,
              when {
                focusCallerIdSection -> Color(0xFF3B82F6)
                callerIdEffectiveActive -> tokens.focusedBorder
                else -> tokens.capsuleBorder
              },
              width = if (focusCallerIdSection) 1.5.dp else 1.dp,
            )
            .testTag("caller_id_settings_card"),
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
              Modifier
                .fillMaxWidth()
                .clickable(role = Role.Switch) { onToggleCallerIdGuard(!callerIdGuardEnabled) },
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
                imageVector = Icons.Outlined.Shield,
                contentDescription = null,
                tint =
                  if (callerIdEffectiveActive) Color(0xFF3B82F6) else tokens.textSecondary,
                modifier = Modifier.size(20.dp),
              )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = stringResource(R.string.caller_id_card_title),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textPrimary,
              )
              Text(
                text = stringResource(R.string.caller_id_card_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary,
              )
            }
            Switch(
              checked = callerIdGuardEnabled,
              onCheckedChange = onToggleCallerIdGuard,
              colors =
                SwitchDefaults.colors(
                  checkedThumbColor = tokens.canvasBackground,
                  checkedTrackColor = Color(0xFF3B82F6),
                  uncheckedThumbColor = tokens.textSecondary,
                  uncheckedTrackColor = tokens.userBubble,
                ),
              modifier = Modifier.testTag("caller_id_toggle_switch"),
            )
          }

          Button(
            onClick = onGrantCallerIdPermission,
            shape = CircleShape,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = if (isCallScreeningPermissionActive) tokens.userBubble else tokens.textPrimary,
                contentColor = if (isCallScreeningPermissionActive) tokens.textPrimary else tokens.canvasBackground,
              ),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("grant_caller_id_button"),
          ) {
            Text(
              text = stringResource(R.string.caller_id_grant_permission),
              style = MaterialTheme.typography.labelLarge,
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier =
              Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(tokens.userBubble)
                .hairlineBorder(CircleShape, tokens.capsuleBorder)
                .clickable(role = Role.Button) {
                  onDismiss()
                  onSimulateIncomingCall()
                }
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("simulate_incoming_call_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.PhoneInTalk,
              contentDescription = null,
              tint = tokens.accentSilverBlue,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(
              text = stringResource(R.string.caller_id_simulate_call),
              style = MaterialTheme.typography.labelMedium,
              color = tokens.accentSilverBlue,
            )
          }
        }
      }

      // Vesper Security Shield: VirusTotal Hash Scanner (Optional Key)
      val hasVtKey = virusTotalKey.isNotBlank()
      val vtCardShape = RoundedCornerShape(18.dp)
      Surface(
        color = tokens.canvasBackground.copy(alpha = 0.65f),
        shape = vtCardShape,
        modifier =
          Modifier
            .fillMaxWidth()
            .hairlineBorder(vtCardShape, if (hasVtKey) tokens.focusedBorder else tokens.capsuleBorder)
            .testTag("virustotal_settings_card"),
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
                  .size(38.dp)
                  .clip(CircleShape)
                  .background(tokens.userBubble),
            ) {
              Icon(
                imageVector = Icons.Outlined.VerifiedUser,
                contentDescription = null,
                tint = if (hasVtKey) tokens.statusGreen else tokens.accentSilverBlue,
                modifier = Modifier.size(19.dp),
              )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = stringResource(R.string.shield_vt_card_title),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textPrimary,
              )
              Text(
                text = stringResource(R.string.shield_vt_card_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary,
              )
            }
            Box(
              modifier =
                Modifier
                  .clip(CircleShape)
                  .background(tokens.elevatedSurface)
                  .hairlineBorder(
                    CircleShape,
                    if (hasVtKey) tokens.statusGreen.copy(alpha = 0.45f) else tokens.hairlineBorder,
                  )
                  .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
              Text(
                text =
                  if (hasVtKey) stringResource(R.string.shield_vt_saved_status)
                  else stringResource(R.string.shield_vt_metadata_status),
                style = MaterialTheme.typography.labelSmall,
                color = if (hasVtKey) tokens.statusGreen else tokens.accentSilverBlue,
              )
            }
          }

          EncryptedKeyInputField(
            label = stringResource(R.string.shield_vt_key_label),
            placeholder = stringResource(R.string.shield_vt_key_hint),
            value = virusTotalInput,
            onValueChange = {
              virusTotalInput = it
              virusTotalSavedNotice = false
            },
            testTag = "virustotal_key_input",
          )

          Button(
            onClick = {
              onSaveVirusTotalKey(virusTotalInput)
              virusTotalSavedNotice = true
            },
            shape = CircleShape,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = tokens.textPrimary,
                contentColor = tokens.canvasBackground,
              ),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_virustotal_key_button"),
          ) {
            Text(
              text =
                if (virusTotalSavedNotice) stringResource(R.string.keys_saved_badge)
                else stringResource(R.string.shield_vt_save_key),
              style = MaterialTheme.typography.labelLarge,
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier =
              Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(tokens.userBubble)
                .hairlineBorder(CircleShape, tokens.capsuleBorder)
                .clickable(role = Role.Button) {
                  onDismiss()
                  onRunPhoneSecurityAudit()
                }
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("run_phone_security_audit_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Shield,
              contentDescription = null,
              tint = tokens.accentSilverBlue,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(
              text = "Run 1-Click Phone Security Audit",
              style = MaterialTheme.typography.labelMedium,
              color = tokens.accentSilverBlue,
            )
          }
        }
      }

      // 4 Interactive Permission Cards
      PermissionCard(
        icon = Icons.Outlined.TouchApp,
        title = stringResource(R.string.perm_phone_control_title),
        description = stringResource(R.string.perm_phone_control_desc),
        isActive = isAccessibilityActive,
        testTag = "perm_card_phone_control",
        onGrantClick = { openHyperPermissionSetting(context, HyperPermissionType.ACCESSIBILITY) },
      )

      PermissionCard(
        icon = Icons.Outlined.NotificationsActive,
        title = stringResource(R.string.perm_message_reader_title),
        description = stringResource(R.string.perm_message_reader_desc),
        isActive = isNotificationAccessActive,
        testTag = "perm_card_message_reader",
        onGrantClick = {
          openHyperPermissionSetting(context, HyperPermissionType.NOTIFICATION_ACCESS)
        },
      )

      PermissionCard(
        icon = Icons.Outlined.BatteryChargingFull,
        title = stringResource(R.string.perm_background_exec_title),
        description = stringResource(R.string.perm_background_exec_desc),
        isActive = isBatteryUnrestrictedActive,
        testTag = "perm_card_battery_unrestricted",
        onGrantClick = {
          openHyperPermissionSetting(context, HyperPermissionType.BATTERY_UNRESTRICTED)
        },
      )

      PermissionCard(
        icon = Icons.Outlined.AttachFile,
        title = stringResource(R.string.perm_file_bridge_title),
        description = stringResource(R.string.perm_file_bridge_desc),
        isActive = isAppFileBridgeActive,
        testTag = "perm_card_file_bridge",
        onGrantClick = {
          onEnableAppFileBridge()
          if (isAppFileBridgeActive) {
            openHyperPermissionSetting(context, HyperPermissionType.APP_FILE_BRIDGE)
          }
        },
      )

      // Restricted Settings Guide Tip Card
      val guideShape = RoundedCornerShape(18.dp)
      Surface(
        color = tokens.userBubble.copy(alpha = 0.72f),
        shape = guideShape,
        modifier =
          Modifier
            .fillMaxWidth()
            .hairlineBorder(guideShape, tokens.capsuleBorder)
            .testTag("restricted_settings_guide_card"),
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Info,
              contentDescription = null,
              tint = tokens.accentSilverBlue,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = stringResource(R.string.restricted_guide_title),
              style = MaterialTheme.typography.labelLarge,
              color = tokens.textPrimary,
            )
          }
          Text(
            text = stringResource(R.string.restricted_guide_body),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
          )
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(tokens.elevatedSurface)
                .hairlineBorder(CircleShape, tokens.capsuleBorder)
                .clickable(role = Role.Button) {
                  openHyperPermissionSetting(context, HyperPermissionType.APP_INFO)
                }
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("restricted_guide_open_app_info"),
          ) {
            Text(
              text = stringResource(R.string.restricted_guide_cta),
              style = MaterialTheme.typography.labelMedium,
              color = tokens.accentSilverBlue,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
    }
  }
}

@Composable
private fun PermissionCard(
  icon: ImageVector,
  title: String,
  description: String,
  isActive: Boolean,
  testTag: String,
  onGrantClick: () -> Unit,
) {
  val tokens = VesperTokens.colors
  val cardShape = RoundedCornerShape(18.dp)
  Surface(
    color = tokens.canvasBackground.copy(alpha = 0.55f),
    shape = cardShape,
    modifier =
      Modifier
        .fillMaxWidth()
        .hairlineBorder(cardShape, if (isActive) tokens.focusedBorder else tokens.hairlineBorder)
        .testTag(testTag),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.fillMaxWidth().padding(14.dp),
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
              .size(36.dp)
              .clip(CircleShape)
              .background(tokens.userBubble),
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isActive) tokens.statusGreen else tokens.textPrimary,
            modifier = Modifier.size(18.dp),
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.textPrimary,
          )
          Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
          )
        }
        Box(
          modifier =
            Modifier
              .clip(CircleShape)
              .background(tokens.elevatedSurface)
              .hairlineBorder(
                CircleShape,
                if (isActive) tokens.statusGreen.copy(alpha = 0.45f) else tokens.hairlineBorder,
              )
              .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
          Text(
            text =
              if (isActive) stringResource(R.string.perm_status_active)
              else stringResource(R.string.perm_status_setup_needed),
            style = MaterialTheme.typography.labelSmall,
            color = if (isActive) tokens.statusGreen else tokens.accentSilverBlue,
          )
        }
      }

      Button(
        onClick = onGrantClick,
        shape = CircleShape,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = if (isActive) tokens.userBubble else tokens.textPrimary,
            contentColor = if (isActive) tokens.textPrimary else tokens.canvasBackground,
          ),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("${testTag}_button"),
      ) {
        Text(
          text = stringResource(R.string.perm_grant_button),
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}
