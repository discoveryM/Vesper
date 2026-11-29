package com.example.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ai.CallerIdResearchEngine
import com.example.ai.CallerIdResult
import com.example.ai.CallerVerdictCategory
import com.example.ui.theme.VesperTokens
import com.example.ui.theme.hairlineBorder

private val CallerSafeGreen = Color(0xFF10B981)
private val CallerOfficialBlue = Color(0xFF3B82F6)
private val CallerSpamPurple = Color(0xFFA855F7)

/**
 * First-Time Slide-Down Banner for Vesper Caller ID & 4-AI Spam Guard.
 */
@Composable
fun CallerIdFirstTimeBanner(
  visible: Boolean,
  onEnableNow: () -> Unit,
  onLater: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VesperTokens.colors
  val bannerShape = RoundedCornerShape(20.dp)

  AnimatedVisibility(
    visible = visible,
    enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(tween(220)),
    exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(tween(180)),
    modifier = modifier.padding(horizontal = 16.dp).widthIn(max = 560.dp),
  ) {
    Surface(
      color = tokens.elevatedSurface,
      shape = bannerShape,
      modifier =
        Modifier
          .fillMaxWidth()
          .hairlineBorder(bannerShape, CallerOfficialBlue.copy(alpha = 0.55f))
          .testTag("caller_id_first_time_banner"),
    ) {
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
      ) {
        Row(
          verticalAlignment = Alignment.Top,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Outlined.Shield,
            contentDescription = null,
            tint = CallerOfficialBlue,
            modifier = Modifier.size(18.dp).padding(top = 2.dp),
          )
          Text(
            text = stringResource(R.string.caller_id_banner_message),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textPrimary,
            modifier = Modifier.weight(1f),
          )
        }

        Row(
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onLater)
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .testTag("caller_id_banner_later_button"),
          ) {
            Text(
              text = stringResource(R.string.caller_id_banner_later),
              style = MaterialTheme.typography.labelLarge,
              color = tokens.textSecondary,
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(tokens.textPrimary)
                .clickable(role = Role.Button, onClick = onEnableNow)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("caller_id_banner_enable_now_button"),
          ) {
            Text(
              text = stringResource(R.string.caller_id_banner_enable_now),
              style = MaterialTheme.typography.labelLarge,
              color = tokens.canvasBackground,
            )
          }
        }
      }
    }
  }
}

/**
 * Compact Truecaller-Style Glassmorphic Caller ID Banner:
 * - Fixed max height 110.dp, max width 360.dp, rounded-2xl (16.dp)
 * - Dark glass surface with 2.dp glowing border (Green=Safe, Blue=Official, Purple=Spam)
 * - Clean 3-line layout only:
 *   Line 1 (14.sp Bold): Caller Name + Blue Checkmark (if Official) + Color Pill (Safe/Official/Hyper Spam)
 *   Line 2 (11.sp Muted): Phone Number • Email (or "No email linked")
 *   Line 3 (11.sp): 1-line Spam Report (max 45 characters)
 */
@Composable
fun CallerIdFloatingCard(
  isLoading: Boolean,
  scanningNumber: String?,
  result: CallerIdResult?,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val visible = isLoading || result != null
  AnimatedVisibility(
    visible = visible,
    enter = slideInVertically(initialOffsetY = { -it / 2 }) + fadeIn(tween(220)),
    exit = slideOutVertically(targetOffsetY = { -it / 2 }) + fadeOut(tween(160)),
    modifier = modifier.padding(horizontal = 16.dp).widthIn(max = 360.dp),
  ) {
    AnimatedContent(
      targetState = result to isLoading,
      transitionSpec = { fadeIn(tween(180)).togetherWith(fadeOut(tween(140))) },
      label = "caller_id_card_state",
    ) { (currentResult, loading) ->
      if (loading && currentResult == null) {
        CallerIdScanningGlassCard(
          phoneNumber = scanningNumber.orEmpty(),
          onDismiss = onDismiss,
        )
      } else if (currentResult != null) {
        CallerIdVerdictGlassCard(
          result = currentResult,
          onDismiss = onDismiss,
        )
      }
    }
  }
}

@Composable
private fun CallerIdScanningGlassCard(
  phoneNumber: String,
  onDismiss: () -> Unit,
) {
  val tokens = VesperTokens.colors
  val cardShape = RoundedCornerShape(16.dp)
  val pulse by
    rememberInfiniteTransition(label = "caller_scan").animateFloat(
      initialValue = 0.4f,
      targetValue = 1f,
      animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
      label = "caller_scan_alpha",
    )

  Surface(
    color = tokens.drawerSurface.copy(alpha = 0.94f),
    shape = cardShape,
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(max = 110.dp)
        .shadow(
          elevation = 14.dp,
          shape = cardShape,
          ambientColor = CallerOfficialBlue.copy(alpha = 0.35f),
          spotColor = CallerOfficialBlue.copy(alpha = 0.35f),
        )
        .border(2.dp, CallerOfficialBlue.copy(alpha = 0.7f * pulse + 0.25f), cardShape)
        .testTag("caller_id_scanning_card"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(CallerOfficialBlue.copy(alpha = 0.16f)),
      ) {
        Icon(
          imageVector = Icons.Outlined.PhoneInTalk,
          contentDescription = null,
          tint = CallerOfficialBlue,
          modifier = Modifier.size(20.dp),
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = stringResource(R.string.caller_id_scanning),
          style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
          color = tokens.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (phoneNumber.isNotBlank()) {
          Text(
            text = phoneNumber,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
            color = tokens.accentSilverBlue,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      IconButton(
        onClick = onDismiss,
        modifier = Modifier.size(48.dp).testTag("caller_id_close_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Close,
          contentDescription = stringResource(R.string.cd_close_caller_id),
          tint = tokens.textSecondary,
          modifier = Modifier.size(16.dp),
        )
      }
    }
  }
}

@Composable
private fun CallerIdVerdictGlassCard(
  result: CallerIdResult,
  onDismiss: () -> Unit,
) {
  val tokens = VesperTokens.colors
  val cardShape = RoundedCornerShape(16.dp)

  val accentColor =
    when (result.category) {
      CallerVerdictCategory.SAFE_PERSON -> CallerSafeGreen
      CallerVerdictCategory.VERIFIED_OFFICIAL -> CallerOfficialBlue
      CallerVerdictCategory.HYPER_SPAM -> CallerSpamPurple
    }
  val pillLabel =
    when (result.category) {
      CallerVerdictCategory.SAFE_PERSON -> stringResource(R.string.caller_id_pill_safe)
      CallerVerdictCategory.VERIFIED_OFFICIAL -> stringResource(R.string.caller_id_pill_official)
      CallerVerdictCategory.HYPER_SPAM -> stringResource(R.string.caller_id_pill_spam)
    }

  val compactEmail =
    result.associatedEmail
      .trim()
      .takeIf { it.contains("@") }
      ?: stringResource(R.string.caller_id_no_email_linked)
  val line2Text = "${result.phoneNumber} • $compactEmail"
  val line3SpamText = CallerIdResearchEngine.compactSpamReport(result.spamReportSummary)
  val badgeInitial =
    result.entityName
      .trim()
      .firstOrNull()
      ?.takeIf { it.isLetterOrDigit() }
      ?.uppercaseChar()
      ?.toString()

  Surface(
    color = tokens.drawerSurface.copy(alpha = 0.94f),
    shape = cardShape,
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(max = 110.dp)
        .shadow(
          elevation = 16.dp,
          shape = cardShape,
          ambientColor = accentColor.copy(alpha = 0.45f),
          spotColor = accentColor.copy(alpha = 0.45f),
        )
        .border(width = 2.dp, color = accentColor, shape = cardShape)
        .testTag("caller_id_verdict_card"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
    ) {
      // Left side: Circular initial / icon badge
      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(accentColor.copy(alpha = 0.16f))
            .border(1.dp, accentColor.copy(alpha = 0.4f), CircleShape),
      ) {
        when (result.category) {
          CallerVerdictCategory.VERIFIED_OFFICIAL ->
            Icon(
              imageVector = Icons.Outlined.AccountBalance,
              contentDescription = null,
              tint = accentColor,
              modifier = Modifier.size(20.dp),
            )
          CallerVerdictCategory.HYPER_SPAM ->
            Icon(
              imageVector = Icons.Outlined.GppMaybe,
              contentDescription = null,
              tint = accentColor,
              modifier = Modifier.size(20.dp),
            )
          CallerVerdictCategory.SAFE_PERSON ->
            Text(
              text = badgeInitial ?: "?",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              color = accentColor,
            )
        }
      }

      // Middle stack: Strictly 3 short lines with text truncation
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        // Line 1 (Bold, 14.sp): Caller Name + Blue Verified Checkmark (if Bank/Official) + Small Color Pill
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = result.entityName,
            style =
              MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
              ),
            color = tokens.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (result.category == CallerVerdictCategory.VERIFIED_OFFICIAL) {
            Icon(
              imageVector = Icons.Rounded.Verified,
              contentDescription = stringResource(R.string.cd_verified_official),
              tint = CallerOfficialBlue,
              modifier = Modifier.size(15.dp).testTag("caller_id_verified_checkmark"),
            )
          }
          Box(
            modifier =
              Modifier
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.18f))
                .border(1.dp, accentColor.copy(alpha = 0.45f), CircleShape)
                .padding(horizontal = 6.dp, vertical = 2.dp),
          ) {
            Text(
              text = pillLabel,
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontSize = 10.sp,
                  lineHeight = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                ),
              color = accentColor,
              maxLines = 1,
            )
          }
        }

        // Line 2 (Muted, 11.sp): Phone Number • Email (or "No email linked")
        Text(
          text = line2Text,
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
          color = tokens.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        // Line 3 (11.sp): 1-line Spam Report (max 45 characters)
        Text(
          text = line3SpamText,
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
          color =
            if (result.category == CallerVerdictCategory.HYPER_SPAM) CallerSpamPurple
            else tokens.textSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      // Right side: Small '✕' close button
      IconButton(
        onClick = onDismiss,
        modifier = Modifier.size(48.dp).testTag("caller_id_close_button"),
      ) {
        Icon(
          imageVector = Icons.Outlined.Close,
          contentDescription = stringResource(R.string.cd_close_caller_id),
          tint = tokens.textSecondary,
          modifier = Modifier.size(16.dp),
        )
      }
    }
  }
}
