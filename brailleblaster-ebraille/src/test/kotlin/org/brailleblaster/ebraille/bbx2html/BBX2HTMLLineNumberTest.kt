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
import org.brailleblaster.ebraille.bbx2html.BbxSamples.body
import org.brailleblaster.ebraille.bbx2html.BbxSamples.brl
import org.brailleblaster.ebraille.bbx2html.BbxSamples.containing
import org.brailleblaster.ebraille.bbx2html.BbxSamples.html
import org.brailleblaster.ebraille.bbx2html.BbxSamples.styled
import org.brailleblaster.ebraille.bbx2html.BbxSamples.with
import org.brailleblaster.utd.properties.UTDElements
import org.brailleblaster.utils.xml.UTD_NS
import org.testng.Assert.assertEquals
import org.testng.annotations.Test

/** Tagging best practices 2.10: line numbers are empty spans whose aria-label is the number in braille. */
class BBX2HTMLLineNumberTest {
    private fun proseNumber(braille: String) = BBX.SPAN.PROSE_LINE_NUMBER.create().with("linenum", braille)

    private fun number(braille: String) = "<span class=\"linenum\" aria-label=\"⠼$braille\"></span>"

    /** Braille with the line number that formatting puts at the end of the braille line. */
    private fun brlWithPageLineNumber(before: String, number: String, after: String) = Element("utd:brl", UTD_NS).apply {
        appendChild(before)
        appendChild(UTDElements.BRLONLY.create().apply {
            addAttribute(Attribute("type", "lineNumber"))
            appendChild(number)
        })
        appendChild(after)
    }

    @Test
    fun proseNumbersAreWhereTheirLinesStart() {
        assertEquals(
            html(
                BBX.CONTAINER.PROSE.create().containing(
                    body(proseNumber("#a"), brlWithPageLineNumber("ab ", "#a", "cd "), proseNumber("#b"), brl("e"))
                )
            ),
            "<div class=\"linenum prose\"><p>${number("⠁")}⠁⠃ ⠉⠙ ${number("⠃")}⠑</p></div>"
        )
    }

    /** A numbered line as translation leaves it: the number's braille on the line, its print in the span. */
    private fun line(text: String, print: String, attribute: String, braille: String) =
        BBX.BLOCK.LIST_ITEM.create().with(attribute, braille)
            .containing(brl(text), BBX.SPAN.POEM_LINE_NUMBER.create().apply { appendChild(print) })

    @Test
    fun poemWithLineNumbersIsInOneDiv() {
        fun stanza(vararg lines: Element) = BBX.CONTAINER.LIST.create(BBX.ListType.POEM_LINE_GROUP).containing(*lines)
        assertEquals(
            html(
                BBX.CONTAINER.LIST.create(BBX.ListType.POEM).containing(
                    stanza(line("a", "5", "linenum", "#e")), stanza(BBX.BLOCK.LIST_ITEM.create().containing(brl("b")))
                )
            ),
            "<div class=\"linenum poetry\"><ul class=\"poetry\"><li>⠁${number("⠑")}</li></ul><ul class=\"poetry\"><li>⠃</li></ul></div>"
        )
    }

    @Test
    fun letteredLinesKeepTheirLetters() {
        assertEquals(
            html(BBX.CONTAINER.LIST.create(BBX.ListType.POEM).containing(line("a", "c", "lineletter", ";c"))),
            "<div class=\"linenum poetry\"><ul class=\"poetry\"><li>⠁<span class=\"linenum\" aria-label=\"⠰⠉\"></span></li></ul></div>"
        )
    }

    @Test
    fun lineNumberStyleIsALineNumber() {
        assertEquals(html(styled("Line Number", "#a")), number("⠁"))
    }

    @Test
    fun untranslatedNumberIsStillBraille() {
        assertEquals(
            html(body(BBX.SPAN.PROSE_LINE_NUMBER.create().with("printLineNum", "10"), brl("a"))), "<p>${number("⠁⠚")}⠁</p>"
        )
    }
}
