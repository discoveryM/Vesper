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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.TaskNoteItem
import com.example.ui.theme.VesperTokens
import com.example.ui.theme.capsuleHairlineBorder
import com.example.ui.theme.hairlineBorder

/**
 * Persistent Tasks & Notes Drawer Sheet inside Vesper Intelligence:
 * - Shows notes/reminders auto-captured from voice & text ("Note that...", "Save note...", "Remind me to...")
 * - Checkboxes to complete tasks + delete buttons + manual add input
 * - Clean minimalist dark UI with zero decorative emojis
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksNotesSheet(
  items: List<TaskNoteItem>,
  onAddItem: (String) -> Unit,
  onToggleCompleted: (String) -> Unit,
  onDeleteItem: (String) -> Unit,
  onClearCompleted: () -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VesperTokens.colors
  var newTaskText by remember { mutableStateOf("") }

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
          .testTag("tasks_notes_sheet"),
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
          Icon(
            imageVector = Icons.Outlined.Checklist,
            contentDescription = null,
            tint = tokens.accentSilverBlue,
            modifier = Modifier.size(20.dp),
          )
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(R.string.tasks_notes_title),
              style = MaterialTheme.typography.titleMedium,
              color = tokens.textPrimary,
            )
            Text(
              text = stringResource(R.string.tasks_notes_subtitle),
              style = MaterialTheme.typography.bodySmall,
              color = tokens.textSecondary,
            )
          }
        }

        if (items.any { it.isCompleted }) {
          Box(
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(tokens.userBubble)
                .hairlineBorder(CircleShape, tokens.capsuleBorder)
                .clickable(role = Role.Button, onClick = onClearCompleted)
                .padding(horizontal = 12.dp, vertical = 6.dp),
          ) {
            Text(
              text = stringResource(R.string.tasks_clear_completed),
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textSecondary,
            )
          }
        }
      }

      HorizontalDivider(color = tokens.hairlineBorder)

      // Add Manual Task / Note Row
      val inputShape = RoundedCornerShape(16.dp)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Box(
          modifier =
            Modifier
              .weight(1f)
              .clip(inputShape)
              .background(tokens.canvasBackground.copy(alpha = 0.7f))
              .capsuleHairlineBorder(inputShape, isFocused = newTaskText.isNotEmpty())
              .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
          if (newTaskText.isEmpty()) {
            Text(
              text = stringResource(R.string.tasks_add_hint),
              style = MaterialTheme.typography.bodySmall,
              color = tokens.textMuted,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          BasicTextField(
            value = newTaskText,
            onValueChange = { newTaskText = it },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
            cursorBrush = SolidColor(tokens.accentSilverBlue),
            modifier = Modifier.fillMaxWidth().testTag("tasks_add_input"),
          )
        }

        Button(
          onClick = {
            if (newTaskText.isNotBlank()) {
              onAddItem(newTaskText)
              newTaskText = ""
            }
          },
          enabled = newTaskText.isNotBlank(),
          shape = CircleShape,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = tokens.textPrimary,
              contentColor = tokens.canvasBackground,
              disabledContainerColor = tokens.userBubble,
              disabledContentColor = tokens.textMuted,
            ),
          modifier = Modifier.height(44.dp).testTag("tasks_add_button"),
        ) {
          Text(text = stringResource(R.string.personal_intel_add_cta), style = MaterialTheme.typography.labelLarge)
        }
      }

      if (items.isEmpty()) {
        val emptyShape = RoundedCornerShape(16.dp)
        Surface(
          color = tokens.canvasBackground.copy(alpha = 0.55f),
          shape = emptyShape,
          modifier = Modifier.fillMaxWidth().hairlineBorder(emptyShape, tokens.hairlineBorder),
        ) {
          Text(
            text = stringResource(R.string.tasks_notes_empty),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
            modifier = Modifier.padding(16.dp),
          )
        }
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          items.forEach { item ->
            val rowShape = RoundedCornerShape(16.dp)
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(rowShape)
                  .background(tokens.canvasBackground.copy(alpha = 0.6f))
                  .hairlineBorder(
                    rowShape,
                    if (item.isCompleted) tokens.hairlineBorder.copy(alpha = 0.45f)
                    else tokens.hairlineBorder,
                  )
                  .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                  .testTag("task_item_${item.id}"),
            ) {
              IconButton(
                onClick = { onToggleCompleted(item.id) },
                modifier = Modifier.size(44.dp).testTag("task_checkbox_${item.id}"),
              ) {
                Icon(
                  imageVector =
                    if (item.isCompleted) Icons.Outlined.CheckBox
                    else Icons.Outlined.CheckBoxOutlineBlank,
                  contentDescription = if (item.isCompleted) "Completed" else "Incomplete",
                  tint = if (item.isCompleted) tokens.statusGreen else tokens.accentSilverBlue,
                  modifier = Modifier.size(20.dp),
                )
              }

              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = item.text,
                  style =
                    MaterialTheme.typography.bodyMedium.copy(
                      textDecoration =
                        if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                  color = if (item.isCompleted) tokens.textMuted else tokens.textPrimary,
                )
                Text(
                  text = item.kind.uppercase(),
                  style = MaterialTheme.typography.labelSmall,
                  color = tokens.textSecondary,
                )
              }

              IconButton(
                onClick = { onDeleteItem(item.id) },
                modifier = Modifier.size(44.dp).testTag("task_delete_${item.id}"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.DeleteOutline,
                  contentDescription = stringResource(R.string.cd_delete_memory_fact),
                  tint = tokens.textSecondary,
                  modifier = Modifier.size(18.dp),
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
