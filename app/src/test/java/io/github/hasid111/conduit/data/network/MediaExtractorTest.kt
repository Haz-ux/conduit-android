package io.github.hasid111.conduit.data.network

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaExtractorTest {

    @Test
    fun `extracts image, file, and MEDIA references cleanly`() {
        val raw = """
            @image:/tmp/photo1.jpg
            @file:/tmp/report.pdf
            Here is the chart:
            MEDIA:/tmp/chart.png
        """.trimIndent()

        val extracted = MediaExtractor.extract(raw)
        assertEquals("Here is the chart:", extracted.cleanedText)
        assertEquals(listOf("/tmp/photo1.jpg", "/tmp/chart.png"), extracted.imagePaths)
        assertEquals(listOf("/tmp/report.pdf"), extracted.filePaths)
    }

    @Test
    fun `parses server search snippet highlight markers`() {
        val parts = MediaExtractor.parseSearchSnippet("Found >>>Tailscale<<< on port >>>9119<<<.")
        assertEquals(
            listOf(
                SearchSnippetPart("Found ", false),
                SearchSnippetPart("Tailscale", true),
                SearchSnippetPart(" on port ", false),
                SearchSnippetPart("9119", true),
                SearchSnippetPart(".", false),
            ),
            parts,
        )
    }
}
