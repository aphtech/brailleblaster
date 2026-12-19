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

import org.brailleblaster.BBIni
import org.brailleblaster.archiver2.ArchiverFactory
import org.brailleblaster.settings.UTDManager
import org.brailleblaster.utils.BBData
import org.brailleblaster.utils.PropertyFileManager
import org.testng.Assert.assertEquals
import org.testng.Assert.assertTrue
import org.testng.annotations.BeforeClass
import org.testng.annotations.Test
import java.nio.file.Files

/**
 * A NIMAS book of tables, imported, translated and formatted as BrailleBlaster does when it opens the
 * book, then written as an eBraille content document.
 */
class NimasTablesToEBrailleTest {
    private lateinit var html: org.jsoup.nodes.Document

    @BeforeClass
    fun convertBook() {
        BBIni.bootDialogsEnabled = false
        BBIni.initialize(
            listOf(), BBData.brailleblasterPath, BBData.userDataPath,
            object : PropertyFileManager(BBData.getBrailleblasterPath("programData", "settings", "user_settings.properties")) {
                // Tests must not change the user's settings
                override fun save() {}
            }
        )
        BBIni.setTestData(Files.createTempFile("bbTest", "recent_documents"))

        val book = Files.createTempFile("nimas-tables", ".xml")
        javaClass.getResourceAsStream("/org/brailleblaster/ebraille/nimas-tables.xml")!!.use { Files.copy(it, book, java.nio.file.StandardCopyOption.REPLACE_EXISTING) }
        val bbx = ArchiverFactory.load(book).bbxDocument
        val utdManager = UTDManager().apply { loadEngineFromDoc(bbx, "bbx") }
        html = BBX2HTML.convertBbxToHtml(utdManager.engine.translateAndFormatDocument(bbx))
    }

    private val tables get() = html.select("table")

    /** A table by the number in its caption: "Table 3" has the braille number #c. */
    private fun captioned(number: Int) = tables.single { it.selectFirst("> caption")?.text()?.contains(brailleNumber(number)) == true }

    private fun brailleNumber(number: Int) = "⠼" + "⠁⠃⠉⠙⠑⠋⠛⠓⠊"[number - 1]

    private fun org.jsoup.nodes.Element.rows(section: String) = select("> $section > tr")

    @Test
    fun everyTableIsWrittenInOrder() {
        assertEquals(tables.size, 8)
        assertEquals(
            tables.map { t -> t.selectFirst("> caption")?.text()?.let { c -> (1..8).single { c.contains(brailleNumber(it)) } } },
            listOf(1, null, 3, 4, 5, 6, 7, 8)
        )
    }

    @Test
    fun tablesKeepTheirPlaceAmongTheText() {
        val blocks = html.body().select("h1, p, table").filter { it.parents().none { p -> p.normalName() == "table" } }
        val kinds = blocks.map { it.normalName() }
        val first = kinds.indexOf("table")
        assertEquals(
            kinds.subList(first - 1, first + 8),
            listOf("p", "table", "p", "table", "table", "table", "table", "table", "table"),
            "Before one, table 1, before two, tables 2 to 7"
        )
        assertEquals(kinds.takeLast(2), listOf("table", "p"), "Table 8 in the list, then the paragraph after the tables")
    }

    @Test
    fun captionsAreTableCaptions() {
        assertEquals(html.select("caption").size, 7)
        assertTrue(html.select("caption").all { it.parent()!!.normalName() == "table" && it.elementSiblingIndex() == 0 })
        val captionTexts = html.select("caption").map { it.text() }.toSet()
        assertTrue(html.select("p").none { it.text() in captionTexts }, "No caption is also written as a paragraph")
    }

    @Test
    fun captionKeepsItsFormatting() {
        val caption = captioned(1).selectFirst("> caption")!!
        assertEquals(caption.select("> em").size, 1)
        assertEquals(caption.select("> strong").size, 1)
    }

    @Test
    fun singleHeaderRow() {
        val table = captioned(1)
        assertEquals(table.rows("thead").size, 1)
        assertEquals(table.rows("thead").single().select("> th").size, 2)
        assertEquals(table.rows("tbody").size, 2)
    }

    @Test
    fun rowHeaderCellsInTheBody() {
        assertEquals(captioned(1).rows("tbody").map { r -> r.children().map { it.normalName() } }, listOf(listOf("th", "td"), listOf("th", "td")))
    }

    @Test
    fun multipleHeaderRowsWithSpans() {
        val table = tables[1]
        val head = table.rows("thead")
        assertEquals(head.size, 2)
        assertEquals(head[0].child(0).attr("rowspan"), "2")
        assertEquals(head[0].child(1).attr("colspan"), "2")
        assertEquals(head[1].select("> th").size, 2)
        assertEquals(table.rows("tbody")[0].child(0).attr("rowspan"), "2")
        assertEquals(table.rows("tbody")[1].children().size, 2)
    }

    @Test
    fun tableWithoutHeaderSection() {
        val table = captioned(3)
        assertTrue(table.select("> thead").isEmpty())
        assertEquals(table.rows("tbody").size, 2)
        assertEquals(table.select("td").size, 4)
        assertEquals(table.select("th").size, 0, "The print book has no headings in this table")
    }

    @Test
    fun headerBodyAndFooter() {
        val table = captioned(4)
        assertEquals(table.children().map { it.normalName() }, listOf("caption", "thead", "tbody", "tfoot"))
        assertEquals(table.rows("tbody").size, 2)
        assertEquals(table.rows("tfoot").size, 1)
    }

    @Test
    fun oneCellTableWithAPicture() {
        val table = captioned(5)
        assertEquals(table.select("td").size, 1)
        assertEquals(table.selectFirst("td img")!!.attr(IMAGE_SOURCE_ATTRIBUTE), "images/table5.jpg")
    }

    @Test
    fun oneRowTable() {
        assertEquals(captioned(6).select("tr").size, 1)
        assertEquals(captioned(6).select("td").size, 3)
        assertEquals(captioned(6).select("th").size, 0)
    }

    @Test
    fun oneColumnTable() {
        val table = captioned(7)
        assertEquals(table.rows("thead").single().children().map { it.normalName() }, listOf("th"))
        assertEquals(table.rows("tbody").size, 2)
    }

    @Test
    fun tableInAList() {
        val table = captioned(8)
        assertEquals(table.rows("thead").size, 1)
        assertEquals(table.rows("tbody").single().select("> td").size, 2)
    }
}
