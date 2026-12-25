package com.example.data

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.pluginHubDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "vesper_plugin_hub")

/** Stores only the user's enabled plugin IDs. OAuth tokens and passwords are never stored here. */
class PluginHubStore(private val context: Context) {
  private val enabledKey = stringSetPreferencesKey("enabled_plugin_ids")
  private val customWebsitesKey = stringSetPreferencesKey("custom_websites")

  val enabledPluginIds: Flow<Set<String>> =
    context.pluginHubDataStore.data.map { it[enabledKey] ?: emptySet() }

  val customWebsites: Flow<Set<String>> =
    context.pluginHubDataStore.data.map { it[customWebsitesKey] ?: emptySet() }

  suspend fun getEnabledPluginIds(): Set<String> = enabledPluginIds.first()

  suspend fun addCustomWebsite(rawUrl: String): Boolean {
    val normalized = rawUrl.trim().let { if (it.startsWith("https://", ignoreCase = true)) it else "https://$it" }
    val uri = Uri.parse(normalized)
    if (uri.scheme != "https" || uri.host.isNullOrBlank()) return false
    context.pluginHubDataStore.edit { prefs ->
      prefs[customWebsitesKey] = (prefs[customWebsitesKey] ?: emptySet()) + normalized
    }
    return true
  }

  suspend fun removeCustomWebsite(url: String) {
    context.pluginHubDataStore.edit { prefs ->
      prefs[customWebsitesKey] = (prefs[customWebsitesKey] ?: emptySet()) - url
      val id = "custom_${url.hashCode()}"
      prefs[enabledKey] = (prefs[enabledKey] ?: emptySet()) - id
    }
  }

  suspend fun setPluginEnabled(pluginId: String, enabled: Boolean) {
    context.pluginHubDataStore.edit { prefs ->
      val current = prefs[enabledKey] ?: emptySet()
      prefs[enabledKey] = if (enabled) current + pluginId else current - pluginId
    }
  }
}
