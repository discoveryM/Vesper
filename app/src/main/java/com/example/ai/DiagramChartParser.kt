package com.example.ai

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

enum class DiagramType(val badgeLabel: String) {
  FLOWCHART("FLOWCHART"),
  MIND_MAP("MIND MAP"),
  SYSTEM_DIAGRAM("SYSTEM DIAGRAM"),
  BAR_CHART("BAR CHART"),
  LINE_CHART("LINE CHART"),
}

@Immutable
data class DiagramNode(
  val id: String,
  val label: String,
)

@Immutable
data class DiagramEdge(
  val fromId: String,
  val toId: String,
  val label: String = "",
)

@Immutable
data class ChartSeriesPoint(
  val label: String,
  val value: Float,
)

@Immutable
data class VisualDiagramSpec(
  val title: String,
  val type: DiagramType,
  val nodes: List<DiagramNode> = emptyList(),
  val edges: List<DiagramEdge> = emptyList(),
  val chartPoints: List<ChartSeriesPoint> = emptyList(),
  val unitLabel: String = "",
  val mermaidSource: String = "",
)

/**
 * Interactive Flowcharts, Mind Maps, System Diagrams & Data Charts Parser:
 * Instructs AI models to emit structured [DIAGRAM_SPEC] JSON (with Mermaid arrow fallback)
 * so Vesper renders crisp dark-themed visual diagrams natively inside chat bubbles.
 */
object DiagramChartParser {

  private val DIAGRAM_BLOCK_REGEX =
    Regex("\\[DIAGRAM_SPEC\\]\\s*([\\s\\S]*?)\\s*\\[/DIAGRAM_SPEC\\]", RegexOption.IGNORE_CASE)
  private val MERMAID_BLOCK_REGEX =
    Regex("```mermaid\\s*([\\s\\S]*?)\\s*```", RegexOption.IGNORE_CASE)
  private val ARROW_LINE_REGEX =
    Regex("([A-Za-z0-9_]+)(?:\\[([^\\]]+)\\]|\\(([^)]+)\\))?\\s*-+>?\\s*(?:\\|([^|]+)\\|\\s*)?([A-Za-z0-9_]+)(?:\\[([^\\]]+)\\]|\\(([^)]+)\\))?")

  fun isDiagramOrChartRequest(promptText: String): Boolean {
    val lower = promptText.lowercase()
    return lower.contains("flowchart") ||
      lower.contains("flow chart") ||
      lower.contains("make a diagram") ||
      lower.contains("create a diagram") ||
      lower.contains("generate a diagram") ||
      lower.contains("draw diagram") ||
      lower.contains("diagram of") ||
      lower.contains("diagram showing") ||
      lower.contains("mind map") ||
      lower.contains("mindmap") ||
      lower.contains("system diagram") ||
      lower.contains("architecture diagram") ||
      lower.contains("sequence diagram") ||
      lower.contains("mermaid") ||
      lower.contains("bar chart") ||
      lower.contains("line chart") ||
      lower.contains("data chart") ||
      lower.contains("draw a chart") ||
      lower.contains("draw a diagram") ||
      lower.contains("visualize") ||
      lower.contains("plot ")
  }

  fun buildDiagramPrompt(userPrompt: String): String {
    val lower = userPrompt.lowercase()
    val suggestedType =
      when {
        lower.contains("bar chart") -> "BAR_CHART"
        lower.contains("line chart") || lower.contains("trend") || lower.contains("plot") -> "LINE_CHART"
        lower.contains("mind map") || lower.contains("mindmap") -> "MIND_MAP"
        lower.contains("system") || lower.contains("architecture") -> "SYSTEM_DIAGRAM"
        else -> "FLOWCHART"
      }

    return buildString {
      appendLine(userPrompt.trim())
      appendLine()
      appendLine("Include a concise plain-text explanation AND append exactly one [DIAGRAM_SPEC]...[/DIAGRAM_SPEC] JSON block at the end.")
      appendLine("JSON schema:")
      appendLine(
        """{"title":"Short Title","type":"$suggestedType","nodes":[{"id":"n1","label":"Step 1"}],"edges":[{"from":"n1","to":"n2","label":""}],"points":[{"label":"Jan","value":42.0}],"unit":""}""",
      )
      appendLine("Rules:")
      appendLine("- For FLOWCHART, MIND_MAP, or SYSTEM_DIAGRAM: populate 4 to 7 concise nodes and edges.")
      appendLine("- For BAR_CHART or LINE_CHART: populate 4 to 8 numeric points and optional unit.")
      appendLine("- Keep node and point labels short (max 24 chars), plain text only, zero emojis.")
    }.trim()
  }

  fun parseFromResponse(
    rawResponse: String,
    fallbackTitle: String,
  ): Pair<String, VisualDiagramSpec?> {
    val match = DIAGRAM_BLOCK_REGEX.find(rawResponse)
    if (match != null) {
      val jsonRaw =
        match.groupValues[1]
          .trim()
          .removePrefix("```json")
          .removePrefix("```")
          .removeSuffix("```")
          .trim()
      val visibleText =
        rawResponse.replace(match.value, "").trim()
          .ifBlank { "Generated interactive visual diagram below." }

      val parsed = parseJsonSpec(jsonRaw, fallbackTitle)
      if (parsed != null) return visibleText to parsed
    }

    val mermaidMatch = MERMAID_BLOCK_REGEX.find(rawResponse)
    if (mermaidMatch != null) {
      val mermaidCode = mermaidMatch.groupValues[1].trim()
      val parsed = parseMermaidFallback(mermaidCode, fallbackTitle)
      if (parsed != null) {
        val visibleText =
          rawResponse.replace(mermaidMatch.value, "").trim()
            .ifBlank { "Generated visual diagram below." }
        return visibleText to parsed
      }
    }

    return rawResponse.trim() to null
  }

  private fun parseJsonSpec(
    jsonRaw: String,
    fallbackTitle: String,
  ): VisualDiagramSpec? {
    return runCatching {
      val obj = JSONObject(jsonRaw)
      val title = obj.optString("title").trim().ifBlank { fallbackTitle }
      val typeStr = obj.optString("type").trim().uppercase()
      val type =
        when (typeStr) {
          "MIND_MAP", "MINDMAP" -> DiagramType.MIND_MAP
          "SYSTEM_DIAGRAM", "ARCHITECTURE" -> DiagramType.SYSTEM_DIAGRAM
          "BAR_CHART", "BAR" -> DiagramType.BAR_CHART
          "LINE_CHART", "LINE" -> DiagramType.LINE_CHART
          else -> DiagramType.FLOWCHART
        }

      val nodesArray = obj.optJSONArray("nodes") ?: JSONArray()
      val nodes =
        buildList {
          for (i in 0 until nodesArray.length()) {
            val nObj = nodesArray.optJSONObject(i) ?: continue
            val id = nObj.optString("id").trim()
            val label = nObj.optString("label").trim()
            if (id.isNotEmpty() && label.isNotEmpty()) {
              add(DiagramNode(id = id, label = label.take(36)))
            }
          }
        }

      val edgesArray = obj.optJSONArray("edges") ?: JSONArray()
      val edges =
        buildList {
          for (i in 0 until edgesArray.length()) {
            val eObj = edgesArray.optJSONObject(i) ?: continue
            val from = eObj.optString("from").trim()
            val to = eObj.optString("to").trim()
            val label = eObj.optString("label").trim()
            if (from.isNotEmpty() && to.isNotEmpty()) {
              add(DiagramEdge(fromId = from, toId = to, label = label.take(18)))
            }
          }
        }

      val pointsArray = obj.optJSONArray("points") ?: JSONArray()
      val points =
        buildList {
          for (i in 0 until pointsArray.length()) {
            val pObj = pointsArray.optJSONObject(i) ?: continue
            val label = pObj.optString("label").trim()
            val value = pObj.optDouble("value", Double.NaN)
            if (label.isNotEmpty() && !value.isNaN()) {
              add(ChartSeriesPoint(label = label.take(18), value = value.toFloat()))
            }
          }
        }

      if (nodes.isEmpty() && points.isEmpty()) return@runCatching null

      val mermaidSummary =
        if (nodes.isNotEmpty()) {
          val labelById = nodes.associate { it.id to it.label }
          edges.joinToString("\n") { e ->
            "${labelById[e.fromId] ?: e.fromId} --> ${labelById[e.toId] ?: e.toId}"
          }
        } else {
          points.joinToString("\n") { "${it.label}: ${it.value}" }
        }

      VisualDiagramSpec(
        title = title,
        type = type,
        nodes = nodes,
        edges = edges,
        chartPoints = points,
        unitLabel = obj.optString("unit").trim(),
        mermaidSource = mermaidSummary,
      )
    }.getOrNull()
  }

  private fun parseMermaidFallback(
    mermaidCode: String,
    fallbackTitle: String,
  ): VisualDiagramSpec? {
    val nodeMap = linkedMapOf<String, DiagramNode>()
    val edges = mutableListOf<DiagramEdge>()

    mermaidCode.lines().forEach { line ->
      val m = ARROW_LINE_REGEX.find(line) ?: return@forEach
      val fromId = m.groupValues[1]
      val fromLabel = m.groupValues[2].ifBlank { m.groupValues[3] }.ifBlank { fromId }
      val edgeLabel = m.groupValues[4].trim()
      val toId = m.groupValues[5]
      val toLabel = m.groupValues[6].ifBlank { m.groupValues[7] }.ifBlank { toId }

      nodeMap.putIfAbsent(fromId, DiagramNode(fromId, fromLabel.take(36)))
      nodeMap.putIfAbsent(toId, DiagramNode(toId, toLabel.take(36)))
      edges.add(DiagramEdge(fromId, toId, edgeLabel.take(18)))
    }

    if (nodeMap.isEmpty()) return null
    val type =
      if (mermaidCode.contains("mindmap", ignoreCase = true)) DiagramType.MIND_MAP
      else DiagramType.FLOWCHART

    return VisualDiagramSpec(
      title = fallbackTitle,
      type = type,
      nodes = nodeMap.values.toList(),
      edges = edges,
      mermaidSource = mermaidCode,
    )
  }
}
