package com.example.ui.home

import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.UploadFile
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.KnowledgeVaultPrefs
import com.example.ui.theme.VesperTokens
import com.example.ui.theme.hairlineBorder

/**
 * Knowledge Vault ("Ask My Docs") Sheet inside Vesper Intelligence:
 * - Upload & store .txt, .md, or .pdf documents locally
 * - Toggle "Use Knowledge Vault" in chat so Vesper searches and cites documents
 * - 1-tap "Quiz Me on My Docs" CTA
 * Clean minimalist dark UI with zero decorative emojis.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KnowledgeVaultSheet(
  prefs: KnowledgeVaultPrefs,
  onToggleUseInChat: (Boolean) -> Unit,
  onImportDocument: (Uri) -> Unit,
  onDeleteDocument: (String) -> Unit,
  onQuizOnDocs: () -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VesperTokens.colors

  val docPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        onImportDocument(uri)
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
          .testTag("knowledge_vault_sheet"),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.MenuBook,
          contentDescription = null,
          tint = tokens.accentSilverBlue,
          modifier = Modifier.size(20.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = stringResource(R.string.knowledge_vault_title),
            style = MaterialTheme.typography.titleMedium,
            color = tokens.textPrimary,
          )
          Text(
            text = stringResource(R.string.knowledge_vault_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
          )
        }
      }

      HorizontalDivider(color = tokens.hairlineBorder)

      // Toggle "Use Knowledge Vault" in chat
      val toggleShape = RoundedCornerShape(18.dp)
      Surface(
        color = tokens.canvasBackground.copy(alpha = 0.65f),
        shape = toggleShape,
        modifier =
          Modifier
            .fillMaxWidth()
            .hairlineBorder(toggleShape, if (prefs.useInChat) tokens.focusedBorder else tokens.capsuleBorder),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier =
            Modifier
              .fillMaxWidth()
              .clickable(role = Role.Switch) { onToggleUseInChat(!prefs.useInChat) }
              .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(R.string.knowledge_vault_use_toggle),
              style = MaterialTheme.typography.bodyMedium,
              color = tokens.textPrimary,
            )
            Text(
              text = stringResource(R.string.knowledge_vault_use_desc),
              style = MaterialTheme.typography.bodySmall,
              color = tokens.textSecondary,
            )
          }
          Switch(
            checked = prefs.useInChat,
            onCheckedChange = onToggleUseInChat,
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = tokens.canvasBackground,
                checkedTrackColor = tokens.accentSilverBlue,
                uncheckedThumbColor = tokens.textSecondary,
                uncheckedTrackColor = tokens.userBubble,
              ),
            modifier = Modifier.testTag("knowledge_vault_use_switch"),
          )
        }
      }

      // Upload Document Button (.txt, .md, .pdf)
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Button(
          onClick = {
            docPickerLauncher.launch(
              arrayOf("text/plain", "text/markdown", "application/pdf", "*/*"),
            )
          },
          shape = CircleShape,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = tokens.textPrimary,
              contentColor = tokens.canvasBackground,
            ),
          modifier = Modifier.weight(1f).height(48.dp).testTag("knowledge_vault_upload_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.UploadFile,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.knowledge_vault_upload_cta),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        if (prefs.documents.isNotEmpty()) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(tokens.userBubble)
                .hairlineBorder(CircleShape, tokens.capsuleBorder)
                .clickable(role = Role.Button) {
                  onDismiss()
                  onQuizOnDocs()
                }
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("knowledge_vault_quiz_cta"),
          ) {
            Icon(
              imageVector = Icons.Outlined.Quiz,
              contentDescription = null,
              tint = tokens.accentSilverBlue,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = stringResource(R.string.knowledge_vault_quiz_cta),
              style = MaterialTheme.typography.labelMedium,
              color = tokens.accentSilverBlue,
            )
          }
        }
      }

      Text(
        text = stringResource(R.string.knowledge_vault_saved_header, prefs.documents.size),
        style = MaterialTheme.typography.labelMedium,
        color = tokens.textSecondary,
      )

      if (prefs.documents.isEmpty()) {
        val emptyShape = RoundedCornerShape(16.dp)
        Surface(
          color = tokens.canvasBackground.copy(alpha = 0.55f),
          shape = emptyShape,
          modifier = Modifier.fillMaxWidth().hairlineBorder(emptyShape, tokens.hairlineBorder),
        ) {
          Text(
            text = stringResource(R.string.knowledge_vault_empty),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
            modifier = Modifier.padding(16.dp),
          )
        }
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          prefs.documents.forEach { doc ->
            val docShape = RoundedCornerShape(16.dp)
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(docShape)
                  .background(tokens.canvasBackground.copy(alpha = 0.6f))
                  .hairlineBorder(docShape, tokens.hairlineBorder)
                  .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                  .testTag("knowledge_doc_${doc.fileName}"),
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
                  imageVector = Icons.Outlined.Description,
                  contentDescription = null,
                  tint = tokens.accentSilverBlue,
                  modifier = Modifier.size(16.dp),
                )
              }
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = doc.fileName,
                  style = MaterialTheme.typography.bodyMedium,
                  color = tokens.textPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${doc.extension} • ${doc.sizeLabel} • ${doc.contentText.length} chars indexed",
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.textSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              IconButton(
                onClick = { onDeleteDocument(doc.id) },
                modifier = Modifier.size(44.dp),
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
