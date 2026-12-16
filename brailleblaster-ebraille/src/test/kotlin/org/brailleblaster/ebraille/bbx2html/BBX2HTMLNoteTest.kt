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
import org.brailleblaster.ebraille.bbx2html.BbxSamples.body
import org.brailleblaster.ebraille.bbx2html.BbxSamples.brl
import org.brailleblaster.ebraille.bbx2html.BbxSamples.containing
import org.brailleblaster.ebraille.bbx2html.BbxSamples.html
import org.brailleblaster.ebraille.bbx2html.BbxSamples.styled
import org.brailleblaster.ebraille.bbx2html.BbxSamples.with
import org.testng.Assert.assertEquals
import org.testng.annotations.Test

class BBX2HTMLNoteTest {
    private fun reference(idref: String) = BBX.SPAN.NOTEREF.create().with("idref", idref).containing(brl("#a"))

    private fun note(id: String, text: String) = BBX.CONTAINER.NOTE.create().with("id", id).containing(body(text))

    /** Tagging best practices 2.7: a reference and its note share an id. */
    @Test
    fun referenceLinksToItsFootnote() {
        val expected = "<p>⠁<a href=\"#fn1\" role=\"doc-noteref\">⠼⠁</a></p>" +
            "<div role=\"doc-footnote\" id=\"fn1\"><p>⠃</p></div>"
        assertEquals(html(body(brl("a"), reference("#fn1")), note("fn1", "b")), expected)
        assertEquals(html(body(brl("a"), reference("fn1")), note("fn1", "b")), expected, "DTBook allows an idref without #")
    }

    @Test
    fun referenceToAMissingNoteIsOnlyItsText() {
        assertEquals(html(body(brl("a"), reference("#gone"))), "<p>⠁⠼⠁</p>")
    }

    @Test
    fun footnoteStyleHasTheRole() {
        assertEquals(html(styled("Footnote", "a")), "<p role=\"doc-footnote\">⠁</p>")
    }

    @Test
    fun footnoteStyleInANoteHasOneRole() {
        assertEquals(
            html(BBX.CONTAINER.NOTE.create().containing(styled("Footnote", "a"))), "<div role=\"doc-footnote\"><p>⠁</p></div>"
        )
    }

    @Test
    fun notesInTheRearMatterAreEndnotes() {
        val rearMatter = BBX.SECTION.OTHER.create().containing(note("n1", "b"), note("n2", "c"))
        BBX._ATTRIB_ORIGINAL_ELEMENT[rearMatter] = "rearmatter"
        assertEquals(
            html(body(brl("a"), reference("#n1")), rearMatter),
            "<p>⠁<a href=\"#n1\" role=\"doc-noteref\">⠼⠁</a></p>" +
                "<section role=\"doc-endnotes\"><div id=\"n1\"><p>⠃</p></div><div><p>⠉</p></div></section>"
        )
    }

    @Test
    fun noteClassDecidesOverItsPlace() {
        assertEquals(
            html(note("n1", "a").with("class", "rearnote"), note("n2", "b").with("class", "footnote")),
            "<section role=\"doc-endnotes\"><div><p>⠁</p></div></section><div role=\"doc-footnote\"><p>⠃</p></div>"
        )
    }

    @Test
    fun productionNoteIsATranscribersNote() {
        assertEquals(
            html(BBX.CONTAINER.PRODNOTE.create().containing(body("a"), body("b"))),
            "<div class=\"transcriber-note\"><p>⠁</p><p>⠃</p></div>"
        )
    }

    @Test
    fun productionNoteOfATranscribersNoteIsOneNote() {
        assertEquals(
            html(BBX.CONTAINER.PRODNOTE.create().containing(styled("TRNote", "a"))),
            "<div class=\"transcriber-note\"><p>⠁</p></div>"
        )
    }
}
