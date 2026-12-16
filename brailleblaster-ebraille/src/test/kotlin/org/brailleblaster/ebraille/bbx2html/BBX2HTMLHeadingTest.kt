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
package org.brailleblaster.ebraille.bbx2html

import nu.xom.Attribute
import nu.xom.Element
import org.brailleblaster.bbx.BBX
import org.brailleblaster.utd.properties.UTDElements
import org.brailleblaster.utils.xml.UTD_NS
import org.testng.Assert.assertEquals
import org.testng.annotations.Test

/** Headings imported from a print book, written to an eBraille content document. */
class BBX2HTMLHeadingTest {
    private fun brl(text: String) = Element("utd:brl", UTD_NS).apply { appendChild(text) }

    private fun convert(vararg content: Element): org.jsoup.nodes.Document {
        val doc = BBX.newDocument()
        doc.rootElement.appendChild(BBX.SECTION.ROOT.create().apply { content.forEach { appendChild(it) } })
        return BBX2HTML.convertBbxToHtml(doc, title = "Sample", language = "en-Brai")
    }

    /** A heading as import and formatting leave it: [origElement] from the print book, in braille [style]. */
    private fun heading(origElement: String?, style: String, text: String = "HEADING") = BBX.BLOCK.STYLE.create(style).apply {
        origElement?.let { BBX._ATTRIB_ORIGINAL_ELEMENT[this] = it }
        addAttribute(Attribute(UTDElements.UTD_STYLE_ATTRIB, style))
        appendChild(brl(text))
    }

    private fun level(n: Int, vararg children: Element) = BBX.SECTION.OTHER.create().apply {
        BBX._ATTRIB_ORIGINAL_ELEMENT[this] = "level$n"
        children.forEach { appendChild(it) }
    }

    private fun org.jsoup.nodes.Document.headingTags() = select("h1, h2, h3, h4, h5, h6").map { it.normalName() }

    @Test
    fun printLevelsAboveThreeKeepTheirLevel() {
        val html = convert(
            level(1, heading("h1", "Centered Heading"),
                level(2, heading("h2", "Cell 5 Heading"),
                    level(3, heading("h3", "Cell 7 Heading"),
                        level(4, heading("h4", "Cell 7 Heading"),
                            level(5, heading("h5", "Cell 7 Heading")))))))
        assertEquals(html.headingTags(), listOf("h1", "h2", "h3", "h4", "h5"))
    }

    @Test
    fun levelsBelowSixStayAtSix() {
        assertEquals(convert(heading("h8", "Cell 7 Heading")).headingTags(), listOf("h6"))
    }

    @Test
    fun genericHeadingIsOneBelowItsSection() {
        val html = convert(level(3, heading("h3", "Cell 7 Heading"), heading("hd", "Cell 5 Heading")))
        assertEquals(html.headingTags(), listOf("h3", "h4"))
    }

    @Test
    fun genericHeadingFindsItsSectionThroughContainers() {
        val box = BBX.CONTAINER.BOX.create().apply { appendChild(heading("hd", "Cell 5 Heading")) }
        assertEquals(convert(level(2, box)).headingTags(), listOf("h3"))
    }

    @Test
    fun genericHeadingOutsideAnySectionIsLevelTwo() {
        assertEquals(convert(heading("hd", "Cell 5 Heading")).headingTags(), listOf("h2"))
    }

    @Test
    fun restyledHeadingTakesItsLevelFromItsStyle() {
        assertEquals(convert(heading("h4", "Centered Heading")).headingTags(), listOf("h1"))
    }

    @Test
    fun headingMadeInBrailleBlasterTakesItsLevelFromItsStyle() {
        assertEquals(convert(heading(null, "Cell 7 Heading")).headingTags(), listOf("h3"))
    }
}
