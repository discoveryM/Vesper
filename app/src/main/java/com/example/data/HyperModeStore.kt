package com.example.data

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.hyperModeDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "vesper_hyper_mode_prefs")

@Immutable
data class HyperModePrefs(
  val hyperModeEnabled: Boolean = false,
  val hyperModePromptDismissed: Boolean = false,
  val appFileBridgeEnabled: Boolean = true,
  val callerIdGuardEnabled: Boolean = false,
  val callerIdPromptDismissed: Boolean = false,
  val hardwareQuickTriggerEnabled: Boolean = false,
)

class HyperModeStore(private val context: Context) {

  val prefsFlow: Flow<HyperModePrefs> =
    context.hyperModeDataStore.data.map { prefs ->
      HyperModePrefs(
        hyperModeEnabled = prefs[KEY_HYPER_ENABLED] ?: false,
        hyperModePromptDismissed = prefs[KEY_HYPER_PROMPT_DISMISSED] ?: false,
        appFileBridgeEnabled = prefs[KEY_APP_FILE_BRIDGE] ?: true,
        callerIdGuardEnabled = prefs[KEY_CALLER_ID_ENABLED] ?: false,
        callerIdPromptDismissed = prefs[KEY_CALLER_ID_DISMISSED] ?: false,
        hardwareQuickTriggerEnabled = prefs[KEY_HARDWARE_QUICK_TRIGGER] ?: false,
      )
    }

  suspend fun setHyperModeEnabled(enabled: Boolean) {
    context.hyperModeDataStore.edit { prefs ->
      prefs[KEY_HYPER_ENABLED] = enabled
    }
  }

  suspend fun setHyperPromptDismissed(dismissed: Boolean) {
    context.hyperModeDataStore.edit { prefs ->
      prefs[KEY_HYPER_PROMPT_DISMISSED] = dismissed
    }
  }

  suspend fun setAppFileBridgeEnabled(enabled: Boolean) {
    context.hyperModeDataStore.edit { prefs ->
      prefs[KEY_APP_FILE_BRIDGE] = enabled
    }
  }

  suspend fun setCallerIdGuardEnabled(enabled: Boolean) {
    context.hyperModeDataStore.edit { prefs ->
      prefs[KEY_CALLER_ID_ENABLED] = enabled
    }
  }

  suspend fun setCallerIdPromptDismissed(dismissed: Boolean) {
    context.hyperModeDataStore.edit { prefs ->
      prefs[KEY_CALLER_ID_DISMISSED] = dismissed
    }
  }

  suspend fun setHardwareQuickTriggerEnabled(enabled: Boolean) {
    context.getSharedPreferences(HW_SHARED_PREFS, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_SYNC_HARDWARE_QUICK_TRIGGER, enabled)
      .apply()
    context.hyperModeDataStore.edit { prefs ->
      prefs[KEY_HARDWARE_QUICK_TRIGGER] = enabled
    }
  }

  companion object {
    const val HW_SHARED_PREFS = "vesper_hw_prefs"
    const val KEY_SYNC_HARDWARE_QUICK_TRIGGER = "hw_quick_trigger_enabled"

    private val KEY_HYPER_ENABLED = booleanPreferencesKey("hyper_mode_enabled")
    private val KEY_HYPER_PROMPT_DISMISSED = booleanPreferencesKey("hyper_mode_prompt_dismissed")
    private val KEY_APP_FILE_BRIDGE = booleanPreferencesKey("app_file_bridge_enabled")
    private val KEY_CALLER_ID_ENABLED = booleanPreferencesKey("caller_id_guard_enabled")
    private val KEY_CALLER_ID_DISMISSED = booleanPreferencesKey("caller_id_prompt_dismissed")
    private val KEY_HARDWARE_QUICK_TRIGGER = booleanPreferencesKey("hardware_quick_trigger_enabled")
  }
}
