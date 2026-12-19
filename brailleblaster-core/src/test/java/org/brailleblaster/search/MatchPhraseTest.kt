/*
 * Copyright (C) 2025 American Printing House for the Blind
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
package org.brailleblaster.search

import org.testng.Assert.assertEquals
import org.testng.annotations.DataProvider
import org.testng.annotations.Test

/** How Find text is matched: as literal text, with Match Case and Whole Word */
class MatchPhraseTest {
    private fun matches(
        text: String,
        phrase: String,
        matchCase: Boolean = false,
        wholeWord: Boolean = false
    ): List<String> =
        SearchUtils.matchPhrase(text, phrase, matchCase, wholeWord).indices.map { text.substring(it.start, it.end) }

    @DataProvider
    fun specialCharacters(): Array<Array<String>> = arrayOf(
        arrayOf("[1]", "see 1 and [1] and [2]"),
        arrayOf("]", "a] b"),
        arrayOf("{2}", "aa a{2} a"),
        arrayOf("}", "x} y"),
        arrayOf("^", "2^3 and 23"),
        arrayOf("a|b", "a b a|b"),
        arrayOf("\\", "C:\\dir"),
        arrayOf("\\Q", "x\\Qy"),
        arrayOf("\\E", "x\\Ey"),
        arrayOf("word.", "words word."),
        arrayOf("(a)", "a (a)"),
        arrayOf("a*", "aaa a*"),
        arrayOf("$5", "\$5 and 5"),
        arrayOf("1+1", "11 1+1"),
        arrayOf("why?", "wh why?"),
    )

    @Test(dataProvider = "specialCharacters")
    fun findTextIsLiteral(phrase: String, text: String) {
        assertEquals(matches(text, phrase), listOf(phrase))
    }

    @Test
    fun spacesMatchAnyWhiteSpace() {
        assertEquals(matches("odd   spacing and odd\nspacing", "odd spacing"), listOf("odd   spacing", "odd\nspacing"))
        assertEquals(matches("a (b)  c", "(b) c"), listOf("(b)  c"))
    }

    @Test
    fun nonBreakingSpaceIsLiteral() {
        assertEquals(matches("a\u00a0b a b", "a\u00a0b"), listOf("a\u00a0b"))
    }

    @Test
    fun matchCase() {
        assertEquals(matches("The the THE", "the"), listOf("The", "the", "THE"))
        assertEquals(matches("The the THE", "the", matchCase = true), listOf("the"))
        assertEquals(matches("U.S. u.s.", "U.S.", matchCase = true), listOf("U.S."))
    }

    @Test
    fun wholeWord() {
        assertEquals(matches("the other then the", "the", wholeWord = true), listOf("the", "the"))
        assertEquals(matches("the other then the", "the"), listOf("the", "the", "the", "the"))
        assertEquals(matches("café caf", "caf", wholeWord = true), listOf("caf"))
    }

    @Test
    fun wholeWordWithPunctuation() {
        assertEquals(matches("U.S. U.S.A. XU.S. U.S.", "U.S.", wholeWord = true), listOf("U.S.", "U.S."))
        assertEquals(matches("U.S. U.S.A. XU.S.", "U.S."), listOf("U.S.", "U.S.", "U.S."))
        assertEquals(matches("[1] x[1] [1]a", "[1]", wholeWord = true), listOf("[1]"))
        assertEquals(matches("U.S.", "U.S.", wholeWord = true), listOf("U.S."))
        assertEquals(matches("can't cant", "can't", wholeWord = true), listOf("can't"))
    }

    @Test
    fun apostrophes() {
        assertEquals(matches("don\u2019t don't", "don't"), listOf("don\u2019t", "don't"))
        assertEquals(matches("don\u2019t don't", "don\u2019t"), listOf("don\u2019t", "don't"))
    }

    @Test
    fun emptyFindTextMatchesNothing() {
        assertEquals(matches("text", ""), emptyList<String>())
    }
}
