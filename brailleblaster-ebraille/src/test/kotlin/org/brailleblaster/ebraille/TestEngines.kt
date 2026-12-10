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
package org.brailleblaster.ebraille

import org.brailleblaster.utd.BrailleSettings
import org.brailleblaster.utd.ITranslationEngine
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito
import org.mwhapples.jlouis.Louis
import org.mwhapples.jlouis.TranslationResult

/** An engine that translates everything to "x" (dots 1-3-4-6), with [table] as its main table. */
internal fun mockTranslationEngine(table: String = "en-ueb-g2.ctb"): ITranslationEngine {
    val translationResult = Mockito.mock(TranslationResult::class.java)
    Mockito.`when`(translationResult.translation).thenReturn("x")
    Mockito.`when`(translationResult.inputPos).thenReturn(intArrayOf(0))

    val louis = Mockito.mock(Louis::class.java)
    Mockito.`when`(louis.translate(anyString(), anyString(), any(), anyInt(), anyInt())).thenReturn(translationResult)

    val settings = BrailleSettings().apply {
        isUseAsciiBraille = true
        mainTranslationTable = table
    }

    val engine = Mockito.mock(ITranslationEngine::class.java)
    Mockito.`when`(engine.brailleTranslator).thenReturn(louis)
    Mockito.`when`(engine.brailleSettings).thenReturn(settings)
    return engine
}
