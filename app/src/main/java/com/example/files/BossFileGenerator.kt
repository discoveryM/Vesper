package com.example.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class DeliverableFileType(
  val extension: String,
  val mimeType: String,
  val badgeLabel: String,
) {
  PPTX(
    extension = "pptx",
    mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    badgeLabel = "PPTX",
  ),
  XLSX(
    extension = "xlsx",
    mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    badgeLabel = "XLSX",
  ),
  DOCX(
    extension = "docx",
    mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    badgeLabel = "DOCX",
  ),
  PDF(
    extension = "pdf",
    mimeType = "application/pdf",
    badgeLabel = "PDF",
  ),
}

@Immutable
data class GeneratedDeliverable(
  val fileName: String,
  val uri: Uri,
  val type: DeliverableFileType,
  val sizeLabel: String,
  val previewSummary: String,
)

data class BossTaskDetection(
  val type: DeliverableFileType,
  val title: String,
  val sourceText: String,
)

/**
 * Smart Boss Task & Native OOXML Deliverable Generator.
 * Detects PowerPoint/Portfolio (.pptx) or Excel/Spreadsheet (.xlsx) requests from pasted
 * messages or attached screenshots and writes real, valid OOXML files exposed via FileProvider.
 */
object BossFileGenerator {

  fun detectBossTask(
    promptText: String,
    hasImageAttachment: Boolean,
  ): BossTaskDetection? {
    val lower = promptText.lowercase()
    val asksForSpreadsheet =
      lower.contains("excel") ||
        lower.contains(".xlsx") ||
        lower.contains("xlsx") ||
        lower.contains("spreadsheet") ||
        lower.contains("workbook") ||
        lower.contains("budget sheet") ||
        lower.contains("tracker")

    val asksForSlides =
      lower.contains("powerpoint") ||
        lower.contains(".pptx") ||
        lower.contains("pptx") ||
        lower.contains("presentation") ||
        lower.contains("slide deck") ||
        lower.contains("slides") ||
        lower.contains("portfolio") ||
        lower.contains("pitch deck")

    val asksToCreateFile =
      Regex("""^(?:(?:please|can you|could you|would you)\\s+)*(?:create|make|generate|prepare|write|export|save|convert)\\b""")
        .containsMatchIn(lower)

    val asksForPdf =
      asksToCreateFile &&
        (lower.contains("pdf") || lower.contains("as pdf"))

    val asksForWordDocument =
      asksToCreateFile &&
        (lower.contains("docx") || lower.contains("word document") || lower.contains("word file"))

    val screenshotBossCue =
      hasImageAttachment &&
        (lower.contains("boss") ||
          lower.contains("screenshot") ||
          lower.contains("whatsapp") ||
          lower.contains("instagram") ||
          lower.contains("gmail") ||
          lower.contains("create") ||
          lower.contains("make") ||
          lower.contains("generate") ||
          lower.contains("prepare") ||
          lower.contains("handle"))

    return when {
      asksForSpreadsheet ->
        BossTaskDetection(
          type = DeliverableFileType.XLSX,
          title = extractCleanTitle(promptText, "Vesper_Executive_Tracker"),
          sourceText = promptText,
        )
      asksForSlides || screenshotBossCue ->
        BossTaskDetection(
          type = DeliverableFileType.PPTX,
          title = extractCleanTitle(promptText, "Vesper_Executive_Deck"),
          sourceText = promptText,
        )
      asksForPdf ->
        BossTaskDetection(
          type = DeliverableFileType.PDF,
          title = extractCleanTitle(promptText, "Vesper_Research_Report"),
          sourceText = promptText,
        )
      asksForWordDocument ->
        BossTaskDetection(
          type = DeliverableFileType.DOCX,
          title = extractCleanTitle(promptText, "Vesper_Document"),
          sourceText = promptText,
        )
      else -> null
    }
  }

  suspend fun generateDeliverable(
    context: Context,
    task: BossTaskDetection,
    structuredBody: String?,
  ): GeneratedDeliverable =
    withContext(Dispatchers.IO) {
      val dir = File(context.cacheDir, "vesper_captures").apply { mkdirs() }
      val fileName = "${task.title}.${task.type.extension}"
      val outFile = File(dir, fileName)

      val previewSummary =
        when (task.type) {
          DeliverableFileType.PPTX -> {
            val slides = parseSlides(task.title.replace('_', ' '), task.sourceText, structuredBody)
            writeValidPptx(outFile, slides)
            "${slides.size} slides ready • Title, insights & action plan"
          }
          DeliverableFileType.XLSX -> {
            val rows = parseSpreadsheetRows(task.title.replace('_', ' '), task.sourceText, structuredBody)
            writeValidXlsx(outFile, rows)
            "${rows.size - 1} structured data rows + totals ready"
          }
          DeliverableFileType.DOCX -> {
            DocumentExporter.exportResponse(
              context = context,
              title = task.title.replace('_', ' '),
              bodyText = structuredBody?.takeIf { it.isNotBlank() } ?: task.sourceText,
              format = ExportDocFormat.DOCX,
            )
            "Polished Word document ready"
          }
          DeliverableFileType.PDF -> {
            DocumentExporter.exportResponse(
              context = context,
              title = task.title.replace('_', ' '),
              bodyText = structuredBody?.takeIf { it.isNotBlank() } ?: task.sourceText,
              format = ExportDocFormat.PDF,
            )
            "Formatted PDF report ready"
          }
        }

      val uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
      val sizeKb = maxOf(1L, outFile.length() / 1024L)

      GeneratedDeliverable(
        fileName = fileName,
        uri = uri,
        type = task.type,
        sizeLabel = "${sizeKb} KB",
        previewSummary = previewSummary,
      )
    }

  suspend fun generateReceiptWorkbook(
    context: Context,
    rawReceiptText: String,
    attachmentName: String? = null,
    aiStructuredLines: String? = null,
  ): GeneratedDeliverable =
    withContext(Dispatchers.IO) {
      val dir = File(context.cacheDir, "vesper_captures").apply { mkdirs() }
      val slug = extractCleanTitle(rawReceiptText.ifBlank { attachmentName.orEmpty() }, "Vesper_Receipt_Log")
      val fileName = "${slug}_Expenses.xlsx"
      val outFile = File(dir, fileName)
      val rows = parseReceiptRows(rawReceiptText, attachmentName, aiStructuredLines)
      writeValidXlsx(outFile, rows)
      val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
      val sizeKb = maxOf(1L, outFile.length() / 1024L)

      GeneratedDeliverable(
        fileName = fileName,
        uri = uri,
        type = DeliverableFileType.XLSX,
        sizeLabel = "${sizeKb} KB",
        previewSummary = "${rows.size - 1} receipt entries logged in Excel (.xlsx)",
      )
    }

  internal fun parseReceiptRows(
    rawReceiptText: String,
    attachmentName: String? = null,
    aiStructuredLines: String? = null,
  ): List<List<String>> {
    val header = listOf("Date", "Merchant", "Category", "Amount", "Notes")
    val rows = mutableListOf(header)

    val structured =
      aiStructuredLines
        ?.lines()
        ?.map { it.trim() }
        ?.filter { it.contains("|") }
        .orEmpty()

    if (structured.isNotEmpty()) {
      structured.take(25).forEach { line ->
        val cols = line.split("|").map { it.trim() }
        if (cols.size >= 4) {
          rows.add(
            listOf(
              cols[0].ifBlank { "Today" }.take(20),
              cols[1].ifBlank { "Receipt Item" }.take(40),
              cols[2].ifBlank { "Expense" }.take(24),
              cols[3].replace(Regex("[^0-9.]"), "").ifBlank { "0.00" },
              cols.getOrElse(4) { "" }.take(60),
            ),
          )
        }
      }
      if (rows.size > 1) return rows
    }

    val amountRegex = Regex("(?:₹|INR|\\$|USD|EUR|€)?\\s*([0-9]+(?:\\.[0-9]{1,2})?)")
    val lines = rawReceiptText.lines().map { it.trim() }.filter { it.isNotBlank() }
    lines.take(20).forEach { line ->
      val amountMatch = amountRegex.findAll(line).lastOrNull()?.groupValues?.getOrNull(1) ?: "0.00"
      val merchant =
        line
          .replace(amountRegex, "")
          .replace(Regex("[-:]+$"), "")
          .trim()
          .ifBlank { attachmentName ?: "Receipt Entry" }
          .take(40)
      val category =
        when {
          line.contains("uber", true) || line.contains("taxi", true) || line.contains("fuel", true) -> "Travel"
          line.contains("coffee", true) || line.contains("cafe", true) || line.contains("lunch", true) || line.contains("dinner", true) -> "Meals"
          line.contains("office", true) || line.contains("paper", true) || line.contains("software", true) -> "Supplies"
          else -> "General"
        }
      rows.add(
        listOf(
          java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()),
          merchant,
          category,
          amountMatch,
          attachmentName?.let { "Source: $it" } ?: "Logged via Vesper",
        ),
      )
    }

    if (rows.size == 1) {
      rows.add(
        listOf(
          java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()),
          attachmentName?.substringBeforeLast('.')?.take(40) ?: "Receipt Photo",
          "General",
          "0.00",
          "Attach amount details to update total",
        ),
      )
    }
    return rows
  }

  fun openFile(context: Context, deliverable: GeneratedDeliverable): Boolean {
    return runCatching {
      val intent =
        Intent(Intent.ACTION_VIEW).apply {
          setDataAndType(deliverable.uri, deliverable.type.mimeType)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(Intent.createChooser(intent, "Open ${deliverable.fileName}").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      })
      true
    }.getOrDefault(false)
  }

  fun shareViaEmail(context: Context, deliverable: GeneratedDeliverable): Boolean {
    return runCatching {
      val intent =
        Intent(Intent.ACTION_SEND).apply {
          type = deliverable.type.mimeType
          putExtra(Intent.EXTRA_STREAM, deliverable.uri)
          putExtra(Intent.EXTRA_SUBJECT, deliverable.fileName)
          putExtra(
            Intent.EXTRA_TEXT,
            "Hi,\n\nPlease find the attached ${deliverable.fileName} prepared with Vesper.\n",
          )
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(
        Intent.createChooser(intent, "Send ${deliverable.fileName} via Email").apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
      )
      true
    }.getOrDefault(false)
  }

  fun shareViaWhatsApp(context: Context, deliverable: GeneratedDeliverable): Boolean {
    return runCatching {
      val pm = context.packageManager
      val whatsappPkg =
        listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pkg ->
          pm.getLaunchIntentForPackage(pkg) != null
        }

      val intent =
        Intent(Intent.ACTION_SEND).apply {
          type = deliverable.type.mimeType
          putExtra(Intent.EXTRA_STREAM, deliverable.uri)
          putExtra(Intent.EXTRA_TEXT, "Sharing ${deliverable.fileName}")
          if (whatsappPkg != null) setPackage(whatsappPkg)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }

      if (whatsappPkg != null) {
        context.startActivity(intent)
      } else {
        context.startActivity(
          Intent.createChooser(intent, "Share ${deliverable.fileName} via WhatsApp").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          },
        )
      }
      true
    }.getOrDefault(false)
  }

  private fun extractCleanTitle(prompt: String, fallback: String): String {
    val words =
      prompt
        .replace(Regex("[^a-zA-Z0-9 ]"), " ")
        .trim()
        .split(Regex("\\s+"))
        .filter { word ->
          word.length >= 2 &&
            word.lowercase() !in setOf(
              "create", "make", "build", "generate", "prepare", "send", "my", "boss",
              "asked", "for", "a", "an", "the", "on", "whatsapp", "instagram", "gmail",
              "screenshot", "please", "need", "me", "to", "powerpoint", "excel", "sheet",
              "pdf", "docx", "word", "document", "report", "about", "as", "slides", "slide", "deck",
              "presentation", "spreadsheet", "workbook", "tracker",
            )
        }
        .take(4)
    val joined = words.joinToString("_")
    return if (joined.length >= 3) joined.take(36) else fallback
  }

  private data class SlideSpec(val title: String, val bullets: List<String>)

  private fun parseSlides(
    deckTitle: String,
    sourceText: String,
    structuredBody: String?,
  ): List<SlideSpec> {
    val slideHeading = Regex("""(?i)^#{0,3}\s*(?:slide\s*)?(\d{1,2})\s*[:.)—-]\s*(.+)$""")
    val parsedSlides = mutableListOf<SlideSpec>()
    var currentTitle: String? = null
    val currentBullets = mutableListOf<String>()

    fun finishSlide() {
      val title = currentTitle ?: return
      parsedSlides.add(
        SlideSpec(
          title = title.take(64),
          bullets = currentBullets.filter { it.isNotBlank() }.take(5).ifEmpty { listOf("Key points to be confirmed") },
        ),
      )
      currentTitle = null
      currentBullets.clear()
    }

    structuredBody.orEmpty().lines().forEach { rawLine ->
      val line = rawLine.trim()
      val heading = slideHeading.find(line)
      if (heading != null) {
        finishSlide()
        currentTitle = heading.groupValues[2].trim().ifBlank { "Slide ${heading.groupValues[1]}" }
      } else if (currentTitle != null && line.isNotBlank()) {
        val bullet = line
          .replace(Regex("""^[-*•]\s*"""), "")
          .replace(Regex("""^\d+[.)]\s*"""), "")
          .trim()
        if (bullet.isNotBlank() && !bullet.startsWith("|")) {
          currentBullets.add(bullet.take(180))
        }
      }
    }
    finishSlide()

    if (parsedSlides.isNotEmpty()) {
      return listOf(
        SlideSpec(
          deckTitle,
          listOf("Prepared by Vesper", "Request: ${sourceText.take(100)}"),
        ),
      ) + parsedSlides.take(9)
    }

    val rawLines =
      structuredBody
        ?.lines()
        ?.map { it.trim().removePrefix("-").removePrefix("*").trim() }
        ?.filter { it.length >= 6 }
        .orEmpty()

    if (rawLines.size >= 4) {
      return listOf(
        SlideSpec(deckTitle, listOf("Prepared by Vesper Executive Assistant", sourceText.take(120))),
        SlideSpec("Executive Overview", rawLines.take(3)),
        SlideSpec("Key Deliverables & Metrics", rawLines.drop(3).take(3).ifEmpty { rawLines.take(3) }),
        SlideSpec("Recommended Next Steps", rawLines.takeLast(3)),
      )
    }

    return listOf(
      SlideSpec(deckTitle, listOf("Executive Summary & Deliverable", "Request: ${sourceText.take(110)}")),
      SlideSpec("Objectives & Scope", listOf("Align stakeholders on core milestones", "Deliver clear measurable outcomes", "Ensure timeline visibility")),
      SlideSpec("Execution Plan", listOf("Phase 1: Data & asset consolidation", "Phase 2: Review & verification", "Phase 3: Final sign-off & distribution")),
      SlideSpec("Next Steps & Action Items", listOf("Confirm review deadline", "Distribute updated package via Email or WhatsApp")),
    )
  }

  private fun parseSpreadsheetRows(
    sheetTitle: String,
    sourceText: String,
    structuredBody: String?,
  ): List<List<String>> {
    val tableRows =
      structuredBody.orEmpty().lines().mapNotNull { rawLine ->
        if (!rawLine.contains("|")) return@mapNotNull null
        val cells = rawLine.trim().trim('|').split('|').map { it.trim() }
        if (cells.isEmpty() || cells.all { it.matches(Regex(""":?-{3,}:?""")) }) null
        else cells.map { it.take(100) }
      }
    if (tableRows.size >= 2) return tableRows.take(41)

    val header = listOf("Item / Workstream", "Owner", "Status", "Estimate / Value")
    val aiLines =
      structuredBody
        ?.lines()
        ?.map { it.trim().removePrefix("-").removePrefix("*").trim() }
        ?.filter { it.length >= 4 }
        ?.take(5)
        .orEmpty()

    if (aiLines.isNotEmpty()) {
      val rows = mutableListOf(header)
      aiLines.forEachIndexed { idx, line ->
        rows.add(listOf(line.take(64), "Assigned", if (idx == 0) "In Progress" else "Planned", "Estimate ${idx + 1}"))
      }
      return rows
    }

    return listOf(
      header,
      listOf("${sheetTitle} — Primary Deliverable", "Lead", "In Progress", "To estimate"),
      listOf("Stakeholder Review (${sourceText.take(28)})", "Team", "Planned", "To estimate"),
      listOf("Final QA & Handoff", "Vesper", "Ready", "To estimate"),
    )
  }

  private fun writeValidPptx(outFile: File, slides: List<SlideSpec>) {
    ZipOutputStream(FileOutputStream(outFile)).use { zip ->
      fun putEntry(path: String, xml: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(xml.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
      }

      val slideOverrides =
        slides.indices.joinToString("\n") { i ->
          """<Override PartName="/ppt/slides/slide${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>"""
        }

      putEntry(
        "[Content_Types].xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>
  <Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>
  <Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>
  <Override PartName="/ppt/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>
  $slideOverrides
</Types>""",
      )

      putEntry(
        "_rels/.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
</Relationships>""",
      )

      val sldIdLst =
        slides.indices.joinToString("\n") { i ->
          """<p:sldId id="${256 + i}" r:id="rId${i + 2}"/>"""
        }

      putEntry(
        "ppt/presentation.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst>
  <p:sldIdLst>$sldIdLst</p:sldIdLst>
  <p:sldSz cx="12192000" cy="6858000" type="screen16x9"/>
  <p:notesSz cx="6858000" cy="9144000"/>
</p:presentation>""",
      )

      val presRels =
        slides.indices.joinToString("\n") { i ->
          """<Relationship Id="rId${i + 2}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide${i + 1}.xml"/>"""
        }

      putEntry(
        "ppt/_rels/presentation.xml.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>
  $presRels
</Relationships>""",
      )

      putEntry(
        "ppt/slideMasters/slideMaster1.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
  <p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>
  <p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>
</p:sldMaster>""",
      )

      putEntry(
        "ppt/slideMasters/_rels/slideMaster1.xml.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="../theme/theme1.xml"/>
</Relationships>""",
      )

      putEntry(
        "ppt/slideLayouts/slideLayout1.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank">
  <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
</p:sldLayout>""",
      )

      putEntry(
        "ppt/slideLayouts/_rels/slideLayout1.xml.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>
</Relationships>""",
      )

      putEntry(
        "ppt/theme/theme1.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="VesperTheme">
  <a:themeElements>
    <a:clrScheme name="Vesper">
      <a:dk1><a:srgbClr val="0A0A0C"/></a:dk1>
      <a:lt1><a:srgbClr val="F5F5F7"/></a:lt1>
      <a:dk2><a:srgbClr val="141417"/></a:dk2>
      <a:lt2><a:srgbClr val="E5E5EA"/></a:lt2>
      <a:accent1><a:srgbClr val="A8C7FA"/></a:accent1>
      <a:accent2><a:srgbClr val="8E8E93"/></a:accent2>
      <a:accent3><a:srgbClr val="34D399"/></a:accent3>
      <a:accent4><a:srgbClr val="F5F5F7"/></a:accent4>
      <a:accent5><a:srgbClr val="A8C7FA"/></a:accent5>
      <a:accent6><a:srgbClr val="8E8E93"/></a:accent6>
      <a:hlink><a:srgbClr val="A8C7FA"/></a:hlink>
      <a:folHlink><a:srgbClr val="8E8E93"/></a:folHlink>
    </a:clrScheme>
    <a:fontScheme name="VesperFont">
      <a:majorFont><a:latin typeface="Calibri"/></a:majorFont>
      <a:minorFont><a:latin typeface="Calibri"/></a:minorFont>
    </a:fontScheme>
    <a:fmtScheme name="VesperFmt">
      <a:fillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:fillStyleLst>
      <a:lnStyleLst><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln></a:lnStyleLst>
      <a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst>
      <a:bgFillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:bgFillStyleLst>
    </a:fmtScheme>
  </a:themeElements>
</a:theme>""",
      )

      slides.forEachIndexed { idx, slide ->
        val bulletParas =
          slide.bullets.joinToString("\n") { bullet ->
            """<a:p><a:r><a:rPr lang="en-US" sz="2000"/><a:t>• ${escapeXml(bullet)}</a:t></a:r></a:p>"""
          }

        putEntry(
          "ppt/slides/slide${idx + 1}.xml",
          """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld>
    <p:spTree>
      <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
      <p:grpSpPr/>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="2" name="Title"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
        <p:spPr><a:xfrm><a:off x="685800" y="457200"/><a:ext cx="7772400" cy="1143000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
        <p:txBody><a:bodyPr/><a:lstStyle/><a:p><a:r><a:rPr lang="en-US" sz="3200" b="1"/><a:t>${escapeXml(slide.title)}</a:t></a:r></a:p></p:txBody>
      </p:sp>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="3" name="Content"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
        <p:spPr><a:xfrm><a:off x="685800" y="1828800"/><a:ext cx="7772400" cy="4343400"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
        <p:txBody><a:bodyPr/><a:lstStyle/>$bulletParas</p:txBody>
      </p:sp>
    </p:spTree>
  </p:cSld>
</p:sld>""",
        )

        putEntry(
          "ppt/slides/_rels/slide${idx + 1}.xml.rels",
          """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
</Relationships>""",
        )
      }
    }
  }

  private fun writeValidXlsx(outFile: File, rows: List<List<String>>) {
    ZipOutputStream(FileOutputStream(outFile)).use { zip ->
      fun putEntry(path: String, xml: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(xml.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
      }

      putEntry(
        "[Content_Types].xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>""",
      )

      putEntry(
        "_rels/.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>""",
      )

      putEntry(
        "xl/workbook.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="Vesper_Data" sheetId="1" r:id="rId1"/></sheets>
</workbook>""",
      )

      putEntry(
        "xl/_rels/workbook.xml.rels",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>""",
      )

      putEntry(
        "xl/styles.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="1"><font><sz val="11"/><name val="Calibri"/></font></fonts>
  <fills count="1"><fill><patternFill patternType="none"/></fill></fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/></cellXfs>
</styleSheet>""",
      )

      val sheetRows =
        rows.mapIndexed { rIdx, cols ->
          val rowNum = rIdx + 1
          val cells =
            cols.mapIndexed { cIdx, value ->
              val colLetter = ('A' + cIdx)
              val numeric = value.toDoubleOrNull()
              if (numeric != null && rIdx > 0) {
                """<c r="$colLetter$rowNum"><v>$numeric</v></c>"""
              } else {
                """<c r="$colLetter$rowNum" t="inlineStr"><is><t>${escapeXml(value)}</t></is></c>"""
              }
            }.joinToString("")
          """<row r="$rowNum">$cells</row>"""
        }.joinToString("\n")

      putEntry(
        "xl/worksheets/sheet1.xml",
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>
    $sheetRows
  </sheetData>
</worksheet>""",
      )
    }
  }

  private fun escapeXml(input: String): String =
    input
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
      .replace("'", "&apos;")
}
