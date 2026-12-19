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
package org.brailleblaster.perspectives.braille.ui

import org.brailleblaster.perspectives.braille.ui.ImagePlaceholder.Companion.inputProblems
import org.brailleblaster.perspectives.braille.ui.ImagePlaceholder.Field
import org.testng.Assert.assertEquals
import org.testng.Assert.assertTrue
import org.testng.annotations.Test

class ImagePlaceholderInputTest {
    private fun fields(lines: String, path: String? = "C:\\pic.pdf", alt: String? = "A map") =
        inputProblems(lines, 25, path, alt).map { it.field }

    @Test
    fun goodValuesHaveNoProblems() {
        assertTrue(inputProblems("24", 25, "C:\\pic.pdf", "A map").isEmpty())
        assertTrue(inputProblems(" 1 ", 25, "pic.png", "x").isEmpty())
    }

    @Test
    fun emptyLinesIsAMessageNotACrash() {
        val problems = inputProblems("", 25, "C:\\pic.pdf", "A map")
        assertEquals(problems.map { it.field }, listOf(Field.LINES))
        assertTrue(problems[0].message.contains("Number of lines"))
    }

    @Test
    fun linesMustFitOnOnePage() {
        assertEquals(fields("0"), listOf(Field.LINES))
        assertEquals(fields("25"), listOf(Field.LINES))
        assertEquals(fields("99999999999"), listOf(Field.LINES), "too big for an Int is still a message")
        assertTrue(inputProblems("25", 25, "p", "a")[0].message.contains("1 to 24"))
    }

    @Test
    fun everyProblemIsReportedInFieldOrder() {
        assertEquals(fields("", null, " "), listOf(Field.LINES, Field.IMAGE, Field.ALT_TEXT))
    }
}
