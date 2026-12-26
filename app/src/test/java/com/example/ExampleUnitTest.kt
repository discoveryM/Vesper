package com.example

import com.example.ai.BeastPerspectives
import com.example.ai.BeastStepProgress
import com.example.ai.FreeAiModel
import com.example.ai.MultiAiResearchEngine
import com.example.ai.PersonalMemoryExtractor
import com.example.ai.isFatalAuthOrConfigErrorMessage
import com.example.ai.isRateLimitOrQuotaErrorMessage
import com.example.data.FreeAiKeys
import com.example.resolver.SmartAppResolver
import com.example.data.HyperModePrefs
import com.example.data.PersonalIntelligencePrefs
import com.example.data.PersonalMemoryFact
import com.example.files.BossFileGenerator
import com.example.files.DeliverableFileType
import com.example.hardware.LocalNotificationMessage
import com.example.security.PhoneSecurityAuditEngine
import com.example.security.SecurityShieldEngine
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.ui.auth.UserProfile
import com.example.ui.auth.isRetryableGoogleCredentialError
import com.example.ui.auth.resolveCandidateWebClientIds
import com.example.ui.auth.resolveGoogleWebClientId
import com.example.ui.home.ChatMessage
import com.example.ui.home.ComplaintSubmitter
import com.example.ui.home.ConversationThread
import com.example.voice.VesperVoiceLanguageDetector
import com.example.voice.VoiceLanguageOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun eightFreeAiEnginesConfiguredInPriorityOrder() {
    assertEquals(8, FreeAiModel.entries.size)
    assertEquals(
      listOf(
        "Gemini 3.8 Flash",
        "Gemini 3.5 Flash-Lite",
        "Gemini 3.1 Flash-Lite",
        "Live Web Search",
        "DeepSeek R1 Reasoning",
        "Fast Lite / Llama 4",
        "Cloudflare Workers AI",
        "Advanced Deep Research",
      ),
      FreeAiModel.entries.map { it.displayName },
    )
  }

  @Test
  fun beastStepProgressAndPerspectivesTrackFourAngles() {
    val initial = BeastStepProgress()
    assertFalse(initial.overviewDone)
    assertFalse(initial.liveWebDone)
    assertFalse(initial.deepLogicDone)
    assertFalse(initial.critiqueDone)
    assertFalse(initial.isSynthesizing)

    val completed =
      initial.copy(
        overviewDone = true,
        liveWebDone = true,
        deepLogicDone = true,
        critiqueDone = true,
        isSynthesizing = true,
      )
    assertTrue(completed.overviewDone && completed.liveWebDone && completed.deepLogicDone && completed.critiqueDone && completed.isSynthesizing)

    val perspectives =
      BeastPerspectives(
        overview = "overview",
        liveWeb = "liveWeb",
        deepLogic = "deepLogic",
        critique = "critique",
      )
    assertEquals("overview", perspectives.overview)
    assertEquals("critique", perspectives.critique)
  }

  @Test
  fun freeAiKeysTracksOptionalProviders() {
    val empty = FreeAiKeys()
    assertFalse(empty.hasAnyKey)
    assertEquals(0, empty.configuredCount)

    val groq = FreeAiKeys(geminiKey = "AIzaTest", openRouterOrGroqKey = "gsk_test")
    assertTrue(groq.hasAnyKey)
    assertTrue(groq.hasGeminiKey)
    assertTrue(groq.isGroqKey)
    assertEquals(2, groq.configuredCount)
  }

  @Test
  fun bossFileGeneratorDetectsPptxAndXlsxRequests() {
    val pptx =
      BossFileGenerator.detectBossTask(
        promptText = "My boss asked on WhatsApp for a Q4 Portfolio PowerPoint deck",
        hasImageAttachment = false,
      )
    assertNotNull(pptx)
    assertEquals(DeliverableFileType.PPTX, pptx?.type)

    val xlsx =
      BossFileGenerator.detectBossTask(
        promptText = "Build an Excel budget tracker spreadsheet from this message",
        hasImageAttachment = false,
      )
    assertNotNull(xlsx)
    assertEquals(DeliverableFileType.XLSX, xlsx?.type)

    val screenshotTask =
      BossFileGenerator.detectBossTask(
        promptText = "Handle this boss WhatsApp screenshot",
        hasImageAttachment = true,
      )
    assertNotNull(screenshotTask)
    assertEquals(DeliverableFileType.PPTX, screenshotTask?.type)

    val normalQuestion =
      BossFileGenerator.detectBossTask(
        promptText = "Compare Rust and Zig memory safety",
        hasImageAttachment = false,
      )
    assertNull(normalQuestion)
  }

  @Test
  fun hyperModePrefsHasSafeDefaults() {
    val defaults = HyperModePrefs()
    assertFalse(defaults.hyperModeEnabled)
    assertFalse(defaults.hyperModePromptDismissed)
    assertTrue(defaults.appFileBridgeEnabled)
  }

  @Test
  fun smartAppResolverSkipsConversationalPromptsAndGreetings() {
    assertFalse(SmartAppResolver.shouldAttemptAppResolution("Hi", hasAttachment = false))
    assertFalse(SmartAppResolver.shouldAttemptAppResolution("Yo", hasAttachment = false))
    assertFalse(SmartAppResolver.shouldAttemptAppResolution("What's your name", hasAttachment = false))
    assertFalse(SmartAppResolver.shouldAttemptAppResolution("How are you doing?", hasAttachment = false))
    assertTrue(SmartAppResolver.shouldAttemptAppResolution("WhatsApp", hasAttachment = false))
    assertTrue(SmartAppResolver.shouldAttemptAppResolution("Open Game Center", hasAttachment = false))
    assertTrue(SmartAppResolver.shouldAttemptAppResolution("launch spotfy", hasAttachment = false))
    assertTrue(SmartAppResolver.shouldAttemptAppResolution("What's this?", hasAttachment = true))
  }

  @Test
  fun geminiErrorClassifiersAllow400And503FailoverWhileBlocking401And403() {
    assertFalse(isFatalAuthOrConfigErrorMessage("Gemini HTTP 400: Request contains an invalid argument."))
    assertFalse(isFatalAuthOrConfigErrorMessage("Gemini HTTP 503: This model is currently experiencing high demand."))
    assertFalse(isFatalAuthOrConfigErrorMessage("Gemini HTTP 429: RESOURCE_EXHAUSTED"))
    assertTrue(isFatalAuthOrConfigErrorMessage("Gemini HTTP 401: Unauthorized"))
    assertTrue(isFatalAuthOrConfigErrorMessage("Gemini HTTP 403: API_KEY_INVALID"))
    assertTrue(isRateLimitOrQuotaErrorMessage("Gemini HTTP 429: You exceeded your current quota"))
    assertTrue(isRateLimitOrQuotaErrorMessage("RESOURCE_EXHAUSTED"))
  }

  @Test
  fun medicalSafetyClassifierDetectsHealthTopics() {
    assertTrue(MultiAiResearchEngine.isMedicalHealthTopic("What dosage of ibuprofen should I take for a headache?"))
    assertTrue(MultiAiResearchEngine.isMedicalHealthTopic("I have a fever and sore throat symptoms"))
    assertFalse(MultiAiResearchEngine.isMedicalHealthTopic("Compare memory safety in Rust vs Zig"))
    assertFalse(MultiAiResearchEngine.isMedicalHealthTopic("Why is my iced coffee cold?"))
    assertFalse(MultiAiResearchEngine.isMedicalHealthTopic("Diagnose why my Gradle build failed"))
    assertFalse(MultiAiResearchEngine.isMedicalHealthTopic("Explain the Great Depression in 1929"))
    assertFalse(
      MultiAiResearchEngine.isMedicalHealthTopic(
        userPrompt = "",
        assistantResponse = "Fever, dosage, and physician advice should not trigger without a medical prompt.",
      ),
    )
  }

  @Test
  fun visualExplainerHeuristicTriggersForDeepAndVisualQuestions() {
    assertTrue(
      MultiAiResearchEngine.shouldExplainVisually(
        userPrompt = "How does photosynthesis work?",
        answerText = "Photosynthesis converts sunlight, water, and carbon dioxide into glucose and oxygen inside plant chloroplasts across light-dependent and Calvin cycle reactions.",
        isBeastReport = false,
      ),
    )
    assertTrue(
      MultiAiResearchEngine.shouldExplainVisually(
        userPrompt = "Explain neural networks",
        answerText = "A".repeat(700),
        isBeastReport = false,
      ),
    )
    assertFalse(
      MultiAiResearchEngine.shouldExplainVisually(
        userPrompt = "What is the capital of France?",
        answerText = "Paris is the capital of France.",
        isBeastReport = false,
      ),
    )
    assertFalse(
      MultiAiResearchEngine.shouldExplainVisually(
        userPrompt = "Write code for binary search in Kotlin",
        answerText = "```kotlin\n" + "fun bs() {}\n".repeat(40) + "\n```",
        isBeastReport = false,
      ),
    )
  }

  @Test
  fun personalMemoryExtractorDetectsPersonalSignalsAndRejectsSecrets() {
    assertTrue(PersonalMemoryExtractor.looksLikePersonalInfo("I use a Pixel 9 Pro and prefer dark mode"))
    assertTrue(PersonalMemoryExtractor.looksLikePersonalInfo("Remember that my goal is launching Vesper v2"))
    assertFalse(PersonalMemoryExtractor.looksLikePersonalInfo("What is the weather in Tokyo?"))
    assertFalse(PersonalMemoryExtractor.looksLikePersonalInfo("My password is supersecret123"))

    val localFacts =
      PersonalMemoryExtractor.extractFactsLocally("I prefer concise answers. My phone is a Pixel 9 Pro.")
    assertEquals(2, localFacts.size)
    assertEquals("Preference", localFacts[0].second)
    assertEquals("Device", localFacts[1].second)
  }

  @Test
  fun personalContextBuilderRespectsMasterAndContextToggles() {
    val fact = PersonalMemoryFact(id = "1", text = "Uses a Pixel 9 Pro", category = "Device")
    val thread =
      ConversationThread(
        id = "t1",
        title = "Kotlin Architecture",
        preview = "Discussed MVVM",
        timeAgo = "1h ago",
        messages = listOf(ChatMessage(id = "m1", isUser = true, text = "How should I structure ViewModel?")),
      )
    val gmail =
      listOf(
        LocalNotificationMessage(
          appName = "Gmail",
          packageName = "com.google.android.gm",
          sender = "Boss",
          body = "Please send Q4 deck by Friday",
          timestampMs = 1L,
        ),
      )

    val full =
      PersonalMemoryExtractor.buildPersonalContext(
        prefs = PersonalIntelligencePrefs(enabled = true, usePastChatHistory = true, useGmailAndFilesContext = true, memories = listOf(fact)),
        activeThreadId = "t2",
        threads = listOf(thread),
        recentNotifications = gmail,
        recentDeliverableNames = listOf("Q4_Portfolio.pptx"),
      )
    assertTrue(full.contains("Uses a Pixel 9 Pro"))
    assertTrue(full.contains("Kotlin Architecture"))
    assertTrue(full.contains("Q4_Portfolio.pptx"))
    assertTrue(full.contains("Boss"))

    val disabled =
      PersonalMemoryExtractor.buildPersonalContext(
        prefs = PersonalIntelligencePrefs(enabled = false, memories = listOf(fact)),
        activeThreadId = "t2",
        threads = listOf(thread),
        recentNotifications = gmail,
        recentDeliverableNames = listOf("Q4_Portfolio.pptx"),
      )
    assertEquals("", disabled)
  }

  @Test
  fun complaintSubmitterBuildsMultipartFormDataWithOptionalImage() {
    val withoutImage =
      ComplaintSubmitter.buildMultipartBody(
        description = "Voice shortcut stopped responding after reboot",
        attachmentBytes = null,
        attachmentName = null,
        attachmentMime = null,
      )
    assertEquals(3, withoutImage.parts.size)

    val withImage =
      ComplaintSubmitter.buildMultipartBody(
        description = "Layout overlap in settings sheet",
        attachmentBytes = byteArrayOf(1, 2, 3, 4),
        attachmentName = "bug_screenshot.png",
        attachmentMime = "image/png",
      )
    assertEquals(4, withImage.parts.size)
  }

  @Test
  fun voiceLanguageOptionsAndDetectorMatchHindiAssameseBengaliSpanishAndEnglish() {
    assertEquals(6, VoiceLanguageOption.entries.size)
    assertEquals(
      listOf(
        "Auto-Detect",
        "Hindi (hi-IN)",
        "English (en-IN)",
        "Assamese (as-IN)",
        "Bengali (bn-IN)",
        "Spanish (es-ES)",
      ),
      VoiceLanguageOption.entries.map { it.displayLabel },
    )

    assertEquals(
      "hi-IN",
      VesperVoiceLanguageDetector.detectTtsLanguageTag(
        text = "नमस्ते, मैं वेस्पर हूँ। मैं आपकी क्या मदद कर सकता हूँ?",
        selectedOption = VoiceLanguageOption.AUTO_DETECT,
      ),
    )
    assertEquals(
      "bn-IN",
      VesperVoiceLanguageDetector.detectTtsLanguageTag(
        text = "নমস্কার, আমি আপনাকে কীভাবে সাহায্য করতে পারি?",
        selectedOption = VoiceLanguageOption.AUTO_DETECT,
      ),
    )
    assertEquals(
      "as-IN",
      VesperVoiceLanguageDetector.detectTtsLanguageTag(
        text = "নমস্কাৰ, মই আপোনাক কেনেকৈ সহায় কৰিব পাৰোঁ?",
        selectedOption = VoiceLanguageOption.AUTO_DETECT,
      ),
    )
    assertEquals(
      "es-ES",
      VesperVoiceLanguageDetector.detectTtsLanguageTag(
        text = "¡Hola! ¿Cómo puedo ayudarte hoy?",
        selectedOption = VoiceLanguageOption.AUTO_DETECT,
      ),
    )
    assertEquals(
      "hi-IN",
      VesperVoiceLanguageDetector.detectTtsLanguageTag(
        text = "Main theek hoon, aap bataiye kya help chahiye.",
        selectedOption = VoiceLanguageOption.HINDI,
      ),
    )

    val cleaned =
      VesperVoiceLanguageDetector.sanitizeTextForSpeech("**Namaste** • Check https://example.com ```val x = 1```")
    assertEquals("Namaste Check", cleaned)
  }

  @Test
  fun securityShieldExtractsUrlsAndDetectsPhishingSignals() {
    assertEquals(
      "https://bit.ly/3xKycFree",
      SecurityShieldEngine.extractFirstUrl("Is https://bit.ly/3xKycFree safe to click?"),
    )
    assertNull(SecurityShieldEngine.extractFirstUrl("Someone sent wedding_invite.apk on WhatsApp"))
    assertNull(SecurityShieldEngine.extractFirstUrl("Update to Version 1.0.0"))

    val shortenerSignals = SecurityShieldEngine.analyzeLocalUrlSignals("http://bit.ly/kyc-update")
    assertTrue(shortenerSignals.isShortener)
    assertTrue(shortenerSignals.isPlainHttp)

    val phishingSignals =
      SecurityShieldEngine.analyzeLocalUrlSignals("https://user@paypa1-verify.com/login")
    assertTrue(phishingSignals.hasUserInfoObfuscation)
    assertTrue(phishingSignals.isLookalikeOrHighRiskBrandSpoof)
  }

  @Test
  fun securityShieldComputesSha256AndDetectsApkScamsAndAuditQueries() {
    // Known SHA-256 vector for "abc"
    assertEquals(
      "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
      SecurityShieldEngine.computeSha256Hex("abc".toByteArray(Charsets.UTF_8)),
    )

    assertTrue(
      SecurityShieldEngine.isApkScamMention(
        "My friend sent wedding_card.apk on WhatsApp, should I open it?",
      ),
    )
    assertTrue(SecurityShieldEngine.isApkScamFileName("SBI_KYC_Update.apk"))
    assertFalse(SecurityShieldEngine.isApkScamFileName("notes_backup.pdf"))

    assertTrue(PhoneSecurityAuditEngine.isPhoneSecurityAuditQuery("Do a full security scan of my phone"))
    assertTrue(PhoneSecurityAuditEngine.isPhoneSecurityAuditQuery("Check if my phone is hacked"))
    assertFalse(PhoneSecurityAuditEngine.isPhoneSecurityAuditQuery("Check if https://example.com is safe"))
  }

  @Test
  fun freeAiKeysTracksSafeBrowsingAndVirusTotalKeys() {
    val keys =
      FreeAiKeys(
        geminiKey = "AIzaTest",
        safeBrowsingKey = "AIzaSbTest",
        virusTotalKey = "vt12345",
        cloudflareAccountId = "cf_acct_123",
        cloudflareApiToken = "cf_token_abc",
      )
    assertTrue(keys.hasSafeBrowsingKey)
    assertTrue(keys.hasVirusTotalKey)
    assertTrue(keys.hasCloudflareKey)
    assertEquals(4, keys.configuredCount)

    val partialCf = FreeAiKeys(cloudflareAccountId = "cf_acct_only")
    assertFalse(partialCf.hasCloudflareKey)
    assertFalse(partialCf.hasAnyKey)
  }

  @Test
  fun userProfileAccountKeySeparatesGoogleAccountsAndGuestMode() {
    val googleWithUid =
      UserProfile(
        firstName = "Alex",
        email = "Alex@Example.com",
        isGuest = false,
        uid = "sub_12345",
      )
    assertEquals("sub_12345", googleWithUid.accountKey)

    val googleEmailFallback =
      UserProfile(
        firstName = "Alex",
        email = "  Alex@Example.com ",
        isGuest = false,
        uid = "",
      )
    assertEquals("alex@example.com", googleEmailFallback.accountKey)

    val guest =
      UserProfile(
        firstName = "Guest",
        email = "ignored@example.com",
        isGuest = true,
        uid = "ignored_uid",
      )
    assertEquals("guest", guest.accountKey)
  }

  @Test
  fun resolveCandidateWebClientIdsPrioritizesBuildConfigThenUserClientThenResource() {
    val userClientId = "276840083192-n4hertreb9tssoaso75iu3d0nhgqlmuq.apps.googleusercontent.com"
    val resClientId = "129269057589-r1cgsnh5pemro34u922bd841c2o3a202.apps.googleusercontent.com"

    assertEquals(
      listOf(userClientId, resClientId),
      resolveCandidateWebClientIds(
        buildConfigWebClientId = "YOUR_GOOGLE_WEB_CLIENT_ID",
        defaultWebClientIdRes = resClientId,
      ),
    )
    assertEquals(
      userClientId,
      resolveGoogleWebClientId(
        buildConfigWebClientId = "YOUR_GOOGLE_WEB_CLIENT_ID",
        defaultWebClientIdRes = resClientId,
      ),
    )

    val customBuildConfig = "999999999999-custom.apps.googleusercontent.com"
    assertEquals(
      listOf(customBuildConfig, userClientId, resClientId),
      resolveCandidateWebClientIds(
        buildConfigWebClientId = customBuildConfig,
        defaultWebClientIdRes = resClientId,
      ),
    )
  }

  @Test
  fun retryableGoogleCredentialErrorDistinguishesReauthConfigFailuresFromUserCancel() {
    assertTrue(isRetryableGoogleCredentialError(NoCredentialException("No credentials available")))
    assertTrue(
      isRetryableGoogleCredentialError(
        GetCredentialCancellationException("[16] Account reauth failed."),
      ),
    )
    assertTrue(
      isRetryableGoogleCredentialError(
        GetCredentialCancellationException("[10] Caller not whitelisted / Developer error"),
      ),
    )
    assertFalse(
      isRetryableGoogleCredentialError(
        GetCredentialCancellationException("activity is cancelled by the user."),
      ),
    )
  }

  @Test
  fun configuredGeminiModelsExcludeDeprecatedGemini25Ids() {
    val geminiIds = FreeAiModel.entries.mapNotNull { it.geminiModelId }
    assertEquals(
      listOf("gemini-3.8-flash", "gemini-3.5-flash-lite", "gemini-3.1-flash-lite"),
      geminiIds,
    )
    assertFalse(geminiIds.any { it.contains("2.5") })
  }
}
