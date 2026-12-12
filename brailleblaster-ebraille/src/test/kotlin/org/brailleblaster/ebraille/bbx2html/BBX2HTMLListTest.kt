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
import org.brailleblaster.utils.xml.UTD_NS
import org.testng.Assert.assertEquals
import org.testng.annotations.Test

/** Lists in BBX, as the NIMAS import makes them, written to an eBraille content document. */
class BBX2HTMLListTest {
    private fun brl(text: String) = Element("utd:brl", UTD_NS).apply { appendChild(text) }

    private fun convert(vararg content: Element): org.jsoup.nodes.Document {
        val doc = BBX.newDocument()
        doc.rootElement.appendChild(BBX.SECTION.ROOT.create().apply { content.forEach { appendChild(it) } })
        return BBX2HTML.convertBbxToHtml(doc, title = "Sample", language = "en-Brai")
    }

    private fun item(text: String, level: Int = 0) = BBX.BLOCK.LIST_ITEM.create().apply {
        BBX.BLOCK.LIST_ITEM.ATTRIB_ITEM_LEVEL.set(this, level)
        appendChild(brl(text))
    }

    private fun term(text: String) = BBX.SPAN.DEFINITION_TERM.create().apply { appendChild(brl(text)) }

    /** A page number block, as import leaves one that sat between two list items. */
    private fun page(print: String) = BBX.BLOCK.PAGE_NUM.create().apply {
        appendChild(brl("").apply {
            addAttribute(Attribute("printPage", print))
            addAttribute(Attribute("printPageBrl", "#$print"))
        })
    }

    private fun list(vararg children: Element, type: BBX.ListType = BBX.ListType.NORMAL) =
        BBX.CONTAINER.LIST.create(type).apply { children.forEach { appendChild(it) } }

    private fun org.jsoup.nodes.Document.pages() = select("""span[role="doc-pagebreak"]""").map { it.attr("aria-label") }

    @Test
    fun pageBetweenItemsEndsTheItemBefore() {
        val html = convert(list(item("A"), page("23"), item("B")))
        val items = html.select("ul > li")
        assertEquals(items.size, 2)
        assertEquals(items[0].children().last()!!.attr("aria-label"), "23")
        assertEquals(items[1].select("span").size, 0)
        assertEquals(html.pages(), listOf("23"))
    }

    @Test
    fun pageBeforeTheFirstItemComesBeforeTheList() {
        val html = convert(list(page("22"), item("A"), item("B")))
        assertEquals(html.body().children().map { it.normalName() }, listOf("span", "ul"))
        assertEquals(html.pages(), listOf("22"))
    }

    @Test
    fun blockHoldingOnlyAPageIsThePage() {
        val pageBlock = BBX.BLOCK.DEFAULT.create().apply {
            appendChild(BBX.SPAN.PAGE_NUM.create().apply { appendChild(page("713").getChild(0).copy()) })
        }
        val html = convert(list(item("A"), pageBlock, item("B")))
        val first = html.select("ul > li").first()!!
        assertEquals(first.children().last()!!.attr("aria-label"), "713")
        assertEquals(first.select("p").size, 0, "No paragraph only for the page number")
    }

    @Test
    fun imageAfterAnItemJoinsIt() {
        val image = BBX.CONTAINER.IMAGE.create()
        val html = convert(list(item("A"), image, item("B")))
        assertEquals(html.select("ul > li").size, 2)
        assertEquals(html.select("ul > li").first()!!.select("> figure").size, 1)
    }

    @Test
    fun listHeadingIsAParagraphBeforeTheList() {
        val heading = BBX.BLOCK.STYLE.create("Cell 5 Heading").apply {
            BBX._ATTRIB_ORIGINAL_ELEMENT[this] = "hd"
            appendChild(brl(",PR9T COMPON5TS"))
        }
        val html = convert(list(heading, item("A")))
        assertEquals(html.body().children().map { it.normalName() }, listOf("p", "ul"))
        assertEquals(html.select("h1, h2, h3, h4, h5, h6").size, 0)
    }

    @Test
    fun pagesKeepTheirOrder() {
        val html = convert(list(page("1"), page("2"), item("A"), page("3"), page("4"), item("B"), page("5")))
        assertEquals(html.pages(), listOf("1", "2", "3", "4", "5"))
    }

    @Test
    fun pageAfterANestedItemStaysInTheNestedList() {
        val html = convert(list(item("A"), item("A1", level = 1), page("30"), item("B")))
        val nested = html.selectFirst("ul > li > ul > li")!!
        assertEquals(nested.children().last()!!.attr("aria-label"), "30")
        assertEquals(html.pages(), listOf("30"))
    }

    @Test
    fun pageInADefinitionListEndsTheDefinition() {
        val definition = BBX.BLOCK.LIST_ITEM.create().apply {
            appendChild(term("TERM"))
            appendChild(brl(" meaning"))
        }
        val html = convert(list(definition, page("56"), type = BBX.ListType.DEFINITION))
        assertEquals(html.selectFirst("dl > dd")!!.children().last()!!.attr("aria-label"), "56")
        assertEquals(html.pages(), listOf("56"))
    }

    @Test
    fun pageAfterAnEmptyItemIsKept() {
        val html = convert(list(item(""), page("R43")))
        assertEquals(html.pages(), listOf("R43"))
        assertEquals(html.select("ul > li").size, 1)
    }

    @Test
    fun pageInAListWithoutItemsFollowsTheList() {
        val html = convert(list(page("R44")))
        assertEquals(html.pages(), listOf("R44"))
        assertEquals(html.select("ul span").size, 0)
    }
}
