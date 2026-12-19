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

import nu.xom.Element
import org.brailleblaster.bbx.BBX
import org.brailleblaster.ebraille.bbx2html.BbxSamples.brl
import org.brailleblaster.ebraille.bbx2html.BbxSamples.containing
import org.brailleblaster.ebraille.bbx2html.BbxSamples.html
import org.brailleblaster.ebraille.bbx2html.BbxSamples.styled
import org.brailleblaster.ebraille.bbx2html.BbxSamples.with
import org.brailleblaster.utd.properties.EmphasisType
import org.testng.Assert.assertEquals
import org.testng.annotations.Test

/** The transcriber's note before a table, as the table editor makes it for each table format. */
class BBX2HTMLTableNoteTest {
    private val note get() = styled("7-5", BBX.INLINE.EMPHASIS.create(EmphasisType.TRANS_NOTE).containing(brl("note")))
    private val noteHtml = "<div class=\"transcriber-note\">⠝⠕⠞⠑</div>"
    private val rows = "<tbody><tr><td>⠭</td><td>⠽</td></tr></tbody>"
    private val headings = "<thead><tr><th>⠁</th><th>⠃</th></tr></thead>"

    private fun tableNote(vararg blocks: Element) = BBX.CONTAINER.TABLETN.create().containing(*blocks)

    private fun cell(text: String) = BBX.BLOCK.TABLE_CELL.create().containing(brl(text))

    private fun row(type: BBX.TableRowType, vararg cells: String) =
        BBX.CONTAINER.TABLE_ROW.create(type).containing(*cells.map(::cell).toTypedArray())

    private fun table(format: String, vararg rows: Element) = BBX.CONTAINER.TABLE.create().with("format", format).containing(*rows)

    private val data get() = row(BBX.TableRowType.NORMAL, "x", "y")

    @Test
    fun stairstepNoteKeepsItsTextAndHeadings() {
        assertEquals(
            html(tableNote(note, styled("1-1", "a"), styled("3-3", "b")), table("stairstep", data)),
            "$noteHtml<table class=\"stairstep\">$headings$rows</table>"
        )
    }

    @Test
    fun linearNoteKeepsItsTextAndHeadings() {
        fun heading(text: String) = BBX.SPAN.OTHER.create().containing(brl(text))
        assertEquals(
            html(tableNote(note, styled("1-3", heading("a"), brl("3 "), heading("b"), brl("4"))), table("linear", data)),
            "$noteHtml<table class=\"linear\">$headings$rows</table>"
        )
    }

    @Test
    fun brailleBetweenTheNoteAndTheTableDoesNotPartThem() {
        assertEquals(
            html(tableNote(note, styled("1-1", "a"), styled("3-3", "b")), brl(" "), table("stairstep", data)),
            "$noteHtml<table class=\"stairstep\">$headings$rows</table>"
        )
    }

    @Test
    fun blocksOfTheHeadingStyleAreHeadings() {
        assertEquals(
            html(tableNote(note, styled("Table TN Heading", "a"), styled("Table TN Heading", "b")), table("linear", data)),
            "$noteHtml<table class=\"linear\">$headings$rows</table>"
        )
    }

    @Test
    fun listedNoteIsKept() {
        assertEquals(
            html(tableNote(note), table("listed", row(BBX.TableRowType.NORMAL, "a", "b"), data)),
            "$noteHtml<table class=\"listed\"><tbody><tr><th>⠁</th><th>⠃</th></tr><tr><td>⠭</td><td>⠽</td></tr></tbody></table>"
        )
    }

    @Test
    fun noteWithoutHeadingsAddsNoHeadingRow() {
        assertEquals(html(tableNote(note), table("linear", data)), "$noteHtml<table class=\"linear\">$rows</table>")
    }

    @Test
    fun headingsStayInTheNoteWhenTheTableHasItsOwn() {
        assertEquals(
            html(tableNote(note, styled("3-3", "c")), table("stairstep", row(BBX.TableRowType.HEAD, "a", "b"), data)),
            "<div class=\"transcriber-note\">$noteHtml<p>⠉</p></div><table class=\"stairstep\">$headings$rows</table>"
        )
    }
}
