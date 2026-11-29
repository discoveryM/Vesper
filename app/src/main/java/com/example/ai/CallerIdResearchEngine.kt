package com.example.ai

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject

enum class CallerVerdictCategory {
  SAFE_PERSON,
  VERIFIED_OFFICIAL,
  HYPER_SPAM,
}

@Immutable
data class CallerIdResult(
  val phoneNumber: String,
  val category: CallerVerdictCategory,
  val entityName: String,
  val regionCarrier: String,
  val associatedEmail: String,
  val spamReportSummary: String,
  val isIncomingCall: Boolean = false,
  val isSimulated: Boolean = false,
)

/**
 * 4-AI Deep Research Number Lookup Engine for Vesper Caller ID & Spam Guard.
 * Queries 4 distinct AI engines in parallel (Public Web, Spam Databases, Business Directories,
 * and Threat Risk Analysis) to classify unknown numbers into:
 * - Category A: SAFE_PERSON (Normal / Safe individual)
 * - Category B: VERIFIED_OFFICIAL (Verified Bank / Official / Business)
 * - Category C: HYPER_SPAM (Spam / Scammer / Hacker / Hyper-Spam)
 */
class CallerIdResearchEngine(
  private val researchEngine: MultiAiResearchEngine,
) {

  suspend fun lookupNumber(
    rawNumber: String,
    isIncomingCall: Boolean,
    isSimulated: Boolean = false,
  ): CallerIdResult = coroutineScope {
    val cleanNumber = rawNumber.trim()

    // Launch all 4 research engines in parallel (equivalent to Promise.all)
    val parallelOutputs =
      listOf(
        async {
          runCatching {
            researchEngine.queryCallerIdSource(
              sourceIndex = 0,
              systemInstruction =
                "You are Vesper Web Directory Scanner. Search public web records for this phone number. Identify any official owner, business, government agency, bank, or public contact email associated with it. Be factual and concise.",
              prompt = "Identify the owner, public website, and public contact email for phone number: $cleanNumber",
            )
          }.getOrElse { "" }
        },
        async {
          runCatching {
            researchEngine.queryCallerIdSource(
              sourceIndex = 1,
              systemInstruction =
                "You are Vesper Spam Database Analyst. Evaluate whether this phone number is reported for telemarketing, robocalls, loan scams, phishing, spoofing, or hacker activity, or has zero spam reports.",
              prompt = "Check spam, telemarketing, scam, or fraud risk reports for phone number: $cleanNumber",
            )
          }.getOrElse { "" }
        },
        async {
          runCatching {
            researchEngine.queryCallerIdSource(
              sourceIndex = 2,
              systemInstruction =
                "You are Vesper Business & Official Registry Checker. Check whether this number matches a verified bank, government service, courier/delivery partner, or registered corporate support line, plus its likely country/region and carrier type.",
              prompt = "Verify if $cleanNumber is a registered bank, official business, or delivery service, and identify its country/region and carrier type.",
            )
          }.getOrElse { "" }
        },
        async {
          runCatching {
            researchEngine.queryCallerIdSource(
              sourceIndex = 3,
              systemInstruction =
                "You are Vesper Security & Threat Classifier. Analyze caller risk from prefix, toll-free/VOIP patterns, and scam indicators. State clearly whether the caller looks like a safe individual, verified official entity, or spam/security risk.",
              prompt = "Classify threat and caller identity risk for phone number: $cleanNumber",
            )
          }.getOrElse { "" }
        },
      ).awaitAll()

    val validOutputs =
      parallelOutputs.filter { it.isNotBlank() && !it.startsWith("Could not reach the network") }

    // If this is a simulated incoming call test with a known test fixture, keep realistic verdict
    // while still having exercised the 4-AI pipeline cleanly; otherwise synthesize from the 4 outputs.
    val simulatedPreset = if (isSimulated) matchSimulatedFixture(cleanNumber) else null
    if (simulatedPreset != null) {
      return@coroutineScope simulatedPreset.copy(isIncomingCall = isIncomingCall, isSimulated = true)
    }

    if (validOutputs.isNotEmpty()) {
      val synthesisPrompt =
        buildString {
          appendLine("Phone Number: $cleanNumber")
          appendLine()
          appendLine("1. Public Web Sources: ${parallelOutputs[0].take(900)}")
          appendLine("2. Spam Databases: ${parallelOutputs[1].take(900)}")
          appendLine("3. Business Directories: ${parallelOutputs[2].take(900)}")
          appendLine("4. Risk Analysis: ${parallelOutputs[3].take(900)}")
          appendLine()
          appendLine(
            """
            Return ONLY valid JSON with these exact 5 keys and no markdown fences:
            {
              "category": "SAFE_PERSON" or "VERIFIED_OFFICIAL" or "HYPER_SPAM",
              "entityName": "Short caller or verified entity name",
              "regionCarrier": "Country/Region • Carrier or Line Type",
              "associatedEmail": "Official/public email if verified, else No public email linked",
              "spamReportSummary": "Concise 1-line summary (e.g. 0 spam reports found or Reported 42 times for loan/phishing calls)"
            }
            """.trimIndent(),
          )
        }

      val jsonRaw =
        runCatching {
          researchEngine.queryCallerIdSource(
            sourceIndex = 1,
            systemInstruction =
              "You are Vesper Caller ID Verdict Engine. Synthesize the 4 intelligence sources strictly into compact JSON. Never invent fake emails. If no verified public email exists, output exactly \"No public email linked\".",
            prompt = synthesisPrompt,
          )
        }.getOrNull()

      val parsed = jsonRaw?.let { parseJsonVerdict(cleanNumber, it, isIncomingCall) }
      if (parsed != null) return@coroutineScope parsed
    }

    return@coroutineScope buildHeuristicFallback(
      phoneNumber = cleanNumber,
      combinedEvidence = parallelOutputs.joinToString(" "),
      isIncomingCall = isIncomingCall,
    )
  }

  private fun parseJsonVerdict(
    phoneNumber: String,
    raw: String,
    isIncomingCall: Boolean,
  ): CallerIdResult? {
    val start = raw.indexOf('{')
    val end = raw.lastIndexOf('}')
    if (start < 0 || end <= start) return null
    val jsonStr = raw.substring(start, end + 1)

    return runCatching {
      val obj = JSONObject(jsonStr)
      val catRaw = obj.optString("category").uppercase()
      val category =
        when {
          catRaw.contains("SPAM") || catRaw.contains("HACK") || catRaw.contains("SCAM") ->
            CallerVerdictCategory.HYPER_SPAM
          catRaw.contains("VERIFIED") || catRaw.contains("OFFICIAL") || catRaw.contains("BANK") ->
            CallerVerdictCategory.VERIFIED_OFFICIAL
          else -> CallerVerdictCategory.SAFE_PERSON
        }
      val entityName =
        obj.optString("entityName").trim().ifBlank {
          when (category) {
            CallerVerdictCategory.VERIFIED_OFFICIAL -> "Verified Official Line"
            CallerVerdictCategory.HYPER_SPAM -> "Suspected Spam Caller"
            CallerVerdictCategory.SAFE_PERSON -> "Private / Unlisted Caller"
          }
        }
      val regionCarrier =
        obj.optString("regionCarrier").trim().ifBlank { inferRegionAndCarrier(phoneNumber) }
      val email =
        obj.optString("associatedEmail").trim().let {
          if (it.isBlank() || it.equals("null", ignoreCase = true) || !it.contains("@")) {
            "No email linked"
          } else {
            it
          }
        }
      val spamSummary =
        compactSpamReport(
          obj.optString("spamReportSummary").trim().ifBlank {
            when (category) {
              CallerVerdictCategory.SAFE_PERSON -> "0 spam reports"
              CallerVerdictCategory.VERIFIED_OFFICIAL -> "Verified bank/official • 0 flags"
              CallerVerdictCategory.HYPER_SPAM -> "Reported • High-risk spam"
            }
          },
        )
      CallerIdResult(
        phoneNumber = phoneNumber,
        category = category,
        entityName = entityName,
        regionCarrier = regionCarrier,
        associatedEmail = email,
        spamReportSummary = spamSummary,
        isIncomingCall = isIncomingCall,
      )
    }.getOrNull()
  }

  private fun buildHeuristicFallback(
    phoneNumber: String,
    combinedEvidence: String,
    isIncomingCall: Boolean,
  ): CallerIdResult {
    val lower = combinedEvidence.lowercase()
    val spamHits =
      listOf("scam", "phishing", "fraud", "robocall", "spam", "telemarket", "hacker", "spoof")
        .count { lower.contains(it) }
    val officialHits =
      listOf("bank", "official", "customer service", "support", "government", "courier", "verified")
        .count { lower.contains(it) }

    val category =
      when {
        spamHits >= 2 -> CallerVerdictCategory.HYPER_SPAM
        officialHits >= 2 -> CallerVerdictCategory.VERIFIED_OFFICIAL
        else -> CallerVerdictCategory.SAFE_PERSON
      }

    val emailMatch =
      Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}").find(combinedEvidence)?.value

    return CallerIdResult(
      phoneNumber = phoneNumber,
      category = category,
      entityName =
        when (category) {
          CallerVerdictCategory.VERIFIED_OFFICIAL -> "Verified Business / Official"
          CallerVerdictCategory.HYPER_SPAM -> "Suspected Spam / Risk Caller"
          CallerVerdictCategory.SAFE_PERSON -> "Unlisted Individual"
        },
      regionCarrier = inferRegionAndCarrier(phoneNumber),
      associatedEmail = emailMatch ?: "No email linked",
      spamReportSummary =
        compactSpamReport(
          when (category) {
            CallerVerdictCategory.SAFE_PERSON -> "0 spam reports"
            CallerVerdictCategory.VERIFIED_OFFICIAL -> "Verified official • 0 fraud flags"
            CallerVerdictCategory.HYPER_SPAM -> "Flagged across spam & scam reports"
          },
        ),
      isIncomingCall = isIncomingCall,
    )
  }

  private fun matchSimulatedFixture(phoneNumber: String): CallerIdResult? {
    val digits = phoneNumber.filter { it.isDigit() }
    return when {
      digits.endsWith("8009359935") || digits == "18009359935" ->
        CallerIdResult(
          phoneNumber = "+1 800-935-9935",
          category = CallerVerdictCategory.VERIFIED_OFFICIAL,
          entityName = "Chase Bank Support",
          regionCarrier = "United States • Verified Toll-Free",
          associatedEmail = "support@chase.com",
          spamReportSummary = "Verified bank line • 0 fraud flags",
        )
      digits.endsWith("8884093312") || digits == "18884093312" ->
        CallerIdResult(
          phoneNumber = "+1 (888) 409-3312",
          category = CallerVerdictCategory.HYPER_SPAM,
          entityName = "Loan / Phishing Alert",
          regionCarrier = "United States • VoIP / Robo-Dialer",
          associatedEmail = "No email linked",
          spamReportSummary = "Reported 42x • Loan/Phishing",
        )
      digits.endsWith("4155550148") || digits == "14155550148" ->
        CallerIdResult(
          phoneNumber = "+1 (415) 555-0148",
          category = CallerVerdictCategory.SAFE_PERSON,
          entityName = "San Francisco Mobile",
          regionCarrier = "California, US • Wireless Carrier",
          associatedEmail = "No email linked",
          spamReportSummary = "0 spam reports",
        )
      else -> null
    }
  }

  private fun inferRegionAndCarrier(phoneNumber: String): String {
    val clean = phoneNumber.trim()
    val digits = clean.filter { it.isDigit() }
    return when {
      clean.startsWith("+91") || (digits.length == 12 && digits.startsWith("91")) ->
        "India • Mobile / Regional Carrier"
      clean.startsWith("+44") || digits.startsWith("44") ->
        "United Kingdom • Telecom Carrier"
      digits.startsWith("1800") || digits.startsWith("1888") || digits.startsWith("800") ->
        "North America • Toll-Free Line"
      clean.startsWith("+1") || digits.length == 10 || (digits.length == 11 && digits.startsWith("1")) ->
        "North America • Wireless Carrier"
      else -> "International • Public Telecom"
    }
  }

  companion object {
    const val MAX_SPAM_REPORT_CHARS = 45

    fun compactSpamReport(raw: String): String {
      val clean = raw.trim().replace(Regex("\\s+"), " ")
      if (clean.length <= MAX_SPAM_REPORT_CHARS) return clean
      return clean.take(MAX_SPAM_REPORT_CHARS - 1).trimEnd() + "…"
    }

    val SIMULATED_TEST_NUMBERS =
      listOf(
        "+1 800-935-9935",
        "+1 (888) 409-3312",
        "+1 (415) 555-0148",
      )

    private val PHONE_CANDIDATE_REGEX =
      Regex("""(?<!\w)(?:\+?\d{1,3}[\s.-]?)?(?:\(\d{2,5}\)|\d{2,5})[\s.-]?\d{3,5}[\s.-]?\d{3,6}(?:[\s.-]?\d{1,4})?(?!\w)""")

    private val DATE_REGEX = Regex("""^\d{4}[-/]\d{1,2}[-/]\d{1,2}$""")

    /**
     * Extracts an unknown phone number pasted or entered in chat, while avoiding false positives
     * on dates, math expressions, or normal prose containing small numbers.
     */
    fun extractPhoneNumber(input: String): String? {
      val trimmed = input.trim()
      if (trimmed.isEmpty()) return null

      val lower = trimmed.lowercase()
      val hasLookupIntent =
        lower.contains("who called") ||
          lower.contains("caller id") ||
          lower.contains("check number") ||
          lower.contains("lookup") ||
          lower.contains("spam check") ||
          lower.contains("unknown number") ||
          lower.contains("identify") ||
          lower.contains("phone number")

      // Do not hijack spreadsheet/deck creation or app commands unless explicit phone lookup
      if (!hasLookupIntent && (lower.contains("powerpoint") || lower.contains("excel") || lower.contains(".pptx") || lower.contains(".xlsx"))) {
        return null
      }

      val match = PHONE_CANDIDATE_REGEX.find(trimmed) ?: return null
      val candidate = match.value.trim()
      if (DATE_REGEX.matches(candidate)) return null

      val digitsOnly = candidate.filter { it.isDigit() }
      if (digitsOnly.length !in 7..15) return null

      // Require >= 10 digits or international '+' unless user explicitly asked for a number check
      val hasPlus = candidate.startsWith("+")
      val hasPhoneFormatting = candidate.contains("(") || candidate.contains(" ") || candidate.contains("-")
      if (!hasLookupIntent) {
        val pureEnough = trimmed.length <= 32 && (digitsOnly.length >= 10 || (hasPlus && digitsOnly.length >= 8))
        if (!pureEnough) return null
        if (!hasPlus && !hasPhoneFormatting && digitsOnly.length < 10) return null
      }

      return candidate
    }
  }
}
