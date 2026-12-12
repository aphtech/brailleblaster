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

import nu.xom.Document
import nu.xom.Element
import nu.xom.Node
import nu.xom.Text
import org.brailleblaster.settings.UTDManager
import org.brailleblaster.utd.internal.xml.FastXPath
import org.brailleblaster.utd.properties.UTDElements
import org.brailleblaster.utils.xml.UTD_NS
import org.testng.Assert.assertEquals
import org.testng.annotations.Test

/** Superscripts and subscripts translated to UEB with their level indicators (Rules of UEB 3.24). */
class ScriptLevelTranslationTest {
    private fun sup(text: String) = BBX.SPAN.SUPERSCRIPT.create().apply { appendChild(text) }
    private fun sub(text: String) = BBX.SPAN.SUBSCRIPT.create().apply { appendChild(text) }

    private fun para(vararg content: Any) = BBX.BLOCK.DEFAULT.create().apply {
        content.forEach { appendChild(if (it is String) Text(it) else it as Node) }
    }

    /** The braille of each block of a document holding [blocks], translated with [table] (UEB when null). */
    private fun translate(vararg blocks: Element, table: String? = null): List<String> {
        val doc = BBX.newDocument()
        doc.rootElement.appendChild(BBX.SECTION.ROOT.create().apply {
            appendChild(BBX.SECTION.OTHER.create().apply { blocks.forEach { appendChild(it) } })
        })
        val utdManager = UTDManager()
        utdManager.loadEngineFromDoc(doc, "bbx")
        table?.let { utdManager.engine.brailleSettings.mainTranslationTable = it }
        val translated = utdManager.engine.translateAndFormatDocument(doc)
        return translated.blockBraille()
    }

    private fun Document.blockBraille(): List<String> = FastXPath.descendant(this).filterIsInstance<Element>()
        .filter { BBX.BLOCK.isA(it) }
        .map { block ->
            FastXPath.descendant(block).filterIsInstance<Element>()
                .filter { UTDElements.BRL.isA(it) || (it.namespaceURI == UTD_NS && it.localName == "tablebrl") }
                .joinToString("") { brl -> brl.childNodes().filterIsInstance<Text>().joinToString("") { it.value } }
        }.toList()

    private fun Element.childNodes() = (0 until childCount).map { getChild(it) }

    @Test
    fun subscriptDigit() {
        assertEquals(translate(para("H", sub("2"), "O")), listOf(",h5#b,o"))
    }

    @Test
    fun superscriptNumberGetsItsOwnNumericIndicator() {
        assertEquals(translate(para("10", sup("23"))), listOf("#aj9#bc"))
    }

    @Test
    fun severalItemsAreGrouped() {
        assertEquals(translate(para("K", sub("eq"))), listOf(",k5<eq>"))
        assertEquals(translate(para("Fe", sup("2+"))), listOf(",fe9<#b\"6>"))
    }

    @Test
    fun singleSymbol() {
        assertEquals(translate(para("H", sup("+"))), listOf(",h9\"6"))
    }

    @Test
    fun registeredSignStaysOnTheBaseLine() {
        assertEquals(translate(para("Design", sup("®"))), listOf(",design~r"))
    }

    @Test
    fun indexMapsEveryCell() {
        val doc = BBX.newDocument()
        doc.rootElement.appendChild(BBX.SECTION.ROOT.create().apply { appendChild(para("x", sup("2"))) })
        val utdManager = UTDManager()
        utdManager.loadEngineFromDoc(doc, "bbx")
        val translated = utdManager.engine.translateAndFormatDocument(doc)
        val brl = FastXPath.descendant(translated).filterIsInstance<Element>()
            .first { UTDElements.BRL.isA(it) && (it.parent as Element).let { p -> BBX.SPAN.SUPERSCRIPT.isA(p) } }
        val cells = brl.childNodes().filterIsInstance<Text>().joinToString("") { it.value }
        assertEquals(cells, "9#b")
        assertEquals(brl.getAttributeValue("index").split(' ').size, cells.length)
    }

    @Test
    fun ebaeIsUnchanged() {
        // EBAE writes levels differently: the text is translated as if it were on the base line
        assertEquals(
            translate(para("H", sub("2"), "O"), table = "en-us-g2.ctb"),
            translate(para("H2O"), table = "en-us-g2.ctb"),
        )
    }
}
