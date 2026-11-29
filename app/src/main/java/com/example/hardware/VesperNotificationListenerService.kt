package com.example.hardware

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class LocalNotificationMessage(
  val appName: String,
  val packageName: String,
  val sender: String,
  val body: String,
  val timestampMs: Long,
)

enum class HyperPermissionType {
  ACCESSIBILITY,
  NOTIFICATION_ACCESS,
  BATTERY_UNRESTRICTED,
  APP_FILE_BRIDGE,
  APP_INFO,
}

/**
 * Local-only Message Reader (NotificationListenerService).
 * Reads incoming WhatsApp / Instagram DM notifications strictly in local RAM
 * and never transmits notification content to any cloud endpoint.
 */
class VesperNotificationListenerService : NotificationListenerService() {

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    val notification = sbn?.notification ?: return
    val pkg = sbn.packageName ?: return
    val appLabel =
      when (pkg) {
        "com.whatsapp", "com.whatsapp.w4b" -> "WhatsApp"
        "com.instagram.android" -> "Instagram"
        "com.google.android.gm" -> "Gmail"
        else -> return
      }

    val extras = notification.extras ?: return
    val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
    val body =
      (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
        ?: extras.getCharSequence(Notification.EXTRA_TEXT))
        ?.toString()
        ?.trim()
        .orEmpty()

    if (sender.isBlank() && body.isBlank()) return

    val entry =
      LocalNotificationMessage(
        appName = appLabel,
        packageName = pkg,
        sender = sender.ifBlank { appLabel },
        body = body,
        timestampMs = sbn.postTime,
      )

    val current = _recentMessages.value
    _recentMessages.value = (listOf(entry) + current).take(25)
  }

  companion object {
    private val _recentMessages = MutableStateFlow<List<LocalNotificationMessage>>(emptyList())
    val recentMessages: StateFlow<List<LocalNotificationMessage>> = _recentMessages.asStateFlow()
  }
}

fun isNotificationAccessEnabled(context: Context): Boolean {
  return NotificationManagerCompat.getEnabledListenerPackages(context)
    .contains(context.packageName)
}

fun isBatteryUnrestricted(context: Context): Boolean {
  val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
  return pm.isIgnoringBatteryOptimizations(context.packageName)
}

fun openHyperPermissionSetting(context: Context, type: HyperPermissionType) {
  val intent =
    when (type) {
      HyperPermissionType.ACCESSIBILITY ->
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
      HyperPermissionType.NOTIFICATION_ACCESS ->
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
      HyperPermissionType.BATTERY_UNRESTRICTED ->
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
      HyperPermissionType.APP_FILE_BRIDGE,
      HyperPermissionType.APP_INFO ->
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
          data = Uri.fromParts("package", context.packageName, null)
        }
    }.apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

  runCatching { context.startActivity(intent) }
    .onFailure {
      val fallback =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
          data = Uri.fromParts("package", context.packageName, null)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      runCatching { context.startActivity(fallback) }
    }
}
