package com.example.security

import androidx.compose.runtime.Immutable
import com.example.hardware.LocalNotificationMessage

@Immutable
data class DigestEntry(
  val source: String,
  val sender: String,
  val summary: String,
)

@Immutable
data class NotificationDigestReport(
  val urgentMessages: List<DigestEntry>,
  val bankOtpAlerts: List<DigestEntry>,
  val mutedPromotions: List<DigestEntry>,
  val totalAnalyzed: Int,
  val usedNotificationAccess: Boolean,
)

/**
 * Smart Notification Digest ("Catch Me Up"):
 * Groups local notifications (or pasted notification lines) into 3 clean buckets:
 * 1. Urgent Messages
 * 2. Bank & OTP Alerts
 * 3. Muted / Promotions
 */
object NotificationDigestEngine {

  fun isDigestRequest(promptText: String): Boolean {
    val lower = promptText.lowercase()
    return lower.contains("catch me up") ||
      lower.contains("summarize notifications") ||
      lower.contains("notification digest") ||
      lower.contains("what did i miss") ||
      lower.contains("summarize my notifications") ||
      lower.contains("unread notifications")
  }

  fun buildDigest(
    notifications: List<LocalNotificationMessage>,
    rawPromptText: String,
    notificationAccessEnabled: Boolean,
  ): NotificationDigestReport {
    val urgent = mutableListOf<DigestEntry>()
    val bankOtp = mutableListOf<DigestEntry>()
    val mutedPromo = mutableListOf<DigestEntry>()

    notifications.forEach { msg ->
      val entry =
        DigestEntry(
          source = msg.appName,
          sender = msg.sender,
          summary = msg.body.ifBlank { "New message from ${msg.sender}" },
        )
      classifyEntry(entry, urgent, bankOtp, mutedPromo)
    }

    // Also parse any pasted notification lines included in the prompt after "catch me up:"
    val pastedLines =
      rawPromptText
        .lines()
        .dropWhile { line ->
          val l = line.lowercase()
          l.contains("catch me up") || l.contains("summarize notification") || l.isBlank()
        }
        .map { it.trim().trimStart('-', '*', '•').trim() }
        .filter { it.length >= 6 }

    pastedLines.forEach { line ->
      val parts = line.split(":", limit = 2)
      val sender = if (parts.size == 2) parts[0].trim() else "Pasted Alert"
      val body = if (parts.size == 2) parts[1].trim() else line
      val entry =
        DigestEntry(
          source = "Pasted",
          sender = sender.take(28),
          summary = body,
        )
      classifyEntry(entry, urgent, bankOtp, mutedPromo)
    }

    return NotificationDigestReport(
      urgentMessages = urgent,
      bankOtpAlerts = bankOtp,
      mutedPromotions = mutedPromo,
      totalAnalyzed = urgent.size + bankOtp.size + mutedPromo.size,
      usedNotificationAccess = notificationAccessEnabled,
    )
  }

  private fun classifyEntry(
    entry: DigestEntry,
    urgent: MutableList<DigestEntry>,
    bankOtp: MutableList<DigestEntry>,
    mutedPromo: MutableList<DigestEntry>,
  ) {
    val combined = "${entry.source} ${entry.sender} ${entry.summary}".lowercase()

    val isBankOrOtp =
      combined.contains("otp") ||
        combined.contains("verification code") ||
        combined.contains("one-time") ||
        combined.contains("debited") ||
        combined.contains("credited") ||
        combined.contains("upi") ||
        combined.contains("bank") ||
        combined.contains("hdfc") ||
        combined.contains("icici") ||
        combined.contains("sbi") ||
        combined.contains("axis") ||
        combined.contains("transaction") ||
        combined.contains("a/c") ||
        combined.contains("card ending")

    if (isBankOrOtp) {
      bankOtp.add(entry)
      return
    }

    val isPromo =
      combined.contains("% off") ||
        combined.contains("sale") ||
        combined.contains("discount") ||
        combined.contains("coupon") ||
        combined.contains("unsubscribe") ||
        combined.contains("newsletter") ||
        combined.contains("offer") ||
        combined.contains("promo") ||
        combined.contains("cashback") ||
        combined.contains("limited time")

    if (isPromo) {
      mutedPromo.add(entry)
      return
    }

    urgent.add(entry)
  }
}
