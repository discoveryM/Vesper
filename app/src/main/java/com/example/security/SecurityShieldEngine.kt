package com.example.security

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import com.example.ai.MultiAiResearchEngine
import com.example.data.FreeAiKeysStore
import com.example.resolver.AttachmentFile
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import org.json.JSONArray
import org.json.JSONObject

enum class SecurityVerdictLevel(val displayTitle: String) {
  SAFE("Safe Link"),
  SUSPICIOUS("Suspicious / Unverified Domain"),
  HIGH_RISK("High Risk: Phishing / Malware Detected"),
}

@Immutable
data class LinkSecurityVerdict(
  val url: String,
  val level: SecurityVerdictLevel,
  val title: String,
  val host: String,
  val domainBreakdown: String,
  val redirectWarning: String? = null,
  val recommendation: String,
  val safeBrowsingChecked: Boolean = false,
  val sourcesSummary: String = "",
)

@Immutable
data class LocalFileInspection(
  val fileName: String,
  val extension: String,
  val mimeType: String,
  val sizeBytes: Long,
  val sizeLabel: String,
  val sha256: String,
  val magicSignatureNote: String,
)

@Immutable
data class FileThreatReport(
  val fileName: String,
  val extension: String,
  val fileSizeLabel: String,
  val sha256: String,
  val level: SecurityVerdictLevel,
  val title: String,
  val engineSource: String,
  val detectionSummary: String,
  val metadataNotes: String,
  val recommendation: String,
)

data class LocalUrlSignals(
  val normalizedUrl: String,
  val scheme: String,
  val host: String,
  val pathAndQuery: String,
  val isShortener: Boolean,
  val hasPunycodeOrNonAscii: Boolean,
  val isRawIpHost: Boolean,
  val hasUserInfoObfuscation: Boolean,
  val isLookalikeOrHighRiskBrandSpoof: Boolean,
  val isPlainHttp: Boolean,
  val localNotes: List<String>,
)

/**
 * Vesper Security Shield Engine:
 * - Automatic Link & Phishing Detection (local URL inspection + optional Google Safe Browsing + Gemini grounded search)
 * - Client-Side SHA-256 File & APK Scanner (zero-execution stream digest + optional VirusTotal v3 + AI metadata check)
 * - Instant WhatsApp / Telegram / SMS APK Scam detector
 */
class SecurityShieldEngine(
  private val keysStore: FreeAiKeysStore,
  private val researchEngine: MultiAiResearchEngine,
) {
  private val httpClient: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .build()

  suspend fun analyzeUrl(rawUrl: String): LinkSecurityVerdict =
    withContext(Dispatchers.IO) {
      val signals = analyzeLocalUrlSignals(rawUrl)
      val keys = keysStore.getKeys()

      var safeBrowsingFlagged = false
      var safeBrowsingChecked = false
      var safeBrowsingDetail: String? = null

      if (keys.hasSafeBrowsingKey) {
        val sbResult = runCatching {
          queryGoogleSafeBrowsing(keys.safeBrowsingKey, signals.normalizedUrl)
        }.getOrNull()
        if (sbResult != null) {
          safeBrowsingChecked = true
          safeBrowsingFlagged = sbResult.first
          safeBrowsingDetail = sbResult.second
        }
      }

      val systemInstruction =
        """
        You are Vesper Security Shield, a cybersecurity analyst.
        Analyze URLs for phishing, lookalike/typosquatted domains, deceptive subdomains, URL shortener obfuscation, and account hijacking risks.
        Return ONLY valid JSON with these exact keys:
        {"verdict":"SAFE|SUSPICIOUS|HIGH_RISK","domainBreakdown":"1 concise sentence explaining root domain, TLD, and any spoofing/shortener","redirectWarning":"short warning if URL shortener or redirect risk exists, or empty string","recommendation":"1 clear actionable safety step"}
        """.trimIndent()

      val prompt =
        buildString {
          appendLine("Analyze this URL for phishing, lookalike domains, URL shorteners, and hijacking risks:")
          appendLine("URL: ${signals.normalizedUrl}")
          appendLine("Host: ${signals.host}")
          appendLine("Path/Query: ${signals.pathAndQuery.ifBlank { "/" }}")
          if (signals.localNotes.isNotEmpty()) {
            appendLine("Observed technical signals: ${signals.localNotes.joinToString("; ")}")
          }
          if (safeBrowsingChecked) {
            appendLine("Google Safe Browsing lookup: ${safeBrowsingDetail ?: "Checked"}")
          }
        }

      val aiRaw = runCatching {
        researchEngine.querySecurityGrounded(
          systemInstruction = systemInstruction,
          prompt = prompt,
          useGoogleSearch = true,
        )
      }.getOrNull().orEmpty()

      val parsedJson = extractJsonObject(aiRaw)
      val aiVerdict = parseLevel(parsedJson?.optString("verdict"))

      val finalLevel =
        when {
          safeBrowsingFlagged || signals.isLookalikeOrHighRiskBrandSpoof || signals.hasUserInfoObfuscation ->
            SecurityVerdictLevel.HIGH_RISK
          aiVerdict == SecurityVerdictLevel.HIGH_RISK -> SecurityVerdictLevel.HIGH_RISK
          signals.isShortener || signals.hasPunycodeOrNonAscii || signals.isRawIpHost || signals.isPlainHttp ->
            if (aiVerdict == SecurityVerdictLevel.SAFE) SecurityVerdictLevel.SUSPICIOUS else (aiVerdict ?: SecurityVerdictLevel.SUSPICIOUS)
          aiVerdict != null -> aiVerdict
          safeBrowsingChecked && !safeBrowsingFlagged -> SecurityVerdictLevel.SAFE
          else -> SecurityVerdictLevel.SUSPICIOUS
        }

      val title =
        when (finalLevel) {
          SecurityVerdictLevel.SAFE -> SecurityVerdictLevel.SAFE.displayTitle
          SecurityVerdictLevel.SUSPICIOUS -> SecurityVerdictLevel.SUSPICIOUS.displayTitle
          SecurityVerdictLevel.HIGH_RISK -> SecurityVerdictLevel.HIGH_RISK.displayTitle
        }

      val domainBreakdown =
        parsedJson?.optString("domainBreakdown")?.trim().orEmpty().ifBlank {
          buildString {
            append("Host: ${signals.host} (${signals.scheme.uppercase(Locale.US)})")
            if (signals.localNotes.isNotEmpty()) {
              append(" — ${signals.localNotes.joinToString(", ")}")
            }
          }
        }

      val redirectWarning =
        parsedJson?.optString("redirectWarning")?.trim()?.takeIf { it.isNotBlank() }
          ?: if (signals.isShortener) {
            "URL shortener detected (${signals.host}). Final destination is hidden until expanded."
          } else if (signals.hasUserInfoObfuscation) {
            "Contains '@' symbol in authority section, a common phishing redirect deception."
          } else {
            null
          }

      val recommendation =
        parsedJson?.optString("recommendation")?.trim().orEmpty().ifBlank {
          when (finalLevel) {
            SecurityVerdictLevel.SAFE ->
              "No obvious phishing patterns detected. Still verify login prompts match the official site."
            SecurityVerdictLevel.SUSPICIOUS ->
              "Avoid entering passwords, OTPs, or payment details unless you independently verify the sender."
            SecurityVerdictLevel.HIGH_RISK ->
              "Do not open this link or enter credentials. Delete the message and verify directly via the official app."
          }
        }

      val sourcesSummary =
        if (safeBrowsingChecked) "Gemini Search Grounding + Google Safe Browsing"
        else "Gemini Search Grounding + Domain Heuristics"

      LinkSecurityVerdict(
        url = signals.normalizedUrl,
        level = finalLevel,
        title = title,
        host = signals.host,
        domainBreakdown = domainBreakdown,
        redirectWarning = redirectWarning,
        recommendation = recommendation,
        safeBrowsingChecked = safeBrowsingChecked,
        sourcesSummary = sourcesSummary,
      )
    }

  suspend fun scanFileSafely(
    context: Context,
    uri: Uri,
    fallbackDisplayName: String? = null,
  ): FileThreatReport =
    withContext(Dispatchers.IO) {
      val inspection = computeSha256AndInspect(context, uri, fallbackDisplayName)
      val keys = keysStore.getKeys()

      var vtMalicious = 0
      var vtSuspicious = 0
      var vtHarmless = 0
      var vtUndetected = 0
      var vtFound = false
      var vtPopularThreatLabel = ""
      var vtAttempted = false

      if (keys.hasVirusTotalKey && inspection.sha256.length == 64) {
        vtAttempted = true
        val vtResult = runCatching {
          queryVirusTotalHash(keys.virusTotalKey, inspection.sha256)
        }.getOrNull()
        if (vtResult != null) {
          vtFound = vtResult.found
          vtMalicious = vtResult.malicious
          vtSuspicious = vtResult.suspicious
          vtHarmless = vtResult.harmless
          vtUndetected = vtResult.undetected
          vtPopularThreatLabel = vtResult.threatLabel
        }
      }

      val isExecutableOrArchive = inspection.extension in HIGH_SCRUTINY_EXTENSIONS
      val looksLikeApkLure = isApkScamFileName(inspection.fileName)

      val aiMetadataAssessment =
        if (!vtFound) {
          runCatching {
            val systemPrompt =
              """
              You are Vesper Security Shield analyzing file metadata and SHA-256 hashes (the file has NOT been executed).
              Return ONLY valid JSON with these keys:
              {"verdict":"SAFE|SUSPICIOUS|HIGH_RISK","metadataNotes":"1 concise sentence about filename, file type, or scam lure signs","recommendation":"1 clear actionable safety instruction"}
              """.trimIndent()
            val prompt =
              """
              Inspect this file safely hashed on-device:
              Filename: ${inspection.fileName}
              Extension: .${inspection.extension}
              MIME: ${inspection.mimeType}
              Size: ${inspection.sizeLabel}
              Header signature: ${inspection.magicSignatureNote}
              SHA-256: ${inspection.sha256}
              VirusTotal status: ${if (vtAttempted) "Hash not yet indexed in VirusTotal" else "No VirusTotal key configured; analyzing metadata + SHA-256"}
              """.trimIndent()
            researchEngine.querySecurityGrounded(
              systemInstruction = systemPrompt,
              prompt = prompt,
              useGoogleSearch = false,
            )
          }.getOrNull().orEmpty()
        } else {
          ""
        }

      val parsedAi = extractJsonObject(aiMetadataAssessment)
      val aiVerdict = parseLevel(parsedAi?.optString("verdict"))

      val level =
        when {
          vtMalicious > 0 || looksLikeApkLure -> SecurityVerdictLevel.HIGH_RISK
          vtSuspicious > 0 -> SecurityVerdictLevel.SUSPICIOUS
          vtFound && vtMalicious == 0 && vtSuspicious == 0 -> SecurityVerdictLevel.SAFE
          isExecutableOrArchive -> aiVerdict ?: SecurityVerdictLevel.SUSPICIOUS
          else -> aiVerdict ?: SecurityVerdictLevel.SAFE
        }

      val title =
        when {
          vtMalicious > 0 -> "Threat Detected ($vtMalicious Engines Flagged)"
          looksLikeApkLure -> "High Risk: APK Scam Pattern Detected"
          level == SecurityVerdictLevel.HIGH_RISK -> "High Risk File"
          level == SecurityVerdictLevel.SUSPICIOUS && inspection.extension == "apk" ->
            "Unverified Android APK Package"
          level == SecurityVerdictLevel.SUSPICIOUS -> "Suspicious / Unverified File"
          vtFound -> "Clean Hash Match (0 Detections)"
          else -> "No Known Threat Indicators"
        }

      val engineSource =
        when {
          vtFound -> "VirusTotal Hash Lookup (SHA-256)"
          vtAttempted -> "SHA-256 + AI Metadata (Unlisted in VT)"
          else -> "Local SHA-256 + AI Metadata Guard"
        }

      val detectionSummary =
        when {
          vtFound -> {
            val total = vtMalicious + vtSuspicious + vtHarmless + vtUndetected
            val labelSuffix =
              if (vtPopularThreatLabel.isNotBlank()) " • Threat: $vtPopularThreatLabel" else ""
            "$vtMalicious/$total security vendors flagged this hash ($vtSuspicious suspicious)$labelSuffix"
          }
          looksLikeApkLure ->
            "Filename matches common WhatsApp/SMS Android Trojan lure pattern (OTP/SMS theft risk)."
          inspection.extension == "apk" ->
            "Android installer package (.apk). Add a free VirusTotal API key in Advanced Features for multi-engine hash lookup."
          else ->
            "Computed SHA-256 locally without executing the file. Header: ${inspection.magicSignatureNote}."
        }

      val metadataNotes =
        parsedAi?.optString("metadataNotes")?.trim().orEmpty().ifBlank {
          "${inspection.sizeLabel} • ${inspection.magicSignatureNote}"
        }

      val recommendation =
        parsedAi?.optString("recommendation")?.trim().orEmpty().ifBlank {
          when (level) {
            SecurityVerdictLevel.HIGH_RISK ->
              "Do NOT install or open this file. Delete it immediately from Downloads and chat."
            SecurityVerdictLevel.SUSPICIOUS ->
              "Only install apps from Google Play Store. Verify the hash or avoid opening unknown attachments."
            SecurityVerdictLevel.SAFE ->
              "No malware detections found for this hash. Keep Play Protect active."
          }
        }

      FileThreatReport(
        fileName = inspection.fileName,
        extension = inspection.extension.uppercase(Locale.US),
        fileSizeLabel = inspection.sizeLabel,
        sha256 = inspection.sha256,
        level = level,
        title = title,
        engineSource = engineSource,
        detectionSummary = detectionSummary,
        metadataNotes = metadataNotes,
        recommendation = recommendation,
      )
    }

  private fun queryGoogleSafeBrowsing(
    apiKey: String,
    url: String,
  ): Pair<Boolean, String> {
    val payload =
      JSONObject().apply {
        put(
          "client",
          JSONObject()
            .put("clientId", "vesper-android")
            .put("clientVersion", "1.0.0"),
        )
        put(
          "threatInfo",
          JSONObject()
            .put(
              "threatTypes",
              JSONArray()
                .put("MALWARE")
                .put("SOCIAL_ENGINEERING")
                .put("UNWANTED_SOFTWARE")
                .put("POTENTIALLY_HARMFUL_APPLICATION"),
            )
            .put("platformTypes", JSONArray().put("ANY_PLATFORM").put("ANDROID"))
            .put("threatEntryTypes", JSONArray().put("URL"))
            .put("threatEntries", JSONArray().put(JSONObject().put("url", url))),
        )
      }

    val endpoint = "https://safebrowsing.googleapis.com/v4/threatMatches:find?key=$apiKey"
    val request =
      Request.Builder()
        .url(endpoint)
        .post(payload.toString().toRequestBody("application/json".toMediaType()))
        .build()

    httpClient.newCall(request).execute().use { response ->
      val body = response.body?.string().orEmpty()
      if (!response.isSuccessful) throw IOException("Safe Browsing HTTP ${response.code}")
      val json = JSONObject(body.ifBlank { "{}" })
      val matches = json.optJSONArray("matches")
      if (matches != null && matches.length() > 0) {
        val threatType = matches.optJSONObject(0)?.optString("threatType").orEmpty()
        return true to "FLAGGED ($threatType)"
      }
      return false to "No matches in Safe Browsing"
    }
  }

  private data class VtLookupResult(
    val found: Boolean,
    val malicious: Int = 0,
    val suspicious: Int = 0,
    val harmless: Int = 0,
    val undetected: Int = 0,
    val threatLabel: String = "",
  )

  private fun queryVirusTotalHash(
    apiKey: String,
    sha256: String,
  ): VtLookupResult {
    val request =
      Request.Builder()
        .url("https://www.virustotal.com/api/v3/files/$sha256")
        .header("x-apikey", apiKey)
        .get()
        .build()

    httpClient.newCall(request).execute().use { response ->
      if (response.code == 404) return VtLookupResult(found = false)
      val body = response.body?.string().orEmpty()
      if (!response.isSuccessful) throw IOException("VirusTotal HTTP ${response.code}")
      val attrs =
        JSONObject(body)
          .optJSONObject("data")
          ?.optJSONObject("attributes")
          ?: return VtLookupResult(found = false)
      val stats = attrs.optJSONObject("last_analysis_stats") ?: return VtLookupResult(found = false)
      val label =
        attrs
          .optJSONObject("popular_threat_classification")
          ?.optString("suggested_threat_label")
          .orEmpty()
      return VtLookupResult(
        found = true,
        malicious = stats.optInt("malicious", 0),
        suspicious = stats.optInt("suspicious", 0),
        harmless = stats.optInt("harmless", 0),
        undetected = stats.optInt("undetected", 0),
        threatLabel = label,
      )
    }
  }

  private fun extractJsonObject(raw: String): JSONObject? {
    val start = raw.indexOf('{')
    val end = raw.lastIndexOf('}')
    if (start == -1 || end <= start) return null
    return runCatching { JSONObject(raw.substring(start, end + 1)) }.getOrNull()
  }

  private fun parseLevel(raw: String?): SecurityVerdictLevel? {
    val norm = raw?.trim()?.uppercase(Locale.US).orEmpty()
    return when {
      norm.contains("HIGH") || norm.contains("MALWARE") || norm.contains("PHISH") ->
        SecurityVerdictLevel.HIGH_RISK
      norm.contains("SUSPIC") || norm.contains("WARN") || norm.contains("UNVERIFIED") ->
        SecurityVerdictLevel.SUSPICIOUS
      norm.contains("SAFE") || norm.contains("CLEAN") ->
        SecurityVerdictLevel.SAFE
      else -> null
    }
  }

  companion object {
    private val URL_WITH_SCHEME_REGEX =
      Regex("https?://[^\\s<>\"'\\])]+", RegexOption.IGNORE_CASE)
    private val BARE_DOMAIN_REGEX =
      Regex(
        "\\b(?:www\\.)?[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.(?:com|net|org|in|co|io|ly|xyz|top|info|biz|me|ru|cn|tk|ml|ga|cf|app|dev|site|online|click|link|live|club|shop|vip|bank|gov|edu|ac|uk|us|de|fr)(?:/[^\\s<>\"'\\])]*)?",
        RegexOption.IGNORE_CASE,
      )

    private val URL_SHORTENERS =
      setOf(
        "bit.ly",
        "tinyurl.com",
        "t.co",
        "goo.gl",
        "ow.ly",
        "is.gd",
        "buff.ly",
        "cutt.ly",
        "rb.gy",
        "shorturl.at",
        "tiny.cc",
        "rebrand.ly",
        "lnkd.in",
        "surl.li",
      )

    private val HIGH_SCRUTINY_EXTENSIONS =
      setOf("apk", "xapk", "apks", "exe", "msi", "bat", "cmd", "sh", "zip", "rar", "7z", "jar", "pdf", "scr")

    private val APK_LURE_KEYWORDS =
      listOf(
        "wedding",
        "shaadi",
        "shadi",
        "invitation",
        "invite",
        "challan",
        "parivahan",
        "echallan",
        "kyc",
        "sbi",
        "hdfc",
        "icici",
        "axis",
        "yono",
        "courier",
        "delhivery",
        "bluedart",
        "dhl",
        "fedex",
        "indiamart",
        "pmkisan",
        "mod",
        "modded",
        "premium",
        "crack",
        "update",
        "aadhaar",
        "pan",
      )

    private val LOOKALIKE_BRAND_TOKENS =
      listOf(
        "paypa1",
        "g00gle",
        "micr0soft",
        "amaz0n",
        "app1e",
        "netf1ix",
        "sbi-",
        "hdfc-",
        "icici-",
        "kyc-",
        "verify-",
        "login-secure",
        "account-verify",
        "free-gift",
        "claim-prize",
        "whatsapp-verify",
      )

    fun extractFirstUrl(text: String): String? {
      URL_WITH_SCHEME_REGEX.find(text)?.value?.let { matched ->
        return matched.trimEnd('.', ',', ';', '!', '?')
      }
      val bare = BARE_DOMAIN_REGEX.find(text)?.value?.trimEnd('.', ',', ';', '!', '?') ?: return null
      val lower = bare.lowercase(Locale.US)
      if (lower.endsWith(".apk") || lower.endsWith(".pdf") || lower.endsWith(".zip") || lower.endsWith(".exe")) {
        return null
      }
      return bare
    }

    fun analyzeLocalUrlSignals(rawUrl: String): LocalUrlSignals {
      val trimmed = rawUrl.trim()
      val normalized =
        if (trimmed.startsWith("http://", ignoreCase = true) ||
          trimmed.startsWith("https://", ignoreCase = true)
        ) {
          trimmed
        } else {
          "https://$trimmed"
        }

      val parsedUri = runCatching { URI(normalized) }.getOrNull()
      val scheme = (parsedUri?.scheme ?: "https").lowercase(Locale.US)
      val rawAuthority = parsedUri?.rawAuthority.orEmpty()
      val host = (parsedUri?.host ?: rawAuthority.substringAfterLast('@').substringBefore(':')).lowercase(Locale.US)
      val pathAndQuery =
        buildString {
          parsedUri?.rawPath?.let { append(it) }
          parsedUri?.rawQuery?.let { append("?").append(it) }
        }

      val isShortener = URL_SHORTENERS.any { host == it || host.endsWith(".$it") }
      val hasPunycodeOrNonAscii = host.contains("xn--") || host.any { it.code > 127 }
      val isRawIpHost = Regex("^\\d{1,3}(?:\\.\\d{1,3}){3}$").matches(host)
      val hasUserInfoObfuscation = rawAuthority.contains('@')
      val isPlainHttp = scheme == "http"
      val lowerFull = normalized.lowercase(Locale.US)
      val isLookalike = LOOKALIKE_BRAND_TOKENS.any { lowerFull.contains(it) }

      val notes = buildList {
        if (isShortener) add("URL shortener hides final destination")
        if (hasPunycodeOrNonAscii) add("Punycode/non-ASCII homograph domain")
        if (isRawIpHost) add("Direct IP address host instead of named domain")
        if (hasUserInfoObfuscation) add("Embedded '@' authority deception")
        if (isPlainHttp) add("Unencrypted HTTP transport")
        if (isLookalike) add("Lookalike or credential-phishing keyword in domain")
      }

      return LocalUrlSignals(
        normalizedUrl = normalized,
        scheme = scheme,
        host = host.ifBlank { trimmed },
        pathAndQuery = pathAndQuery,
        isShortener = isShortener,
        hasPunycodeOrNonAscii = hasPunycodeOrNonAscii,
        isRawIpHost = isRawIpHost,
        hasUserInfoObfuscation = hasUserInfoObfuscation,
        isLookalikeOrHighRiskBrandSpoof = isLookalike,
        isPlainHttp = isPlainHttp,
        localNotes = notes,
      )
    }

    fun isApkScamMention(text: String): Boolean {
      val lower = text.lowercase(Locale.US)
      val mentionsApk = lower.contains(".apk") || Regex("\\bapk\\b").containsMatchIn(lower)
      if (!mentionsApk) return false
      val scamChannelsOrLures =
        listOf(
          "whatsapp",
          "telegram",
          "sms",
          "text message",
          "wedding",
          "shaadi",
          "invite",
          "courier",
          "delivery",
          "kyc",
          "bank",
          "challan",
          "mod",
          "modded",
          "unknown",
          "stranger",
          "safe",
          "install",
          "received",
          "got an",
          "sent me",
        )
      return scamChannelsOrLures.any { lower.contains(it) }
    }

    fun isApkScamFileName(fileName: String): Boolean {
      val lower = fileName.lowercase(Locale.US)
      if (!lower.endsWith(".apk")) return false
      return APK_LURE_KEYWORDS.any { lower.contains(it) }
    }

    fun isScannableFileAttachment(attachment: AttachmentFile): Boolean {
      val ext = attachment.displayName.substringAfterLast('.', "").lowercase(Locale.US)
      return ext in HIGH_SCRUTINY_EXTENSIONS ||
        attachment.mimeType.equals("application/vnd.android.package-archive", ignoreCase = true) ||
        attachment.mimeType.equals("application/x-msdownload", ignoreCase = true) ||
        attachment.mimeType.equals("application/zip", ignoreCase = true) ||
        attachment.mimeType.equals("application/pdf", ignoreCase = true)
    }

    fun computeSha256Hex(bytes: ByteArray): String {
      val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
      return digest.joinToString("") { "%02x".format(it) }
    }

    fun computeSha256AndInspect(
      context: Context,
      uri: Uri,
      fallbackDisplayName: String? = null,
    ): LocalFileInspection {
      var resolvedName = fallbackDisplayName?.trim().orEmpty()
      var queriedSize = -1L

      runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
          if (cursor.moveToFirst()) {
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (nameIdx >= 0 && resolvedName.isBlank()) {
              resolvedName = cursor.getString(nameIdx).orEmpty()
            }
            if (sizeIdx >= 0) {
              queriedSize = cursor.getLong(sizeIdx)
            }
          }
        }
      }

      if (resolvedName.isBlank()) {
        resolvedName = uri.lastPathSegment?.substringAfterLast('/') ?: "selected_file"
      }

      val mimeType = context.contentResolver.getType(uri).orEmpty().ifBlank { "application/octet-stream" }
      val ext = resolvedName.substringAfterLast('.', "").lowercase(Locale.US).ifBlank {
        when {
          mimeType.contains("android.package-archive") -> "apk"
          mimeType.contains("pdf") -> "pdf"
          mimeType.contains("zip") -> "zip"
          else -> "bin"
        }
      }

      val digest = MessageDigest.getInstance("SHA-256")
      val headerBytes = ByteArray(8)
      var headerCount = 0
      var totalBytesRead = 0L

      context.contentResolver.openInputStream(uri)?.use { stream ->
        val buffer = ByteArray(16 * 1024)
        while (true) {
          val read = stream.read(buffer)
          if (read <= 0) break
          if (headerCount < headerBytes.size) {
            val toCopy = minOf(read, headerBytes.size - headerCount)
            System.arraycopy(buffer, 0, headerBytes, headerCount, toCopy)
            headerCount += toCopy
          }
          digest.update(buffer, 0, read)
          totalBytesRead += read
        }
      }

      val effectiveSize = if (totalBytesRead > 0) totalBytesRead else maxOf(0L, queriedSize)
      val sha256Hex = digest.digest().joinToString("") { "%02x".format(it) }
      val magicNote = describeMagicHeader(headerBytes, headerCount, ext)

      return LocalFileInspection(
        fileName = resolvedName,
        extension = ext,
        mimeType = mimeType,
        sizeBytes = effectiveSize,
        sizeLabel = formatByteSize(effectiveSize),
        sha256 = sha256Hex,
        magicSignatureNote = magicNote,
      )
    }

    private fun describeMagicHeader(
      header: ByteArray,
      count: Int,
      ext: String,
    ): String {
      if (count >= 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()) {
        return if (ext == "apk") "ZIP/APK package container (PK)" else "ZIP compressed archive (PK)"
      }
      if (count >= 2 && header[0] == 0x4D.toByte() && header[1] == 0x5A.toByte()) {
        return "Windows PE/EXE executable header (MZ)"
      }
      if (count >= 4 && header[0] == 0x25.toByte() && header[1] == 0x50.toByte() &&
        header[2] == 0x44.toByte() && header[3] == 0x46.toByte()
      ) {
        return "PDF document header (%PDF)"
      }
      if (count >= 4 && header[0] == 0x7F.toByte() && header[1] == 0x45.toByte() &&
        header[2] == 0x4C.toByte() && header[3] == 0x46.toByte()
      ) {
        return "ELF native binary executable"
      }
      return "Binary stream ($ext)"
    }

    private fun formatByteSize(bytes: Long): String {
      if (bytes <= 0L) return "0 B"
      if (bytes < 1024L) return "$bytes B"
      val kb = bytes / 1024.0
      if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
      val mb = kb / 1024.0
      return String.format(Locale.US, "%.2f MB", mb)
    }
  }
}
