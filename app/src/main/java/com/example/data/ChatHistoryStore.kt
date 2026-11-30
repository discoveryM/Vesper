package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.ai.BeastPerspectives
import com.example.ai.ChartSeriesPoint
import com.example.ai.DiagramEdge
import com.example.ai.DiagramNode
import com.example.ai.DiagramType
import com.example.ai.SearchCitation
import com.example.ai.VisualDiagramSpec
import com.example.ui.home.ChatMessage
import com.example.ui.home.ConversationThread
import com.example.ui.home.ResponseCategory
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "ChatHistoryStore"

/**
 * Per-account chat history storage.
 * - Locally caches each account's conversations in a separate file keyed by sanitized `accountKey`
 *   (Google `uid` / `email`, or `"guest"` for Guest mode).
 * - When Firebase/Firestore is configured and the account is not Guest, syncs threads under
 *   `users/{uid}/chats/{threadId}`.
 */
class ChatHistoryStore(private val context: Context) {

  private val appContext = context.applicationContext

  suspend fun loadThreads(accountKey: String): List<ConversationThread> =
    withContext(Dispatchers.IO) {
      val localThreads = readLocalThreads(accountKey)
      if (accountKey == "guest") {
        return@withContext localThreads
      }

      val firestore = getConfiguredFirestore() ?: return@withContext localThreads
      val remoteThreads =
        runCatching {
          val snapshot =
            awaitTask(
              firestore
                .collection("users")
                .document(sanitizeDocId(accountKey))
                .collection("chats")
                .orderBy("updatedAtMs", Query.Direction.DESCENDING)
                .limit(50)
                .get(),
            )
          snapshot.documents.mapNotNull { doc ->
            val payload = doc.getString("payloadJson") ?: return@mapNotNull null
            runCatching { jsonToThread(JSONObject(payload)) }.getOrNull()
          }
        }.onFailure { err ->
          Log.w(TAG, "Firestore load skipped/failed for $accountKey: ${err.message}")
        }.getOrNull()

      if (remoteThreads.isNullOrEmpty()) {
        return@withContext localThreads
      }

      val merged = mergeThreads(localThreads = localThreads, remoteThreads = remoteThreads)
      writeLocalThreads(accountKey, merged)
      merged
    }

  suspend fun saveThread(
    accountKey: String,
    updatedThreads: List<ConversationThread>,
    changedThread: ConversationThread,
  ) = withContext(Dispatchers.IO) {
    writeLocalThreads(accountKey, updatedThreads)
    if (accountKey == "guest") return@withContext

    val firestore = getConfiguredFirestore() ?: return@withContext
    runCatching {
      val docData =
        mapOf(
          "id" to changedThread.id,
          "title" to changedThread.title,
          "preview" to changedThread.preview,
          "timeAgo" to changedThread.timeAgo,
          "updatedAtMs" to System.currentTimeMillis(),
          "payloadJson" to threadToJson(changedThread).toString(),
        )
      awaitTask(
        firestore
          .collection("users")
          .document(sanitizeDocId(accountKey))
          .collection("chats")
          .document(sanitizeDocId(changedThread.id))
          .set(docData),
      )
    }.onFailure { err ->
      Log.w(TAG, "Firestore sync skipped/failed for $accountKey: ${err.message}")
    }
  }

  private fun getConfiguredFirestore(): FirebaseFirestore? {
    return runCatching {
      val app = FirebaseApp.getInstance()
      val dbIdRes =
        appContext.resources.getIdentifier("firestore_database_id", "string", appContext.packageName)
      val dbId = if (dbIdRes != 0) appContext.getString(dbIdRes).trim() else ""
      if (dbId.isNotBlank()) FirebaseFirestore.getInstance(app, dbId)
      else FirebaseFirestore.getInstance(app)
    }.getOrNull()
  }

  private fun localHistoryFile(accountKey: String): File {
    val safeKey = sanitizeDocId(accountKey)
    return File(appContext.filesDir, "vesper_chat_history_${safeKey}.json")
  }

  private fun readLocalThreads(accountKey: String): List<ConversationThread> {
    val file = localHistoryFile(accountKey)
    if (!file.exists()) return emptyList()
    return runCatching {
      val arr = JSONArray(file.readText(Charsets.UTF_8))
      buildList {
        for (i in 0 until arr.length()) {
          arr.optJSONObject(i)?.let { add(jsonToThread(it)) }
        }
      }
    }.getOrElse {
      Log.w(TAG, "Failed reading local threads for $accountKey", it)
      emptyList()
    }
  }

  private fun writeLocalThreads(accountKey: String, threads: List<ConversationThread>) {
    runCatching {
      val arr = JSONArray()
      threads.take(50).forEach { arr.put(threadToJson(it)) }
      localHistoryFile(accountKey).writeText(arr.toString(), Charsets.UTF_8)
    }.onFailure {
      Log.w(TAG, "Failed writing local threads for $accountKey", it)
    }
  }

  private fun mergeThreads(
    localThreads: List<ConversationThread>,
    remoteThreads: List<ConversationThread>,
  ): List<ConversationThread> {
    val byId = LinkedHashMap<String, ConversationThread>()
    for (remote in remoteThreads) {
      byId[remote.id] = remote
    }
    for (local in localThreads) {
      val existing = byId[local.id]
      if (existing == null || local.messages.size > existing.messages.size) {
        byId[local.id] = local
      }
    }
    return byId.values.toList()
  }

  private fun sanitizeDocId(raw: String): String {
    return raw.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "guest" }
  }

  private fun threadToJson(thread: ConversationThread): JSONObject {
    val msgArr = JSONArray()
    thread.messages.forEach { msg ->
      msgArr.put(
        JSONObject().apply {
          put("id", msg.id)
          put("isUser", msg.isUser)
          put("text", msg.text)
          msg.category?.let { put("category", it.name) }
          msg.attachmentLabel?.let { put("attachmentLabel", it) }
          put("attributionTags", JSONArray(msg.attributionTags))
          put("isMedicalSafetyRequired", msg.isMedicalSafetyRequired)
          put("offerApkHashScan", msg.offerApkHashScan)
          put("citedVaultDocs", JSONArray(msg.citedVaultDocs))
          if (msg.citations.isNotEmpty()) {
            val citArr = JSONArray()
            msg.citations.forEach { c ->
              citArr.put(JSONObject().put("title", c.title).put("url", c.url))
            }
            put("citations", citArr)
          }
          msg.rawPerspectives?.let { p ->
            put(
              "rawPerspectives",
              JSONObject()
                .put("overview", p.overview)
                .put("liveWeb", p.liveWeb)
                .put("deepLogic", p.deepLogic)
                .put("critique", p.critique),
            )
          }
          msg.visualImagePath?.let { put("visualImagePath", it) }
          msg.visualImageCaption?.let { put("visualImageCaption", it) }
          msg.diagramSpec?.let { spec ->
            put("diagramSpec", diagramSpecToJson(spec))
          }
        },
      )
    }
    return JSONObject()
      .put("id", thread.id)
      .put("title", thread.title)
      .put("preview", thread.preview)
      .put("timeAgo", thread.timeAgo)
      .put("messages", msgArr)
  }

  private fun jsonToThread(obj: JSONObject): ConversationThread {
    val msgArr = obj.optJSONArray("messages") ?: JSONArray()
    val messages =
      buildList {
        for (i in 0 until msgArr.length()) {
          val m = msgArr.optJSONObject(i) ?: continue
          val catName = m.optString("category", "")
          val category =
            runCatching {
              if (catName.isNotBlank()) ResponseCategory.valueOf(catName) else null
            }.getOrNull()
          val tagsArr = m.optJSONArray("attributionTags") ?: JSONArray()
          val tags = buildList {
            for (t in 0 until tagsArr.length()) {
              tagsArr.optString(t).takeIf { it.isNotBlank() }?.let { add(it) }
            }
          }
          val vaultArr = m.optJSONArray("citedVaultDocs") ?: JSONArray()
          val vaultDocs = buildList {
            for (v in 0 until vaultArr.length()) {
              vaultArr.optString(v).takeIf { it.isNotBlank() }?.let { add(it) }
            }
          }
          val citArr = m.optJSONArray("citations") ?: JSONArray()
          val citations = buildList {
            for (c in 0 until citArr.length()) {
              val cObj = citArr.optJSONObject(c) ?: continue
              val url = cObj.optString("url").trim()
              if (url.isNotEmpty()) {
                add(SearchCitation(title = cObj.optString("title", url), url = url))
              }
            }
          }
          val pObj = m.optJSONObject("rawPerspectives")
          val perspectives =
            pObj?.let {
              BeastPerspectives(
                overview = it.optString("overview"),
                liveWeb = it.optString("liveWeb"),
                deepLogic = it.optString("deepLogic"),
                critique = it.optString("critique"),
              )
            }
          val visualPath = m.optString("visualImagePath").takeIf { it.isNotBlank() }
          val visualCaption = m.optString("visualImageCaption").takeIf { it.isNotBlank() }
          val diagramSpec = m.optJSONObject("diagramSpec")?.let(::jsonToDiagramSpec)
          add(
            ChatMessage(
              id = m.optString("id"),
              isUser = m.optBoolean("isUser", false),
              text = m.optString("text"),
              category = category,
              attachmentLabel = m.optString("attachmentLabel").takeIf { it.isNotBlank() },
              attributionTags = tags,
              rawPerspectives = perspectives,
              isMedicalSafetyRequired = m.optBoolean("isMedicalSafetyRequired", false),
              offerApkHashScan = m.optBoolean("offerApkHashScan", false),
              citedVaultDocs = vaultDocs,
              citations = citations,
              visualImagePath = visualPath,
              visualImageCaption = visualCaption,
              diagramSpec = diagramSpec,
            ),
          )
        }
      }
    return ConversationThread(
      id = obj.optString("id"),
      title = obj.optString("title"),
      preview = obj.optString("preview"),
      timeAgo = obj.optString("timeAgo", "Recent"),
      messages = messages,
    )
  }

  private fun diagramSpecToJson(spec: VisualDiagramSpec): JSONObject {
    val nodesArr = JSONArray().apply {
      spec.nodes.forEach { n -> put(JSONObject().put("id", n.id).put("label", n.label)) }
    }
    val edgesArr = JSONArray().apply {
      spec.edges.forEach { e ->
        put(JSONObject().put("fromId", e.fromId).put("toId", e.toId).put("label", e.label))
      }
    }
    val pointsArr = JSONArray().apply {
      spec.chartPoints.forEach { pt ->
        put(JSONObject().put("label", pt.label).put("value", pt.value.toDouble()))
      }
    }
    return JSONObject()
      .put("title", spec.title)
      .put("type", spec.type.name)
      .put("nodes", nodesArr)
      .put("edges", edgesArr)
      .put("chartPoints", pointsArr)
      .put("unitLabel", spec.unitLabel)
      .put("mermaidSource", spec.mermaidSource)
  }

  private fun jsonToDiagramSpec(obj: JSONObject): VisualDiagramSpec? {
    val type = runCatching { DiagramType.valueOf(obj.optString("type")) }.getOrNull() ?: return null
    val nodesArr = obj.optJSONArray("nodes") ?: JSONArray()
    val nodes = buildList {
      for (i in 0 until nodesArr.length()) {
        val n = nodesArr.optJSONObject(i) ?: continue
        val id = n.optString("id")
        val label = n.optString("label")
        if (id.isNotBlank() && label.isNotBlank()) add(DiagramNode(id = id, label = label))
      }
    }
    val edgesArr = obj.optJSONArray("edges") ?: JSONArray()
    val edges = buildList {
      for (i in 0 until edgesArr.length()) {
        val e = edgesArr.optJSONObject(i) ?: continue
        val fromId = e.optString("fromId")
        val toId = e.optString("toId")
        if (fromId.isNotBlank() && toId.isNotBlank()) {
          add(DiagramEdge(fromId = fromId, toId = toId, label = e.optString("label")))
        }
      }
    }
    val pointsArr = obj.optJSONArray("chartPoints") ?: JSONArray()
    val points = buildList {
      for (i in 0 until pointsArr.length()) {
        val p = pointsArr.optJSONObject(i) ?: continue
        val label = p.optString("label")
        if (label.isNotBlank()) {
          add(ChartSeriesPoint(label = label, value = p.optDouble("value", 0.0).toFloat()))
        }
      }
    }
    return VisualDiagramSpec(
      title = obj.optString("title", "Diagram"),
      type = type,
      nodes = nodes,
      edges = edges,
      chartPoints = points,
      unitLabel = obj.optString("unitLabel"),
      mermaidSource = obj.optString("mermaidSource"),
    )
  }

  private suspend fun <T> awaitTask(task: Task<T>): T =
    suspendCancellableCoroutine { cont ->
      task.addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
      }.addOnFailureListener { exception ->
        if (cont.isActive) cont.resumeWithException(exception)
      }
    }
}
