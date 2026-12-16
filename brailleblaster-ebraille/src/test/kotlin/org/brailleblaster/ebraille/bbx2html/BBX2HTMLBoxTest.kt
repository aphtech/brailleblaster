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
import org.brailleblaster.ebraille.bbx2html.BbxSamples.containing
import org.brailleblaster.ebraille.bbx2html.BbxSamples.html
import org.brailleblaster.ebraille.bbx2html.BbxSamples.resolvedStyle
import org.testng.Assert.assertEquals
import org.testng.annotations.Test

class BBX2HTMLBoxTest {
    private fun box(style: String, vararg content: Element) =
        BBX.CONTAINER.BOX.create().resolvedStyle(style).containing(*content)

    @Test
    fun sidebarIsAnAside() {
        assertEquals(html(box("Sidebar", body("a"))), "<aside><p>⠁</p></aside>")
    }

    /** Tagging best practices 2.2: a Nemeth box has the begin and end Nemeth symbols in its box lines. */
    @Test
    fun boxOfOneNemethPassageIsANemethBox() {
        assertEquals(
            html(box("Box", body("_% x+y"), body("z _:"))), "<div class=\"box nemeth\" type=\"⠶\"><p>⠭⠬⠽</p><p>⠵</p></div>"
        )
    }

    @Test
    fun indicatorsOnLinesOfTheirOwnLeaveNoEmptyParagraph() {
        assertEquals(
            html(box("Box", body("_%"), body("x"), body("_:"))), "<div class=\"box nemeth\" type=\"⠶\"><p>⠭</p></div>"
        )
    }

    @Test
    fun boxWithOtherTextKeepsItsIndicators() {
        assertEquals(
            html(box("Box", body("a"), body("_% x _:"))), "<div class=\"box\" type=\"⠶\"><p>⠁</p><p>⠸⠩ ⠭ ⠸⠱</p></div>"
        )
        assertEquals(
            html(box("Box", body("_% x _:"), body("_% y _:"))),
            "<div class=\"box\" type=\"⠶\"><p>⠸⠩ ⠭ ⠸⠱</p><p>⠸⠩ ⠽ ⠸⠱</p></div>"
        )
    }

    @Test
    fun boxIsADiv() {
        assertEquals(html(box("Box", body("a"))), "<div class=\"box\" type=\"⠶\"><p>⠁</p></div>")
    }
}
