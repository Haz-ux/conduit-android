package io.github.hasid111.conduit.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun `parses headings, code blocks, lists, tasks, quotes, and dividers`() {
        val md = """
            # Release Notes
            Here is a **bold** summary.

            ```kotlin
            val x = 42
            ```

            - [x] Done item
            - [ ] Todo item
            - Bullet item
            1. First step
            > Important callout
            ---
        """.trimIndent()

        val blocks = MarkdownParser.parse(md)
        assertEquals(9, blocks.size)
        assertEquals(MarkdownBlock.Heading(1, "Release Notes"), blocks[0])
        assertEquals(MarkdownBlock.Paragraph("Here is a **bold** summary."), blocks[1])
        assertEquals(MarkdownBlock.CodeBlock("kotlin", "val x = 42"), blocks[2])
        assertEquals(MarkdownBlock.TaskItem(true, "Done item"), blocks[3])
        assertEquals(MarkdownBlock.TaskItem(false, "Todo item"), blocks[4])
        assertEquals(MarkdownBlock.BulletItem("Bullet item"), blocks[5])
        assertEquals(MarkdownBlock.NumberedItem("1.", "First step"), blocks[6])
        assertEquals(MarkdownBlock.BlockQuote("Important callout"), blocks[7])
        assertEquals(MarkdownBlock.Divider, blocks[8])
    }

    @Test
    fun `handles unclosed fenced code block while streaming`() {
        val streaming = "```python\nprint('hello')"
        val blocks = MarkdownParser.parse(streaming)
        assertEquals(1, blocks.size)
        assertTrue(blocks[0] is MarkdownBlock.CodeBlock)
        assertEquals("python", (blocks[0] as MarkdownBlock.CodeBlock).language)
        assertEquals("print('hello')", (blocks[0] as MarkdownBlock.CodeBlock).code)
    }

    @Test
    fun `parses GFM markdown tables cleanly`() {
        val md = """
            | Feature | Status |
            | --- | --- |
            | Tables | Done |
            | Steer | Done |
        """.trimIndent()
        val blocks = MarkdownParser.parse(md)
        assertEquals(1, blocks.size)
        val table = blocks[0] as MarkdownBlock.Table
        assertEquals(listOf("Feature", "Status"), table.headers)
        assertEquals(listOf(listOf("Tables", "Done"), listOf("Steer", "Done")), table.rows)
    }

    @Test
    fun `parses display LaTeX math and interactive preview blocks`() {
        val md = """
            $$
            E = mc^2
            $$

            :::preview
            <h1>Hello Chart</h1>
            :::
        """.trimIndent()
        val blocks = MarkdownParser.parse(md)
        assertEquals(2, blocks.size)
        assertEquals(MarkdownBlock.MathBlock("E = mc^2"), blocks[0])
        assertEquals(MarkdownBlock.HtmlPreview("<h1>Hello Chart</h1>"), blocks[1])
    }
}
