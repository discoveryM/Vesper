package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.GeminiSseStreamParser
import com.example.ai.SearchCitation
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Vesper", appName)
  }

  @Test
  fun `gemini sse parser emits chunks incrementally filters thoughts and extracts citations`() {
    val sseLines =
      listOf(
        ": keep-alive",
        """data: {"candidates":[{"content":{"parts":[{"text":"Internal thinking","thought":true},{"text":"Hello "}]}}]}""",
        "",
        """data: {"candidates":[{"content":{"parts":[{"text":"world"}]}}]}""",
        "",
        "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"!\"}]},",
        "data: \"groundingMetadata\":{\"groundingChunks\":[{\"web\":{\"uri\":\"https://example.com/a\",\"title\":\"Example A\"}}]}}]}",
        "",
        "data: [DONE]",
      )
    val iterator = sseLines.iterator()
    val streamedUpdates = mutableListOf<String>()
    val streamedCitations = mutableListOf<List<SearchCitation>>()

    val result =
      GeminiSseStreamParser.parseSseLines(
        readLine = { if (iterator.hasNext()) iterator.next() else null },
        onChunkText = { streamedUpdates.add(it) },
        onCitations = { streamedCitations.add(it) },
      )

    assertEquals(listOf("Hello ", "Hello world", "Hello world!"), streamedUpdates)
    assertEquals("Hello world!", result.text)
    assertEquals(1, result.citations.size)
    assertEquals("Example A", result.citations.first().title)
    assertEquals("https://example.com/a", result.citations.first().url)
    assertEquals(1, streamedCitations.size)
  }

  @Test
  fun `gemini sse parser handles non sse json array fallback`() {
    val jsonArray =
      """[{"candidates":[{"content":{"parts":[{"text":"First "}]}}]},{"candidates":[{"content":{"parts":[{"text":"part"}]}}]}]"""
    val emitted = mutableListOf<String>()
    val result =
      GeminiSseStreamParser.parseNonSseJsonResponse(
        rawBody = jsonArray,
        onChunkText = { emitted.add(it) },
      )
    assertEquals(listOf("First ", "First part"), emitted)
    assertEquals("First part", result.text)
  }

  @Test
  fun `google sign in uses buildConfig web client id and disables authorized account filtering`() {
    val resolvedFromBuildConfig =
      com.example.ui.auth.resolveGoogleWebClientId(
        buildConfigWebClientId = "12345-web.apps.googleusercontent.com",
        defaultWebClientIdRes = "99999-default.apps.googleusercontent.com",
      )
    assertEquals("99999-default.apps.googleusercontent.com", resolvedFromBuildConfig)

    val fallbackToUserClientId =
      com.example.ui.auth.resolveGoogleWebClientId(
        buildConfigWebClientId = "YOUR_GOOGLE_WEB_CLIENT_ID",
        defaultWebClientIdRes = "99999-default.apps.googleusercontent.com",
      )
    assertEquals(
      "276840083192-n4hertreb9tssoaso75iu3d0nhgqlmuq.apps.googleusercontent.com",
      fallbackToUserClientId,
    )
    assertEquals(
      listOf(
        "99999-default.apps.googleusercontent.com",
        "276840083192-n4hertreb9tssoaso75iu3d0nhgqlmuq.apps.googleusercontent.com",
      ),
      com.example.ui.auth.resolveCandidateWebClientIds(
        buildConfigWebClientId = "YOUR_GOOGLE_WEB_CLIENT_ID",
        defaultWebClientIdRes = "99999-default.apps.googleusercontent.com",
      ),
    )

    val option =
      com.example.ui.auth.buildGoogleIdOption(
        serverClientId = resolvedFromBuildConfig,
        nonce = "test-nonce",
      )
    assertEquals(false, option.filterByAuthorizedAccounts)
    assertEquals(false, option.autoSelectEnabled)
    assertEquals("99999-default.apps.googleusercontent.com", option.serverClientId)
  }

  @Test
  fun `credential exception formatter exposes exact error details for ui`() {
    val err =
      androidx.credentials.exceptions.GetCredentialCancellationException(
        errorMessage = "Caller not whitelisted or signature mismatch [28444]",
      )
    val uiMessage =
      com.example.ui.auth.formatCredentialExceptionMessage(
        exception = err,
        packageName = "com.discoverym.vesper",
        packageSha1 = "AA:BB:CC",
        serverClientId = "12345-web.apps.googleusercontent.com",
      )
    org.junit.Assert.assertTrue(uiMessage.contains("GetCredentialCancellationException"))
    org.junit.Assert.assertTrue(uiMessage.contains("Caller not whitelisted or signature mismatch [28444]"))
    org.junit.Assert.assertTrue(uiMessage.contains("AA:BB:CC"))
  }
}
