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
import org.brailleblaster.ebraille.asciiToEbraille
import org.brailleblaster.utd.properties.EmphasisType
import org.brailleblaster.utils.xml.UTD_NS
import org.testng.Assert.assertEquals
import org.testng.Assert.assertNull
import org.testng.annotations.Test

/** Transcriber's notes take the class the eBraille tagging best practices reserve: transcriber-note. */
class BBX2HTMLTranscriberNoteTest {
    private fun brl(text: String) = Element("utd:brl", UTD_NS).apply { appendChild(text) }

    private fun convert(vararg content: Element): org.jsoup.nodes.Document {
        val doc = BBX.newDocument()
        doc.rootElement.appendChild(BBX.SECTION.ROOT.create().apply { content.forEach { appendChild(it) } })
        return BBX2HTML.convertBbxToHtml(doc, title = "Sample", language = "en-Brai")
    }

    private fun note(text: String) = BBX.INLINE.EMPHASIS.create(EmphasisType.TRANS_NOTE).apply { appendChild(brl(text)) }

    @Test
    fun aNoteBlockIsADiv() {
        val html = convert(BBX.BLOCK.STYLE.create("7-5").apply { appendChild(note("`.<,image`.>")) })
        val div = html.selectFirst("div.transcriber-note")!!
        assertEquals(div.text(), asciiToEbraille("`.<,image`.>"))
        assertNull(div.selectFirst("span, em"), "the div is the note: no span inside it")
    }

    @Test
    fun aNoteInAParagraphIsASpan() {
        val html = convert(BBX.BLOCK.DEFAULT.create().apply {
            appendChild(brl("text "))
            appendChild(note("`.<note`.>"))
        })
        val span = html.selectFirst("p > span.transcriber-note")!!
        assertEquals(span.text(), asciiToEbraille("`.<note`.>"))
        assertNull(html.selectFirst("div.transcriber-note"))
    }
}
