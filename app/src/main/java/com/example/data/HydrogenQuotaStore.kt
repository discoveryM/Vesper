package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit

/**
 * Tracks daily quota and speed preferences for Gemini 4 Hydrogen in Deep Research mode.
 * Default daily cap: 20 requests/day, auto-resetting every 24 hours.
 * Locks immediately to 0 when an HTTP 429 / RESOURCE_EXHAUSTED error is encountered.
 */
class HydrogenQuotaStore(context: Context) {

  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _remainingFlow = MutableStateFlow(readAndCheckReset())
  val remainingFlow: StateFlow<Int> = _remainingFlow.asStateFlow()

  private val _isFasterModeFlow = MutableStateFlow(prefs.getBoolean(KEY_FASTER_MODE, false))
  val isFasterModeFlow: StateFlow<Boolean> = _isFasterModeFlow.asStateFlow()

  fun getRemainingRequests(): Int {
    val current = readAndCheckReset()
    _remainingFlow.value = current
    return current
  }

  fun isFasterMode(): Boolean = _isFasterModeFlow.value

  fun setFasterMode(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_FASTER_MODE, enabled).apply()
    _isFasterModeFlow.value = enabled
  }

  @Synchronized
  fun recordRequestCompleted() {
    val current = readAndCheckReset()
    val updated = (current - 1).coerceAtLeast(0)
    prefs.edit().putInt(KEY_REMAINING_REQUESTS, updated).apply()
    _remainingFlow.value = updated
    Log.d(TAG, "Gemini 4 Hydrogen request completed. Remaining today: $updated/$DAILY_CAP")
  }

  @Synchronized
  fun recordQuotaExceeded() {
    prefs.edit().putInt(KEY_REMAINING_REQUESTS, 0).apply()
    _remainingFlow.value = 0
    Log.w(TAG, "Gemini 4 Hydrogen hit quota exhaustion/429. Locked to 0/$DAILY_CAP for current cycle.")
  }

  @Synchronized
  fun resetDailyQuotaNow() {
    prefs.edit()
      .putInt(KEY_REMAINING_REQUESTS, DAILY_CAP)
      .putLong(KEY_RESET_TIMESTAMP, System.currentTimeMillis())
      .apply()
    _remainingFlow.value = DAILY_CAP
    Log.d(TAG, "Gemini 4 Hydrogen quota reset to $DAILY_CAP.")
  }

  @Synchronized
  private fun readAndCheckReset(): Int {
    val now = System.currentTimeMillis()
    val lastReset = prefs.getLong(KEY_RESET_TIMESTAMP, 0L)
    val elapsed = now - lastReset

    if (lastReset == 0L || elapsed >= RESET_INTERVAL_MS) {
      prefs.edit()
        .putInt(KEY_REMAINING_REQUESTS, DAILY_CAP)
        .putLong(KEY_RESET_TIMESTAMP, now)
        .apply()
      return DAILY_CAP
    }

    return prefs.getInt(KEY_REMAINING_REQUESTS, DAILY_CAP).coerceIn(0, DAILY_CAP)
  }

  companion object {
    private const val TAG = "HydrogenQuotaStore"
    private const val PREFS_NAME = "vesper_hydrogen_quota_prefs"
    private const val KEY_REMAINING_REQUESTS = "hydrogen_remaining_requests"
    private const val KEY_RESET_TIMESTAMP = "hydrogen_reset_timestamp"
    private const val KEY_FASTER_MODE = "hydrogen_faster_mode"
    const val DAILY_CAP = 20
    private val RESET_INTERVAL_MS = TimeUnit.HOURS.toMillis(24)
  }
}
