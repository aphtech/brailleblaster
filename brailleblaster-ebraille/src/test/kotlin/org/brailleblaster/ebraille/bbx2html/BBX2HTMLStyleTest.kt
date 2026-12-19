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
import org.testng.Assert.assertFalse
import org.testng.annotations.DataProvider
import org.testng.annotations.Test

/**
 * eBraille 1.0 and its tagging best practices define no class for displayed
 * material, so displayed paragraphs must be exported as plain `<p>`.
 * https://daisy.github.io/ebraille/published/1.0/FINAL-ebraille-20250814/
 * https://daisy.github.io/ebraille/published/best-practices/tagging/#para
 */
class BBX2HTMLStyleTest {
    private fun brl(text: String) = Element("utd:brl", UTD_NS).apply { appendChild(text) }

    /**
     * A style block as the saved BBX has it (utd:overrideStyle), with the
     * resolved style name translation adds (utd-style), which the exporter reads.
     */
    private fun styled(style: String, text: String = "A") = BBX.BLOCK.STYLE.create(style).apply {
        addAttribute(Attribute(UTDElements.UTD_STYLE_ATTRIB, style))
        appendChild(brl(text))
    }

    private fun convert(vararg content: Element): org.jsoup.nodes.Document {
        val doc = BBX.newDocument()
        doc.rootElement.appendChild(BBX.SECTION.ROOT.create().apply { content.forEach { appendChild(it) } })
        return BBX2HTML.convertBbxToHtml(doc, title = "Sample", language = "en-Brai")
    }

    @DataProvider
    fun plainParagraphStyles(): Array<Array<Any>> = arrayOf(
        arrayOf("Body Text"),
        arrayOf("Displayed Body Text"),
        arrayOf("Displayed Blocked Text"),
        arrayOf("Displayed 3-5"),
    )

    @Test(dataProvider = "plainParagraphStyles")
    fun styleIsAPlainParagraph(style: String) {
        val p = convert(styled(style)).selectFirst("body > p")!!
        assertFalse(p.hasAttr("class"), "$style must be a plain <p>, got ${p.outerHtml()}")
        assertEquals(p.text(), "⠁")
    }

    @Test
    fun displayedParagraphsFromTheReportAreAllPlainParagraphs() {
        // The document from mark-report: two paragraphs each of Displayed Body and Displayed Block.
        val ps = convert(
            styled("Displayed Body Text", "A"), styled("Displayed Body Text", "B"),
            styled("Displayed Blocked Text", "C"), styled("Displayed Blocked Text", "D"),
        ).select("body > p")
        assertEquals(ps.map { it.text() }, listOf("⠁", "⠃", "⠉", "⠙"))
        ps.forEach { assertFalse(it.hasAttr("class"), "unexpected class on ${it.outerHtml()}") }
    }
}
