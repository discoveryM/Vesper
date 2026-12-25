package com.example.plugins

/**
 * Small in-process registry for built-in integrations. A future plugin
 * marketplace can load trusted, signed provider modules into the same contract.
 */
class PluginRegistry(plugins: Collection<VesperPlugin> = emptyList()) {
  private val providers = plugins.associateBy { it.descriptor.id }

  fun list(): List<PluginDescriptor> = providers.values.map { it.descriptor }.sortedBy { it.name }

  fun get(providerId: String): VesperPlugin? = providers[providerId]

  fun findAction(providerId: String, actionId: String): PluginAction? =
    providers[providerId]?.descriptor?.actions?.firstOrNull { it.id == actionId }
}

/**
 * Central policy check to keep provider actions least-privilege and consent-gated.
 * Call this before obtaining a token or invoking a provider adapter.
 */
object PluginExecutionPolicy {
  fun check(
    plugin: VesperPlugin,
    actionId: String,
    grantedScopes: Set<String>,
    providerConnected: Boolean,
    userConfirmed: Boolean,
  ): PluginExecutionResult? {
    val action = plugin.descriptor.actions.firstOrNull { it.id == actionId }
      ?: return PluginExecutionResult.Failure("This action is not supported by the provider.")

    if (!providerConnected) {
      return PluginExecutionResult.NeedsConnection(plugin.descriptor.id)
    }

    val missingScopes = action.requiredScopes - grantedScopes
    if (missingScopes.isNotEmpty()) {
      return PluginExecutionResult.NeedsPermission(missingScopes)
    }

    if (action.requiresUserConfirmation && !userConfirmed) {
      return PluginExecutionResult.NeedsConfirmation(
        actionId = action.id,
        summary = "Vesper is requesting approval to: ${action.title}",
      )
    }

    return null
  }
}
