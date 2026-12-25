package com.example.ui.home

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Schema
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.R
import com.example.ai.DiagramType
import com.example.ai.VisualDiagramSpec
import com.example.security.DigestEntry
import com.example.security.NotificationDigestReport
import com.example.ui.theme.VesperTokens
import com.example.ui.theme.hairlineBorder
import java.io.File
import java.io.FileOutputStream
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Smart Notification Digest ("Catch Me Up") 3-section card:
 * 1. Urgent Messages
 * 2. Bank & OTP Alerts
 * 3. Muted / Promotions
 * Zero decorative emojis.
 */
@Composable
fun NotificationDigestCard(
  report: NotificationDigestReport,
  modifier: Modifier = Modifier,
) {
  val tokens = VesperTokens.colors
  val cardShape = RoundedCornerShape(18.dp)

  Surface(
    color = tokens.elevatedSurface,
    shape = cardShape,
    modifier =
      modifier
        .fillMaxWidth()
        .hairlineBorder(cardShape, tokens.capsuleBorder)
        .testTag("notification_digest_card"),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.fillMaxWidth().padding(16.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = stringResource(R.string.digest_card_title),
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
          color = tokens.textPrimary,
        )
        Text(
          text = "${report.totalAnalyzed} analyzed",
          style = MaterialTheme.typography.labelSmall,
          color = tokens.accentSilverBlue,
        )
      }

      HorizontalDivider(color = tokens.hairlineBorder)

      DigestSectionBlock(
        icon = Icons.Outlined.PriorityHigh,
        title = stringResource(R.string.digest_section_urgent),
        accent = Color(0xFFF59E0B),
        entries = report.urgentMessages,
        emptyText = stringResource(R.string.digest_empty_section),
        testTag = "digest_section_urgent",
      )

      DigestSectionBlock(
        icon = Icons.Outlined.AccountBalance,
        title = stringResource(R.string.digest_section_bank_otp),
        accent = Color(0xFF3B82F6),
        entries = report.bankOtpAlerts,
        emptyText = stringResource(R.string.digest_empty_section),
        testTag = "digest_section_bank",
      )

      DigestSectionBlock(
        icon = Icons.Outlined.NotificationsOff,
        title = stringResource(R.string.digest_section_muted_promo),
        accent = tokens.textSecondary,
        entries = report.mutedPromotions,
        emptyText = stringResource(R.string.digest_empty_section),
        testTag = "digest_section_promo",
      )
    }
  }
}

@Composable
private fun DigestSectionBlock(
  icon: ImageVector,
  title: String,
  accent: Color,
  entries: List<DigestEntry>,
  emptyText: String,
  testTag: String,
) {
  val tokens = VesperTokens.colors
  val blockShape = RoundedCornerShape(14.dp)

  Column(
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(blockShape)
        .background(tokens.canvasBackground.copy(alpha = 0.6f))
        .hairlineBorder(blockShape, accent.copy(alpha = 0.35f))
        .padding(12.dp)
        .testTag(testTag),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accent,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = title,
          style = MaterialTheme.typography.labelLarge,
          color = tokens.textPrimary,
        )
      }
      Text(
        text = entries.size.toString(),
        style = MaterialTheme.typography.labelSmall,
        color = accent,
      )
    }

    if (entries.isEmpty()) {
      Text(
        text = emptyText,
        style = MaterialTheme.typography.bodySmall,
        color = tokens.textMuted,
      )
    } else {
      entries.take(5).forEach { entry ->
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
          Text(
            text = "${entry.sender} • ${entry.source}",
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = entry.summary,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

/**
 * Interactive Flowcharts, Mind Maps, System Diagrams & Data Charts Renderer with 1-tap PNG Download.
 * Zero decorative emojis.
 */
@Composable
fun InteractiveDiagramCard(
  spec: VisualDiagramSpec,
  onPngExported: (Boolean, String?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val tokens = VesperTokens.colors
  val scope = rememberCoroutineScope()
  val cardShape = RoundedCornerShape(18.dp)

  Surface(
    color = tokens.elevatedSurface,
    shape = cardShape,
    modifier =
      modifier
        .fillMaxWidth()
        .hairlineBorder(cardShape, tokens.capsuleBorder)
        .testTag("interactive_diagram_card"),
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.fillMaxWidth().padding(16.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Outlined.Schema,
            contentDescription = null,
            tint = tokens.accentSilverBlue,
            modifier = Modifier.size(18.dp),
          )
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = spec.title,
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              color = tokens.textPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = spec.type.badgeLabel,
              style = MaterialTheme.typography.labelSmall,
              color = tokens.accentSilverBlue,
            )
            Text(
              text = "Preview in chat · export only when needed",
              style = MaterialTheme.typography.labelSmall,
              color = tokens.textMuted,
            )
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
          modifier =
            Modifier
              .minimumInteractiveComponentSize()
              .clip(CircleShape)
              .background(tokens.userBubble)
              .hairlineBorder(CircleShape, tokens.capsuleBorder)
              .clickable(role = Role.Button) {
                scope.launch {
                  val savedName = exportDiagramPngAndShare(context, spec)
                  onPngExported(savedName != null, savedName)
                }
              }
              .padding(horizontal = 12.dp, vertical = 7.dp)
              .testTag("diagram_download_png_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Download,
            contentDescription = null,
            tint = tokens.accentSilverBlue,
            modifier = Modifier.size(15.dp),
          )
          Text(
            text = "Export PNG",
            style = MaterialTheme.typography.labelMedium,
            color = tokens.textPrimary,
          )
        }
      }

      val canvasShape = RoundedCornerShape(14.dp)
      val isChart =
        (spec.type == DiagramType.BAR_CHART || spec.type == DiagramType.LINE_CHART) &&
          spec.chartPoints.isNotEmpty()
      val nodeCount = max(spec.nodes.size, 1)
      val canvasHeightDp =
        if (isChart) 220.dp
        else (nodeCount * 68 + 36).coerceIn(220, 440).dp

      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(canvasHeightDp)
            .clip(canvasShape)
            .background(tokens.canvasBackground)
            .hairlineBorder(canvasShape, tokens.hairlineBorder)
            .padding(8.dp),
      ) {
        if (isChart) {
          ChartCanvas(spec = spec)
        } else {
          NodeFlowCanvas(spec = spec)
        }
      }
    }
  }
}

@Composable
private fun ChartCanvas(spec: VisualDiagramSpec) {
  val tokens = VesperTokens.colors
  val points = spec.chartPoints
  val accent = tokens.accentSilverBlue
  val green = tokens.statusGreen
  val gridColor = tokens.hairlineBorder
  val labelColorArgb = tokens.textSecondary.toArgb()
  val valueColorArgb = tokens.textPrimary.toArgb()

  Canvas(modifier = Modifier.fillMaxWidth().height(204.dp)) {
    if (points.isEmpty()) return@Canvas
    val padLeft = 20f
    val padRight = 20f
    val padTop = 26f
    val padBottom = 38f
    val plotW = (size.width - padLeft - padRight).coerceAtLeast(40f)
    val plotH = (size.height - padTop - padBottom).coerceAtLeast(40f)
    val maxVal = max(points.maxOf { it.value }, 1f)

    // Gridlines
    for (step in 0..3) {
      val y = padTop + plotH * (step / 3f)
      drawLine(
        color = gridColor.copy(alpha = 0.55f),
        start = Offset(padLeft, y),
        end = Offset(padLeft + plotW, y),
        strokeWidth = 1.dp.toPx(),
      )
    }

    val labelPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = labelColorArgb
        textSize = 10.dp.toPx()
        textAlign = Paint.Align.CENTER
      }
    val valPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = valueColorArgb
        textSize = 10.dp.toPx()
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }

    if (spec.type == DiagramType.BAR_CHART) {
      val slotW = plotW / points.size
      val barW = (slotW * 0.54f).coerceAtMost(42.dp.toPx())
      points.forEachIndexed { idx, pt ->
        val ratio = (pt.value / maxVal).coerceIn(0.04f, 1f)
        val barH = plotH * ratio
        val cx = padLeft + slotW * idx + slotW / 2f
        val left = cx - barW / 2f
        val top = padTop + plotH - barH

        drawRoundRect(
          color = if (idx % 2 == 0) accent else green,
          topLeft = Offset(left, top),
          size = Size(barW, barH),
          cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
        )

        val valueStr =
          if (pt.value % 1f == 0f) pt.value.toInt().toString()
          else String.format("%.1f", pt.value)
        drawContext.canvas.nativeCanvas.drawText(
          valueStr,
          cx,
          top - 6.dp.toPx(),
          valPaint,
        )
        drawContext.canvas.nativeCanvas.drawText(
          pt.label.take(10),
          cx,
          size.height - 10.dp.toPx(),
          labelPaint,
        )
      }
    } else {
      val stepX = if (points.size > 1) plotW / (points.size - 1) else 0f
      val coords =
        points.mapIndexed { idx, pt ->
          val ratio = (pt.value / maxVal).coerceIn(0.04f, 1f)
          val x = if (points.size == 1) padLeft + plotW / 2f else padLeft + stepX * idx
          val y = padTop + plotH - plotH * ratio
          Offset(x, y)
        }

      if (coords.size > 1) {
        val linePath =
          Path().apply {
            moveTo(coords.first().x, coords.first().y)
            coords.drop(1).forEach { lineTo(it.x, it.y) }
          }
        drawPath(
          path = linePath,
          color = accent,
          style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
        )
      }

      coords.forEachIndexed { idx, offset ->
        val pt = points[idx]
        drawCircle(color = green, radius = 4.5.dp.toPx(), center = offset)
        val valueStr =
          if (pt.value % 1f == 0f) pt.value.toInt().toString()
          else String.format("%.1f", pt.value)
        drawContext.canvas.nativeCanvas.drawText(
          valueStr,
          offset.x,
          offset.y - 8.dp.toPx(),
          valPaint,
        )
        drawContext.canvas.nativeCanvas.drawText(
          pt.label.take(10),
          offset.x,
          size.height - 10.dp.toPx(),
          labelPaint,
        )
      }
    }
  }
}

@Composable
private fun NodeFlowCanvas(spec: VisualDiagramSpec) {
  val tokens = VesperTokens.colors
  val nodes = spec.nodes
  val nodeBg = tokens.elevatedSurface
  val nodeBorder = tokens.focusedBorder
  val edgeColor = tokens.accentSilverBlue
  val textColorArgb = tokens.textPrimary.toArgb()

  Canvas(modifier = Modifier.fillMaxWidth().height((max(nodes.size, 1) * 68 + 20).coerceIn(204, 424).dp)) {
    if (nodes.isEmpty()) return@Canvas

    val count = nodes.size
    val nodeW = (size.width * 0.62f).coerceIn(140.dp.toPx(), 260.dp.toPx())
    val nodeH = 38.dp.toPx()
    val verticalGap = ((size.height - nodeH * count) / (count + 1)).coerceAtLeast(12.dp.toPx())

    val centers = linkedMapOf<String, Offset>()
    nodes.forEachIndexed { idx, node ->
      val zigOffset =
        if (spec.type == DiagramType.MIND_MAP && idx > 0) {
          if (idx % 2 == 1) -size.width * 0.14f else size.width * 0.14f
        } else {
          0f
        }
      val cx = (size.width / 2f + zigOffset).coerceIn(nodeW / 2f + 8f, size.width - nodeW / 2f - 8f)
      val top = verticalGap + idx * (nodeH + verticalGap)
      centers[node.id] = Offset(cx, top + nodeH / 2f)
    }

    // Edges with arrows
    spec.edges.forEach { edge ->
      val startC = centers[edge.fromId] ?: return@forEach
      val endC = centers[edge.toId] ?: return@forEach
      val startPt = Offset(startC.x, startC.y + nodeH / 2f)
      val endPt = Offset(endC.x, endC.y - nodeH / 2f)

      drawLine(
        color = edgeColor.copy(alpha = 0.8f),
        start = startPt,
        end = endPt,
        strokeWidth = 1.8.dp.toPx(),
        cap = StrokeCap.Round,
      )

      val angle = atan2((endPt.y - startPt.y).toDouble(), (endPt.x - startPt.x).toDouble())
      val arrowLen = 7.dp.toPx()
      val leftWing =
        Offset(
          (endPt.x - arrowLen * cos(angle - 0.45)).toFloat(),
          (endPt.y - arrowLen * sin(angle - 0.45)).toFloat(),
        )
      val rightWing =
        Offset(
          (endPt.x - arrowLen * cos(angle + 0.45)).toFloat(),
          (endPt.y - arrowLen * sin(angle + 0.45)).toFloat(),
        )
      drawLine(edgeColor, endPt, leftWing, strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
      drawLine(edgeColor, endPt, rightWing, strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
    }

    val textPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColorArgb
        textSize = 11.dp.toPx()
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }

    nodes.forEach { node ->
      val c = centers[node.id] ?: return@forEach
      val left = c.x - nodeW / 2f
      val top = c.y - nodeH / 2f
      drawRoundRect(
        color = nodeBg,
        topLeft = Offset(left, top),
        size = Size(nodeW, nodeH),
        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
      )
      drawRoundRect(
        color = nodeBorder,
        topLeft = Offset(left, top),
        size = Size(nodeW, nodeH),
        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
        style = Stroke(width = 1.2.dp.toPx()),
      )
      drawContext.canvas.nativeCanvas.drawText(
        node.label.take(26),
        c.x,
        c.y + 4.dp.toPx(),
        textPaint,
      )
    }
  }
}

private suspend fun exportDiagramPngAndShare(
  context: Context,
  spec: VisualDiagramSpec,
): String? =
  withContext(Dispatchers.IO) {
    runCatching {
      val width = 1080
      val isChart =
        (spec.type == DiagramType.BAR_CHART || spec.type == DiagramType.LINE_CHART) &&
          spec.chartPoints.isNotEmpty()
      val height =
        if (isChart) 720
        else max(720, spec.nodes.size * 150 + 220)

      val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
      val canvas = android.graphics.Canvas(bitmap)
      canvas.drawColor(android.graphics.Color.rgb(12, 13, 18))

      val titlePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = android.graphics.Color.WHITE
          textSize = 40f
          typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
      val subPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = android.graphics.Color.rgb(168, 199, 250)
          textSize = 26f
        }
      canvas.drawText(spec.title.take(40), 56f, 84f, titlePaint)
      canvas.drawText(spec.type.badgeLabel, 56f, 122f, subPaint)

      if (isChart) {
        val points = spec.chartPoints
        val maxVal = max(points.maxOf { it.value }, 1f)
        val plotLeft = 80f
        val plotTop = 180f
        val plotW = width - 160f
        val plotH = height - 290f

        val barPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(168, 199, 250)
          }
        val labelPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.LTGRAY
            textSize = 24f
            textAlign = Paint.Align.CENTER
          }
        val slotW = plotW / points.size
        val barW = minOf(slotW * 0.55f, 90f)
        points.forEachIndexed { idx, pt ->
          val ratio = (pt.value / maxVal).coerceIn(0.05f, 1f)
          val bh = plotH * ratio
          val cx = plotLeft + slotW * idx + slotW / 2f
          val rect = RectF(cx - barW / 2f, plotTop + plotH - bh, cx + barW / 2f, plotTop + plotH)
          canvas.drawRoundRect(rect, 14f, 14f, barPaint)
          canvas.drawText(pt.label.take(10), cx, plotTop + plotH + 40f, labelPaint)
        }
      } else {
        val nodes = spec.nodes
        val nodeW = 540f
        val nodeH = 88f
        val gap = ((height - 190f - nodes.size * nodeH) / max(nodes.size + 1, 1)).coerceAtLeast(32f)
        val centers = linkedMapOf<String, Pair<Float, Float>>()
        nodes.forEachIndexed { idx, node ->
          val top = 170f + gap + idx * (nodeH + gap)
          centers[node.id] = (width / 2f) to (top + nodeH / 2f)
        }

        val linePaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(168, 199, 250)
            strokeWidth = 4f
          }
        spec.edges.forEach { e ->
          val s = centers[e.fromId] ?: return@forEach
          val t = centers[e.toId] ?: return@forEach
          canvas.drawLine(s.first, s.second + nodeH / 2f, t.first, t.second - nodeH / 2f, linePaint)
        }

        val boxPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(22, 24, 32)
          }
        val borderPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(168, 199, 250)
            style = Paint.Style.STROKE
            strokeWidth = 3f
          }
        val textPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 28f
            textAlign = Paint.Align.CENTER
          }
        nodes.forEach { n ->
          val c = centers[n.id] ?: return@forEach
          val rect = RectF(c.first - nodeW / 2f, c.second - nodeH / 2f, c.first + nodeW / 2f, c.second + nodeH / 2f)
          canvas.drawRoundRect(rect, 20f, 20f, boxPaint)
          canvas.drawRoundRect(rect, 20f, 20f, borderPaint)
          canvas.drawText(n.label.take(26), c.first, c.second + 10f, textPaint)
        }
      }

      val dir = File(context.cacheDir, "vesper_captures").apply { mkdirs() }
      val slug =
        spec.title
          .replace(Regex("[^a-zA-Z0-9 ]"), " ")
          .trim()
          .split(Regex("\\s+"))
          .take(3)
          .joinToString("_")
          .ifBlank { "Vesper_Diagram" }
      val fileName = "${slug}.png"
      val outFile = File(dir, fileName)
      FileOutputStream(outFile).use { fos ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
      }
      bitmap.recycle()

      val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
      val shareIntent =
        Intent(Intent.ACTION_SEND).apply {
          type = "image/png"
          putExtra(Intent.EXTRA_STREAM, uri)
          putExtra(Intent.EXTRA_SUBJECT, fileName)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      withContext(Dispatchers.Main) {
        context.startActivity(
          Intent.createChooser(shareIntent, "Save or Share $fileName").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          },
        )
      }
      fileName
    }.getOrNull()
  }
