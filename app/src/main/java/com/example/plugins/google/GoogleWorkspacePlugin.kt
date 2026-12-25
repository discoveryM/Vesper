package com.example.plugins.google

import com.example.plugins.PluginAction
import com.example.plugins.PluginDescriptor
import com.example.plugins.PluginExecutionResult
import com.example.plugins.VesperPlugin

/**
 * First provider adapter for Google Workspace.
 *
 * The caller must run PluginExecutionPolicy before invoking this adapter,
 * obtain a fresh token from OAuthConnectionManager, and request explicit
 * confirmation for write actions. Tokens must never be logged or persisted here.
 */
class GoogleWorkspacePlugin(
  private val driveApi: GoogleDriveApi = GoogleWorkspaceApiFactory.drive(),
  private val docsApi: GoogleDocsApi = GoogleWorkspaceApiFactory.docs(),
) : VesperPlugin {
  override val descriptor = PluginDescriptor(
    id = "google-workspace-api",
    name = "Google Workspace",
    description = "Create Google Docs and manage files accessible to Vesper.",
    website = "https://developers.google.com/workspace",
    actions = listOf(
      PluginAction(
        id = "drive.list_files",
        title = "List Vesper-accessible Drive files",
        description = "List files accessible under the drive.file scope.",
        requiredScopes = setOf(GoogleWorkspaceScopes.DRIVE_FILE),
        isReadOnly = true,
      ),
      PluginAction(
        id = "drive.create_file",
        title = "Create a Drive file",
        description = "Create a file in the connected user's Drive.",
        requiredScopes = setOf(GoogleWorkspaceScopes.DRIVE_FILE),
      ),
      PluginAction(
        id = "docs.create_document",
        title = "Create a Google document",
        description = "Create a Google document.",
        requiredScopes = setOf(GoogleWorkspaceScopes.DOCUMENTS),
      ),
      PluginAction(
        id = "docs.insert_text",
        title = "Insert text into a Google document",
        description = "Insert supplied text at the start of a selected document.",
        requiredScopes = setOf(GoogleWorkspaceScopes.DOCUMENTS),
      ),
    ),
  )

  override suspend fun execute(
    actionId: String,
    arguments: Map<String, Any?>,
    accessToken: String,
  ): PluginExecutionResult {
    if (accessToken.isBlank()) return PluginExecutionResult.NeedsConnection(descriptor.id)
    val authorization = "Bearer $accessToken"

    return try {
      when (actionId) {
        "drive.list_files" -> {
          val query = (arguments["query"] as? String)?.take(500)
          val response = driveApi.listFiles(authorization, query)
          if (response.isSuccessful) {
            PluginExecutionResult.Success("Drive files retrieved.", response.body().orEmpty())
          } else {
            PluginExecutionResult.Failure(
              "Google Drive returned HTTP ${response.code()}.",
              response.code() >= 500,
            )
          }
        }

        "drive.create_file" -> {
          val name = (arguments["name"] as? String)?.trim().orEmpty()
          if (name.isBlank() || name.length > 180) {
            return PluginExecutionResult.Failure("Provide a file name of 1–180 characters.")
          }
          val metadata = buildMap<String, Any?> {
            put("name", name)
            (arguments["mimeType"] as? String)?.take(120)?.let { put("mimeType", it) }
          }
          val response = driveApi.createFile(authorization, metadata)
          if (response.isSuccessful) {
            PluginExecutionResult.Success("Drive file created.", response.body().orEmpty())
          } else {
            PluginExecutionResult.Failure(
              "Google Drive returned HTTP ${response.code()}.",
              response.code() >= 500,
            )
          }
        }

        "docs.create_document" -> {
          val title = (arguments["title"] as? String)?.trim().orEmpty()
          if (title.isBlank() || title.length > 180) {
            return PluginExecutionResult.Failure("Provide a document title of 1–180 characters.")
          }
          val response = docsApi.createDocument(authorization, mapOf("title" to title))
          if (response.isSuccessful) {
            PluginExecutionResult.Success("Google document created.", response.body().orEmpty())
          } else {
            PluginExecutionResult.Failure(
              "Google Docs returned HTTP ${response.code()}.",
              response.code() >= 500,
            )
          }
        }

        "docs.insert_text" -> {
          val documentId = (arguments["documentId"] as? String)?.trim().orEmpty()
          val text = (arguments["text"] as? String).orEmpty()
          if (documentId.isBlank() || documentId.length > 256) {
            return PluginExecutionResult.Failure("A valid document ID is required.")
          }
          if (text.isBlank() || text.length > 20_000) {
            return PluginExecutionResult.Failure("Provide text between 1 and 20,000 characters.")
          }
          val request = mapOf(
            "requests" to listOf(
              mapOf(
                "insertText" to mapOf(
                  "location" to mapOf("index" to 1),
                  "text" to text,
                ),
              ),
            ),
          )
          val response = docsApi.batchUpdate(authorization, documentId, request)
          if (response.isSuccessful) {
            PluginExecutionResult.Success("Text inserted into the Google document.", response.body().orEmpty())
          } else {
            PluginExecutionResult.Failure(
              "Google Docs returned HTTP ${response.code()}.",
              response.code() >= 500,
            )
          }
        }

        else -> PluginExecutionResult.Failure("This Google Workspace action is not supported.")
      }
    } catch (_: Exception) {
      // Avoid returning request headers, tokens, or raw provider exception details.
      PluginExecutionResult.Failure("Google Workspace could not complete the request. Check the connection and try again.", true)
    }
  }
}
