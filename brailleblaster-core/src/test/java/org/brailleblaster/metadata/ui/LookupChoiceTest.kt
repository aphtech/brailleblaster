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
import org.brailleblaster.metadata.Provenance
import org.brailleblaster.metadata.Title
import org.brailleblaster.metadata.lookup.BookRecord
import org.testng.Assert.assertEquals
import org.testng.annotations.Test

class LookupChoiceTest {
    private val original = BookMetadata(
        identifier = "urn:uuid:1",
        titles = listOf(Title("Untitled", titleType = "main"), Title("Second title")),
        creators = listOf(Creator("Unknown")),
        dateCopyrighted = "1900",
    )
    private val current = MetadataForm.from(original)
    private val record = BookRecord(
        title = "Moby Dick", authors = listOf("Herman Melville"), publisher = "Penguin",
        publishDate = "June 30, 1981", publishYear = 1981, isbns = listOf("9780142437247"),
    )

    @Test
    fun takesOnlyTheTickedValues() {
        val choice = LookupChoice.apply(current, record, setOf(LookupField.TITLE, LookupField.PRINT_PUBLISHER), "978-0-14-243724-7")
        assertEquals(choice.form.titles, listOf("Moby Dick", "Second title"))
        assertEquals(choice.form.creators, listOf("Unknown"))
        assertEquals(choice.form.sourcePublisher, "Penguin")
        assertEquals(choice.form.sourceDate, "")
        assertEquals(choice.form.isbn, "9780142437247")
        assertEquals(choice.form.dateCopyrighted, "1900")
        assertEquals(choice.lookedUp.keys, setOf(MetadataField.TITLES, MetadataField.SOURCE))
    }

    @Test
    fun keptValuesAreMarkedAsLookedUp() {
        val choice = LookupChoice.apply(current, record, LookupField.entries.toSet(), "9780142437247")
        val saved = choice.form.applyTo(original, choice.lookedUp)
        assertEquals(saved.title, "Moby Dick")
        assertEquals(saved.creators.map { it.name }, listOf("Herman Melville"))
        assertEquals(saved.source.publisher, "Penguin")
        assertEquals(saved.source.date, "1981-06-30")
        assertEquals(saved.dateCopyrighted, "1981")
        listOf(MetadataField.TITLES, MetadataField.CREATORS, MetadataField.SOURCE, MetadataField.DATE_COPYRIGHTED)
            .forEach { assertEquals(saved.provenanceOf(it), Provenance.LOOKUP, it.name) }
    }

    @Test
    fun valuesEditedAfterTheLookupAreTheUsers() {
        val choice = LookupChoice.apply(current, record, setOf(LookupField.TITLE, LookupField.AUTHORS), "9780142437247")
        val edited = choice.form.copy(titles = listOf("Moby-Dick; or, The Whale", "Second title"))
        val saved = edited.applyTo(original, choice.lookedUp)
        assertEquals(saved.title, "Moby-Dick; or, The Whale")
        assertEquals(saved.provenanceOf(MetadataField.TITLES), Provenance.USER)
        assertEquals(saved.provenanceOf(MetadataField.CREATORS), Provenance.LOOKUP)
    }

    @Test
    fun cancellingTheLookupChangesNothing() {
        // Cancel never calls LookupChoice.apply: the form is applied with no looked-up values
        assertEquals(current.applyTo(original), original)
    }

    @Test
    fun missingValuesAreLeftAlone() {
        val sparse = BookRecord(title = null, authors = emptyList(), publishYear = null)
        val choice = LookupChoice.apply(current, sparse, LookupField.entries.toSet(), "9780142437247")
        assertEquals(choice.form, current)
        assertEquals(choice.lookedUp, emptyMap<MetadataField, Any>())
    }

    @Test
    fun checkboxTextValues() {
        assertEquals(LookupField.AUTHORS.valueIn(record), "Herman Melville")
        assertEquals(LookupField.PRINT_DATE.valueIn(record), "1981-06-30")
        assertEquals(LookupField.COPYRIGHT_YEAR.valueIn(current), "1900")
    }
}
