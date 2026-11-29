package com.example.hardware

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.telecom.Call
import android.telecom.CallScreeningService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Play-Policy compliant CallScreeningService for Vesper Caller ID & 4-AI Spam Guard.
 * Receives incoming call metadata via RoleManager.ROLE_CALL_SCREENING without needing
 * READ_CALL_LOG or SYSTEM_ALERT_WINDOW permissions.
 */
class VesperCallScreeningService : CallScreeningService() {

  override fun onScreenCall(callDetails: Call.Details) {
    val isIncoming =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        callDetails.callDirection == Call.Details.DIRECTION_INCOMING
      } else {
        true
      }

    if (isIncoming) {
      val handle = callDetails.handle?.schemeSpecificPart?.trim()
      if (!handle.isNullOrBlank()) {
        _incomingNumbers.tryEmit(handle)
      }
    }

    // Never block or delay the user's call by default; respond immediately.
    respondToCall(callDetails, CallResponse.Builder().build())
  }

  companion object {
    private val _incomingNumbers = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val incomingNumbers: SharedFlow<String> = _incomingNumbers.asSharedFlow()
  }
}

fun isCallScreeningRoleHeld(context: Context): Boolean {
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
  val roleManager = context.getSystemService(RoleManager::class.java) ?: return false
  return roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) &&
    roleManager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
}

fun createCallScreeningPermissionIntent(context: Context): Intent {
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
    val roleManager = context.getSystemService(RoleManager::class.java)
    if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
      return roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
    }
  }
  return Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply {
    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  }
}
