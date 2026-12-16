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
import org.brailleblaster.ebraille.bbx2html.BbxSamples.containing
import org.brailleblaster.ebraille.bbx2html.BbxSamples.html
import org.brailleblaster.ebraille.bbx2html.BbxSamples.styled
import org.testng.Assert.assertEquals
import org.testng.annotations.Test

class BBX2HTMLNoteTest {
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
