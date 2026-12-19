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

import nu.xom.Element
import org.brailleblaster.bbx.BBX
import org.brailleblaster.utils.xml.UTD_NS
import org.testng.Assert.assertEquals
import org.testng.Assert.assertFalse
import org.testng.Assert.assertTrue
import org.testng.annotations.Test

class BBX2HTMLImageTest {
    private fun brl(text: String) = Element("utd:brl", UTD_NS).apply { appendChild(text) }

    private fun block(vararg children: nu.xom.Node) = BBX.BLOCK.DEFAULT.create().apply { children.forEach { appendChild(it) } }

    private fun convert(vararg content: Element): org.jsoup.nodes.Document {
        val doc = BBX.newDocument()
        doc.rootElement.appendChild(BBX.SECTION.ROOT.create().apply { content.forEach { appendChild(it) } })
        return BBX2HTML.convertBbxToHtml(doc, title = "Sample", language = "en-Brai")
    }

    private fun image(source: String) = BBX.SPAN.IMAGE.create().apply { BBX.SPAN.IMAGE.ATTRIB_SOURCE.set(this, source) }

    @Test
    fun imagesWithoutDescriptionOrAltTextAreCounted() {
        val described = BBX.CONTAINER.IMAGE.create().apply {
            BBX.SPAN.IMAGE.ATTRIB_SOURCE.set(this, "images/described.png")
            appendChild(block(brl("A")))
        }
        val withAlt = BBX.CONTAINER.IMAGE.create().apply {
            BBX.SPAN.IMAGE.ATTRIB_SOURCE.set(this, "images/alt.png")
            addAttribute(nu.xom.Attribute("alt", "A map"))
        }
        val bare = BBX.CONTAINER.IMAGE.create().apply { BBX.SPAN.IMAGE.ATTRIB_SOURCE.set(this, "images/bare.png") }
        val noSource = BBX.CONTAINER.IMAGE.create()
        val doc = BBX.newDocument().apply {
            rootElement.appendChild(BBX.SECTION.ROOT.create().apply {
                listOf(described, withAlt, bare, noSource, block(image("images/inline.png"))).forEach { appendChild(it) }
            })
        }
        assertEquals(undescribedImages(doc), 2, "the bare group and the inline image")
    }

    @Test
    fun imageGroupBecomesAFigure() {
        val group = BBX.CONTAINER.IMAGE.create().apply {
            BBX.SPAN.IMAGE.ATTRIB_SOURCE.set(this, "images/map.png")
            appendChild(block(brl("A")))
        }
        val figure = convert(group).selectFirst("figure")!!
        val img = figure.selectFirst("img")!!
        assertEquals(img.attr(IMAGE_SOURCE_ATTRIBUTE), "images/map.png")
        assertTrue(img.hasAttr(IMAGE_DESCRIBED_ATTRIBUTE))
        assertEquals(figure.selectFirst("p")!!.text(), "⠁")
    }

    @Test
    fun inlineImageKeepsItsPlaceInTheParagraph() {
        val html = convert(block(brl("A"), image("a.png")))
        val p = html.selectFirst("p")!!
        assertEquals(p.selectFirst("img")!!.attr(IMAGE_SOURCE_ATTRIBUTE), "a.png")
        assertFalse(p.selectFirst("img")!!.hasAttr(IMAGE_DESCRIBED_ATTRIBUTE))
    }

    @Test
    fun imageOutsideABlockKeepsItsDescription() {
        val html = convert(image("a.png").apply { appendChild(brl("B")) })
        assertEquals(html.select("img").size, 1)
        assertEquals(html.selectFirst("p")!!.text(), "⠃")
    }

    @Test
    fun placeholderCarriesItsAltText() {
        val placeholder = BBX.BLOCK.IMAGE_PLACEHOLDER.create().apply {
            addAttribute(BBX.BLOCK.IMAGE_PLACEHOLDER.ATTRIB_IMG_PATH.newAttribute("C:/pictures/cat.png"))
            addAttribute(BBX.BLOCK.IMAGE_PLACEHOLDER.ATTRIB_ALT_TEXT.newAttribute("A cat"))
        }
        val img = convert(placeholder).selectFirst("img")!!
        assertEquals(img.attr(IMAGE_SOURCE_ATTRIBUTE), "C:/pictures/cat.png")
        assertEquals(img.attr(IMAGE_ALT_ATTRIBUTE), "A cat")
    }

    @Test
    fun imageWithoutSourceIsNotWritten() {
        assertEquals(convert(block(brl("A"), BBX.SPAN.IMAGE.create())).select("img").size, 0)
    }

    @Test
    fun headHasTitleAndLanguage() {
        val html = convert(block(brl("A")))
        assertEquals(html.title(), "Sample")
        assertEquals(html.selectFirst("html")!!.attr("lang"), "en-Brai")
        assertEquals(html.selectFirst("html")!!.attr("xml:lang"), "en-Brai")
    }
}
