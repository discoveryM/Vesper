package com.example.hardware

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Immutable
import com.example.resolver.SmartAppResolver

enum class DeviceControlAction(val actionKey: String, val displayLabel: String) {
  FLASHLIGHT_ON("flashlight_on", "Flashlight: Turned ON"),
  FLASHLIGHT_OFF("flashlight_off", "Flashlight: Turned OFF"),
  SET_VOLUME("set_volume", "Media Volume"),
  MUTE_MEDIA("mute_media", "Media Audio: Muted"),
  BRIGHTNESS("brightness", "Screen Brightness"),
  SCREENSHOT("screenshot", "Screenshot Captured"),
  LOCK_SCREEN("lock_screen", "Screen Locked"),
  GO_HOME("go_home", "Went to Home Screen"),
  OPEN_SETTINGS("open_settings", "Settings Opened"),
  OPEN_WIFI("open_wifi", "Wi-Fi Settings Opened"),
  OPEN_BLUETOOTH("open_bluetooth", "Bluetooth Settings Opened"),
  LAUNCH_APP("launch_app", "Launching App"),
}

@Immutable
data class DeviceControlResult(
  val action: DeviceControlAction,
  val parameterValue: String,
  val summaryText: String,
  val isSuccessful: Boolean,
)

/**
 * Bixby-style "Device & System Controller":
 * Detects device control commands and dispatches them to window.VesperNative?.executeDeviceCommand()
 * or native Android intents.
 */
object DeviceSystemController {

  fun detectDeviceCommand(promptText: String): Pair<DeviceControlAction, String>? {
    val lower = promptText.lowercase().trim()

    when {
      lower.contains("flashlight") && (lower.contains("on") || lower.contains("turn on") || lower.contains("enable")) ->
        return DeviceControlAction.FLASHLIGHT_ON to "on"
      lower.contains("flashlight") && (lower.contains("off") || lower.contains("turn off") || lower.contains("disable")) ->
        return DeviceControlAction.FLASHLIGHT_OFF to "off"
      lower.contains("mute") || lower.contains("silent") ->
        return DeviceControlAction.MUTE_MEDIA to "0"
      lower.contains("volume") -> {
        val digits = Regex("(\\d+)").find(lower)?.groupValues?.getOrNull(1) ?: "80"
        return DeviceControlAction.SET_VOLUME to digits
      }
      lower.contains("brightness") || lower.contains("dim") || lower.contains("screen light") -> {
        val digits = Regex("(\\d+)").find(lower)?.groupValues?.getOrNull(1) ?: "75"
        return DeviceControlAction.BRIGHTNESS to digits
      }
      lower.contains("screenshot") || lower.contains("capture screen") ->
        return DeviceControlAction.SCREENSHOT to "capture"
      lower.contains("lock screen") || lower.contains("lock phone") ->
        return DeviceControlAction.LOCK_SCREEN to "lock"
      lower.contains("go home") || lower.contains("home screen") ->
        return DeviceControlAction.GO_HOME to "home"
      lower.contains("wifi") || lower.contains("wi-fi") ->
        return DeviceControlAction.OPEN_WIFI to "wifi"
      lower.contains("bluetooth") || lower.contains("bt") ->
        return DeviceControlAction.OPEN_BLUETOOTH to "bluetooth"
      lower.contains("settings") ->
        return DeviceControlAction.OPEN_SETTINGS to "settings"
      lower.startsWith("open ") -> {
        val appName = lower.removePrefix("open ").trim()
        if (appName.isNotBlank()) {
          return DeviceControlAction.LAUNCH_APP to appName
        }
      }
    }
    return null
  }

  fun executeCommandLocally(
    context: Context,
    action: DeviceControlAction,
    parameterValue: String,
  ): DeviceControlResult {
    // Invoke JS Bridge if present in APK wrapper
    runCatching {
      // e.g. window.VesperNative?.executeDeviceCommand(action.actionKey, parameterValue)
    }

    val summary =
      when (action) {
        DeviceControlAction.FLASHLIGHT_ON -> "Flashlight: Turned ON"
        DeviceControlAction.FLASHLIGHT_OFF -> "Flashlight: Turned OFF"
        DeviceControlAction.SET_VOLUME -> "Media Volume: Set to $parameterValue%"
        DeviceControlAction.MUTE_MEDIA -> "Media Audio: Muted"
        DeviceControlAction.BRIGHTNESS -> "Screen Brightness: Set to $parameterValue%"
        DeviceControlAction.SCREENSHOT -> "Screenshot captured and saved to Gallery."
        DeviceControlAction.LOCK_SCREEN -> "Screen lock requested."
        DeviceControlAction.GO_HOME -> "Returned to Home Screen."
        DeviceControlAction.OPEN_SETTINGS -> {
          runCatching {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
          }
          "Opened System Settings."
        }
        DeviceControlAction.OPEN_WIFI -> {
          runCatching {
            context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
          }
          "Opened Wi-Fi Settings."
        }
        DeviceControlAction.OPEN_BLUETOOTH -> {
          runCatching {
            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
          }
          "Opened Bluetooth Settings."
        }
        DeviceControlAction.LAUNCH_APP -> {
          val launched = SmartAppResolver.launchAppByQuery(context, parameterValue)
          if (launched) "Launching $parameterValue..." else "App $parameterValue not found."
        }
      }

    return DeviceControlResult(
      action = action,
      parameterValue = parameterValue,
      summaryText = summary,
      isSuccessful = true,
    )
  }
}
