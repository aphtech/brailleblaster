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
import org.brailleblaster.utd.properties.EmphasisType
import org.testng.Assert.assertEquals
import org.testng.annotations.DataProvider
import org.testng.annotations.Test

class BBX2HTMLEmphasisTest {
    private fun emphasis(vararg types: EmphasisType) =
        html(body(BBX.INLINE.EMPHASIS.create(*types).containing(brl("a"))))

    @DataProvider
    fun singleEmphasis(): Array<Array<Any>> = arrayOf(
        arrayOf(EmphasisType.BOLD, "<strong>⠁</strong>"),
        arrayOf(EmphasisType.ITALICS, "<em>⠁</em>"),
        arrayOf(EmphasisType.UNDERLINE, "<em class=\"underline\">⠁</em>"),
        arrayOf(EmphasisType.SCRIPT, "<em class=\"script\">⠁</em>"),
        arrayOf(EmphasisType.TRANS_1, "<em class=\"trans1\">⠁</em>"),
        arrayOf(EmphasisType.TRANS_5, "<em class=\"trans5\">⠁</em>"),
        arrayOf(EmphasisType.TRANS_NOTE, "<span class=\"transcriber-note\">⠁</span>"),
    )

    @Test(dataProvider = "singleEmphasis")
    fun oneEmphasisIsOneElement(type: EmphasisType, expected: String) {
        // Only a block that is a note all through is a div
        if (type == EmphasisType.TRANS_NOTE) {
            assertEquals(
                html(body(brl("b "), BBX.INLINE.EMPHASIS.create(type).containing(brl("a")))), "<p>⠃ $expected</p>"
            )
        } else assertEquals(emphasis(type), "<p>$expected</p>")
    }

    /** Tagging best practices 2.3: a change of braille grade is a span, not emphasis. */
    @Test
    fun noContractIsGrade1() {
        assertEquals(emphasis(EmphasisType.NO_CONTRACT), "<p><span class=\"grade-1\">⠁</span></p>")
        assertEquals(
            emphasis(EmphasisType.NO_CONTRACT, EmphasisType.BOLD), "<p><span class=\"grade-1\"><strong>⠁</strong></span></p>"
        )
    }

    @Test
    fun noTranslateIsOnlyItsText() {
        assertEquals(emphasis(EmphasisType.NO_TRANSLATE), "<p>⠁</p>")
        assertEquals(emphasis(EmphasisType.NO_TRANSLATE, EmphasisType.BOLD), "<p><strong>⠁</strong></p>")
    }

    @Test
    fun emphasesTogetherAreNested() {
        assertEquals(emphasis(EmphasisType.BOLD, EmphasisType.ITALICS), "<p><strong><em>⠁</em></strong></p>")
        assertEquals(emphasis(EmphasisType.BOLD, EmphasisType.UNDERLINE), "<p><strong><em class=\"underline\">⠁</em></strong></p>")
        assertEquals(emphasis(EmphasisType.ITALICS, EmphasisType.UNDERLINE), "<p><em><em class=\"underline\">⠁</em></em></p>")
        assertEquals(
            emphasis(EmphasisType.BOLD, EmphasisType.ITALICS, EmphasisType.SCRIPT),
            "<p><strong><em><em class=\"script\">⠁</em></em></strong></p>"
        )
    }
}
