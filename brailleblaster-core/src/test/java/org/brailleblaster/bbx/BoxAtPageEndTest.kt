/*
 * Copyright (C) 2026 American Printing House for the Blind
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
package org.brailleblaster.bbx

import nu.xom.Element
import nu.xom.Text
import org.brailleblaster.settings.UTDManager
import org.brailleblaster.utd.BRFWriter
import org.brailleblaster.utils.xml.UTD_NS
import org.testng.Assert.assertEquals
import org.testng.annotations.DataProvider
import org.testng.annotations.Test
import java.io.StringWriter

/** Boxes that end near the foot of a braille page, as a print book's sidebars do. */
class BoxAtPageEndTest {
    private fun para(text: String) = BBX.BLOCK.DEFAULT.create().apply { appendChild(Text(text)) }

    private fun box(style: String, vararg children: Element) = BBX.CONTAINER.BOX.create().apply {
        BBX._ATTRIB_OVERRIDE_STYLE[this] = style
        children.forEach { appendChild(it) }
    }

    private fun heading(text: String) = BBX.BLOCK.STYLE.create("Cell 5 Heading").apply { appendChild(Text(text)) }

    private fun listItem(text: String) = BBX.BLOCK.LIST_ITEM.create().apply { appendChild(Text(text)) }

    private fun list() = BBX.CONTAINER.LIST.create(BBX.ListType.NORMAL).apply {
        BBX.CONTAINER.LIST.ATTRIB_LIST_LEVEL[this] = 0
        (1..30).forEach { appendChild(listItem("$it. Question $it")) }
    }

    private fun paragraphs(count: Int) = (1..count).map { para("Paragraph $it of the body.") }.toTypedArray()

    /** Every BRF line that is a run of [cell], the way a box line is drawn. */
    private fun String.boxLines(cell: Char) = lines().count { line -> line.contains(cell.toString().repeat(20)) }

    // A box placed from line 14 on: its lines meet the foot of the first braille page in every way
    @DataProvider
    fun linesBefore(): Array<Array<Any>> = (14..26).map { arrayOf<Any>(it) }.toTypedArray()

    private fun writeBrf(vararg content: Element): String {
        val doc = BBX.newDocument()
        BBX.getHead(doc).appendChild(Element("isNormalised", UTD_NS).apply { appendChild("true") })
        doc.rootElement.appendChild(BBX.SECTION.ROOT.create().apply {
            appendChild(BBX.SECTION.OTHER.create().apply { content.forEach { appendChild(it) } })
        })
        val utdManager = UTDManager()
        utdManager.loadEngineFromDoc(doc, "bbx")
        val translated = utdManager.engine.translateAndFormatDocument(doc)
        return StringWriter().also { utdManager.engine.toBRF(translated, it, 0, BRFWriter.EMPTY_PAGE_LISTENER) }.toString()
    }

    @Test(dataProvider = "linesBefore")
    fun boxEndingWithAHeadingInAFullBox(lines: Int) {
        val brf = writeBrf(
            *paragraphs(lines),
            box("Full Box", para("Outer sidebar text."), box("Box", heading("Key Equation"), BBX.CONTAINER.IMAGE.create())),
            list(),
        )
        assertEquals(brf.boxLines('7'), 1, "box top lines")
        assertEquals(brf.boxLines('g'), 1, "box bottom lines")
        assertEquals(brf.boxLines('='), 2, "full box lines")
    }

    @Test(dataProvider = "linesBefore")
    fun boxAtThePageEnd(lines: Int) {
        val brf = writeBrf(*paragraphs(lines), box("Box", heading("Key Equation"), para("Sidebar text.")), list())
        assertEquals(brf.boxLines('7'), 1, "box top lines")
        assertEquals(brf.boxLines('g'), 1, "box bottom lines")
    }
}
