/*
 * Copyright (C) 2025-2026 American Printing House for the Blind
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation, version 3.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package org.brailleblaster.ebraille.bbx2html

import nu.xom.Attribute
import nu.xom.Element
import org.brailleblaster.bbx.BBX
import org.brailleblaster.utils.xml.UTD_NS
import org.testng.Assert.assertEquals
import org.testng.Assert.assertNull
import org.testng.annotations.Test

/** Tables in BBX, as the NIMAS import makes them, written to an eBraille content document. */
class BBX2HTMLTableTest {
    private fun brl(text: String) = Element("utd:brl", UTD_NS).apply { appendChild(text) }

    /** A translated table holds its braille in tablebrl elements. */
    private fun tableBrl(text: String) = Element("utd:tablebrl", UTD_NS).apply { appendChild(text) }

    private fun block(vararg children: nu.xom.Node) = BBX.BLOCK.DEFAULT.create().apply { children.forEach { appendChild(it) } }

    private fun convert(vararg content: Element): org.jsoup.nodes.Document {
        val doc = BBX.newDocument()
        doc.rootElement.appendChild(BBX.SECTION.ROOT.create().apply { content.forEach { appendChild(it) } })
        return BBX2HTML.convertBbxToHtml(doc, title = "Sample", language = "en-Brai")
    }

    /** A cell imported from a print book's [origElement]; null for a cell made in BrailleBlaster. */
    private fun cell(text: String, origElement: String? = "td", vararg attributes: Pair<String, String>) =
        BBX.BLOCK.TABLE_CELL.create().apply {
            origElement?.let { BBX._ATTRIB_ORIGINAL_ELEMENT[this] = it }
            attributes.forEach { (k, v) -> addAttribute(Attribute(k, v)) }
            appendChild(tableBrl(text))
        }

    private fun row(type: BBX.TableRowType, vararg cells: Element) =
        BBX.CONTAINER.TABLE_ROW.create(type).apply { cells.forEach { appendChild(it) } }

    private fun headRow(vararg text: String) = row(BBX.TableRowType.HEAD, *text.map { cell(it, "th") }.toTypedArray())
    private fun bodyRow(vararg text: String) = row(BBX.TableRowType.NORMAL, *text.map { cell(it) }.toTypedArray())

    /** A row of cells made in BrailleBlaster, which don't say whether they are headings. */
    private fun madeRow(vararg text: String) = row(BBX.TableRowType.NORMAL, *text.map { cell(it, null) }.toTypedArray())

    private fun caption(vararg blocks: Element) = BBX.CONTAINER.CAPTION.create().apply { blocks.forEach { appendChild(it) } }

    private fun table(format: String? = null, vararg children: Element) = BBX.CONTAINER.TABLE.create().apply {
        format?.let { addAttribute(Attribute("format", it)) }
        children.forEach { appendChild(it) }
    }

    private fun org.jsoup.nodes.Element.rows(section: String) = select("> $section > tr")
    private fun org.jsoup.nodes.Element.cellTags() = children().map { it.normalName() }

    @Test
    fun captionIsTheTablesFirstChild() {
        val html = convert(table("simple", caption(block(tableBrl(",TABLE #A"))), headRow("A", "B"), bodyRow("C", "D")))
        val table = html.selectFirst("table")!!
        assertEquals(table.child(0).normalName(), "caption")
        assertEquals(table.child(0).text(), "⠠⠞⠁⠃⠇⠑ ⠼⠁")
        assertEquals(html.select("p").size, 0, "The caption is not a paragraph")
    }

    @Test
    fun tableWithoutCaptionHasNone() {
        val html = convert(table("simple", headRow("A", "B"), bodyRow("C", "D")))
        assertNull(html.selectFirst("caption"))
    }

    @Test
    fun captionKeepsItsFormatting() {
        val italic = BBX.INLINE.EMPHASIS.create(java.util.EnumSet.of(org.brailleblaster.utd.properties.EmphasisType.ITALICS)).apply {
            appendChild(tableBrl("SALT"))
        }
        val html = convert(table("simple", caption(block(tableBrl("EFFECT OF "), italic)), headRow("A", "B"), bodyRow("C", "D")))
        val caption = html.selectFirst("table > caption")!!
        assertEquals(caption.selectFirst("> em")!!.text(), "⠎⠁⠇⠞")
        assertEquals(caption.text(), "⠑⠋⠋⠑⠉⠞ ⠕⠋ ⠎⠁⠇⠞")
    }

    @Test
    fun captionOfSeveralParagraphsKeepsThem() {
        val html = convert(table("simple", caption(block(tableBrl("A")), block(tableBrl("B"))), headRow("A", "B"), bodyRow("C", "D")))
        assertEquals(html.select("table > caption > p").size, 2)
    }

    @Test
    fun singleHeaderRowGoesInThead() {
        val table = convert(table("simple", headRow("A", "B"), bodyRow("C", "D"), bodyRow("E", "F"))).selectFirst("table")!!
        assertEquals(table.children().map { it.normalName() }, listOf("thead", "tbody"))
        assertEquals(table.rows("thead").single().cellTags(), listOf("th", "th"))
        assertEquals(table.rows("tbody").map { it.cellTags() }, listOf(listOf("td", "td"), listOf("td", "td")))
    }

    @Test
    fun multipleHeaderRowsStayTogether() {
        val table = convert(table("listed", headRow("A", "B"), headRow("C", "D"), bodyRow("E", "F"))).selectFirst("table")!!
        assertEquals(table.rows("thead").size, 2)
        assertEquals(table.rows("thead").flatMap { it.cellTags() }, listOf("th", "th", "th", "th"))
        assertEquals(table.rows("tbody").single().cellTags(), listOf("td", "td"), "Header rows take the place of the listed table's first row")
    }

    @Test
    fun headerBodyAndFooterSections() {
        val table = convert(
            table(
                "simple",
                headRow("A", "B"),
                row(BBX.TableRowType.FOOT, cell("Y"), cell("Z")),
                bodyRow("C", "D"),
            )
        ).selectFirst("table")!!
        assertEquals(table.children().map { it.normalName() }, listOf("thead", "tbody", "tfoot"))
        assertEquals(table.rows("tfoot").single().text(), "⠽ ⠵")
        assertEquals(table.rows("tbody").single().text(), "⠉ ⠙")
    }

    @Test
    fun withoutHeaderRowsSimpleTableHeadsItsFirstRow() {
        val table = convert(table("simple", madeRow("A", "B"), madeRow("C", "D"))).selectFirst("table")!!
        assertNull(table.selectFirst("thead"))
        assertEquals(table.rows("tbody").map { it.cellTags() }, listOf(listOf("th", "th"), listOf("td", "td")))
    }

    @Test
    fun withoutHeaderRowsListedTableHeadsItsFirstRow() {
        val table = convert(table("listed", madeRow("A", "B"), madeRow("C", "D"))).selectFirst("table")!!
        assertEquals(table.rows("tbody").map { it.cellTags() }, listOf(listOf("th", "th"), listOf("td", "td")))
    }

    @Test
    fun withoutHeaderRowsColumnHeadingsCanBeOff() {
        val table = convert(
            table("simple", madeRow("A", "B"), madeRow("C", "D")).apply { addAttribute(Attribute("columnHeading", "false")) }
        ).selectFirst("table")!!
        assertEquals(table.select("th").size, 0)
    }

    /** The print book had only td cells: the braille format doesn't make headings of them. */
    @Test
    fun importedTableWithoutHeadingsGetsNone() {
        listOf("simple", "listed").forEach { format ->
            val table = convert(table(format, bodyRow("A", "B"), bodyRow("C", "D"))).selectFirst("table")!!
            assertEquals(table.select("th").size, 0, format)
            assertEquals(table.select("td").size, 4, format)
        }
    }

    @Test
    fun withoutHeaderRowsOrFormatEveryCellIsData() {
        val table = convert(table(null, madeRow("A", "B"), madeRow("C", "D"))).selectFirst("table")!!
        assertNull(table.selectFirst("thead"))
        assertEquals(table.select("td").size, 4)
        assertEquals(table.select("th").size, 0)
    }

    @Test
    fun headerCellInABodyRowStaysAHeaderCell() {
        val table = convert(table("simple", headRow("A", "B"), row(BBX.TableRowType.NORMAL, cell("C", "th"), cell("D")))).selectFirst("table")!!
        assertEquals(table.rows("tbody").single().cellTags(), listOf("th", "td"))
    }

    @Test
    fun dataCellInAHeaderRowStaysADataCell() {
        val table = convert(table("simple", row(BBX.TableRowType.HEAD, cell("A", "td"), cell("B", "th")), bodyRow("C", "D"))).selectFirst("table")!!
        assertEquals(table.rows("thead").single().cellTags(), listOf("td", "th"))
    }

    @Test
    fun headerRowMadeInBrailleBlasterHasHeaderCells() {
        val table = convert(table("simple", row(BBX.TableRowType.HEAD, cell("A", null), cell("B", null)), madeRow("C", "D"))).selectFirst("table")!!
        assertEquals(table.rows("thead").single().cellTags(), listOf("th", "th"))
        assertEquals(table.rows("tbody").single().cellTags(), listOf("td", "td"))
    }

    @Test
    fun spansAreKept() {
        val table = convert(
            table(
                "listed",
                row(BBX.TableRowType.HEAD, cell("A", "th", "colspan" to "2")),
                row(BBX.TableRowType.NORMAL, cell("B", "td", "rowspan" to "2"), cell("C")),
                row(BBX.TableRowType.NORMAL, cell("D", "td", "rowspan" to "1", "colspan" to "x")),
            )
        ).selectFirst("table")!!
        assertEquals(table.selectFirst("thead th")!!.attr("colspan"), "2")
        assertEquals(table.rows("tbody")[0].child(0).attr("rowspan"), "2")
        val plain = table.rows("tbody")[1].child(0)
        assertEquals(plain.attributes().size(), 0, "A span of 1 or one that isn't a number is not written")
    }

    @Test
    fun stairstepTranscriberNoteGivesTheHeaderRow() {
        val tn = BBX.CONTAINER.TABLETN.create().apply {
            appendChild(block(brl("NOTE")))
            appendChild(block(brl("A")))
            appendChild(block(brl("B")))
        }
        val table = convert(tn, table("stairstep", bodyRow("C", "D"))).selectFirst("table")!!
        assertEquals(table.rows("thead").single().cellTags(), listOf("th", "th"))
        assertEquals(table.rows("thead").single().text(), "⠁ ⠃")
    }

    @Test
    fun tablesKeepTheirOrderAndPlace() {
        val html = convert(
            block(brl("BEFORE")),
            table("simple", caption(block(tableBrl("#A"))), headRow("A", "B"), bodyRow("C", "D")),
            block(brl("BETWEEN")),
            table("simple", caption(block(tableBrl("#B"))), headRow("A", "B"), bodyRow("C", "D")),
            block(brl("AFTER")),
        )
        assertEquals(
            html.body().children().map { if (it.normalName() == "table") "table " + it.selectFirst("caption")!!.text() else it.text() },
            listOf("⠃⠑⠋⠕⠗⠑", "table ⠼⠁", "⠃⠑⠞⠺⠑⠑⠝", "table ⠼⠃", "⠁⠋⠞⠑⠗")
        )
    }

    @Test
    fun tableCopyIsNotWritten() {
        val copy = table("simple", caption(block(brl("#A"))), headRow("A", "B"), bodyRow("C", "D")).apply {
            addAttribute(Attribute("utd:tableCopy", UTD_NS, "true"))
        }
        val html = convert(table("simple", caption(block(tableBrl("#A"))), headRow("A", "B"), bodyRow("C", "D")), copy)
        assertEquals(html.select("table").size, 1)
        assertEquals(html.select("caption").size, 1)
    }
}
