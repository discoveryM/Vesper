package com.example.plugins.google

import com.squareup.moshi.Moshi
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Google Workspace REST API definitions. Tokens are supplied per request and
 * must come from the OAuth connection manager; never place them in URLs/logs.
 */
interface GoogleDriveApi {
  @GET("drive/v3/files")
  suspend fun listFiles(
    @Header("Authorization") authorization: String,
    @Query("q") query: String? = null,
    @Query("pageSize") pageSize: Int = 25,
    @Query("fields") fields: String = "files(id,name,mimeType,webViewLink),nextPageToken",
  ): Response<Map<String, Any?>>

  @POST("drive/v3/files")
  suspend fun createFile(
    @Header("Authorization") authorization: String,
    @Body metadata: Map<String, Any?>,
  ): Response<Map<String, Any?>>
}

interface GoogleDocsApi {
  @POST("v1/documents")
  suspend fun createDocument(
    @Header("Authorization") authorization: String,
    @Body request: Map<String, Any?>,
  ): Response<Map<String, Any?>>

  @GET("v1/documents/{documentId}")
  suspend fun getDocument(
    @Header("Authorization") authorization: String,
    @Path("documentId") documentId: String,
  ): Response<Map<String, Any?>>

  @POST("v1/documents/{documentId}:batchUpdate")
  suspend fun batchUpdate(
    @Header("Authorization") authorization: String,
    @Path("documentId") documentId: String,
    @Body request: Map<String, Any?>,
  ): Response<Map<String, Any?>>
}

object GoogleWorkspaceApiFactory {
  private val moshi = Moshi.Builder().build()

  private fun retrofit(baseUrl: String): Retrofit =
    Retrofit.Builder()
      .baseUrl(baseUrl)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()

  fun drive(): GoogleDriveApi = retrofit("https://www.googleapis.com/").create(GoogleDriveApi::class.java)

  fun docs(): GoogleDocsApi = retrofit("https://docs.googleapis.com/").create(GoogleDocsApi::class.java)
}

/**
 * Scopes are intentionally narrow. Add broader scopes only when a feature
 * genuinely needs them and after explaining the access to the user.
 */
object GoogleWorkspaceScopes {
  const val DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
  const val DOCUMENTS = "https://www.googleapis.com/auth/documents"
  val CREATE_AND_EDIT_DOCUMENTS: Set<String> = setOf(DRIVE_FILE, DOCUMENTS)
}
