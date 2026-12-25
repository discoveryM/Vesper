package com.example.ui.home

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppVaultStore
import com.example.data.PluginHubStore
import com.example.resolver.InstalledAppInfo
import com.example.resolver.SmartAppResolver
import com.example.ui.theme.VesperTokens
import kotlinx.coroutines.launch

private data class PluginCatalogEntry(
  val id: String,
  val name: String,
  val category: String,
  val description: String,
  val website: String,
  val packageNames: Set<String> = emptySet(),
  val permissionNote: String,
)

private data class PendingPluginLaunch(
  val title: String,
  val detail: String,
  val action: () -> Unit,
)

private val pluginCatalog = listOf(
  PluginCatalogEntry(
    id = "gemini",
    name = "Gemini",
    category = "AI",
    description = "Open Google's AI assistant in its official app or website.",
    website = "https://gemini.google.com/",
    packageNames = setOf("com.google.android.apps.bard"),
    permissionNote = "Vesper will only open Gemini. Your conversations and account remain inside Google's service.",
  ),
  PluginCatalogEntry(
    id = "penpot",
    name = "Penpot",
    category = "Design",
    description = "Open the open-source design and prototyping workspace — an alternative to Figma.",
    website = "https://design.penpot.app/",
    permissionNote = "Vesper opens Penpot only. Choose your account and decide what files to upload on Penpot itself.",
  ),
  PluginCatalogEntry(
    id = "notion",
    name = "Notion",
    category = "Productivity",
    description = "Open your notes, documents and workspace.",
    website = "https://www.notion.so/",
    packageNames = setOf("notion.id"),
    permissionNote = "Vesper opens Notion only. It cannot read your workspace through this launcher.",
  ),
  PluginCatalogEntry(
    id = "google-drive",
    name = "Google Drive",
    category = "Productivity",
    description = "Open cloud files and folders.",
    website = "https://drive.google.com/",
    packageNames = setOf("com.google.android.apps.docs"),
    permissionNote = "Vesper opens Drive only. It does not receive access to your files or Google account.",
  ),
  PluginCatalogEntry(
    id = "google-docs",
    name = "Google Docs",
    category = "Productivity",
    description = "Create and edit documents in the official Docs service.",
    website = "https://docs.google.com/document/",
    packageNames = setOf("com.google.android.apps.docs.editors.docs"),
    permissionNote = "Vesper opens Docs only. Choose the Google account inside Google's own sign-in flow.",
  ),
  PluginCatalogEntry(
    id = "github",
    name = "GitHub",
    category = "Development",
    description = "Open repositories, issues and code on GitHub.",
    website = "https://github.com/",
    permissionNote = "Vesper opens GitHub only. Repository permissions are managed by GitHub.",
  ),
  PluginCatalogEntry(
    id = "whatsapp",
    name = "WhatsApp",
    category = "Communication",
    description = "Open chats in WhatsApp or WhatsApp Web.",
    website = "https://web.whatsapp.com/",
    packageNames = setOf("com.whatsapp"),
    permissionNote = "Vesper opens WhatsApp. It does not read chats through this plugin shortcut.",
  ),
  PluginCatalogEntry(
    id = "telegram",
    name = "Telegram",
    category = "Communication",
    description = "Open Telegram or Telegram Web.",
    website = "https://web.telegram.org/",
    packageNames = setOf("org.telegram.messenger"),
    permissionNote = "Vesper opens Telegram only. Your messages remain inside Telegram.",
  ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginHubSheet(
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val tokens = VesperTokens.colors
  val scope = rememberCoroutineScope()
  val pluginStore = remember(context) { PluginHubStore(context.applicationContext) }
  val appVaultStore = remember(context) { AppVaultStore(context.applicationContext) }
  val resolver = remember(context) { SmartAppResolver(context.applicationContext, appVaultStore) }
  val enabledPlugins by pluginStore.enabledPluginIds.collectAsState(initial = emptySet())
  val customWebsites by pluginStore.customWebsites.collectAsState(initial = emptySet())
  val enabledAppPackages by pluginStore.enabledAppPackages.collectAsState(initial = emptySet())
  val disabledPackages by appVaultStore.disabledPackagesFlow.collectAsState(initial = emptySet())
  var installedApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
  var customWebsiteInput by remember { mutableStateOf("") }
  var installedAppQuery by remember { mutableStateOf("") }
  var customWebsiteError by remember { mutableStateOf<String?>(null) }
  var pendingLaunch by remember { mutableStateOf<PendingPluginLaunch?>(null) }

  LaunchedEffect(resolver) {
    installedApps = runCatching { resolver.loadAllLaunchableAppsForVault(includeIcons = true) }
      .getOrDefault(emptyList())
  }

  fun requestWebsiteLaunch(plugin: PluginCatalogEntry) {
    pendingLaunch = PendingPluginLaunch(
      title = "Open ${plugin.name}?",
      detail = "${plugin.permissionNote}\n\nAccount selection happens on the service's official sign-in screen. Vesper does not ask for or store your password.",
      action = {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(plugin.website)))
      },
    )
  }

  fun requestAppLaunch(app: InstalledAppInfo) {
    pendingLaunch = PendingPluginLaunch(
      title = "Open ${app.label}?",
      detail = "Vesper will launch this installed app. The app controls its own permissions and account sign-in. Vesper cannot read its private app data.",
      action = {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(app.packageName)
          ?: Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(app.packageName)
          }
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
      },
    )
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = tokens.elevatedSurface,
    contentColor = tokens.textPrimary,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Vesper Plugin Hub", style = MaterialTheme.typography.titleLarge, color = tokens.textPrimary)
        Text(
          "Choose the services and apps Vesper is allowed to open.",
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textSecondary,
        )
      }

      Surface(
        color = tokens.canvasBackground.copy(alpha = 0.72f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, tokens.hairlineBorder, RoundedCornerShape(16.dp)),
      ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Privacy & account control", fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
          Text(
            "Plugins start disabled. Enabling one lets Vesper offer its official app or website. Every launch still asks for your approval. Sign in and choose the account on the service itself; Vesper never stores service passwords.",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
          )
        }
      }

      pluginCatalog.groupBy { it.category }.forEach { (category, entries) ->
        Text(category.uppercase(), style = MaterialTheme.typography.labelMedium, color = tokens.accentSilverBlue)
        entries.forEach { plugin ->
          val enabled = plugin.id in enabledPlugins
          val matchingApp = installedApps.firstOrNull { app ->
            app.packageName in plugin.packageNames ||
              app.label.equals(plugin.name, ignoreCase = true)
          }
          PluginCatalogRow(
            plugin = plugin,
            enabled = enabled,
            installedApp = matchingApp,
            installedAppAllowed = matchingApp != null &&
              matchingApp.packageName in enabledAppPackages &&
              matchingApp.packageName !in disabledPackages,
            onEnabledChange = { checked ->
              scope.launch { pluginStore.setPluginEnabled(plugin.id, checked) }
            },
            onOpenApp = { matchingApp?.let(::requestAppLaunch) },
            onOpenWeb = { requestWebsiteLaunch(plugin) },
          )
        }
      }

      HorizontalDivider(color = tokens.hairlineBorder)
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("YOUR WEBSITES", style = MaterialTheme.typography.labelMedium, color = tokens.accentSilverBlue)
        Text(
          "Add any HTTPS website as a personal Vesper shortcut. It opens in your browser; it does not grant the site access to Vesper data.",
          style = MaterialTheme.typography.bodySmall,
          color = tokens.textSecondary,
        )
        OutlinedTextField(
          value = customWebsiteInput,
          onValueChange = {
            customWebsiteInput = it
            customWebsiteError = null
          },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true,
          label = { Text("Website URL") },
          placeholder = { Text("https://example.com") },
        )
        customWebsiteError?.let {
          Text(it, color = tokens.errorText, style = MaterialTheme.typography.bodySmall)
        }
        Button(
          onClick = {
            scope.launch {
              val saved = pluginStore.addCustomWebsite(customWebsiteInput)
              if (saved) customWebsiteInput = "" else customWebsiteError = "Enter a valid HTTPS website address."
            }
          },
          enabled = customWebsiteInput.isNotBlank(),
          colors = ButtonDefaults.buttonColors(containerColor = tokens.accentSilverBlue),
          modifier = Modifier.fillMaxWidth(),
        ) { Text("Add website") }
        customWebsites.sorted().forEach { url ->
          val id = "custom_${url.hashCode()}"
          val customEntry = PluginCatalogEntry(
            id = id,
            name = Uri.parse(url).host ?: url,
            category = "Your website",
            description = url,
            website = url,
            permissionNote = "Vesper will open this website in your browser. Sign in and choose an account on that website.",
          )
          PluginCatalogRow(
            plugin = customEntry,
            enabled = id in enabledPlugins,
            installedApp = null,
            onEnabledChange = { checked ->
              scope.launch { pluginStore.setPluginEnabled(id, checked) }
            },
            onOpenApp = {},
            onOpenWeb = { requestWebsiteLaunch(customEntry) },
          )
          TextButton(
            onClick = { scope.launch { pluginStore.removeCustomWebsite(url) } },
            modifier = Modifier.align(Alignment.End),
          ) { Text("Remove website") }
        }
      }

      HorizontalDivider(color = tokens.hairlineBorder)
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Text("Installed apps", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
          Text(
            "${installedApps.size} launchable apps found on this phone. APKs appear here after Android installs them.",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
          )
          Text(
            "Grant access only to apps you want Vesper to launch or automate. Until enabled, Vesper's app resolver will not target them. This does not unlock an app's private data.",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textMuted,
          )
        }
      }

      OutlinedTextField(
        value = installedAppQuery,
        onValueChange = { installedAppQuery = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text("Search installed apps") },
      )
      installedApps
        .filter { it.label.contains(installedAppQuery, ignoreCase = true) }
        .forEach { app ->
        val appEnabled = app.packageName in enabledAppPackages && app.packageName !in disabledPackages
        InstalledAppRow(
          app = app,
          enabled = appEnabled,
          blocked = app.packageName in disabledPackages,
          onEnabledChange = { checked ->
            scope.launch {
              pluginStore.setAppPackageEnabled(app.packageName, checked)
              if (checked) appVaultStore.setAppEnabled(app.packageName, true)
            }
          },
          onOpen = { if (appEnabled) requestAppLaunch(app) },
        )
      }

      Text(
        "Website-only services work without installing an APK. If an app is installed, use its app button; otherwise use the website button. Some services may require their own account or subscription.",
        style = MaterialTheme.typography.bodySmall,
        color = tokens.textMuted,
        modifier = Modifier.padding(bottom = 16.dp),
      )
    }
  }

  pendingLaunch?.let { request ->
    AlertDialog(
      onDismissRequest = { pendingLaunch = null },
      title = { Text(request.title) },
      text = { Text(request.detail) },
      confirmButton = {
        TextButton(
          onClick = {
            pendingLaunch = null
            runCatching { request.action() }
          },
        ) { Text("Allow & continue") }
      },
      dismissButton = {
        TextButton(onClick = { pendingLaunch = null }) { Text("Cancel") }
      },
      containerColor = tokens.elevatedSurface,
      titleContentColor = tokens.textPrimary,
      textContentColor = tokens.textSecondary,
    )
  }
}

@Composable
private fun PluginCatalogRow(
  plugin: PluginCatalogEntry,
  enabled: Boolean,
  installedApp: InstalledAppInfo?,
  installedAppAllowed: Boolean = false,
  onEnabledChange: (Boolean) -> Unit,
  onOpenApp: () -> Unit,
  onOpenWeb: () -> Unit,
) {
  val tokens = VesperTokens.colors
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .background(tokens.canvasBackground.copy(alpha = 0.58f))
      .border(1.dp, tokens.hairlineBorder, RoundedCornerShape(16.dp))
      .padding(13.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(plugin.name, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        Text(plugin.description, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
        Text(
          if (enabled) "ENABLED · permission required at launch" else "DISABLED",
          style = MaterialTheme.typography.labelSmall,
          color = if (enabled) tokens.statusGreen else tokens.textMuted,
        )
      }
      Switch(checked = enabled, onCheckedChange = onEnabledChange)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      if (installedApp != null) {
        OutlinedButton(
          onClick = onOpenApp,
          enabled = enabled && installedAppAllowed,
          modifier = Modifier.weight(1f),
          contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 7.dp),
        ) { Text("Open app", maxLines = 1) }
      }
      Button(
        onClick = onOpenWeb,
        enabled = enabled,
        modifier = Modifier.weight(1f),
        colors = ButtonDefaults.buttonColors(containerColor = tokens.accentSilverBlue),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 7.dp),
      ) { Text("Open website", maxLines = 1) }
    }
  }
}

@Composable
private fun InstalledAppRow(
  app: InstalledAppInfo,
  enabled: Boolean,
  blocked: Boolean,
  onEnabledChange: (Boolean) -> Unit,
  onOpen: () -> Unit,
) {
  val tokens = VesperTokens.colors
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .background(tokens.canvasBackground.copy(alpha = 0.55f))
      .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (app.icon != null) {
      Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)))
    } else {
      Box(
        modifier = Modifier.size(34.dp).clip(CircleShape).background(tokens.userBubble),
        contentAlignment = Alignment.Center,
      ) { Text(app.label.take(1).uppercase(), color = tokens.textPrimary) }
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(app.label, style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(
        when {
          blocked -> "Blocked in App Vault"
          enabled -> "Permission granted"
          else -> "Permission needed"
        },
        style = MaterialTheme.typography.labelSmall,
        color = if (enabled) tokens.statusGreen else tokens.textMuted,
      )
    }
    Switch(checked = enabled, onCheckedChange = onEnabledChange)
    TextButton(onClick = onOpen, enabled = enabled) { Text("Open") }
  }
}
