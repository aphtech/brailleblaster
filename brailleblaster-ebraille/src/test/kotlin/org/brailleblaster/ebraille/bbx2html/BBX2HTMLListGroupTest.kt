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
import org.brailleblaster.ebraille.bbx2html.BbxSamples.body
import org.brailleblaster.ebraille.bbx2html.BbxSamples.brl
import org.brailleblaster.ebraille.bbx2html.BbxSamples.containing
import org.brailleblaster.ebraille.bbx2html.BbxSamples.html
import org.brailleblaster.ebraille.bbx2html.BbxSamples.page
import org.brailleblaster.ebraille.bbx2html.BbxSamples.resolvedStyle
import org.brailleblaster.ebraille.bbx2html.BbxSamples.styled
import org.testng.Assert.assertEquals
import org.testng.annotations.Test

/** Blocks that BrailleBlaster styles one by one but that make up one list. */
class BBX2HTMLListGroupTest {
    private fun margin(type: BBX.MarginType, style: String, vararg content: Element) =
        BBX.BLOCK.MARGIN.create(type).resolvedStyle(style).containing(*content)

    private fun list(type: BBX.ListType, vararg children: Element) = BBX.CONTAINER.LIST.create(type).containing(*children)

    private fun item(text: String, style: String = "L1-3") =
        BBX.BLOCK.LIST_ITEM.create().resolvedStyle(style).containing(brl(text))

    private fun pageHtml(braille: String, print: String) = "<span role=\"doc-pagebreak\" aria-label=\"$print\">⠼$braille</span>"

    private fun exercise(style: String, text: String) = margin(BBX.MarginType.EXERCISE, style, brl(text))

    @Test
    fun exercisesAreOneNestedList() {
        assertEquals(
            html(exercise("E1-5", "a"), exercise("E3-5", "b"), exercise("E3-5", "c"), exercise("E1-5", "d"), body("e")),
            "<ul class=\"exercise\"><li>⠁<ul><li>⠃</li><li>⠉</li></ul></li><li>⠙</li></ul><p>⠑</p>"
        )
    }

    @Test
    fun exerciseItemStyleIsInTheList() {
        assertEquals(html(styled("Exercise Item", "a")), "<ul class=\"exercise\"><li>⠁</li></ul>")
    }

    @Test
    fun exercisesInAListContainerAreOneList() {
        assertEquals(
            html(list(BBX.ListType.NORMAL, exercise("E1-3", "a"), exercise("E1-3", "b"))), "<ul class=\"exercise\"><li>⠁</li><li>⠃</li></ul>"
        )
        assertEquals(
            html(list(BBX.ListType.NORMAL, item("a", "E1-3"), item("b", "E1-3"))), "<ul class=\"exercise\"><li>⠁</li><li>⠃</li></ul>"
        )
    }

    @Test
    fun listStartingAtTheSecondLevelHasNoEmptyItem() {
        assertEquals(
            html(exercise("E3-5", "a"), exercise("E1-5", "b")), "<ul class=\"exercise\"><li>⠁</li><li>⠃</li></ul>"
        )
    }

    @Test
    fun pageBetweenEntriesKeepsThemInOneList() {
        assertEquals(
            html(exercise("E1-3", "a"), page("b"), exercise("E1-3", "c")),
            "<ul class=\"exercise\"><li>⠁${pageHtml("⠃", "b")}</li><li>⠉</li></ul>"
        )
    }

    @Test
    fun pageAfterTheLastEntryFollowsTheList() {
        assertEquals(
            html(exercise("E1-3", "a"), page("b"), body("c")),
            "<ul class=\"exercise\"><li>⠁</li></ul>${pageHtml("⠃", "b")}<p>⠉</p>"
        )
    }

    @Test
    fun normalListIsWrittenAsBefore() {
        assertEquals(
            html(list(BBX.ListType.NORMAL, item("a"), item("b"))), "<ul style=\"list-style-type: none\"><li>⠁</li><li>⠃</li></ul>"
        )
    }

    @Test
    fun indexEntriesAreOneNestedList() {
        fun entry(style: String, text: String) = margin(BBX.MarginType.INDEX, style, brl(text))
        assertEquals(
            html(entry("I1-5", "a"), entry("I3-5", "b"), exercise("E1-3", "c")),
            "<ul class=\"index\"><li>⠁<ul><li>⠃</li></ul></li></ul><ul class=\"exercise\"><li>⠉</li></ul>"
        )
    }

    private fun term(text: String) = BBX.SPAN.DEFINITION_TERM.create().containing(brl(text))

    @Test
    fun definitionListIsAGlossary() {
        val entry = BBX.BLOCK.LIST_ITEM.create().resolvedStyle("G1-3").containing(term("a"), brl("b"))
        assertEquals(html(list(BBX.ListType.DEFINITION, entry)), "<dl class=\"glossary\"><dt>⠁</dt><dd>⠃</dd></dl>")
    }

    @Test
    fun glossaryStylesAreOneGlossary() {
        val guideWord = BBX.SPAN.GUIDEWORD.create().containing(brl("a"))
        assertEquals(
            html(styled("G1-3", guideWord, brl("b")), styled("G1-3", term("c"), brl("d")), styled("Base Glossary Term", "e")),
            "<dl class=\"glossary\"><dt>⠁</dt><dd>⠃</dd><dt>⠉</dt><dd>⠙</dd><dt>⠑</dt></dl>"
        )
    }

    @Test
    fun nestedGlossaryIsInADefinition() {
        assertEquals(
            html(styled("Base Glossary Term", "a"), styled("G3-5", term("b"), brl("c"))),
            "<dl class=\"glossary\"><dt>⠁</dt><dd><dl><dt>⠃</dt><dd>⠉</dd></dl></dd></dl>"
        )
    }

    @Test
    fun glossaryStartsWithATerm() {
        assertEquals(html(styled("G1-3", "a")), "<dl class=\"glossary\"><dt>⠁</dt></dl>")
    }

    private fun line(text: String, level: Int = 0) =
        BBX.BLOCK.LIST_ITEM.create().resolvedStyle("Poetry Line").containing(brl(text))
            .also { BBX.BLOCK.LIST_ITEM.ATTRIB_ITEM_LEVEL.set(it, level) }

    @Test
    fun eachStanzaOfAPoemIsAList() {
        assertEquals(
            html(
                list(
                    BBX.ListType.POEM,
                    list(BBX.ListType.POEM_LINE_GROUP, line("a"), line("b", level = 1)), list(BBX.ListType.POEM_LINE_GROUP, line("c"))
                )
            ),
            "<ul class=\"poetry\"><li>⠁<ul><li>⠃</li></ul></li></ul><ul class=\"poetry\"><li>⠉</li></ul>"
        )
    }

    @Test
    fun poemWithoutStanzasIsOneList() {
        assertEquals(html(list(BBX.ListType.POEM, line("a"), line("b"))), "<ul class=\"poetry\"><li>⠁</li><li>⠃</li></ul>")
    }

    @Test
    fun savedPoetryStyleSetsTheLevel() {
        // Formatting a poem replaces the resolved style, not the saved one
        fun line(style: String, text: String) = BBX.BLOCK.STYLE.create(style).resolvedStyle("Poetry Line").containing(brl(text))
        assertEquals(html(line("P1-5", "a"), line("P3-5", "b")), "<ul class=\"poetry\"><li>⠁<ul><li>⠃</li></ul></li></ul>")
    }

    @Test
    fun stanzaBlocksStayApart() {
        assertEquals(
            html(styled("Poetic Stanza", "a"), styled("Poetic Stanza", "b")),
            "<ul class=\"poetry\"><li>⠁</li></ul><ul class=\"poetry\"><li>⠃</li></ul>"
        )
    }

    @Test
    fun depthsCountOnlyTheLevelsInUse() {
        assertEquals(nestingDepths(listOf(0, 1, 2, 0)), listOf(0, 1, 2, 0))
        assertEquals(nestingDepths(listOf(1, 1, 0, 1)), listOf(0, 0, 0, 1))
        assertEquals(nestingDepths(listOf(0, 3, 3, 1)), listOf(0, 1, 1, 1))
    }
}
