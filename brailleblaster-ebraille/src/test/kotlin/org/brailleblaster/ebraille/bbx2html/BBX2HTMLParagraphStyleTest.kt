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

import org.brailleblaster.bbx.BBX
import org.brailleblaster.ebraille.bbx2html.BbxSamples.brl
import org.brailleblaster.ebraille.bbx2html.BbxSamples.containing
import org.brailleblaster.ebraille.bbx2html.BbxSamples.html
import org.brailleblaster.ebraille.bbx2html.BbxSamples.resolvedStyle
import org.brailleblaster.ebraille.bbx2html.BbxSamples.styled
import org.testng.Assert.assertEquals
import org.testng.annotations.DataProvider
import org.testng.annotations.Test

/** Styles with a paragraph class, or an element, in the eBraille tagging best practices. */
class BBX2HTMLParagraphStyleTest {
    @DataProvider
    fun styles(): Array<Array<Any>> = arrayOf(
        arrayOf("1-1", "<p class=\"left-aligned\">⠁</p>"),
        arrayOf("Blocked Text Skip", "<p class=\"left-aligned\">⠁</p>"),
        arrayOf("1-3", "<p class=\"hanging\">⠁</p>"),
        arrayOf("Directions", "<p class=\"directions\">⠁</p>"),
        arrayOf("Directions 7-5", "<p class=\"directions\">⠁</p>"),
        arrayOf("TRNote", "<div class=\"transcriber-note\"><p>⠁</p></div>"),
        arrayOf("Transcriber Notes TPage Element", "<div class=\"transcriber-note\"><p>⠁</p></div>"),
        arrayOf("Centered Heading", "<h1>⠁</h1>"),
        arrayOf("Cell 5 Heading", "<h2>⠁</h2>"),
        arrayOf("Cell 7 Heading", "<h3>⠁</h3>"),
        arrayOf("TOC Centered Heading", "<h1>⠁</h1>"),
        arrayOf("TOC Centered Heading NB", "<h1>⠁</h1>"),
        arrayOf("TOC Cell 5 Heading", "<h2>⠁</h2>"),
        arrayOf("TOC Cell 7 Heading", "<h3>⠁</h3>"),
        arrayOf("TPage Heading", "<h1>⠁</h1>"),
        arrayOf("Special Symbol Heading", "<h2>⠁</h2>"),
        arrayOf("Blocked Text", "<p class=\"left-justified\">⠁</p>"),
        arrayOf("Centered Text", "<p class=\"centered\">⠁</p>"),
        arrayOf("3-1", "<p>⠁</p>"),
    )

    @Test(dataProvider = "styles")
    fun styleIsWritten(style: String, expected: String) {
        assertEquals(html(styled(style, "a")), expected)
    }

    @Test
    fun emptyNoteIsNotWritten() {
        assertEquals(html(styled("TRNote")), "")
    }

    /** Formatting numbered prose leaves its blocks without the style name translation resolves. */
    @Test
    fun savedStyleIsUsedWhenNoneIsResolved() {
        assertEquals(html(BBX.BLOCK.STYLE.create("1-1").containing(brl("a"))), "<p class=\"left-aligned\">⠁</p>")
    }

    /** A paragraph can be left with no style at all. */
    @Test
    fun importedParagraphWithoutAStyleIsAParagraph() {
        val block = BBX.BLOCK.DEFAULT.create().containing(brl("a"))
        BBX._ATTRIB_ORIGINAL_ELEMENT[block] = "p"
        assertEquals(html(block), "<p>⠁</p>")
    }

    @Test
    fun styleOnAPlainBlockIsWritten() {
        assertEquals(html(BBX.BLOCK.DEFAULT.create().resolvedStyle("1-1").containing(brl("a"))), "<p class=\"left-aligned\">⠁</p>")
    }
}
