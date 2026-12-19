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

import org.brailleblaster.search.SearchUtils.matchReplaceCase
import org.brailleblaster.search.SearchUtils.replaceMatches
import org.testng.Assert.assertEquals
import org.testng.annotations.DataProvider
import org.testng.annotations.Test

/** The capitalization Replace and Replace All give the replacement text, modeled on Microsoft Word */
class ReplaceCaseTest {
    @DataProvider
    fun matchCaseOff(): Array<Array<String>> = arrayOf(
        // all capitals: the whole replacement is made capitals
        arrayOf("THE", "that", "THAT"),
        arrayOf("THE", "McDonald", "MCDONALD"),
        arrayOf("U.S.", "usa", "USA"),
        // first letter a capital: only the replacement's first letter is raised
        arrayOf("The", "that", "That"),
        arrayOf("The", "McDonald", "McDonald"),
        arrayOf("The", "iPhone", "IPhone"),
        arrayOf("McDonald", "smith", "Smith"),
        arrayOf("A", "an", "An"),
        arrayOf("'Tis", "it is", "It is"),
        arrayOf("The", "'tis", "'Tis"),
        arrayOf("The", "1st", "1st"),
        // all lowercase: as typed
        arrayOf("the", "McDonald", "McDonald"),
        arrayOf("the", "NASA", "NASA"),
        arrayOf("iphone", "iPhone", "iPhone"),
        arrayOf("a", "An", "An"),
        arrayOf("tHE", "that", "that"),
        // typed capitals are never lowercased
        arrayOf("THE", "NASA", "NASA"),
        arrayOf("The", "NASA", "NASA"),
        // no letters in the match or the replacement: as typed
        arrayOf("123", "McDonald", "McDonald"),
        arrayOf("[1]", "(a)", "(a)"),
        arrayOf("THE", "42", "42"),
        arrayOf("The", "--", "--"),
    )

    @Test(dataProvider = "matchCaseOff")
    fun followsTheMatchedText(matched: String, replacement: String, expected: String) {
        assertEquals(matchReplaceCase(matched, replacement, matchCase = false), expected)
    }

    @Test
    fun matchCaseInsertsAsTyped() {
        listOf("THE", "The", "the", "A", "123").forEach { matched ->
            listOf("McDonald", "iPhone", "NASA", "that", "42").forEach { replacement ->
                assertEquals(matchReplaceCase(matched, replacement, matchCase = true), replacement)
            }
        }
    }

    @Test
    fun eachMatchHasItsOwnCapitalization() {
        val text = "THE cat. The dog. the bird."
        val matches = SearchUtils.matchPhrase(text, "the", matchCase = false, wholeWord = false).indices
        assertEquals(replaceMatches(text, matches, "McDonald", false), "MCDONALD cat. McDonald dog. McDonald bird.")
    }

    @Test
    fun replacementContainingTheFindTextIsReplacedOnce() {
        val text = "the the"
        val matches = SearchUtils.matchPhrase(text, "the", matchCase = false, wholeWord = true).indices
        assertEquals(replaceMatches(text, matches, "then the", false), "then the then the")
    }

    @Test
    fun noReplacementKeepsTheMatches() {
        val text = "Word word WORD"
        val matches = SearchUtils.matchPhrase(text, "word", matchCase = false, wholeWord = false).indices
        assertEquals(replaceMatches(text, matches, null, false), text)
    }

    @Test
    fun emptyReplacementDeletes() {
        val text = "good bad good bad"
        val matches = SearchUtils.matchPhrase(text, "bad", matchCase = false, wholeWord = false).indices
        assertEquals(replaceMatches(text, matches, "", false), "good  good ")
    }

    @Test
    fun rangesAreWhereTheReplacedTextEnds() {
        val text = "cat dog dog"
        val matches = SearchUtils.matchPhrase(text, "dog", matchCase = false, wholeWord = false).indices
        val (result, ranges) = SearchUtils.replaceMatchesWithRanges(text, matches, "bird", false)
        assertEquals(result, "cat bird bird")
        assertEquals(ranges.map { result.substring(it.start, it.end) }, listOf("bird", "bird"))
        assertEquals(ranges.map { it.start }, listOf(4, 9))
    }
}
