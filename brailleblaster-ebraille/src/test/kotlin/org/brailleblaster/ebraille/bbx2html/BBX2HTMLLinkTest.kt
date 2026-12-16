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
import org.brailleblaster.ebraille.asciiToEbraille
import org.brailleblaster.utils.xml.UTD_NS
import org.testng.Assert.assertEquals
import org.testng.Assert.assertNull
import org.testng.Assert.assertTrue
import org.testng.annotations.Test

/** Links and the ids they point at, as the NIMAS import keeps them, written to an eBraille content document. */
class BBX2HTMLLinkTest {
    private fun brl(text: String) = Element("utd:brl", UTD_NS).apply { appendChild(text) }

    private fun convert(vararg content: Element): org.jsoup.nodes.Document {
        val doc = BBX.newDocument()
        doc.rootElement.appendChild(BBX.SECTION.ROOT.create().apply { content.forEach { appendChild(it) } })
        return BBX2HTML.convertBbxToHtml(doc, title = "Sample", language = "en-Brai")
    }

    private fun Element.id(id: String) = apply { addAttribute(Attribute("id", id)) }

    private fun block(vararg children: nu.xom.Node) = BBX.BLOCK.DEFAULT.create().apply { children.forEach { appendChild(it) } }

    /** An `a` from the print book, which import keeps as a span with its attributes. */
    private fun sourceLink(href: String?, text: String) = BBX.SPAN.OTHER.create().apply {
        BBX._ATTRIB_ORIGINAL_ELEMENT[this] = "a"
        href?.let { addAttribute(Attribute("href", it)) }
        appendChild(brl(text))
    }

    private fun page(print: String) = BBX.BLOCK.PAGE_NUM.create().apply {
        appendChild(brl("").apply {
            addAttribute(Attribute("printPage", print))
            addAttribute(Attribute("printPageBrl", "#$print"))
        })
    }

    @Test
    fun indexEntryLinksToItsPage() {
        val html = convert(page("156").id("p156"), block(brl("credits "), sourceLink("#p156", "#afe")))
        val link = html.selectFirst("a")!!
        assertEquals(link.attr("href"), "#p156")
        assertEquals(link.text(), asciiToEbraille("#afe"))
        assertEquals(html.getElementById("p156")!!.attr("role"), "doc-pagebreak")
    }

    @Test
    fun linkToASpanKeepsTheSpansId() {
        val target = BBX.SPAN.OTHER.create().id("solution-1").apply { appendChild(brl("ANSWER")) }
        val html = convert(block(sourceLink("#solution-1", "*")), block(target))
        assertEquals(html.selectFirst("a")!!.attr("href"), "#solution-1")
        assertEquals(html.getElementById("solution-1")!!.text(), asciiToEbraille("ANSWER"))
    }

    @Test
    fun linkToASectionPointsAtItsFirstBlock() {
        val section = BBX.SECTION.OTHER.create().id("appendix-e").apply { appendChild(block(brl("APPENDIX E"))) }
        val html = convert(block(sourceLink("#appendix-e", "SEE")), section)
        assertEquals(html.getElementById("appendix-e")!!.text(), asciiToEbraille("APPENDIX E"))
    }

    @Test
    fun tableFootnoteLinksToItsCell() {
        val marker = BBX.BLOCK.TABLE_CELL.create().apply { appendChild(sourceLink("#fn1", "*")) }
        val note = BBX.BLOCK.TABLE_CELL.create().id("fn1").apply { appendChild(brl("*NOTE")) }
        val table = BBX.CONTAINER.TABLE.create().apply {
            addAttribute(Attribute("format", "simple"))
            appendChild(BBX.CONTAINER.TABLE_ROW.create(BBX.TableRowType.NORMAL).apply { appendChild(marker) })
            appendChild(BBX.CONTAINER.TABLE_ROW.create(BBX.TableRowType.FOOT).apply { appendChild(note) })
        }
        val html = convert(table)
        assertEquals(html.selectFirst("tbody a, thead a")!!.attr("href"), "#fn1")
        assertEquals(html.getElementById("fn1")!!.normalName(), "td")
    }

    @Test
    fun externalLinkKeepsItsUrl() {
        val html = convert(block(sourceLink("http://www.PearsonChem.com", "PEARSONCHEM4COM")))
        assertEquals(html.selectFirst("a")!!.attr("href"), "http://www.PearsonChem.com")
    }

    @Test
    fun linkToAMissingIdIsText() {
        val html = convert(block(brl("see "), sourceLink("#nowhere", "THERE")))
        assertNull(html.selectFirst("a"))
        assertEquals(html.selectFirst("p")!!.text(), asciiToEbraille("see THERE"))
    }

    @Test
    fun anchorWithoutHrefIsNotALink() {
        val html = convert(block(sourceLink(null, "TEXT")))
        assertNull(html.selectFirst("a"))
        assertEquals(html.selectFirst("p")!!.text(), asciiToEbraille("TEXT"))
    }

    @Test
    fun idsNothingLinksToAreLeftOut() {
        val html = convert(page("2").id("p2"), block(BBX.SPAN.OTHER.create().id("x1").apply { appendChild(brl("WORD")) }).id("b1"))
        assertTrue(html.select("[id]").isEmpty(), "No id is written that no link uses")
        assertTrue(html.select("[data-bb-source-id]").isEmpty())
        assertEquals(html.select("p > span").size, 0, "The span made for the id is gone")
    }

    @Test
    fun internalLinkMadeInBrailleBlasterPointsAtItsBookmark() {
        val target = block(brl("TARGET")).apply { BBX.BLOCK.LINKID[this] = "bookmark1" }
        val link = BBX.INLINE.LINK.create().apply {
            addAttribute(BBX.INLINE.LINK.IS_EXTERNAL.newAttribute(false))
            addAttribute(BBX.INLINE.LINK.ATTRIB_HREF.newAttribute("bookmark1"))
            appendChild(brl("GO"))
        }
        val html = convert(block(link), target)
        assertEquals(html.selectFirst("a")!!.attr("href"), "#bookmark1")
        assertEquals(html.getElementById("bookmark1")!!.text(), asciiToEbraille("TARGET"))
    }

    @Test
    fun sidebarKeepsTheIdALinkPointsAt() {
        val box = BBX.CONTAINER.BOX.create().id("sb1").apply { appendChild(block(brl("aside"))) }
        val html = convert(box, block(sourceLink("#sb1", "see")))
        assertEquals(html.selectFirst("div.box")!!.id(), "sb1")
        assertEquals(html.selectFirst("a")!!.attr("href"), "#sb1")
    }
}
