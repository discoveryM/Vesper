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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PersonalIntelligencePrefs
import com.example.data.PersonalMemoryFact
import com.example.ui.theme.VesperTokens
import com.example.ui.theme.capsuleHairlineBorder
import com.example.ui.theme.hairlineBorder

/**
 * Settings Sheet for 🧠 Personal Intelligence:
 * - Master Toggle: "Enable Personal Intelligence" (ON by default)
 * - Connected Context Toggles: "Use Past Chat History" & "Use Connected Gmail & Files Context"
 * - "What Vesper Remembers About You" Memory Manager with Add Custom Fact, Delete item, and Clear All
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalIntelligenceSheet(
  prefs: PersonalIntelligencePrefs,
  onToggleEnabled: (Boolean) -> Unit,
  onTogglePastChatHistory: (Boolean) -> Unit,
  onToggleGmailAndFiles: (Boolean) -> Unit,
  onAddCustomFact: (String) -> Unit,
  onDeleteFact: (String) -> Unit,
  onClearAllMemories: () -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VesperTokens.colors
  var customFactInput by remember { mutableStateOf("") }

  fun submitCustomFact() {
    val clean = customFactInput.trim()
    if (clean.length >= 3) {
      onAddCustomFact(clean)
      customFactInput = ""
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
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 24.dp, vertical = 14.dp)
          .testTag("personal_intelligence_sheet"),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = stringResource(R.string.personal_intel_title),
          style = MaterialTheme.typography.titleMedium,
          color = tokens.textPrimary,
        )
        Text(
          text = stringResource(R.string.personal_intel_subtitle),
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textSecondary,
        )
      }

      HorizontalDivider(color = tokens.hairlineBorder)

      // Master Toggle: Enable Personal Intelligence
      PersonalToggleCard(
        icon = Icons.Outlined.Psychology,
        title = stringResource(R.string.personal_intel_master_toggle),
        subtitle = stringResource(R.string.personal_intel_master_desc),
        checked = prefs.enabled,
        enabled = true,
        emphasized = prefs.enabled,
        testTag = "personal_intel_master_switch",
        onCheckedChange = onToggleEnabled,
      )

      // Connected Context Toggles
      PersonalToggleCard(
        icon = Icons.Outlined.History,
        title = stringResource(R.string.personal_intel_past_chats),
        subtitle = stringResource(R.string.personal_intel_past_chats_desc),
        checked = prefs.usePastChatHistory,
        enabled = prefs.enabled,
        emphasized = false,
        testTag = "personal_intel_past_chats_switch",
        onCheckedChange = onTogglePastChatHistory,
      )

      PersonalToggleCard(
        icon = Icons.Outlined.FolderOpen,
        title = stringResource(R.string.personal_intel_gmail_files),
        subtitle = stringResource(R.string.personal_intel_gmail_files_desc),
        checked = prefs.useGmailAndFilesContext,
        enabled = prefs.enabled,
        emphasized = false,
        testTag = "personal_intel_gmail_files_switch",
        onCheckedChange = onToggleGmailAndFiles,
      )

      HorizontalDivider(color = tokens.hairlineBorder)

      // "What Vesper Remembers About You" Memory Manager
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = stringResource(R.string.personal_intel_memories_header),
          style = MaterialTheme.typography.titleSmall,
          color = tokens.textPrimary,
        )
        Box(
          modifier =
            Modifier
              .clip(CircleShape)
              .background(tokens.userBubble)
              .hairlineBorder(CircleShape, tokens.hairlineBorder)
              .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
          Text(
            text = "${prefs.memories.size}",
            style = MaterialTheme.typography.labelSmall,
            color = tokens.accentSilverBlue,
          )
        }
      }

      // "+ Add Custom Fact" Input Box
      val inputShape = RoundedCornerShape(16.dp)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(inputShape)
            .background(tokens.userBubble)
            .capsuleHairlineBorder(inputShape, isFocused = customFactInput.isNotEmpty())
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
      ) {
        Box(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
          if (customFactInput.isEmpty()) {
            Text(
              text = stringResource(R.string.personal_intel_add_hint),
              style = MaterialTheme.typography.bodySmall,
              color = tokens.textMuted,
            )
          }
          BasicTextField(
            value = customFactInput,
            onValueChange = { customFactInput = it },
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
            cursorBrush = SolidColor(tokens.accentSilverBlue),
            maxLines = 2,
            keyboardOptions =
              KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
              ),
            keyboardActions = KeyboardActions(onDone = { submitCustomFact() }),
            modifier = Modifier.fillMaxWidth().testTag("personal_intel_add_input"),
          )
        }

        val canAdd = customFactInput.trim().length >= 3
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier
              .minimumInteractiveComponentSize()
              .clip(CircleShape)
              .background(if (canAdd) tokens.textPrimary else tokens.elevatedSurface)
              .hairlineBorder(CircleShape, tokens.capsuleBorder)
              .clickable(enabled = canAdd, role = Role.Button) { submitCustomFact() }
              .padding(horizontal = 14.dp, vertical = 8.dp)
              .testTag("personal_intel_add_button"),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Add,
              contentDescription = null,
              tint = if (canAdd) tokens.canvasBackground else tokens.textMuted,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = stringResource(R.string.personal_intel_add_cta),
              style = MaterialTheme.typography.labelMedium,
              color = if (canAdd) tokens.canvasBackground else tokens.textMuted,
            )
          }
        }
      }

      if (prefs.memories.isEmpty()) {
        val emptyShape = RoundedCornerShape(16.dp)
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(emptyShape)
              .background(tokens.canvasBackground.copy(alpha = 0.5f))
              .hairlineBorder(emptyShape, tokens.hairlineBorder)
              .padding(16.dp)
              .testTag("personal_intel_empty_state"),
        ) {
          Text(
            text = stringResource(R.string.personal_intel_empty),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
          )
        }
      } else {
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth().testTag("personal_intel_memory_list"),
        ) {
          prefs.memories.forEach { fact ->
            MemoryFactRow(
              fact = fact,
              onDelete = { onDeleteFact(fact.id) },
            )
          }
        }

        val clearShape = CircleShape
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .clip(clearShape)
              .background(Color(0xFFEF4444).copy(alpha = 0.12f))
              .hairlineBorder(clearShape, Color(0xFFEF4444).copy(alpha = 0.35f))
              .clickable(role = Role.Button, onClick = onClearAllMemories)
              .padding(vertical = 12.dp)
              .testTag("personal_intel_clear_all_button"),
        ) {
          Text(
            text = stringResource(R.string.personal_intel_clear_all),
            style = MaterialTheme.typography.labelLarge,
            color = Color(0xFFFCA5A5),
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}

/**
 * Quick review/undo sheet opened when tapping the "🧠 Saved to Personal Intelligence" pill
 * above a response bubble.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedMemoryQuickSheet(
  facts: List<PersonalMemoryFact>,
  onUndoAll: () -> Unit,
  onManageAll: () -> Unit,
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
      verticalArrangement = Arrangement.spacedBy(14.dp),
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 24.dp, vertical = 14.dp)
          .testTag("saved_memory_quick_sheet"),
    ) {
      Text(
        text = stringResource(R.string.personal_intel_saved_pill),
        style = MaterialTheme.typography.titleMedium,
        color = tokens.textPrimary,
      )

      facts.forEach { fact ->
        val factShape = RoundedCornerShape(14.dp)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(factShape)
              .background(tokens.canvasBackground.copy(alpha = 0.6f))
              .hairlineBorder(factShape, tokens.hairlineBorder)
              .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
          Box(
            modifier =
              Modifier
                .clip(CircleShape)
                .background(tokens.userBubble)
                .padding(horizontal = 8.dp, vertical = 3.dp),
          ) {
            Text(
              text = fact.category.uppercase(),
              style = MaterialTheme.typography.labelSmall,
              color = tokens.accentSilverBlue,
            )
          }
          Text(
            text = fact.text,
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.textPrimary,
            modifier = Modifier.weight(1f),
          )
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
              .clip(CircleShape)
              .background(tokens.userBubble)
              .hairlineBorder(CircleShape, tokens.capsuleBorder)
              .clickable(role = Role.Button) {
                onUndoAll()
                onDismiss()
              }
              .padding(vertical = 12.dp)
              .testTag("saved_memory_undo_button"),
        ) {
          Text(
            text = stringResource(R.string.personal_intel_undo),
            style = MaterialTheme.typography.labelLarge,
            color = Color(0xFFFCA5A5),
          )
        }

        Button(
          onClick = {
            onDismiss()
            onManageAll()
          },
          shape = CircleShape,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = tokens.textPrimary,
              contentColor = tokens.canvasBackground,
            ),
          modifier = Modifier.weight(1f).height(48.dp).testTag("saved_memory_manage_button"),
        ) {
          Text(
            text = stringResource(R.string.personal_intel_manage_all),
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}

@Composable
private fun PersonalToggleCard(
  icon: ImageVector,
  title: String,
  subtitle: String,
  checked: Boolean,
  enabled: Boolean,
  emphasized: Boolean,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  val tokens = VesperTokens.colors
  val cardShape = RoundedCornerShape(18.dp)
  Surface(
    color = tokens.canvasBackground.copy(alpha = 0.65f),
    shape = cardShape,
    modifier =
      Modifier
        .fillMaxWidth()
        .hairlineBorder(
          cardShape,
          if (emphasized) tokens.focusedBorder else tokens.capsuleBorder,
        ),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      modifier =
        Modifier
          .fillMaxWidth()
          .clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }
          .padding(horizontal = 16.dp, vertical = 12.dp),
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
          tint = if (checked && enabled) tokens.accentSilverBlue else tokens.textSecondary,
          modifier = Modifier.size(19.dp),
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.bodyMedium,
          color = if (enabled) tokens.textPrimary else tokens.textMuted,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = if (enabled) tokens.textSecondary else tokens.textMuted,
        )
      }
      Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors =
          SwitchDefaults.colors(
            checkedThumbColor = tokens.canvasBackground,
            checkedTrackColor = tokens.accentSilverBlue,
            uncheckedThumbColor = tokens.textSecondary,
            uncheckedTrackColor = tokens.userBubble,
          ),
        modifier = Modifier.testTag(testTag),
      )
    }
  }
}

@Composable
private fun MemoryFactRow(
  fact: PersonalMemoryFact,
  onDelete: () -> Unit,
) {
  val tokens = VesperTokens.colors
  val rowShape = RoundedCornerShape(16.dp)
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(rowShape)
        .background(tokens.canvasBackground.copy(alpha = 0.55f))
        .hairlineBorder(rowShape, tokens.hairlineBorder)
        .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
        .testTag("memory_fact_row_${fact.id}"),
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Box(
        modifier =
          Modifier
            .clip(CircleShape)
            .background(tokens.userBubble)
            .padding(horizontal = 8.dp, vertical = 2.dp),
      ) {
        Text(
          text = fact.category.uppercase(),
          style = MaterialTheme.typography.labelSmall,
          color = tokens.accentSilverBlue,
        )
      }
      Text(
        text = fact.text,
        style = MaterialTheme.typography.bodyMedium,
        color = tokens.textPrimary,
      )
    }
    IconButton(
      onClick = onDelete,
      modifier = Modifier.size(48.dp).testTag("delete_memory_${fact.id}"),
    ) {
      Icon(
        imageVector = Icons.Outlined.DeleteOutline,
        contentDescription = stringResource(R.string.cd_delete_memory_fact),
        tint = tokens.textSecondary,
        modifier = Modifier.size(19.dp),
      )
    }
  }
}
