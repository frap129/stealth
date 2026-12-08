package com.cosmos.unreddit.util

import android.view.Gravity
import androidx.core.text.HtmlCompat
import com.cosmos.unreddit.data.model.Block.TableBlock
import com.cosmos.unreddit.data.model.Block.TextBlock
import com.cosmos.unreddit.data.model.HtmlBlock
import com.cosmos.unreddit.data.model.RedditText
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.util.LinkedList

class HtmlParser(private val defaultDispatcher: CoroutineDispatcher) {

    private val TABLE_REGEX = Regex("<table>.*?</table>", RegexOption.DOT_MATCHES_ALL)
    private val CODE_REGEX = Regex("<pre><code>(.*?)</code></pre>", RegexOption.DOT_MATCHES_ALL)

    private val tagHandler = RedditTagHandler()

    suspend fun separateHtmlBlocks(html: String?): RedditText = withContext(defaultDispatcher) {
        val redditText: RedditText = RedditText()

        if (html == null) return@withContext redditText

        val tables: LinkedList<String> = LinkedList()
        val codes: LinkedList<String> = LinkedList()
        val newHtml: String = replacePlaceholders(html, tables, codes)

        for (chunk: HtmlChunk in splitHtmlByPlaceholders(newHtml)) {
            when (chunk.placeholder) {
                null -> redditText.addBlock(getTextBlock(chunk.html), HtmlBlock.BlockType.TEXT)
                Placeholder.TABLE -> {
                    val tableBlock: TableBlock = getTableFromHtmlTable(tables.pop())
                    redditText.addBlock(tableBlock, HtmlBlock.BlockType.TABLE)
                }
                Placeholder.CODE -> {
                    val codeBlock: String = Parser.unescapeEntities(codes.pop(), true)
                    redditText.addBlock(TextBlock(codeBlock), HtmlBlock.BlockType.CODE)
                }
            }
        }

        return@withContext redditText
    }

    private fun replacePlaceholders(
        html: String,
        tables: LinkedList<String>,
        codes: LinkedList<String>
    ): String {
        val withoutTables: String = html.replace(TABLE_REGEX) { match: MatchResult ->
            tables.add(match.groupValues[0])
            TABLE_PLACEHOLDER
        }

        return withoutTables.replace(CODE_REGEX) { match: MatchResult ->
            codes.add(match.groupValues[1])
            CODE_PLACEHOLDER
        }
    }

    private fun getTableFromHtmlTable(html: String): TableBlock {
        val table = TableBlock()

        val doc = Jsoup.parse(html)

        val rows = doc.select("tr")

        for (row in rows) {
            var isHeader = false

            val cols = if (row.select("td").isNotEmpty()) {
                row.select("td")
            } else {
                isHeader = true
                row.select("th")
            }

            val tableRow = TableBlock.Row(isHeader)

            for (col in cols) {
                val alignment = col.attr("align")

                val spannedHtml = fromHtml(col.html())
                val gravity = getGravityFromAlign(alignment)

                tableRow.addColumn(spannedHtml, gravity)
            }

            table.addRow(tableRow)
        }

        return table
    }

    private fun getGravityFromAlign(align: String): Int {
        return when (align) {
            "left" -> Gravity.START
            "right" -> Gravity.END
            "center" -> Gravity.CENTER
            else -> Gravity.START
        }
    }

    private fun getTextBlock(html: String): TextBlock {
        return TextBlock(fromHtml(html))
    }

    private fun fromHtml(html: String): CharSequence {
        val overriddenHtml = tagHandler.overrideTags(html)
        return HtmlCompat.fromHtml(
            overriddenHtml,
            HtmlCompat.FROM_HTML_MODE_LEGACY,
            null,
            tagHandler
        ).removeSuffix("\n\n")
    }

    internal data class HtmlChunk(val html: String, val placeholder: Placeholder? = null)

    internal enum class Placeholder {
        TABLE,
        CODE
    }

    companion object {
        private const val TABLE_PLACEHOLDER = "<table_placeholder/>"
        private const val CODE_PLACEHOLDER = "<code_placeholder/>"

        private val PLACEHOLDER_REGEX: Regex = Regex("<(table|code)_placeholder/>")

        internal fun splitHtmlByPlaceholders(html: String): List<HtmlChunk> {
            val chunks: MutableList<HtmlChunk> = mutableListOf()
            var lastIndex: Int = 0

            for (match: MatchResult in PLACEHOLDER_REGEX.findAll(html)) {
                if (match.range.first > lastIndex) {
                    chunks.add(HtmlChunk(html.substring(lastIndex, match.range.first)))
                }
                chunks.add(HtmlChunk("", getPlaceholder(match.value)))
                lastIndex = match.range.last + 1
            }

            if (chunks.isEmpty() || lastIndex < html.length) {
                chunks.add(HtmlChunk(html.substring(lastIndex)))
            }

            return chunks
        }

        private fun getPlaceholder(placeholder: String): Placeholder =
            if (placeholder == TABLE_PLACEHOLDER) Placeholder.TABLE else Placeholder.CODE
    }
}
