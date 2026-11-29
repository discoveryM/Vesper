package com.example.vault

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.resolver.InstalledAppInfo
import com.example.ui.theme.VesperTokens
import com.example.ui.theme.capsuleHairlineBorder
import com.example.ui.theme.hairlineBorder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Phase 5 First-Time "Save [App Name] Login Once" capture bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveOnceCredentialSheet(
  appLabel: String,
  initialUsername: String = "",
  onSaveAndContinue: (username: String, passwordChars: CharArray) -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VesperTokens.colors
  var username by remember(initialUsername) { mutableStateOf(initialUsername) }
  var password by remember { mutableStateOf("") }
  var showPassword by remember { mutableStateOf(false) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = tokens.elevatedSurface,
    contentColor = tokens.textPrimary,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(14.dp),
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 24.dp, vertical = 14.dp)
          .testTag("save_once_sheet"),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Outlined.Lock,
          contentDescription = null,
          tint = tokens.accentSilverBlue,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = stringResource(R.string.save_once_title, appLabel),
          style = MaterialTheme.typography.titleMedium,
          color = tokens.textPrimary,
        )
      }

      // Security Chip Reassurance Badge
      Surface(
        color = tokens.canvasBackground.copy(alpha = 0.55f),
        shape = RoundedCornerShape(14.dp),
        modifier =
          Modifier
            .fillMaxWidth()
            .hairlineBorder(RoundedCornerShape(14.dp), tokens.hairlineBorder),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
          Box(
            modifier = Modifier.size(6.dp).clip(CircleShape).background(tokens.statusGreen),
          )
          Text(
            text = stringResource(R.string.save_once_badge),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
          )
        }
      }

      VaultTextInput(
        label = stringResource(R.string.save_once_username_label),
        placeholder = stringResource(R.string.save_once_username_hint),
        value = username,
        onValueChange = { username = it },
        isPassword = false,
        reveal = true,
        onToggleReveal = {},
        testTag = "save_once_username",
      )

      VaultTextInput(
        label = stringResource(R.string.save_once_password_label),
        placeholder = stringResource(R.string.save_once_password_hint),
        value = password,
        onValueChange = { password = it },
        isPassword = true,
        reveal = showPassword,
        onToggleReveal = { showPassword = !showPassword },
        testTag = "save_once_password",
      )

      Button(
        onClick = {
          val chars = password.toCharArray()
          password = ""
          onSaveAndContinue(username.trim(), chars)
        },
        enabled = username.isNotBlank() && password.isNotEmpty(),
        shape = CircleShape,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = tokens.textPrimary,
            contentColor = tokens.canvasBackground,
            disabledContainerColor = tokens.userBubble,
            disabledContentColor = tokens.textMuted,
          ),
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_once_submit"),
      ) {
        Text(
          text = stringResource(R.string.save_once_button),
          style = MaterialTheme.typography.labelLarge,
        )
      }

      Spacer(modifier = Modifier.height(8.dp))
    }
  }
}

private enum class VaultTab {
  CONNECTED_APPS,
  SAVED_LOGINS,
  CREDENTIALS_WIFI_SAFE,
}

/**
 * Combined Vault & Connected Apps Manager:
 * - Tab 1: Searchable installed user apps with opt-out toggles (Phase 2)
 * - Tab 2: Biometric-gated Saved Logins Vault Manager (Phase 5)
 * - Tab 3: Local Encrypted Credential & Wi-Fi Safe (Account Logins, Wi-Fi Passwords, Recovery Codes)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultHubBottomSheet(
  apps: List<InstalledAppInfo>,
  disabledPackages: Set<String>,
  isLoadingApps: Boolean,
  credentials: List<VaultCredentialMeta>,
  biometricLockEnabled: Boolean,
  onLoadApps: () -> Unit,
  onToggleApp: (String, Boolean) -> Unit,
  onSaveCredential: (InstalledAppInfo, String, CharArray) -> Unit,
  onSaveSafeEntry: (category: String, label: String, identifier: String, secretChars: CharArray, notes: String) -> Unit = { _, _, _, chars, _ ->
    chars.fill('\u0000')
  },
  onDeleteCredential: (String) -> Unit,
  onReadPasswordTemp: (String) -> CharArray?,
  onToggleBiometricLock: (Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VesperTokens.colors
  val activity = LocalActivity.current as? FragmentActivity
  val clipboardManager = LocalClipboardManager.current
  val scope = rememberCoroutineScope()

  var activeTab by remember { mutableStateOf(VaultTab.CONNECTED_APPS) }
  var isSafeUnlocked by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }
  var safeCategoryFilter by remember { mutableStateOf("All") }
  var revealedCredId by remember { mutableStateOf<String?>(null) }
  var revealedPasswordText by remember { mutableStateOf<String?>(null) }
  var copiedCredId by remember { mutableStateOf<String?>(null) }
  var addLoginTargetApp by remember { mutableStateOf<InstalledAppInfo?>(null) }
  var showAddSafeEntrySheet by remember { mutableStateOf(false) }
  var biometricError by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(Unit) { onLoadApps() }

  val filteredApps =
    remember(apps, searchQuery) {
      val q = searchQuery.trim().lowercase()
      if (q.isEmpty()) apps
      else apps.filter { it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
    }

  val appLogins =
    remember(credentials) {
      credentials.filter { !it.packageName.startsWith("safe.") }
    }

  val safeEntries =
    remember(credentials, safeCategoryFilter) {
      val base = credentials.filter { it.packageName.startsWith("safe.") }
      if (safeCategoryFilter == "All") base
      else base.filter { it.category == safeCategoryFilter }
    }

  fun runBiometricGate(title: String, subtitle: String, action: () -> Unit) {
    if (activity == null) {
      action()
      return
    }
    LocalPasswordVault.authenticateWithBiometrics(
      activity = activity,
      title = title,
      subtitle = subtitle,
      onSuccess = {
        biometricError = null
        action()
      },
      onError = { err -> biometricError = err },
    )
  }

  ModalBottomSheet(
    onDismissRequest = {
      revealedPasswordText = null
      revealedCredId = null
      onDismiss()
    },
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = tokens.elevatedSurface,
    contentColor = tokens.textPrimary,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .fillMaxHeight(0.88f)
          .navigationBarsPadding()
          .padding(horizontal = 20.dp),
    ) {
      // Segmented Minimalist Tabs (Connected Apps | Saved Logins | Creds & Wi-Fi Safe)
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(tokens.canvasBackground.copy(alpha = 0.6f))
            .hairlineBorder(CircleShape, tokens.hairlineBorder)
            .padding(4.dp),
      ) {
        VaultSegmentTab(
          label = stringResource(R.string.vault_tab_connected_apps),
          selected = activeTab == VaultTab.CONNECTED_APPS,
          onClick = { activeTab = VaultTab.CONNECTED_APPS },
          modifier = Modifier.weight(1f).testTag("vault_tab_apps"),
        )
        VaultSegmentTab(
          label = "${stringResource(R.string.vault_tab_saved_logins)} (${appLogins.size})",
          selected = activeTab == VaultTab.SAVED_LOGINS,
          onClick = { activeTab = VaultTab.SAVED_LOGINS },
          modifier = Modifier.weight(1f).testTag("vault_tab_logins"),
        )
        VaultSegmentTab(
          label = stringResource(R.string.vault_tab_creds_safe),
          selected = activeTab == VaultTab.CREDENTIALS_WIFI_SAFE,
          onClick = {
            if (biometricLockEnabled && !isSafeUnlocked) {
              runBiometricGate(
                title = "Unlock Credentials & Wi-Fi Safe",
                subtitle = "Verify PIN or biometrics to access encrypted credentials",
              ) {
                isSafeUnlocked = true
                activeTab = VaultTab.CREDENTIALS_WIFI_SAFE
              }
            } else {
              isSafeUnlocked = true
              activeTab = VaultTab.CREDENTIALS_WIFI_SAFE
            }
          },
          modifier = Modifier.weight(1f).testTag("vault_tab_safe"),
        )
      }

      Spacer(modifier = Modifier.height(14.dp))

      when (activeTab) {
        VaultTab.CONNECTED_APPS -> {
          Text(
            text = stringResource(R.string.vault_apps_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
          )
          Spacer(modifier = Modifier.height(12.dp))

          val searchShape = RoundedCornerShape(16.dp)
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(searchShape)
                .background(tokens.userBubble)
                .hairlineBorder(searchShape, tokens.capsuleBorder)
                .padding(horizontal = 14.dp, vertical = 11.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Search,
              contentDescription = null,
              tint = tokens.textSecondary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
              if (searchQuery.isEmpty()) {
                Text(
                  text = stringResource(R.string.vault_apps_search_hint),
                  style = MaterialTheme.typography.bodyMedium,
                  color = tokens.textSecondary,
                )
              }
              BasicTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
                cursorBrush = SolidColor(tokens.accentSilverBlue),
                modifier = Modifier.fillMaxWidth().testTag("vault_apps_search"),
              )
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
          HorizontalDivider(color = tokens.hairlineBorder)

          when {
            isLoadingApps -> {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().weight(1f)) {
                CircularProgressIndicator(color = tokens.accentSilverBlue, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
              }
            }
            filteredApps.isEmpty() -> {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().weight(1f)) {
                Text(text = stringResource(R.string.vault_apps_empty), style = MaterialTheme.typography.bodyMedium, color = tokens.textSecondary)
              }
            }
            else -> {
              LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                items(filteredApps, key = { it.packageName }) { app ->
                  val isEnabled = app.packageName !in disabledPackages
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.canvasBackground.copy(alpha = 0.45f))
                        .hairlineBorder(RoundedCornerShape(14.dp), tokens.hairlineBorder)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                  ) {
                    AppIconThumb(app)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                      Text(text = app.label, style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text(text = app.packageName, style = MaterialTheme.typography.bodySmall, color = tokens.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Switch(
                      checked = isEnabled,
                      onCheckedChange = { checked -> onToggleApp(app.packageName, checked) },
                      colors =
                        SwitchDefaults.colors(
                          checkedThumbColor = tokens.canvasBackground,
                          checkedTrackColor = tokens.accentSilverBlue,
                          uncheckedThumbColor = tokens.textSecondary,
                          uncheckedTrackColor = tokens.userBubble,
                        ),
                    )
                  }
                }
              }
            }
          }
        }

        VaultTab.SAVED_LOGINS -> {
          // Saved Logins Vault Manager
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(tokens.canvasBackground.copy(alpha = 0.45f))
                .hairlineBorder(RoundedCornerShape(14.dp), tokens.hairlineBorder)
                .padding(horizontal = 12.dp, vertical = 10.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.Fingerprint,
              contentDescription = null,
              tint = tokens.accentSilverBlue,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text(text = stringResource(R.string.vault_biometric_lock_label), style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary)
              Text(text = stringResource(R.string.vault_biometric_lock_desc), style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
            }
            Switch(
              checked = biometricLockEnabled,
              onCheckedChange = onToggleBiometricLock,
              colors =
                SwitchDefaults.colors(
                  checkedThumbColor = tokens.canvasBackground,
                  checkedTrackColor = tokens.accentSilverBlue,
                  uncheckedThumbColor = tokens.textSecondary,
                  uncheckedTrackColor = tokens.userBubble,
                ),
            )
          }

          if (biometricError != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = biometricError.orEmpty(),
              style = MaterialTheme.typography.bodySmall,
              color = tokens.accentSilverBlue,
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          // Add New Login Pill
          val defaultAddApp =
            apps.firstOrNull { !it.isSystemApp }
              ?: apps.firstOrNull()
              ?: InstalledAppInfo("com.example.app", "Custom App")

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier =
              Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(tokens.userBubble)
                .hairlineBorder(CircleShape, tokens.capsuleBorder)
                .clickable(role = Role.Button) { addLoginTargetApp = defaultAddApp }
                .padding(vertical = 11.dp)
                .testTag("vault_add_login_button"),
          ) {
            Icon(imageVector = Icons.Outlined.Add, contentDescription = null, tint = tokens.textPrimary, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(R.string.vault_add_login), style = MaterialTheme.typography.labelLarge, color = tokens.textPrimary)
          }

          Spacer(modifier = Modifier.height(10.dp))
          HorizontalDivider(color = tokens.hairlineBorder)

          if (appLogins.isEmpty()) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().weight(1f)) {
              Text(
                text = stringResource(R.string.vault_empty_logins),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary,
              )
            }
          } else {
            LazyColumn(
              modifier = Modifier.weight(1f),
              contentPadding = PaddingValues(vertical = 10.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(appLogins, key = { it.id }) { cred ->
                val isRevealed = revealedCredId == cred.id && revealedPasswordText != null
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(14.dp))
                      .background(tokens.canvasBackground.copy(alpha = 0.45f))
                      .hairlineBorder(RoundedCornerShape(14.dp), tokens.hairlineBorder)
                      .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(text = cred.appLabel, style = MaterialTheme.typography.bodyMedium, color = tokens.textPrimary)
                    Text(text = cred.username, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
                    Text(
                      text = if (isRevealed) revealedPasswordText.orEmpty() else "••••••••••••",
                      style = MaterialTheme.typography.labelSmall,
                      color = if (isRevealed) tokens.accentSilverBlue else tokens.textMuted,
                      modifier = Modifier.padding(top = 4.dp),
                    )
                  }

                  IconButton(
                    onClick = {
                      if (isRevealed) {
                        revealedCredId = null
                        revealedPasswordText = null
                      } else {
                        runBiometricGate(
                          title = "Unlock ${cred.appLabel} Password",
                          subtitle = "Verify identity to reveal encrypted credential",
                        ) {
                          val chars = onReadPasswordTemp(cred.id)
                          if (chars != null) {
                            revealedCredId = cred.id
                            revealedPasswordText = String(chars)
                            chars.fill('\u0000')
                          }
                        }
                      }
                    },
                  ) {
                    Icon(
                      imageVector = if (isRevealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                      contentDescription = "Reveal password",
                      tint = tokens.textSecondary,
                      modifier = Modifier.size(18.dp),
                    )
                  }

                  IconButton(
                    onClick = {
                      runBiometricGate(
                        title = "Delete ${cred.appLabel} Login",
                        subtitle = "Verify identity to remove saved credential",
                      ) {
                        if (revealedCredId == cred.id) {
                          revealedCredId = null
                          revealedPasswordText = null
                        }
                        onDeleteCredential(cred.id)
                      }
                    },
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.DeleteOutline,
                      contentDescription = "Delete credential",
                      tint = tokens.textSecondary,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
            }
          }
        }

        VaultTab.CREDENTIALS_WIFI_SAFE -> {
          // Local Encrypted Credential Safe (Android Keystore AES-256-GCM, strictly on-device)
          Surface(
            color = tokens.canvasBackground.copy(alpha = 0.6f),
            shape = RoundedCornerShape(14.dp),
            modifier =
              Modifier
                .fillMaxWidth()
                .hairlineBorder(RoundedCornerShape(14.dp), tokens.hairlineBorder),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
              Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = tokens.statusGreen,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = stringResource(R.string.vault_safe_encryption_banner),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textSecondary,
              )
            }
          }

          if (biometricError != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = biometricError.orEmpty(),
              style = MaterialTheme.typography.bodySmall,
              color = tokens.accentSilverBlue,
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          // Category Filter Chips (All, Account, Wi-Fi, Recovery)
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          ) {
            listOf(
              "All",
              VaultCredentialMeta.CATEGORY_ACCOUNT,
              VaultCredentialMeta.CATEGORY_WIFI,
              VaultCredentialMeta.CATEGORY_RECOVERY,
            ).forEach { cat ->
              val selected = safeCategoryFilter == cat
              Box(
                contentAlignment = Alignment.Center,
                modifier =
                  Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .background(if (selected) tokens.userBubble else tokens.canvasBackground.copy(alpha = 0.6f))
                    .hairlineBorder(CircleShape, if (selected) tokens.focusedBorder else tokens.hairlineBorder)
                    .clickable(role = Role.Tab) { safeCategoryFilter = cat }
                    .padding(horizontal = 14.dp, vertical = 7.dp)
                    .testTag("safe_filter_${cat.lowercase().replace("-", "")}"),
              ) {
                Text(
                  text = cat,
                  style = MaterialTheme.typography.labelMedium,
                  color = if (selected) tokens.accentSilverBlue else tokens.textSecondary,
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier =
              Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(tokens.textPrimary)
                .clickable(role = Role.Button) { showAddSafeEntrySheet = true }
                .padding(vertical = 11.dp)
                .testTag("vault_add_safe_entry_button"),
          ) {
            Icon(imageVector = Icons.Outlined.Add, contentDescription = null, tint = tokens.canvasBackground, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(R.string.vault_add_safe_entry),
              style = MaterialTheme.typography.labelLarge,
              color = tokens.canvasBackground,
            )
          }

          Spacer(modifier = Modifier.height(10.dp))
          HorizontalDivider(color = tokens.hairlineBorder)

          if (safeEntries.isEmpty()) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().weight(1f)) {
              Text(
                text = stringResource(R.string.vault_safe_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary,
              )
            }
          } else {
            LazyColumn(
              modifier = Modifier.weight(1f),
              contentPadding = PaddingValues(vertical = 10.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(safeEntries, key = { it.id }) { entry ->
                val isRevealed = revealedCredId == entry.id && revealedPasswordText != null
                val isCopied = copiedCredId == entry.id
                val entryShape = RoundedCornerShape(16.dp)
                Column(
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .clip(entryShape)
                      .background(tokens.canvasBackground.copy(alpha = 0.5f))
                      .hairlineBorder(entryShape, tokens.hairlineBorder)
                      .padding(12.dp)
                      .testTag("safe_entry_${entry.id}"),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier =
                        Modifier
                          .size(34.dp)
                          .clip(CircleShape)
                          .background(tokens.userBubble),
                    ) {
                      Icon(
                        imageVector =
                          if (entry.category == VaultCredentialMeta.CATEGORY_WIFI) Icons.Outlined.Wifi
                          else Icons.Outlined.Key,
                        contentDescription = null,
                        tint = tokens.accentSilverBlue,
                        modifier = Modifier.size(17.dp),
                      )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                      ) {
                        Text(
                          text = entry.appLabel,
                          style = MaterialTheme.typography.bodyMedium,
                          color = tokens.textPrimary,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        Box(
                          modifier =
                            Modifier
                              .clip(CircleShape)
                              .background(tokens.userBubble)
                              .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                          Text(
                            text = entry.category.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.accentSilverBlue,
                          )
                        }
                      }
                      if (entry.username.isNotBlank()) {
                        Text(
                          text = entry.username,
                          style = MaterialTheme.typography.bodySmall,
                          color = tokens.textSecondary,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      Text(
                        text = if (isRevealed) revealedPasswordText.orEmpty() else "••••••••••••",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isRevealed) tokens.accentSilverBlue else tokens.textMuted,
                      )
                      if (entry.notes.isNotBlank()) {
                        Text(
                          text = entry.notes,
                          style = MaterialTheme.typography.bodySmall,
                          color = tokens.textMuted,
                          maxLines = 2,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }

                    IconButton(
                      onClick = {
                        if (isRevealed) {
                          revealedCredId = null
                          revealedPasswordText = null
                        } else {
                          val chars = onReadPasswordTemp(entry.id)
                          if (chars != null) {
                            revealedCredId = entry.id
                            revealedPasswordText = String(chars)
                            chars.fill('\u0000')
                          }
                        }
                      },
                    ) {
                      Icon(
                        imageVector = if (isRevealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = "Reveal secret",
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(18.dp),
                      )
                    }

                    IconButton(
                      onClick = {
                        if (revealedCredId == entry.id) {
                          revealedCredId = null
                          revealedPasswordText = null
                        }
                        onDeleteCredential(entry.id)
                      },
                    ) {
                      Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete safe entry",
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  }

                  // 1-Tap Copy Password Button
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(if (isCopied) tokens.statusGreen.copy(alpha = 0.14f) else tokens.userBubble)
                        .hairlineBorder(
                          CircleShape,
                          if (isCopied) tokens.statusGreen else tokens.capsuleBorder,
                        )
                        .clickable(role = Role.Button) {
                          val chars = onReadPasswordTemp(entry.id)
                          if (chars != null) {
                            clipboardManager.setText(AnnotatedString(String(chars)))
                            chars.fill('\u0000')
                            copiedCredId = entry.id
                            scope.launch {
                              delay(1800L)
                              if (copiedCredId == entry.id) copiedCredId = null
                            }
                          }
                        }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                        .testTag("safe_copy_password_${entry.id}"),
                  ) {
                    Icon(
                      imageVector = if (isCopied) Icons.Rounded.Check else Icons.Outlined.ContentCopy,
                      contentDescription = null,
                      tint = if (isCopied) tokens.statusGreen else tokens.accentSilverBlue,
                      modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                      text =
                        if (isCopied) stringResource(R.string.vault_copied_password)
                        else stringResource(R.string.vault_copy_password),
                      style = MaterialTheme.typography.labelMedium,
                      color = if (isCopied) tokens.statusGreen else tokens.textPrimary,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  addLoginTargetApp?.let { target ->
    SaveOnceCredentialSheet(
      appLabel = target.label,
      onSaveAndContinue = { user, passChars ->
        onSaveCredential(target, user, passChars)
        addLoginTargetApp = null
      },
      onDismiss = { addLoginTargetApp = null },
    )
  }

  if (showAddSafeEntrySheet) {
    SaveSafeEntrySheet(
      onSave = { category, label, identifier, secretChars, notes ->
        onSaveSafeEntry(category, label, identifier, secretChars, notes)
        showAddSafeEntrySheet = false
      },
      onDismiss = { showAddSafeEntrySheet = false },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SaveSafeEntrySheet(
  onSave: (category: String, label: String, identifier: String, secretChars: CharArray, notes: String) -> Unit,
  onDismiss: () -> Unit,
) {
  val tokens = VesperTokens.colors
  var category by remember { mutableStateOf(VaultCredentialMeta.CATEGORY_ACCOUNT) }
  var label by remember { mutableStateOf("") }
  var identifier by remember { mutableStateOf("") }
  var secret by remember { mutableStateOf("") }
  var notes by remember { mutableStateOf("") }
  var showSecret by remember { mutableStateOf(false) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = tokens.elevatedSurface,
    contentColor = tokens.textPrimary,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 24.dp, vertical = 14.dp)
          .testTag("save_safe_entry_sheet"),
    ) {
      Text(
        text = stringResource(R.string.vault_add_safe_entry),
        style = MaterialTheme.typography.titleMedium,
        color = tokens.textPrimary,
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
          VaultCredentialMeta.CATEGORY_ACCOUNT,
          VaultCredentialMeta.CATEGORY_WIFI,
          VaultCredentialMeta.CATEGORY_RECOVERY,
        ).forEach { cat ->
          val active = category == cat
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .background(if (active) tokens.userBubble else tokens.canvasBackground)
                .hairlineBorder(CircleShape, if (active) tokens.focusedBorder else tokens.hairlineBorder)
                .clickable(role = Role.RadioButton) { category = cat }
                .padding(horizontal = 14.dp, vertical = 8.dp),
          ) {
            Text(
              text = cat,
              style = MaterialTheme.typography.labelMedium,
              color = if (active) tokens.accentSilverBlue else tokens.textSecondary,
            )
          }
        }
      }

      VaultTextInput(
        label =
          when (category) {
            VaultCredentialMeta.CATEGORY_WIFI -> "Network Name (SSID)"
            VaultCredentialMeta.CATEGORY_RECOVERY -> "Service / Account"
            else -> "Service Name"
          },
        placeholder =
          when (category) {
            VaultCredentialMeta.CATEGORY_WIFI -> "Home Fiber 5G"
            VaultCredentialMeta.CATEGORY_RECOVERY -> "Google / GitHub Backup"
            else -> "GitHub / Banking / Portal"
          },
        value = label,
        onValueChange = { label = it },
        isPassword = false,
        reveal = true,
        onToggleReveal = {},
        testTag = "safe_entry_label_input",
      )

      VaultTextInput(
        label =
          when (category) {
            VaultCredentialMeta.CATEGORY_WIFI -> "Security Type / Band"
            VaultCredentialMeta.CATEGORY_RECOVERY -> "Account Email / Label"
            else -> "Username / Email"
          },
        placeholder =
          when (category) {
            VaultCredentialMeta.CATEGORY_WIFI -> "WPA2 / WPA3"
            else -> "name@example.com"
          },
        value = identifier,
        onValueChange = { identifier = it },
        isPassword = false,
        reveal = true,
        onToggleReveal = {},
        testTag = "safe_entry_identifier_input",
      )

      VaultTextInput(
        label =
          when (category) {
            VaultCredentialMeta.CATEGORY_WIFI -> "Wi-Fi Password"
            VaultCredentialMeta.CATEGORY_RECOVERY -> "Recovery Code / Key"
            else -> "Password"
          },
        placeholder = "Encrypted locally with Android Keystore",
        value = secret,
        onValueChange = { secret = it },
        isPassword = true,
        reveal = showSecret,
        onToggleReveal = { showSecret = !showSecret },
        testTag = "safe_entry_secret_input",
      )

      VaultTextInput(
        label = "Notes (Optional)",
        placeholder = "Router IP or hint",
        value = notes,
        onValueChange = { notes = it },
        isPassword = false,
        reveal = true,
        onToggleReveal = {},
        testTag = "safe_entry_notes_input",
      )

      Button(
        onClick = {
          val chars = secret.toCharArray()
          secret = ""
          onSave(category, label.trim(), identifier.trim(), chars, notes.trim())
        },
        enabled = label.isNotBlank() && secret.isNotEmpty(),
        shape = CircleShape,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = tokens.textPrimary,
            contentColor = tokens.canvasBackground,
            disabledContainerColor = tokens.userBubble,
            disabledContentColor = tokens.textMuted,
          ),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("safe_entry_submit"),
      ) {
        Text(text = stringResource(R.string.vault_save_encrypted), style = MaterialTheme.typography.labelLarge)
      }
      Spacer(modifier = Modifier.height(6.dp))
    }
  }
}

@Composable
private fun VaultSegmentTab(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VesperTokens.colors
  Box(
    contentAlignment = Alignment.Center,
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(CircleShape)
        .background(if (selected) tokens.userBubble else Color.Transparent)
        .clickable(role = Role.Tab, onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 8.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = if (selected) tokens.textPrimary else tokens.textSecondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun AppIconThumb(app: InstalledAppInfo) {
  val tokens = VesperTokens.colors
  if (app.icon != null) {
    Image(
      bitmap = app.icon,
      contentDescription = app.label,
      modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)),
    )
  } else {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(tokens.userBubble),
    ) {
      Icon(
        imageVector = Icons.Outlined.Apps,
        contentDescription = null,
        tint = tokens.textSecondary,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
private fun VaultTextInput(
  label: String,
  placeholder: String,
  value: String,
  onValueChange: (String) -> Unit,
  isPassword: Boolean,
  reveal: Boolean,
  onToggleReveal: () -> Unit,
  testTag: String,
) {
  val tokens = VesperTokens.colors
  val shape = RoundedCornerShape(14.dp)

  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(text = label, style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(shape)
          .background(tokens.userBubble)
          .capsuleHairlineBorder(shape, isFocused = value.isNotEmpty())
          .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
    ) {
      Box(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
        if (value.isEmpty()) {
          Text(text = placeholder, style = MaterialTheme.typography.bodyMedium, color = tokens.textMuted)
        }
        BasicTextField(
          value = value,
          onValueChange = onValueChange,
          singleLine = true,
          visualTransformation =
            if (isPassword && !reveal) PasswordVisualTransformation()
            else VisualTransformation.None,
          textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
          cursorBrush = SolidColor(tokens.accentSilverBlue),
          modifier = Modifier.fillMaxWidth().testTag(testTag),
        )
      }
      if (isPassword) {
        IconButton(onClick = onToggleReveal, modifier = Modifier.size(48.dp)) {
          Icon(
            imageVector = if (reveal) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
            contentDescription = stringResource(R.string.vault_toggle_password_visibility),
            tint = tokens.textSecondary,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}
