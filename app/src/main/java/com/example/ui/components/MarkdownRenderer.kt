package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import kotlinx.coroutines.delay

sealed interface MarkdownBlock {
  data class Paragraph(val text: String) : MarkdownBlock

  data class Heading(val level: Int, val text: String) : MarkdownBlock

  data class CodeBlock(val language: String, val code: String) : MarkdownBlock

  data class BulletItem(val marker: String, val text: String) : MarkdownBlock

  data class Quote(val text: String) : MarkdownBlock
}

internal fun parseMarkdownBlocks(input: String): List<MarkdownBlock> {
  if (input.isEmpty()) return emptyList()

  val lines = input.replace("\r\n", "\n").split('\n')
  val blocks = ArrayList<MarkdownBlock>()
  val paragraphBuffer = StringBuilder()
  val codeBuffer = StringBuilder()
  var inCodeBlock = false
  var codeLanguage = ""

  fun flushParagraph() {
    val text = paragraphBuffer.toString().trimEnd()
    if (text.isNotEmpty()) {
      blocks.add(MarkdownBlock.Paragraph(text))
    }
    paragraphBuffer.clear()
  }

  for (line in lines) {
    val trimmedStart = line.trimStart()
    if (trimmedStart.startsWith("```")) {
      if (inCodeBlock) {
        blocks.add(MarkdownBlock.CodeBlock(codeLanguage, codeBuffer.toString().trimEnd('\n')))
        codeBuffer.clear()
        codeLanguage = ""
        inCodeBlock = false
      } else {
        flushParagraph()
        inCodeBlock = true
        codeLanguage = trimmedStart.removePrefix("```").trim()
      }
      continue
    }

    if (inCodeBlock) {
      if (codeBuffer.isNotEmpty()) codeBuffer.append('\n')
      codeBuffer.append(line)
      continue
    }

    val trimmed = line.trim()
    if (trimmed.isEmpty()) {
      flushParagraph()
      continue
    }

    // Headings (#, ##, ###)
    val headingMatch = HEADING_REGEX.matchEntire(trimmedStart)
    if (headingMatch != null) {
      flushParagraph()
      blocks.add(
        MarkdownBlock.Heading(
          level = headingMatch.groupValues[1].length,
          text = headingMatch.groupValues[2].trim(),
        )
      )
      continue
    }

    // Blockquote
    if (trimmedStart.startsWith("> ")) {
      flushParagraph()
      blocks.add(MarkdownBlock.Quote(trimmedStart.removePrefix("> ").trim()))
      continue
    }

    // Unordered list item
    if (trimmedStart.startsWith("- ") || trimmedStart.startsWith("* ")) {
      flushParagraph()
      blocks.add(MarkdownBlock.BulletItem("•", trimmedStart.drop(2).trim()))
      continue
    }

    // Ordered list item (e.g. "1. item")
    val orderedMatch = ORDERED_LIST_REGEX.matchEntire(trimmedStart)
    if (orderedMatch != null) {
      flushParagraph()
      blocks.add(
        MarkdownBlock.BulletItem(
          marker = "${orderedMatch.groupValues[1]}.",
          text = orderedMatch.groupValues[2].trim(),
        )
      )
      continue
    }

    if (paragraphBuffer.isNotEmpty()) paragraphBuffer.append('\n')
    paragraphBuffer.append(line)
  }

  if (inCodeBlock) {
    // Support unclosed code block gracefully while streaming
    blocks.add(MarkdownBlock.CodeBlock(codeLanguage, codeBuffer.toString().trimEnd('\n')))
  } else {
    flushParagraph()
  }

  return blocks
}

private val HEADING_REGEX = Regex("^(#{1,4})\\s+(.+)$")
private val ORDERED_LIST_REGEX = Regex("^(\\d+)\\.\\s+(.+)$")

@Composable
fun MarkdownText(
  markdown: String,
  modifier: Modifier = Modifier,
) {
  val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
  val codeBg = MaterialTheme.colorScheme.surfaceContainer

  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    blocks.forEach { block ->
      when (block) {
        is MarkdownBlock.Paragraph -> {
          SelectionContainer {
            Text(
              text = rememberInlineMarkdown(block.text, codeBg),
              style = MaterialTheme.typography.bodyLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
        is MarkdownBlock.Heading -> {
          val textStyle =
            when (block.level) {
              1 -> MaterialTheme.typography.titleLarge
              2 -> MaterialTheme.typography.titleMedium
              else -> MaterialTheme.typography.titleSmall
            }
          SelectionContainer {
            Text(
              text = rememberInlineMarkdown(block.text, codeBg),
              style = textStyle,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.padding(top = 4.dp),
            )
          }
        }
        is MarkdownBlock.Quote -> {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
          ) {
            Box(
              modifier =
                Modifier.width(3.dp).fillMaxHeight().background(MaterialTheme.colorScheme.primary)
            )
            SelectionContainer {
              Text(
                text = rememberInlineMarkdown(block.text, codeBg),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              )
            }
          }
        }
        is MarkdownBlock.BulletItem -> {
          Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = block.marker,
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.primary,
            )
            SelectionContainer {
              Text(
                text = rememberInlineMarkdown(block.text, codeBg),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
        is MarkdownBlock.CodeBlock -> {
          CodeBlockCard(language = block.language, code = block.code)
        }
      }
    }
  }
}

@Composable
private fun CodeBlockCard(language: String, code: String) {
  val clipboardManager = LocalClipboardManager.current
  var copied by remember { mutableStateOf(false) }

  LaunchedEffect(copied) {
    if (copied) {
      delay(1500)
      copied = false
    }
  }

  Surface(
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = language.ifBlank { "code" },
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        IconButton(
          onClick = {
            clipboardManager.setText(AnnotatedString(code))
            copied = true
          },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("copy_code_button"),
        ) {
          Icon(
            imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
            contentDescription =
              if (copied) stringResource(R.string.copied) else stringResource(R.string.copy_desc),
            tint =
              if (copied) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      val scrollState = rememberScrollState()
      SelectionContainer {
        Text(
          text = code,
          fontFamily = FontFamily.Monospace,
          fontSize = 13.sp,
          lineHeight = 19.sp,
          color = MaterialTheme.colorScheme.onSurface,
          softWrap = false,
          modifier =
            Modifier.fillMaxWidth().horizontalScroll(scrollState).padding(12.dp),
        )
      }
    }
  }
}

@Composable
private fun rememberInlineMarkdown(text: String, inlineCodeBg: Color): AnnotatedString {
  return remember(text, inlineCodeBg) { parseInlineMarkdown(text, inlineCodeBg) }
}

internal fun parseInlineMarkdown(text: String, inlineCodeBg: Color): AnnotatedString {
  return buildAnnotatedString {
    var i = 0
    val len = text.length
    while (i < len) {
      when {
        // Inline code: `...`
        text[i] == '`' -> {
          val end = text.indexOf('`', i + 1)
          if (end > i + 1) {
            pushStyle(
              SpanStyle(
                fontFamily = FontFamily.Monospace,
                background = inlineCodeBg,
                fontSize = 13.sp,
              )
            )
            append(text.substring(i + 1, end))
            pop()
            i = end + 1
          } else {
            append(text[i])
            i++
          }
        }
        // Bold: **...**
        i + 1 < len && text[i] == '*' && text[i + 1] == '*' -> {
          val end = text.indexOf("**", i + 2)
          if (end > i + 2) {
            pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
            append(text.substring(i + 2, end))
            pop()
            i = end + 2
          } else {
            append("**")
            i += 2
          }
        }
        // Strikethrough: ~~...~~
        i + 1 < len && text[i] == '~' && text[i + 1] == '~' -> {
          val end = text.indexOf("~~", i + 2)
          if (end > i + 2) {
            pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
            append(text.substring(i + 2, end))
            pop()
            i = end + 2
          } else {
            append("~~")
            i += 2
          }
        }
        // Italic: *...*
        text[i] == '*' -> {
          val end = text.indexOf('*', i + 1)
          if (end > i + 1) {
            pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
            append(text.substring(i + 1, end))
            pop()
            i = end + 1
          } else {
            append('*')
            i++
          }
        }
        else -> {
          append(text[i])
          i++
        }
      }
    }
  }
}
