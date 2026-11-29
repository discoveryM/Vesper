package com.example.security

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationManagerCompat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class AuditStepStatus {
  CLEAR,
  REVIEW_NEEDED,
  ACTION_READY,
}

@Immutable
data class SecurityAuditStep(
  val stepNumber: Int,
  val title: String,
  val status: AuditStepStatus,
  val summary: String,
  val details: String? = null,
)

@Immutable
data class PhoneSecurityAuditReport(
  val overallLevel: SecurityVerdictLevel,
  val headline: String,
  val steps: List<SecurityAuditStep>,
  val auditedAppCount: Int,
  val sideloadedApps: List<String>,
  val riskyPermissionApps: List<String>,
)

object PhoneSecurityAuditEngine {

  private val TRUSTED_INSTALLERS =
    setOf(
      "com.android.vending",
      "com.google.android.feedback",
      "com.sec.android.app.samsungapps",
      "com.amazon.venezia",
      "com.huawei.appmarket",
      "com.xiaomi.market",
      "com.oppo.market",
      "com.heytap.market",
      "com.vivo.appstore",
      "com.oneplus.backuprestore",
    )

  private val AUDIT_INTENT_REGEX =
    Regex(
      "\\b(" +
        "full security scan|security scan|security audit|hijack audit|phone audit|" +
        "scan my phone|check my phone|is my phone hacked|am i hacked|been hacked|" +
        "hacked|hijack|hijacked|hijacking|spyware|stalkerware|virus scan|malware scan" +
        ")\\b",
      RegexOption.IGNORE_CASE,
    )

  fun isPhoneSecurityAuditQuery(text: String): Boolean {
    val lower = text.lowercase(Locale.US)
    if (SecurityShieldEngine.extractFirstUrl(text) != null) return false
    if (AUDIT_INTENT_REGEX.containsMatchIn(lower)) return true
    val asksToScanOrCheck =
      lower.contains("scan") || lower.contains("audit") || lower.contains("check")
    val targetsPhoneOrSecurity =
      (lower.contains("phone") || lower.contains("device") || lower.contains("android")) &&
        (lower.contains("virus") || lower.contains("malware") || lower.contains("hack") || lower.contains("security"))
    return asksToScanOrCheck && targetsPhoneOrSecurity
  }

  suspend fun runOnDeviceAudit(context: Context): PhoneSecurityAuditReport =
    withContext(Dispatchers.IO) {
      val pm = context.packageManager
      val selfPkg = context.packageName

      val launcherIntent =
        Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
      val resolveInfos =
        runCatching { pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL) }
          .getOrDefault(emptyList())

      val userApps =
        resolveInfos
          .mapNotNull { it.activityInfo?.applicationInfo }
          .distinctBy { it.packageName }
          .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != selfPkg }

      val sideloadedLabels = mutableListOf<String>()
      val smsHoldingSideloaded = mutableListOf<String>()

      for (appInfo in userApps) {
        val pkg = appInfo.packageName
        val label = runCatching { pm.getApplicationLabel(appInfo).toString().trim() }
          .getOrDefault(pkg)
          .ifBlank { pkg }

        val installer = resolveInstallerPackage(pm, pkg)
        val isTrustedInstaller = installer != null && installer in TRUSTED_INSTALLERS
        if (!isTrustedInstaller) {
          sideloadedLabels.add(
            if (installer.isNullOrBlank()) "$label (Unknown source)"
            else "$label ($installer)",
          )
        }

        val pkgInfo =
          runCatching { pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS) }.getOrNull()
        val requested = pkgInfo?.requestedPermissions?.toSet().orEmpty()
        val holdsSms =
          Manifest.permission.RECEIVE_SMS in requested ||
            Manifest.permission.READ_SMS in requested
        if (holdsSms && !isTrustedInstaller) {
          smsHoldingSideloaded.add("$label (SMS access)")
        }
      }

      // Step 2: Inspect enabled Accessibility Services, Notification Listeners, and Device Admins
      val accessibilityManager =
        context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
      val thirdPartyAccessibility =
        runCatching {
          accessibilityManager
            ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .orEmpty()
            .mapNotNull { it.resolveInfo?.serviceInfo?.packageName }
            .distinct()
            .filter { it != selfPkg && !it.startsWith("com.google.") && !it.startsWith("com.android.") }
        }.getOrDefault(emptyList())

      val thirdPartyNotifications =
        runCatching {
          NotificationManagerCompat
            .getEnabledListenerPackages(context)
            .filter { it != selfPkg && !it.startsWith("com.google.") && !it.startsWith("com.android.") }
        }.getOrDefault(emptyList())

      val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
      val thirdPartyAdmins =
        runCatching {
          dpm?.activeAdmins
            .orEmpty()
            .map { it.packageName }
            .distinct()
            .filter { !it.startsWith("com.google.") && !it.startsWith("com.android.") }
        }.getOrDefault(emptyList())

      val riskyPermissionFindings =
        buildList {
          thirdPartyAccessibility.forEach { add("${resolveAppLabel(pm, it)} (Accessibility)") }
          thirdPartyNotifications.forEach { add("${resolveAppLabel(pm, it)} (Notification Access)") }
          thirdPartyAdmins.forEach { add("${resolveAppLabel(pm, it)} (Device Admin)") }
          addAll(smsHoldingSideloaded)
        }.distinct()

      val step1Status =
        if (sideloadedLabels.isEmpty()) AuditStepStatus.CLEAR else AuditStepStatus.REVIEW_NEEDED
      val step1Summary =
        if (sideloadedLabels.isEmpty()) {
          "Checked ${userApps.size} installed apps — all sourced from verified app stores."
        } else {
          "Found ${sideloadedLabels.size} sideloaded or unknown-installer app(s) out of ${userApps.size}."
        }
      val step1Details =
        if (sideloadedLabels.isNotEmpty()) sideloadedLabels.take(4).joinToString(", ")
        else null

      val step2Status =
        if (riskyPermissionFindings.isEmpty()) AuditStepStatus.CLEAR else AuditStepStatus.REVIEW_NEEDED
      val step2Summary =
        if (riskyPermissionFindings.isEmpty()) {
          "No third-party Accessibility, Notification, Device Admin, or sideloaded SMS risks active."
        } else {
          "${riskyPermissionFindings.size} high-risk permission grant(s) active on third-party apps."
        }
      val step2Details =
        if (riskyPermissionFindings.isNotEmpty()) riskyPermissionFindings.take(4).joinToString(", ")
        else null

      val step3 =
        SecurityAuditStep(
          stepNumber = 3,
          title = "Downloads Folder .apk Hash Scan",
          status = AuditStepStatus.ACTION_READY,
          summary = "Select any downloaded .apk, .zip, or .pdf file to inspect its SHA-256 hash without installing.",
        )

      val step4 =
        SecurityAuditStep(
          stepNumber = 4,
          title = "Account & Hijack Health Check",
          status = AuditStepStatus.ACTION_READY,
          summary = "Verify carrier Call Forwarding status via *#21# and review Google & WhatsApp linked devices.",
        )

      val overallLevel =
        when {
          smsHoldingSideloaded.isNotEmpty() || thirdPartyAdmins.isNotEmpty() ->
            SecurityVerdictLevel.HIGH_RISK
          sideloadedLabels.isNotEmpty() || riskyPermissionFindings.isNotEmpty() ->
            SecurityVerdictLevel.SUSPICIOUS
          else -> SecurityVerdictLevel.SAFE
        }

      val headline =
        when (overallLevel) {
          SecurityVerdictLevel.SAFE -> "No Immediate Hijack Indicators"
          SecurityVerdictLevel.SUSPICIOUS -> "Review Flagged Apps & Permissions"
          SecurityVerdictLevel.HIGH_RISK -> "High-Risk Sideloaded or Admin Access Found"
        }

      PhoneSecurityAuditReport(
        overallLevel = overallLevel,
        headline = headline,
        steps =
          listOf(
            SecurityAuditStep(
              stepNumber = 1,
              title = "Sideloaded & Unknown APK Check",
              status = step1Status,
              summary = step1Summary,
              details = step1Details,
            ),
            SecurityAuditStep(
              stepNumber = 2,
              title = "High-Risk Permissions Audit",
              status = step2Status,
              summary = step2Summary,
              details = step2Details,
            ),
            step3,
            step4,
          ),
        auditedAppCount = userApps.size,
        sideloadedApps = sideloadedLabels,
        riskyPermissionApps = riskyPermissionFindings,
      )
    }

  private fun resolveInstallerPackage(
    pm: PackageManager,
    packageName: String,
  ): String? {
    return runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        pm.getInstallSourceInfo(packageName).installingPackageName
      } else {
        @Suppress("DEPRECATION")
        pm.getInstallerPackageName(packageName)
      }
    }.getOrNull()
  }

  private fun resolveAppLabel(
    pm: PackageManager,
    packageName: String,
  ): String {
    return runCatching {
      val info = pm.getApplicationInfo(packageName, 0)
      pm.getApplicationLabel(info).toString().trim().ifBlank { packageName }
    }.getOrDefault(packageName)
  }

  fun dialCallForwardingCheckIntent(): Intent {
    // %23 is '#' encoded for tel: URI so *#21# pre-fills cleanly in the Android dialer without CALL_PHONE
    return Intent(Intent.ACTION_DIAL, Uri.parse("tel:*%2321%23")).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  }

  fun openAccessibilitySettingsIntent(): Intent =
    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

  fun openNotificationAccessSettingsIntent(): Intent =
    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

  fun openSecuritySettingsIntent(): Intent =
    Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

  fun openGoogleAccountDevicesIntent(): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse("https://myaccount.google.com/device-activity")).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
