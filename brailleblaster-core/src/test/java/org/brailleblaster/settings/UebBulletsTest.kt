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
package org.brailleblaster.settings

import org.brailleblaster.bbx.BookToBBXConverter
import org.testng.Assert.assertEquals
import org.testng.Assert.assertTrue
import org.testng.annotations.BeforeClass
import org.testng.annotations.DataProvider
import org.testng.annotations.Test

/** Triangles a print book uses as bullets are the UEB bullet, as "•" is, in every predominant quote setting. */
class UebBulletsTest {
    @BeforeClass
    fun init() {
        BookToBBXConverter.devSetup(arrayOf())
    }

    @DataProvider
    fun quotes(): Array<Array<Any>> = PredominantQuoteSetting.entries.map { arrayOf<Any>(it) }.toTypedArray()

    @Test(dataProvider = "quotes")
    fun trianglesAreBullets(quote: PredominantQuoteSetting) {
        val manager = UTDManager().apply {
            predominantQuoteSetting = quote
            applyBrailleStandard(brailleStandard)
        }
        val table = manager.engine.brailleSettings.mainTranslationTable
        assertTrue(table.contains("UEB-quotes-${quote.name.lowercase()}.cti"), table)
        val translate = { text: String -> manager.engine.brailleTranslator.translateString(table, text, 0) }

        assertEquals(translate("\u2022 Connect"), "_4 ,3nect")
        assertEquals(translate("\u25b8 Connect"), "_4 ,3nect")
        assertEquals(translate("\u25ba Connect"), "_4 ,3nect")
    }
}
