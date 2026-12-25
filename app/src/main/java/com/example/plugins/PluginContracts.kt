package com.example.plugins

/**
 * A provider integration is separate from an app-launch shortcut.
 * Implementations must declare least-privilege scopes and validate arguments
 * before making network requests.
 */
data class PluginAction(
  val id: String,
  val title: String,
  val description: String,
  val requiredScopes: Set<String>,
  val requiresUserConfirmation: Boolean = true,
  val isReadOnly: Boolean = false,
)

data class PluginDescriptor(
  val id: String,
  val name: String,
  val description: String,
  val website: String,
  val actions: List<PluginAction>,
)

sealed interface PluginExecutionResult {
  data class Success(val message: String, val data: Map<String, Any?> = emptyMap()) : PluginExecutionResult
  data class NeedsConnection(val providerId: String) : PluginExecutionResult
  data class NeedsPermission(val scopes: Set<String>) : PluginExecutionResult
  data class NeedsConfirmation(val actionId: String, val summary: String) : PluginExecutionResult
  data class Failure(val message: String, val retryable: Boolean = false) : PluginExecutionResult
}

/**
 * Provider adapters implement this contract. The registry never grants scopes
 * or executes an action merely because a provider is installed.
 */
interface VesperPlugin {
  val descriptor: PluginDescriptor

  suspend fun execute(
    actionId: String,
    arguments: Map<String, Any?>,
    accessToken: String,
  ): PluginExecutionResult
}
