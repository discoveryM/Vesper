package com.example.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.VesperPersonalizationPrefs
import com.example.ui.theme.VesperTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonalizationSheet(
  prefs: VesperPersonalizationPrefs,
  onUpdate: (VesperPersonalizationPrefs) -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VesperTokens.colors
  var instructions by remember(prefs.customInstructions) { mutableStateOf(prefs.customInstructions) }
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = tokens.elevatedSurface,
    contentColor = tokens.textPrimary,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("Personalization", style = MaterialTheme.typography.titleLarge)
      Text("Choose how Vesper responds. Changes are saved automatically.", style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
      HorizontalDivider(color = tokens.hairlineBorder)
      ChoiceRow("Personality", prefs.personality, listOf("Balanced", "Professional", "Creative", "Analytical", "Casual")) { onUpdate(prefs.copy(personality = it)) }
      ChoiceRow("Response length", prefs.responseLength, listOf("Concise", "Balanced", "Detailed")) { onUpdate(prefs.copy(responseLength = it)) }
      ChoiceRow("Tone", prefs.tone, listOf("Friendly", "Direct", "Formal", "Playful")) { onUpdate(prefs.copy(tone = it)) }
      ChoiceRow("Preferred language", prefs.language, listOf("Auto", "English", "Hindi", "Assamese")) { onUpdate(prefs.copy(language = it)) }
      HorizontalDivider(color = tokens.hairlineBorder)
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Use emojis", style = MaterialTheme.typography.bodyMedium)
          Text("Allow occasional emoji in replies", style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
        }
        Switch(checked = prefs.useEmojis, onCheckedChange = { onUpdate(prefs.copy(useEmojis = it)) })
      }
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Suggest next steps", style = MaterialTheme.typography.bodyMedium)
          Text("Offer a useful next action when appropriate", style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
        }
        Switch(checked = prefs.suggestNextSteps, onCheckedChange = { onUpdate(prefs.copy(suggestNextSteps = it)) })
      }
      OutlinedTextField(
        value = instructions,
        onValueChange = { instructions = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Custom instructions") },
        supportingText = { Text("Up to 1,200 characters. Avoid adding passwords or private secrets.") },
        minLines = 3,
        maxLines = 5,
      )
      TextButton(onClick = { onUpdate(prefs.copy(customInstructions = instructions.take(1200))) }, modifier = Modifier.fillMaxWidth()) {
        Text("Save custom instructions")
      }
      Spacer(Modifier.height(18.dp))
    }
  }
}

@Composable
private fun ChoiceRow(title: String, selected: String, options: List<String>, onSelect: (String) -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
      options.forEach { option ->
        TextButton(onClick = { onSelect(option) }) {
          Text(if (option == selected) "✓ $option" else option, style = MaterialTheme.typography.labelSmall)
        }
      }
    }
  }
}
