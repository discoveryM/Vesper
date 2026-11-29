package com.example.hardware

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.Settings
import androidx.compose.runtime.Immutable
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class DeviceHealthSnapshot(
  val batteryPercent: Int,
  val isCharging: Boolean,
  val connectionType: String,
  val connectionSpeedLabel: String,
  val isOnline: Boolean,
  val storageUsedLabel: String,
  val storageTotalLabel: String,
  val storageUsedFraction: Float,
)

/**
 * Live Android telemetry reader for Device Health & Offline Mode detection.
 */
object DeviceHealthDiagnostics {

  fun isCurrentlyOnline(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
      (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
  }

  fun captureSnapshot(context: Context): DeviceHealthSnapshot {
    // 1. Battery & Charging Status
    val batteryIntent =
      runCatching {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
      }.getOrNull()
    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val batteryPct =
      if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100)
      else 100
    val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val isCharging =
      status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL

    // 2. Network Type & Downstream Speed
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    val activeNetwork = cm?.activeNetwork
    val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
    val online =
      caps != null &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    val connectionType =
      when {
        !online -> "Disconnected"
        caps!!.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        else -> "Online"
      }
    val downKbps = caps?.linkDownstreamBandwidthKbps ?: 0
    val speedLabel =
      when {
        !online -> "Offline"
        downKbps >= 1000 -> "${downKbps / 1000} Mbps"
        downKbps > 0 -> "$downKbps Kbps"
        else -> "Active"
      }

    // 3. Internal Storage Telemetry
    val stat = StatFs(Environment.getDataDirectory().path)
    val totalBytes = stat.totalBytes.coerceAtLeast(1L)
    val availBytes = stat.availableBytes.coerceIn(0L, totalBytes)
    val usedBytes = (totalBytes - availBytes).coerceAtLeast(0L)
    val usedFraction = (usedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)

    return DeviceHealthSnapshot(
      batteryPercent = batteryPct,
      isCharging = isCharging,
      connectionType = connectionType,
      connectionSpeedLabel = speedLabel,
      isOnline = online,
      storageUsedLabel = formatGb(usedBytes),
      storageTotalLabel = formatGb(totalBytes),
      storageUsedFraction = usedFraction,
    )
  }

  fun openStorageSettings(context: Context): Boolean {
    val candidates =
      buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          add(Intent(StorageManager.ACTION_MANAGE_STORAGE))
        }
        add(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
        add(Intent(Settings.ACTION_SETTINGS))
      }
    for (intent in candidates) {
      val launched =
        runCatching {
          intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          context.startActivity(intent)
          true
        }.getOrDefault(false)
      if (launched) return true
    }
    return false
  }

  private fun formatGb(bytes: Long): String {
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f GB", gb)
  }
}

class NetworkConnectivityMonitor(context: Context) {
  private val appContext = context.applicationContext
  private val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

  private val _isOnline = MutableStateFlow(DeviceHealthDiagnostics.isCurrentlyOnline(appContext))
  val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

  private val callback =
    object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        _isOnline.value = DeviceHealthDiagnostics.isCurrentlyOnline(appContext)
      }

      override fun onLost(network: Network) {
        _isOnline.value = DeviceHealthDiagnostics.isCurrentlyOnline(appContext)
      }

      override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
        _isOnline.value = DeviceHealthDiagnostics.isCurrentlyOnline(appContext)
      }
    }

  init {
    runCatching { cm?.registerDefaultNetworkCallback(callback) }
  }

  fun release() {
    runCatching { cm?.unregisterNetworkCallback(callback) }
  }
}
