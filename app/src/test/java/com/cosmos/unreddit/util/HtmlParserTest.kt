package com.cosmos.unreddit.util

import com.cosmos.unreddit.util.HtmlParser.HtmlChunk
import com.cosmos.unreddit.util.HtmlParser.Placeholder
import org.junit.Assert.assertEquals
import org.junit.Test

class HtmlParserTest {

    @Test
    fun `splits adjacent table and code placeholders`() {
        val inputHtml: String = "<table_placeholder/><code_placeholder/>"
        val expectedChunks: List<HtmlChunk> =
            listOf(
                HtmlChunk("", Placeholder.TABLE),
                HtmlChunk("", Placeholder.CODE)
            )

        val actualChunks: List<HtmlChunk> = HtmlParser.splitHtmlByPlaceholders(inputHtml)

        assertEquals(expectedChunks, actualChunks)
    }

    @Test
    fun `splits adjacent code and table placeholders`() {
        val inputHtml: String = "<code_placeholder/><table_placeholder/>"
        val expectedChunks: List<HtmlChunk> =
            listOf(
                HtmlChunk("", Placeholder.CODE),
                HtmlChunk("", Placeholder.TABLE)
            )

        val actualChunks: List<HtmlChunk> = HtmlParser.splitHtmlByPlaceholders(inputHtml)

        assertEquals(expectedChunks, actualChunks)
    }

    @Test
    fun `preserves text around placeholders`() {
        val inputHtml: String = "before<table_placeholder/>after"
        val expectedChunks: List<HtmlChunk> =
            listOf(
                HtmlChunk("before"),
                HtmlChunk("", Placeholder.TABLE),
                HtmlChunk("after")
            )

        val actualChunks: List<HtmlChunk> = HtmlParser.splitHtmlByPlaceholders(inputHtml)

        assertEquals(expectedChunks, actualChunks)
    }

    @Test
    fun `keeps html without placeholders as one text chunk`() {
        val inputHtml: String = "<p>text</p>"
        val expectedChunks: List<HtmlChunk> = listOf(HtmlChunk(inputHtml))

        val actualChunks: List<HtmlChunk> = HtmlParser.splitHtmlByPlaceholders(inputHtml)

        assertEquals(expectedChunks, actualChunks)
    }

    @Test
    fun `keeps empty html as one empty text chunk`() {
        val expectedChunks: List<HtmlChunk> = listOf(HtmlChunk(""))

        val actualChunks: List<HtmlChunk> = HtmlParser.splitHtmlByPlaceholders("")

        assertEquals(expectedChunks, actualChunks)
    }
}
