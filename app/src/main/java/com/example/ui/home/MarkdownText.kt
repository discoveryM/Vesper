package com.example.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.VesperExtendedTokens
import com.example.ui.theme.VesperTokens
import com.example.ui.theme.hairlineBorder
import kotlinx.coroutines.delay

private sealed interface MarkdownBlock {
  data class Heading(val level: Int, val text: String) : MarkdownBlock

  data class Paragraph(val text: String) : MarkdownBlock

  data class BulletItem(val text: String, val indentLevel: Int = 0) : MarkdownBlock

  data class OrderedItem(val numberLabel: String, val text: String, val indentLevel: Int = 0) : MarkdownBlock

  data class Blockquote(val text: String) : MarkdownBlock

  data class CodeBlock(val language: String, val code: String) : MarkdownBlock

  data object Divider : MarkdownBlock
}

/**
 * Minimalist editorial Markdown renderer for Vesper Obsidian UI.
 * Strips raw `###` / `**` / `*` tokens into refined typography, structured lists,
 * blockquotes, hairline dividers, clickable links, and copyable code blocks.
 */
@Composable
fun StylishMarkdownText(
  text: String,
  modifier: Modifier = Modifier,
  baseStyle: TextStyle = MaterialTheme.typography.bodyLarge,
  baseColor: Color = VesperTokens.colors.textPrimary,
) {
  val tokens = VesperTokens.colors
  val blocks = remember(text) { parseMarkdownBlocks(text) }

  if (blocks.isEmpty()) {
    return
  }

  Column(
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = modifier.fillMaxWidth(),
  ) {
    blocks.forEachIndexed { index, block ->
      when (block) {
        is MarkdownBlock.Heading -> {
          val topPad = if (index == 0) 0.dp else if (block.level <= 2) 6.dp else 4.dp
          val headingStyle =
            when (block.level) {
              1 ->
                baseStyle.copy(
                  fontSize = 19.sp,
                  lineHeight = 26.sp,
                  fontWeight = FontWeight.SemiBold,
                  letterSpacing = (-0.3).sp,
                )
              2 ->
                baseStyle.copy(
                  fontSize = 17.sp,
                  lineHeight = 24.sp,
                  fontWeight = FontWeight.SemiBold,
                  letterSpacing = (-0.2).sp,
                )
              else ->
                baseStyle.copy(
                  fontSize = 15.5.sp,
                  lineHeight = 22.sp,
                  fontWeight = FontWeight.SemiBold,
                  letterSpacing = (-0.1).sp,
                )
            }
          val headingColor =
            if (block.level >= 3) tokens.accentSilverBlue else baseColor
          Text(
            text = formatInlineMarkdown(block.text, tokens, headingColor),
            style = headingStyle,
            color = headingColor,
            modifier = Modifier.padding(top = topPad),
          )
        }

        is MarkdownBlock.Paragraph -> {
          Text(
            text = formatInlineMarkdown(block.text, tokens, baseColor),
            style = baseStyle,
            color = baseColor,
          )
        }

        is MarkdownBlock.BulletItem -> {
          val startIndent = (block.indentLevel.coerceAtMost(3) * 14 + 4).dp
          Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().padding(start = startIndent),
          ) {
            Box(
              modifier =
                Modifier
                  .padding(top = 9.dp)
                  .size(5.dp)
                  .clip(CircleShape)
                  .background(tokens.accentSilverBlue.copy(alpha = 0.85f)),
            )
            Text(
              text = formatInlineMarkdown(block.text, tokens, baseColor),
              style = baseStyle,
              color = baseColor,
              modifier = Modifier.weight(1f),
            )
          }
        }

        is MarkdownBlock.OrderedItem -> {
          val startIndent = (block.indentLevel.coerceAtMost(3) * 14 + 2).dp
          Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(start = startIndent),
          ) {
            Text(
              text = block.numberLabel,
              style =
                baseStyle.copy(
                  fontFamily = JetBrainsMonoFontFamily,
                  fontSize = 13.sp,
                  fontWeight = FontWeight.Medium,
                ),
              color = tokens.accentSilverBlue,
              modifier = Modifier.padding(top = 2.dp),
            )
            Text(
              text = formatInlineMarkdown(block.text, tokens, baseColor),
              style = baseStyle,
              color = baseColor,
              modifier = Modifier.weight(1f),
            )
          }
        }

        is MarkdownBlock.Blockquote -> {
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(10.dp))
                .background(tokens.elevatedSurface.copy(alpha = 0.72f))
                .padding(horizontal = 12.dp, vertical = 10.dp),
          ) {
            Box(
              modifier =
                Modifier
                  .width(2.5.dp)
                  .fillMaxHeight()
                  .clip(CircleShape)
                  .background(tokens.accentSilverBlue.copy(alpha = 0.7f)),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = formatInlineMarkdown(block.text, tokens, tokens.textSecondary),
              style = baseStyle.copy(fontSize = (baseStyle.fontSize.value - 0.5f).sp),
              color = tokens.textSecondary,
              modifier = Modifier.weight(1f),
            )
          }
        }

        is MarkdownBlock.CodeBlock -> {
          MarkdownCodeCard(language = block.language, code = block.code)
        }

        MarkdownBlock.Divider -> {
          HorizontalDivider(
            color = tokens.hairlineBorder,
            modifier = Modifier.padding(vertical = 4.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun MarkdownCodeCard(
  language: String,
  code: String,
) {
  val tokens = VesperTokens.colors
  val clipboardManager = LocalClipboardManager.current
  var copied by remember { mutableStateOf(false) }

  LaunchedEffect(copied) {
    if (copied) {
      delay(1400L)
      copied = false
    }
  }

  val cardShape = RoundedCornerShape(14.dp)
  Surface(
    color = tokens.elevatedSurface,
    shape = cardShape,
    modifier =
      Modifier
        .fillMaxWidth()
        .hairlineBorder(cardShape, tokens.capsuleBorder),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier =
          Modifier
            .fillMaxWidth()
            .background(tokens.userBubble.copy(alpha = 0.5f))
            .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
      ) {
        Text(
          text = language.ifBlank { "CODE" }.uppercase(),
          style = MaterialTheme.typography.labelSmall,
          color = tokens.accentSilverBlue,
        )
        IconButton(
          onClick = {
            clipboardManager.setText(AnnotatedString(code))
            copied = true
          },
          modifier = Modifier.size(48.dp),
        ) {
          Icon(
            imageVector = if (copied) Icons.Rounded.Check else Icons.Outlined.ContentCopy,
            contentDescription = stringResource(R.string.cd_copy_response),
            tint = if (copied) tokens.statusGreen else tokens.textSecondary,
            modifier = Modifier.size(16.dp),
          )
        }
      }

      HorizontalDivider(color = tokens.hairlineBorder)

      Text(
        text = code,
        style =
          TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.5.sp,
            lineHeight = 19.sp,
            color = tokens.textPrimary,
          ),
        modifier =
          Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
      )
    }
  }
}

private val HEADING_REGEX = Regex("^\\s{0,3}(#{1,6})\\s+(.+?)\\s*#*$")
private val BULLET_REGEX = Regex("^(\\s*)[*\\-•+]\\s+(.+)$")
private val ORDERED_REGEX = Regex("^(\\s*)(\\d+[.)])\\s+(.+)$")
private val DIVIDER_REGEX = Regex("^\\s{0,3}([-*_])(\\s*\\1){2,}\\s*$")

private fun parseMarkdownBlocks(rawText: String): List<MarkdownBlock> {
  if (rawText.isBlank()) return emptyList()
  val lines = rawText.replace("\r\n", "\n").split('\n')
  val blocks = mutableListOf<MarkdownBlock>()
  val paragraphBuffer = mutableListOf<String>()
  val quoteBuffer = mutableListOf<String>()

  fun flushParagraph() {
    if (paragraphBuffer.isNotEmpty()) {
      val joined = paragraphBuffer.joinToString("\n").trim()
      if (joined.isNotEmpty()) {
        blocks.add(MarkdownBlock.Paragraph(joined))
      }
      paragraphBuffer.clear()
    }
  }

  fun flushQuote() {
    if (quoteBuffer.isNotEmpty()) {
      val joined = quoteBuffer.joinToString("\n").trim()
      if (joined.isNotEmpty()) {
        blocks.add(MarkdownBlock.Blockquote(joined))
      }
      quoteBuffer.clear()
    }
  }

  var idx = 0
  while (idx < lines.size) {
    val line = lines[idx]
    val trimmed = line.trim()

    if (trimmed.startsWith("```")) {
      flushParagraph()
      flushQuote()
      val lang = trimmed.removePrefix("```").trim()
      val codeLines = mutableListOf<String>()
      idx += 1
      while (idx < lines.size && !lines[idx].trim().startsWith("```")) {
        codeLines.add(lines[idx])
        idx += 1
      }
      blocks.add(
        MarkdownBlock.CodeBlock(
          language = lang,
          code = codeLines.joinToString("\n").trimEnd(),
        ),
      )
      idx += 1
      continue
    }

    if (trimmed.isEmpty()) {
      flushParagraph()
      flushQuote()
      idx += 1
      continue
    }

    if (DIVIDER_REGEX.matches(line)) {
      flushParagraph()
      flushQuote()
      blocks.add(MarkdownBlock.Divider)
      idx += 1
      continue
    }

    val headingMatch = HEADING_REGEX.matchEntire(line)
    if (headingMatch != null) {
      flushParagraph()
      flushQuote()
      val level = headingMatch.groupValues[1].length
      val content = headingMatch.groupValues[2].trim()
      if (content.isNotEmpty()) {
        blocks.add(MarkdownBlock.Heading(level = level, text = content))
      }
      idx += 1
      continue
    }

    if (trimmed.startsWith(">")) {
      flushParagraph()
      quoteBuffer.add(trimmed.removePrefix(">").trimStart())
      idx += 1
      continue
    } else {
      flushQuote()
    }

    val bulletMatch = BULLET_REGEX.matchEntire(line)
    if (bulletMatch != null) {
      flushParagraph()
      val indent = bulletMatch.groupValues[1].length / 2
      val content = bulletMatch.groupValues[2].trim()
      if (content.isNotEmpty()) {
        blocks.add(MarkdownBlock.BulletItem(text = content, indentLevel = indent))
      }
      idx += 1
      continue
    }

    val orderedMatch = ORDERED_REGEX.matchEntire(line)
    if (orderedMatch != null) {
      flushParagraph()
      val indent = orderedMatch.groupValues[1].length / 2
      val numberLabel = orderedMatch.groupValues[2]
      val content = orderedMatch.groupValues[3].trim()
      if (content.isNotEmpty()) {
        blocks.add(
          MarkdownBlock.OrderedItem(
            numberLabel = numberLabel,
            text = content,
            indentLevel = indent,
          ),
        )
      }
      idx += 1
      continue
    }

    paragraphBuffer.add(trimmed)
    idx += 1
  }

  flushParagraph()
  flushQuote()
  return blocks
}

private val INLINE_TOKEN_REGEX =
  Regex(
    "(\\[([^\\]]+)\\]\\((https?://[^)\\s]+)\\))|" +
      "(`([^`]+)`)|" +
      "(\\*\\*(.+?)\\*\\*|__(.+?)__)|" +
      "(?<!\\w)(\\*([^*\n]+?)\\*|_([^_\n]+?)_)(?!\\w)",
  )

private fun formatInlineMarkdown(
  raw: String,
  tokens: VesperExtendedTokens,
  baseColor: Color,
): AnnotatedString {
  return buildAnnotatedString {
    var cursor = 0
    for (match in INLINE_TOKEN_REGEX.findAll(raw)) {
      if (match.range.first > cursor) {
        append(raw.substring(cursor, match.range.first))
      }
      val linkText = match.groupValues[2]
      val linkUrl = match.groupValues[3]
      val inlineCode = match.groupValues[5]
      val boldText = match.groupValues[7].ifEmpty { match.groupValues[8] }
      val italicText = match.groupValues[10].ifEmpty { match.groupValues[11] }

      when {
        linkText.isNotEmpty() && linkUrl.isNotEmpty() -> {
          val linkStyle =
            TextLinkStyles(
              style =
                SpanStyle(
                  color = tokens.accentSilverBlue,
                  fontWeight = FontWeight.Medium,
                  textDecoration = TextDecoration.Underline,
                ),
            )
          pushLink(LinkAnnotation.Url(url = linkUrl, styles = linkStyle))
          append(linkText)
          pop()
        }

        inlineCode.isNotEmpty() -> {
          pushStyle(
            SpanStyle(
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 13.5.sp,
              color = tokens.accentSilverBlue,
              background = tokens.userBubble,
            ),
          )
          append(" $inlineCode ")
          pop()
        }

        boldText.isNotEmpty() -> {
          pushStyle(
            SpanStyle(
              fontWeight = FontWeight.SemiBold,
              color = baseColor,
            ),
          )
          append(boldText)
          pop()
        }

        italicText.isNotEmpty() -> {
          pushStyle(
            SpanStyle(
              fontStyle = FontStyle.Italic,
              color = baseColor,
            ),
          )
          append(italicText)
          pop()
        }

        else -> append(match.value)
      }
      cursor = match.range.last + 1
    }
    if (cursor < raw.length) {
      append(raw.substring(cursor))
    }
  }
}
