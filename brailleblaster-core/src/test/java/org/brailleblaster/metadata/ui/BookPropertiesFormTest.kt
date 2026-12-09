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
package org.brailleblaster.metadata.ui

import org.brailleblaster.metadata.BookMetadata
import org.brailleblaster.metadata.Creator
import org.brailleblaster.metadata.MetadataField
import org.brailleblaster.metadata.MetadataOpf
import org.brailleblaster.metadata.Provenance
import org.brailleblaster.metadata.SourceInfo
import org.brailleblaster.metadata.Title
import org.testng.Assert.assertEquals
import org.testng.Assert.assertSame
import org.testng.Assert.assertTrue
import org.testng.annotations.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class BookPropertiesFormTest {
    private val original = BookMetadata.create(
        listOf("en-Brai"),
        Clock.fixed(Instant.parse("2026-12-09T00:00:00Z"), ZoneOffset.UTC),
        UUID.fromString("00000000-0000-4000-8000-000000000002"),
    ).copy(
        titles = listOf(Title("Moby Dick", lang = "en", titleType = "main")),
        creators = listOf(Creator("Herman Melville", role = "aut", fileAs = "Melville, Herman")),
        source = SourceInfo(isbn = "9780142437247"),
    ).withProvenance(MetadataField.TITLES, Provenance.IMPORTED)

    @Test
    fun unchangedFormGivesBackTheSameMetadata() {
        assertSame(BookPropertiesForm.from(original).applyTo(original), original)
    }

    @Test
    fun onlyChangedFieldsAreWrittenAndMarkedAsTheUsers() {
        val edited = BookPropertiesForm.from(original).copy(publisher = " APH ", subjects = listOf("Whales", " ")).applyTo(original)
        assertEquals(edited.publisher, "APH")
        assertEquals(edited.subjects, listOf("Whales"))
        assertEquals(edited.provenanceOf(MetadataField.PUBLISHER), Provenance.USER)
        assertEquals(edited.provenanceOf(MetadataField.SUBJECTS), Provenance.USER)
        assertEquals(edited.provenanceOf(MetadataField.TITLES), Provenance.IMPORTED, "titles were not touched")
        assertEquals(edited.identifier, original.identifier)
    }

    @Test
    fun whitespaceAloneIsNotAChange() {
        val form = BookPropertiesForm.from(original).copy(titles = listOf(" Moby Dick "), creators = listOf("Herman Melville", ""))
        assertSame(form.applyTo(original), original)
    }

    @Test
    fun retypedListsKeepDetailsOfValuesThatStayed() {
        val edited = BookPropertiesForm.from(original)
            .copy(creators = listOf("Herman Melville", "Rockwell Kent"), titles = listOf("Moby Dick", "or, The Whale"))
            .applyTo(original)
        assertEquals(edited.creators, listOf(Creator("Herman Melville", "aut", "Melville, Herman"), Creator("Rockwell Kent")))
        assertEquals(edited.titles, listOf(Title("Moby Dick", "en", "main"), Title("or, The Whale")))
    }

    @Test
    fun firstTitleOfANewBookIsTheMainTitle() {
        val blank = BookMetadata.create()
        val edited = BookPropertiesForm.from(blank).copy(titles = listOf("New Book")).applyTo(blank)
        assertEquals(edited.titles, listOf(Title("New Book", titleType = "main")))
    }

    @Test
    fun isbnIsNormalized() {
        val edited = BookPropertiesForm.from(original).copy(isbn = "0-14-243724-7").applyTo(original)
        assertEquals(edited.source.isbn, "0142437247")
        assertEquals(edited.provenanceOf(MetadataField.SOURCE), Provenance.USER)
    }

    @Test
    fun invalidDatesAndIsbnStopOk() {
        val form = BookPropertiesForm.from(original).copy(date = "12/09/2026", isbn = "978-0-14-243724-8", sourceDate = "1851")
        assertEquals(form.invalidValues().map { it.field }, listOf("Date of this edition", "ISBN"))
        assertTrue(BookPropertiesForm.from(original).invalidValues().isEmpty())
    }

    @Test
    fun problemsListMissingFieldsOnce() {
        val blank = BookMetadata.create()
        val problems = BookPropertiesForm.from(blank).copy(date = "soon").problems(blank)
        assertEquals(problems.map { it.field }, listOf("Date of this edition", "title", "creator", "language"))
    }

    @Test
    fun editedValuesSurviveTheOpfRoundTrip() {
        val edited = BookPropertiesForm.from(original).copy(rights = "All rights reserved", description = "A whale of a tale").applyTo(original)
        assertEquals(MetadataOpf.read(MetadataOpf.write(edited)), edited)
    }
}
