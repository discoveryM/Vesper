package com.example.ui.home

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.VesperTokens
import com.example.ui.theme.hairlineBorder

/**
 * Direct One-Tap Obsidian Setup Popup for the Volume Down Voice Shortcut.
 * Shown automatically once on Home if Vesper's AccessibilityService is not yet active,
 * or on-demand from Settings -> Volume Button Shortcut.
 */
@Composable
fun VolumeShortcutPopup(
  onOpenDirectSetting: () -> Unit,
  onDismissForSession: () -> Unit,
) {
  val context = LocalContext.current
  val tokens = VesperTokens.colors
  val cardShape = RoundedCornerShape(24.dp)

  Dialog(
    onDismissRequest = onDismissForSession,
    properties =
      DialogProperties(
        dismissOnBackPress = true,
        dismissOnClickOutside = true,
        usePlatformDefaultWidth = false,
      ),
  ) {
    Surface(
      color = tokens.elevatedSurface,
      contentColor = tokens.textPrimary,
      shape = cardShape,
      tonalElevation = 0.dp,
      shadowElevation = 0.dp,
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 24.dp)
          .widthIn(max = 400.dp)
          .hairlineBorder(cardShape, tokens.capsuleBorder)
          .testTag("volume_shortcut_popup"),
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 26.dp),
      ) {
        // Minimalist Volume-Wave Emblem
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier
              .size(56.dp)
              .clip(CircleShape)
              .background(tokens.userBubble)
              .hairlineBorder(CircleShape, tokens.hairlineBorder),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
            contentDescription = null,
            tint = tokens.accentSilverBlue,
            modifier = Modifier.size(26.dp),
          )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
          text = stringResource(R.string.volume_popup_title),
          style = MaterialTheme.typography.titleLarge,
          color = tokens.textPrimary,
          textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
          text = stringResource(R.string.volume_popup_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = tokens.textSecondary,
          textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
          onClick = {
            openDirectAccessibilitySettings(context)
            onOpenDirectSetting()
          },
          shape = CircleShape,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = tokens.textPrimary,
              contentColor = tokens.canvasBackground,
            ),
          modifier =
            Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("volume_popup_open_setting"),
        ) {
          Text(
            text = stringResource(R.string.volume_popup_primary_cta),
            style = MaterialTheme.typography.labelLarge,
          )
        }

        Spacer(modifier = Modifier.height(6.dp))

        TextButton(
          onClick = onDismissForSession,
          modifier = Modifier.height(48.dp).testTag("volume_popup_maybe_later"),
        ) {
          Text(
            text = stringResource(R.string.volume_popup_secondary_cta),
            style = MaterialTheme.typography.labelLarge,
            color = tokens.textSecondary,
          )
        }
      }
    }
  }
}

private fun openDirectAccessibilitySettings(context: Context) {
  runCatching {
    val intent =
      Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    context.startActivity(intent)
  }
}
