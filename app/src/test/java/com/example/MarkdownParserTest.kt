package com.example

import com.example.ui.components.MarkdownBlock
import com.example.ui.components.parseMarkdownBlocks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

  @Test
  fun `parses headings, paragraphs, bullets, and fenced code blocks`() {
    val md =
      """
      # Title
      Hello **world**

      ```kotlin
      fun main() {
        println("hi")
      }
      ```

      - First item
      1. Numbered item
      > Quote line
      """
        .trimIndent()

    val blocks = parseMarkdownBlocks(md)
    assertEquals(6, blocks.size)
    assertTrue(blocks[0] is MarkdownBlock.Heading)
    assertEquals("Title", (blocks[0] as MarkdownBlock.Heading).text)
    assertTrue(blocks[1] is MarkdownBlock.Paragraph)
    assertTrue(blocks[2] is MarkdownBlock.CodeBlock)
    val code = blocks[2] as MarkdownBlock.CodeBlock
    assertEquals("kotlin", code.language)
    assertTrue(code.code.contains("println(\"hi\")"))
    assertTrue(blocks[3] is MarkdownBlock.BulletItem)
    assertTrue(blocks[4] is MarkdownBlock.BulletItem)
    assertTrue(blocks[5] is MarkdownBlock.Quote)
  }

  @Test
  fun `parses unclosed streaming code block safely`() {
    val md = "Here is code:\n```python\nprint(1)"
    val blocks = parseMarkdownBlocks(md)
    assertEquals(2, blocks.size)
    val code = blocks[1] as MarkdownBlock.CodeBlock
    assertEquals("python", code.language)
    assertEquals("print(1)", code.code)
  }
}
