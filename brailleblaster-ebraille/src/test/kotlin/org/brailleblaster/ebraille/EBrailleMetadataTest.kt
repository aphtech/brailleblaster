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

import org.brailleblaster.metadata.BookMetadata
import org.brailleblaster.metadata.ExtraMeta
import org.brailleblaster.metadata.MetadataOpf
import org.testng.Assert.assertEquals
import org.testng.Assert.assertNull
import org.testng.annotations.Test

class EBrailleMetadataTest {
    private val book = BookMetadata(identifier = "urn:uuid:1")

    @Test
    fun emptyWhenNothingStored() {
        assertEquals(EBrailleMetadata.from(book), EBrailleMetadata())
    }

    @Test
    fun valuesSurviveTheBbzPackageFile() {
        val values = EBrailleMetadata(listOf("UEB grade2", "Nemeth no-grade math"), true, listOf("APH", "A. Transcriber"))
        val saved = MetadataOpf.read(MetadataOpf.write(values.applyTo(book)))
        assertEquals(EBrailleMetadata.from(saved), values)
    }

    @Test
    fun applyReplacesOnlyItsOwnValues() {
        val stored = book.copy(extra = listOf(
            ExtraMeta(EBrailleMetadata.PRODUCER, "Old"),
            ExtraMeta("schema:accessMode", "tactile"),
            ExtraMeta(EBrailleMetadata.PRODUCER, "refinement, not a producer", refines = "creator-1"),
        ))
        val applied = EBrailleMetadata(producers = listOf("New")).applyTo(stored)
        assertEquals(applied.extra, listOf(
            ExtraMeta("schema:accessMode", "tactile"),
            ExtraMeta(EBrailleMetadata.PRODUCER, "refinement, not a producer", refines = "creator-1"),
            ExtraMeta(EBrailleMetadata.PRODUCER, "New"),
        ))
    }

    @Test
    fun blankValuesAreDropped() {
        val applied = EBrailleMetadata(brailleSystems = listOf(" ", "UEB grade1 "), producers = listOf("")).applyTo(book)
        assertEquals(EBrailleMetadata.from(applied), EBrailleMetadata(brailleSystems = listOf("UEB grade1")))
    }

    @Test
    fun unreadableCompleteTranscriptionIsNotSet() {
        val stored = book.copy(extra = listOf(ExtraMeta(EBrailleMetadata.COMPLETE_TRANSCRIPTION, "maybe")))
        assertNull(EBrailleMetadata.from(stored).completeTranscription)
    }

    @Test
    fun brailleSystemFromTranslationTable() {
        assertEquals(EBrailleMetadata.brailleSystemOf("/x/UEB-quotes-double.cti,en-ueb-g2.ctb"), "UEB grade2")
        assertEquals(EBrailleMetadata.brailleSystemOf("en-ueb-g1.ctb"), "UEB grade1")
        assertEquals(EBrailleMetadata.brailleSystemOf("C:\\tables\\en-us-g2.ctb"), "EBAE grade2")
        assertEquals(EBrailleMetadata.brailleSystemOf("es-g1.ctb"), "Spanish grade1")
        assertNull(EBrailleMetadata.brailleSystemOf("nemeth.ctb"))
        assertNull(EBrailleMetadata.brailleSystemOf(null))
    }
}
