package com.example.ui.home

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.VesperTokens
import com.example.ui.theme.capsuleHairlineBorder
import com.example.ui.theme.hairlineBorder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

private const val MAX_ATTACHMENT_BYTES = 5 * 1024 * 1024

data class ComplaintAttachment(
  val uri: Uri,
  val fileName: String,
  val mimeType: String,
)

sealed interface ComplaintSubmitResult {
  data object Success : ComplaintSubmitResult
  data class Failure(val message: String) : ComplaintSubmitResult
}

object ComplaintSubmitter {
  private const val ENDPOINT_URL = "https://formsubmit.co/ajax/uala468@gmail.com"

  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(20, TimeUnit.SECONDS)
      .writeTimeout(30, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .build()

  internal fun buildMultipartBody(
    description: String,
    attachmentBytes: ByteArray?,
    attachmentName: String?,
    attachmentMime: String?,
  ): MultipartBody {
    val builder =
      MultipartBody.Builder()
        .setType(MultipartBody.FORM)
        .addFormDataPart("_subject", "Vesper Help & Support Complaint")
        .addFormDataPart("_captcha", "false")
        .addFormDataPart("message", description.trim())

    if (attachmentBytes != null && !attachmentName.isNullOrBlank()) {
      val mediaType = (attachmentMime ?: "image/jpeg").toMediaTypeOrNull()
      builder.addFormDataPart(
        "attachment",
        attachmentName,
        attachmentBytes.toRequestBody(mediaType),
      )
    }

    return builder.build()
  }

  suspend fun submit(
    context: Context,
    description: String,
    attachment: ComplaintAttachment?,
  ): ComplaintSubmitResult =
    withContext(Dispatchers.IO) {
      val cleanDescription = description.trim()
      if (cleanDescription.isEmpty()) {
        return@withContext ComplaintSubmitResult.Failure("Please describe the problem.")
      }

      val attachmentBytes =
        attachment?.let { item ->
          runCatching {
            context.contentResolver.openInputStream(item.uri)?.use { stream ->
              val buffer = stream.readBytes()
              if (buffer.size > MAX_ATTACHMENT_BYTES) null else buffer
            }
          }.getOrNull()
        }

      if (attachment != null && attachmentBytes == null) {
        return@withContext ComplaintSubmitResult.Failure(
          "Selected image could not be read or exceeds 5 MB.",
        )
      }

      val body =
        buildMultipartBody(
          description = cleanDescription,
          attachmentBytes = attachmentBytes,
          attachmentName = attachment?.fileName,
          attachmentMime = attachment?.mimeType,
        )

      val request =
        Request.Builder()
          .url(ENDPOINT_URL)
          .addHeader("Accept", "application/json")
          .post(body)
          .build()

      runCatching {
        client.newCall(request).execute().use { response ->
          val rawBody = response.body?.string().orEmpty()
          if (response.isSuccessful) {
            val parsedSuccess =
              runCatching {
                val json = JSONObject(rawBody)
                val successVal = json.opt("success")
                successVal == true || successVal?.toString()?.equals("true", ignoreCase = true) == true
              }.getOrDefault(true)

            if (parsedSuccess) {
              ComplaintSubmitResult.Success
            } else {
              ComplaintSubmitResult.Failure("Unable to submit right now. Please try again.")
            }
          } else {
            ComplaintSubmitResult.Failure("Unable to submit right now. Please try again.")
          }
        }
      }.getOrElse {
        ComplaintSubmitResult.Failure("Network error. Check your connection and try again.")
      }
    }

  fun resolveImageAttachment(context: Context, uri: Uri): ComplaintAttachment {
    val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
    var displayName: String? = null
    runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) displayName = cursor.getString(idx)
          }
        }
    }
    val safeName = displayName?.takeIf { it.isNotBlank() } ?: "screenshot.jpg"
    return ComplaintAttachment(uri = uri, fileName = safeName, mimeType = mimeType)
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpSupportSheet(
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val tokens = VesperTokens.colors
  val scope = rememberCoroutineScope()

  var problemDescription by remember { mutableStateOf("") }
  var isInputFocused by remember { mutableStateOf(false) }
  var selectedImage by remember { mutableStateOf<ComplaintAttachment?>(null) }
  var isSubmitting by remember { mutableStateOf(false) }
  var isSubmitted by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  val imagePickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) {
        selectedImage = ComplaintSubmitter.resolveImageAttachment(context, uri)
        errorMessage = null
      }
    }

  LaunchedEffect(isSubmitted) {
    if (isSubmitted) {
      delay(1400L)
      onDismiss()
    }
  }

  ModalBottomSheet(
    onDismissRequest = { if (!isSubmitting) onDismiss() },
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
          .testTag("help_support_sheet"),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.ErrorOutline,
          contentDescription = null,
          tint = tokens.accentSilverBlue,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = stringResource(R.string.help_support_title),
          style = MaterialTheme.typography.titleMedium,
          color = tokens.textPrimary,
        )
      }

      HorizontalDivider(color = tokens.hairlineBorder)

      if (isSubmitted) {
        val successShape = RoundedCornerShape(16.dp)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(successShape)
              .background(tokens.statusGreen.copy(alpha = 0.12f))
              .hairlineBorder(successShape, tokens.statusGreen.copy(alpha = 0.45f))
              .padding(horizontal = 16.dp, vertical = 18.dp)
              .testTag("help_submitted_confirmation"),
        ) {
          Icon(
            imageVector = Icons.Outlined.CheckCircle,
            contentDescription = null,
            tint = tokens.statusGreen,
            modifier = Modifier.size(22.dp),
          )
          Text(
            text = stringResource(R.string.help_submitted_confirmation),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.textPrimary,
          )
        }
      } else {
        // 1) Multi-line text box labeled "Describe the problem" (required)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = stringResource(R.string.help_describe_problem_label),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.textPrimary,
          )
          val boxShape = RoundedCornerShape(16.dp)
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp)
                .clip(boxShape)
                .background(tokens.userBubble)
                .capsuleHairlineBorder(
                  shape = boxShape,
                  isFocused = isInputFocused || problemDescription.isNotBlank(),
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
          ) {
            if (problemDescription.isEmpty()) {
              Text(
                text = stringResource(R.string.help_describe_problem_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textMuted,
              )
            }
            BasicTextField(
              value = problemDescription,
              onValueChange = {
                problemDescription = it
                errorMessage = null
              },
              enabled = !isSubmitting,
              textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
              cursorBrush = SolidColor(tokens.accentSilverBlue),
              minLines = 4,
              maxLines = 8,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .onFocusChanged { isInputFocused = it.isFocused }
                  .testTag("help_description_input"),
            )
          }
        }

        // 2) File upload input underneath labeled "Attach a screenshot or photo (optional)" accepting image/*
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = stringResource(R.string.help_attach_image_label),
            style = MaterialTheme.typography.labelMedium,
            color = tokens.textPrimary,
          )
          val uploadShape = RoundedCornerShape(14.dp)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier =
              Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(uploadShape)
                .background(tokens.canvasBackground.copy(alpha = 0.55f))
                .hairlineBorder(uploadShape, tokens.hairlineBorder)
                .clickable(enabled = !isSubmitting, role = Role.Button) {
                  imagePickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                  )
                }
                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                .testTag("help_attach_image_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.AddPhotoAlternate,
              contentDescription = null,
              tint = if (selectedImage != null) tokens.accentSilverBlue else tokens.textSecondary,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = selectedImage?.fileName ?: stringResource(R.string.help_attach_image_placeholder),
              style = MaterialTheme.typography.bodySmall,
              color = if (selectedImage != null) tokens.textPrimary else tokens.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            if (selectedImage != null && !isSubmitting) {
              IconButton(
                onClick = { selectedImage = null },
                modifier = Modifier.size(48.dp).testTag("help_remove_image_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Close,
                  contentDescription = stringResource(R.string.cd_remove_attachment),
                  tint = tokens.textSecondary,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
        }

        if (errorMessage != null) {
          Text(
            text = errorMessage.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFFCA5A5),
            modifier = Modifier.testTag("help_error_text"),
          )
        }

        // 3) Single primary button labeled "Submit Form"
        val canSubmit = problemDescription.isNotBlank() && !isSubmitting
        Button(
          onClick = {
            if (!canSubmit) return@Button
            isSubmitting = true
            errorMessage = null
            scope.launch {
              when (
                val result =
                  ComplaintSubmitter.submit(
                    context = context,
                    description = problemDescription,
                    attachment = selectedImage,
                  )
              ) {
                is ComplaintSubmitResult.Success -> {
                  isSubmitting = false
                  isSubmitted = true
                }
                is ComplaintSubmitResult.Failure -> {
                  isSubmitting = false
                  errorMessage = result.message
                }
              }
            }
          },
          enabled = canSubmit,
          shape = CircleShape,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = tokens.textPrimary,
              contentColor = tokens.canvasBackground,
              disabledContainerColor = tokens.userBubble,
              disabledContentColor = tokens.textMuted,
            ),
          modifier =
            Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("help_submit_button"),
        ) {
          if (isSubmitting) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = tokens.textPrimary,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = stringResource(R.string.help_submitting),
                style = MaterialTheme.typography.labelLarge,
              )
            }
          } else {
            Text(
              text = stringResource(R.string.help_submit_form),
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}
