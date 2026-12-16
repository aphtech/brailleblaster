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
import org.brailleblaster.utd.properties.UTDElements
import org.brailleblaster.utils.xml.UTD_NS

/** Pieces of BBX as they are after translation, for tests of one style at a time. */
internal object BbxSamples {
    fun brl(text: String) = Element("utd:brl", UTD_NS).apply { appendChild(text) }

    fun Element.containing(vararg children: Element) = apply { children.forEach { appendChild(it) } }

    fun Element.with(name: String, value: String) = apply { addAttribute(Attribute(name, value)) }

    /** Gives the element the resolved style name that translation adds. */
    fun Element.resolvedStyle(style: String) = with(UTDElements.UTD_STYLE_ATTRIB, style)

    fun styled(style: String, vararg content: Element) =
        BBX.BLOCK.STYLE.create(style).resolvedStyle(style).containing(*content)

    fun styled(style: String, text: String) = styled(style, brl(text))

    fun body(text: String) = body(brl(text))

    fun body(vararg content: Element) = BBX.BLOCK.DEFAULT.create().resolvedStyle("Body Text").containing(*content)

    /** A page number block, as import leaves one that sat between two other blocks. */
    fun page(print: String) = BBX.BLOCK.PAGE_NUM.create().containing(brl("").with("printPage", print).with("printPageBrl", "#$print"))

    fun convert(vararg content: Element): org.jsoup.nodes.Document {
        val doc = BBX.newDocument()
        doc.rootElement.appendChild(BBX.SECTION.ROOT.create().containing(*content))
        return BBX2HTML.convertBbxToHtml(doc, title = "Sample", language = "en-Brai")
    }

    /** The document body on one line, without the whitespace of pretty printing. */
    fun html(vararg content: Element): String =
        convert(*content).apply { outputSettings().prettyPrint(false) }.body().html().trim()
}
