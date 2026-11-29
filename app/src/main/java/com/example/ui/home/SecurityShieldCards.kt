package com.example.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.GppBad
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.security.AuditStepStatus
import com.example.security.FileThreatReport
import com.example.security.LinkSecurityVerdict
import com.example.security.PhoneSecurityAuditReport
import com.example.security.SecurityAuditStep
import com.example.security.SecurityVerdictLevel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.VesperTokens
import com.example.ui.theme.hairlineBorder

private val ShieldSafeGreen = Color(0xFF10B981)
private val ShieldWarnYellow = Color(0xFFF59E0B)
private val ShieldHighRed = Color(0xFFEF4444)
private val ShieldHighPurple = Color(0xFFA855F7)

@Composable
fun LinkSecurityVerdictCard(
  verdict: LinkSecurityVerdict,
  modifier: Modifier = Modifier,
) {
  val tokens = VesperTokens.colors
  val cardShape = RoundedCornerShape(18.dp)

  val primaryColor =
    when (verdict.level) {
      SecurityVerdictLevel.SAFE -> ShieldSafeGreen
      SecurityVerdictLevel.SUSPICIOUS -> ShieldWarnYellow
      SecurityVerdictLevel.HIGH_RISK -> ShieldHighRed
    }

  val borderBrush =
    when (verdict.level) {
      SecurityVerdictLevel.HIGH_RISK ->
        Brush.horizontalGradient(listOf(ShieldHighRed, ShieldHighPurple))
      else -> Brush.horizontalGradient(listOf(primaryColor, primaryColor))
    }

  val icon =
    when (verdict.level) {
      SecurityVerdictLevel.SAFE -> Icons.Outlined.VerifiedUser
      SecurityVerdictLevel.SUSPICIOUS -> Icons.Outlined.WarningAmber
      SecurityVerdictLevel.HIGH_RISK -> Icons.Outlined.GppBad
    }

  Surface(
    color = tokens.elevatedSurface,
    shape = cardShape,
    modifier =
      modifier
        .fillMaxWidth()
        .border(width = 1.75.dp, brush = borderBrush, shape = cardShape)
        .testTag("link_security_verdict_card"),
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
              .background(primaryColor.copy(alpha = 0.16f)),
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = primaryColor,
            modifier = Modifier.size(19.dp),
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = verdict.title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = primaryColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Link,
              contentDescription = null,
              tint = tokens.textMuted,
              modifier = Modifier.size(13.dp),
            )
            Text(
              text = verdict.host,
              style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
              color = tokens.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tokens.canvasBackground.copy(alpha = 0.65f))
            .hairlineBorder(RoundedCornerShape(12.dp), tokens.hairlineBorder)
            .padding(12.dp),
      ) {
        SecurityDetailRow(
          label = stringResource(R.string.shield_domain_breakdown_label),
          value = verdict.domainBreakdown,
        )
        verdict.redirectWarning?.takeIf { it.isNotBlank() }?.let { warning ->
          SecurityDetailRow(
            label = stringResource(R.string.shield_redirect_warning_label),
            value = warning,
            valueColor = if (verdict.level == SecurityVerdictLevel.HIGH_RISK) ShieldHighRed else ShieldWarnYellow,
          )
        }
        SecurityDetailRow(
          label = stringResource(R.string.shield_recommendation_label),
          value = verdict.recommendation,
        )
      }

      if (verdict.sourcesSummary.isNotBlank()) {
        Text(
          text = verdict.sourcesSummary,
          style = MaterialTheme.typography.labelSmall,
          color = tokens.textMuted,
        )
      }
    }
  }
}

@Composable
fun FileThreatReportCard(
  report: FileThreatReport,
  onCopyHash: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VesperTokens.colors
  val cardShape = RoundedCornerShape(18.dp)

  val primaryColor =
    when (report.level) {
      SecurityVerdictLevel.SAFE -> ShieldSafeGreen
      SecurityVerdictLevel.SUSPICIOUS -> ShieldWarnYellow
      SecurityVerdictLevel.HIGH_RISK -> ShieldHighRed
    }

  val borderBrush =
    when (report.level) {
      SecurityVerdictLevel.HIGH_RISK ->
        Brush.horizontalGradient(listOf(ShieldHighRed, ShieldHighPurple))
      else -> Brush.horizontalGradient(listOf(primaryColor, primaryColor))
    }

  val icon =
    when (report.level) {
      SecurityVerdictLevel.SAFE -> Icons.Outlined.VerifiedUser
      SecurityVerdictLevel.SUSPICIOUS -> Icons.Outlined.WarningAmber
      SecurityVerdictLevel.HIGH_RISK -> Icons.Outlined.GppBad
    }

  Surface(
    color = tokens.elevatedSurface,
    shape = cardShape,
    modifier =
      modifier
        .fillMaxWidth()
        .border(width = 1.75.dp, brush = borderBrush, shape = cardShape)
        .testTag("file_threat_report_card"),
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
              .size(38.dp)
              .clip(CircleShape)
              .background(primaryColor.copy(alpha = 0.16f)),
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = primaryColor,
            modifier = Modifier.size(20.dp),
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = report.title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = primaryColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${report.fileName} • ${report.fileSizeLabel}",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Box(
          modifier =
            Modifier
              .clip(CircleShape)
              .background(tokens.userBubble)
              .hairlineBorder(CircleShape, primaryColor.copy(alpha = 0.45f))
              .padding(horizontal = 9.dp, vertical = 4.dp),
        ) {
          Text(
            text = report.extension,
            style = MaterialTheme.typography.labelSmall,
            color = primaryColor,
          )
        }
      }

      Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tokens.canvasBackground.copy(alpha = 0.65f))
            .hairlineBorder(RoundedCornerShape(12.dp), tokens.hairlineBorder)
            .padding(12.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(R.string.shield_sha256_label),
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textMuted,
            )
            Text(
              text = report.sha256,
              style =
                MaterialTheme.typography.bodySmall.copy(
                  fontFamily = JetBrainsMonoFontFamily,
                  fontSize = 11.sp,
                ),
              color = tokens.accentSilverBlue,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.testTag("file_threat_sha256_text"),
            )
          }
          IconButton(
            onClick = { onCopyHash(report.sha256) },
            modifier = Modifier.size(48.dp).testTag("copy_file_sha256_button"),
          ) {
            Icon(
              imageVector = Icons.Outlined.ContentCopy,
              contentDescription = stringResource(R.string.shield_copy_hash),
              tint = tokens.textSecondary,
              modifier = Modifier.size(16.dp),
            )
          }
        }

        SecurityDetailRow(
          label = stringResource(R.string.shield_detection_label),
          value = report.detectionSummary,
        )
        SecurityDetailRow(
          label = stringResource(R.string.shield_metadata_label),
          value = report.metadataNotes,
        )
        SecurityDetailRow(
          label = stringResource(R.string.shield_recommendation_label),
          value = report.recommendation,
        )
      }

      Text(
        text = "${report.engineSource} • Executed: Never (Static Hash Only)",
        style = MaterialTheme.typography.labelSmall,
        color = tokens.textMuted,
      )
    }
  }
}

@Composable
fun ApkHashScanPromptButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VesperTokens.colors
  val pillShape = RoundedCornerShape(14.dp)

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
    modifier =
      modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clip(pillShape)
        .background(tokens.elevatedSurface)
        .border(1.2.dp, ShieldWarnYellow.copy(alpha = 0.65f), pillShape)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 12.dp)
        .testTag("apk_scam_safe_upload_button"),
  ) {
    Icon(
      imageVector = Icons.Outlined.UploadFile,
      contentDescription = null,
      tint = ShieldWarnYellow,
      modifier = Modifier.size(18.dp),
    )
    Spacer(modifier = Modifier.width(8.dp))
    Text(
      text = stringResource(R.string.shield_upload_apk_safely_cta),
      style = MaterialTheme.typography.labelLarge,
      color = tokens.textPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(modifier = Modifier.width(6.dp))
    Icon(
      imageVector = Icons.Outlined.Shield,
      contentDescription = null,
      tint = ShieldWarnYellow,
      modifier = Modifier.size(16.dp),
    )
  }
}

@Composable
private fun SecurityDetailRow(
  label: String,
  value: String,
  valueColor: Color = VesperTokens.colors.textPrimary,
) {
  val tokens = VesperTokens.colors
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = tokens.textMuted,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      color = valueColor,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhoneSecurityAuditCard(
  report: PhoneSecurityAuditReport,
  onOpenAccessibilitySettings: () -> Unit,
  onOpenNotificationSettings: () -> Unit,
  onOpenSecuritySettings: () -> Unit,
  onSelectApkForScan: () -> Unit,
  onDialCallForwardingCheck: () -> Unit,
  onOpenGoogleDevices: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VesperTokens.colors
  val cardShape = RoundedCornerShape(18.dp)

  val headerColor =
    when (report.overallLevel) {
      SecurityVerdictLevel.SAFE -> ShieldSafeGreen
      SecurityVerdictLevel.SUSPICIOUS -> ShieldWarnYellow
      SecurityVerdictLevel.HIGH_RISK -> ShieldHighRed
    }

  val borderBrush =
    when (report.overallLevel) {
      SecurityVerdictLevel.HIGH_RISK ->
        Brush.horizontalGradient(listOf(ShieldHighRed, ShieldHighPurple))
      else -> Brush.horizontalGradient(listOf(headerColor, headerColor))
    }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.fillMaxWidth()) {
    Surface(
      color = tokens.elevatedSurface,
      shape = cardShape,
      modifier =
        Modifier
          .fillMaxWidth()
          .border(width = 1.75.dp, brush = borderBrush, shape = cardShape)
          .testTag("phone_security_audit_card"),
    ) {
      Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
                .size(38.dp)
                .clip(CircleShape)
                .background(headerColor.copy(alpha = 0.16f)),
          ) {
            Icon(
              imageVector = Icons.Outlined.Security,
              contentDescription = null,
              tint = headerColor,
              modifier = Modifier.size(20.dp),
            )
          }
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = report.headline,
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
              color = headerColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = stringResource(R.string.audit_card_subtitle),
              style = MaterialTheme.typography.bodySmall,
              color = tokens.textSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        report.steps.forEach { step ->
          AuditStepBlock(
            step = step,
            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            onOpenNotificationSettings = onOpenNotificationSettings,
            onOpenSecuritySettings = onOpenSecuritySettings,
            onSelectApkForScan = onSelectApkForScan,
            onDialCallForwardingCheck = onDialCallForwardingCheck,
            onOpenGoogleDevices = onOpenGoogleDevices,
          )
        }
      }
    }

    Text(
      text = stringResource(R.string.audit_honest_security_note),
      style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
      color = tokens.textMuted,
      modifier = Modifier.padding(horizontal = 4.dp).testTag("audit_honest_security_note"),
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AuditStepBlock(
  step: SecurityAuditStep,
  onOpenAccessibilitySettings: () -> Unit,
  onOpenNotificationSettings: () -> Unit,
  onOpenSecuritySettings: () -> Unit,
  onSelectApkForScan: () -> Unit,
  onDialCallForwardingCheck: () -> Unit,
  onOpenGoogleDevices: () -> Unit,
) {
  val tokens = VesperTokens.colors
  val stepShape = RoundedCornerShape(14.dp)

  val stepColor =
    when (step.status) {
      AuditStepStatus.CLEAR -> ShieldSafeGreen
      AuditStepStatus.REVIEW_NEEDED -> ShieldWarnYellow
      AuditStepStatus.ACTION_READY -> tokens.accentSilverBlue
    }
  val stepIcon =
    when (step.status) {
      AuditStepStatus.CLEAR -> Icons.Outlined.CheckCircle
      AuditStepStatus.REVIEW_NEEDED -> Icons.Outlined.WarningAmber
      AuditStepStatus.ACTION_READY -> Icons.Outlined.Shield
    }

  Column(
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(stepShape)
        .background(tokens.canvasBackground.copy(alpha = 0.65f))
        .hairlineBorder(stepShape, tokens.hairlineBorder)
        .padding(12.dp)
        .testTag("security_audit_step_${step.stepNumber}"),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Icon(
        imageVector = stepIcon,
        contentDescription = null,
        tint = stepColor,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = "Step ${step.stepNumber}: ${step.title}",
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = tokens.textPrimary,
        modifier = Modifier.weight(1f),
      )
    }

    Text(
      text = step.summary,
      style = MaterialTheme.typography.bodySmall,
      color = tokens.textSecondary,
    )

    step.details?.takeIf { it.isNotBlank() }?.let { detailText ->
      Text(
        text = detailText,
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp),
        color = ShieldWarnYellow,
      )
    }

    when (step.stepNumber) {
      2 -> {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          AuditActionChip(
            icon = null,
            label = stringResource(R.string.audit_check_accessibility),
            testTag = "audit_open_accessibility",
            onClick = onOpenAccessibilitySettings,
          )
          AuditActionChip(
            icon = null,
            label = stringResource(R.string.audit_check_notifications),
            testTag = "audit_open_notifications",
            onClick = onOpenNotificationSettings,
          )
          AuditActionChip(
            icon = null,
            label = stringResource(R.string.audit_check_device_admin),
            testTag = "audit_open_device_admin",
            onClick = onOpenSecuritySettings,
          )
        }
      }
      3 -> {
        AuditActionChip(
          icon = Icons.Outlined.UploadFile,
          label = stringResource(R.string.audit_select_downloaded_apk),
          testTag = "audit_select_apk_button",
          onClick = onSelectApkForScan,
        )
      }
      4 -> {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          AuditActionChip(
            icon = Icons.Outlined.Call,
            label = stringResource(R.string.audit_dial_call_forwarding),
            testTag = "audit_dial_call_forwarding",
            onClick = onDialCallForwardingCheck,
          )
          AuditActionChip(
            icon = Icons.Outlined.Devices,
            label = stringResource(R.string.audit_check_google_devices),
            testTag = "audit_open_google_devices",
            onClick = onOpenGoogleDevices,
          )
        }
      }
    }
  }
}

@Composable
private fun AuditActionChip(
  icon: androidx.compose.ui.graphics.vector.ImageVector?,
  label: String,
  testTag: String,
  onClick: () -> Unit,
) {
  val tokens = VesperTokens.colors
  val chipShape = CircleShape
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
    modifier =
      Modifier
        .minimumInteractiveComponentSize()
        .clip(chipShape)
        .background(tokens.userBubble)
        .hairlineBorder(chipShape, tokens.capsuleBorder)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 11.dp, vertical = 7.dp)
        .testTag(testTag),
  ) {
    if (icon != null) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tokens.accentSilverBlue,
        modifier = Modifier.size(14.dp),
      )
    }
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = tokens.accentSilverBlue,
      maxLines = 1,
    )
  }
}
