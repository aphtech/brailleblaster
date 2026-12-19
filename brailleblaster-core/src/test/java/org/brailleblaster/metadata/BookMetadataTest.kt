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
package org.brailleblaster.metadata

import org.testng.Assert.assertEquals
import org.testng.Assert.assertFalse
import org.testng.Assert.assertNull
import org.testng.Assert.assertTrue
import org.testng.annotations.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class BookMetadataTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-08T15:00:00Z"), ZoneOffset.UTC)
    private val uuid = UUID.fromString("00000000-0000-4000-8000-000000000001")

    private fun base() = BookMetadata.create(listOf("en"), clock, uuid)

    @Test
    fun createGivesIdentifierDateAndLanguage() {
        val meta = base()
        assertEquals(meta.identifier, "urn:uuid:00000000-0000-4000-8000-000000000001")
        assertEquals(meta.date, "2026-12-08")
        assertEquals(meta.languages, listOf("en"))
        assertTrue(meta.titles.isEmpty())
        MetadataField.entries.forEach { assertEquals(meta.provenanceOf(it), Provenance.DEFAULT, it.name) }
    }

    @Test
    fun createMakesADifferentIdentifierEachTime() {
        assertFalse(BookMetadata.create().identifier == BookMetadata.create().identifier)
    }

    @Test
    fun mainTitleIsPreferred() {
        val meta = base().copy(titles = listOf(Title("Sub", titleType = "subtitle"), Title("Main", titleType = "main")))
        assertEquals(meta.title, "Main")
        assertEquals(base().copy(titles = listOf(Title("Only"))).title, "Only")
        assertNull(base().title)
    }

    @Test
    fun validateReportsMissingRequiredFields() {
        val problems = base().copy(languages = emptyList()).validate()
        assertEquals(problems.filter { it.severity == Severity.ERROR }.map { it.field }, listOf("title"))
        assertEquals(problems.filter { it.severity == Severity.WARNING }.map { it.field }, listOf("creator", "language"))
    }

    @Test
    fun validateAcceptsCompleteMetadata() {
        val meta = base().copy(titles = listOf(Title("Book")), creators = listOf(Creator("Ann Author")), dateCopyrighted = "1999")
        assertEquals(meta.validate(), emptyList<MetadataProblem>())
    }

    @Test
    fun validateRejectsBadDates() {
        val meta = base().copy(titles = listOf(Title("Book")), dateCopyrighted = "March 1999", source = SourceInfo(date = "99"))
        assertEquals(meta.validate().filter { it.severity == Severity.ERROR }.map { it.field }, listOf("dateCopyrighted", "source date"))
    }

    @Test
    fun w3cDates() {
        listOf("1999", "1999-03", "1999-03-04", "2026-12-08T15:00:00Z", "2026-12-08T15:00+01:00")
            .forEach { assertTrue(BookMetadata.isW3cDate(it), it) }
        listOf("", "99", "1999/03/04", "March 1999", "1999-3-4").forEach { assertFalse(BookMetadata.isW3cDate(it), it) }
    }

    @Test
    fun mergeFillsEmptyFieldsAndRecordsProvenance() {
        val imported = BookMetadata(
            identifier = "urn:isbn:9780000000002",
            titles = listOf(Title("Imported")),
            source = SourceInfo(isbn = "9780000000002"),
            provenance = mapOf(MetadataField.TITLES to Provenance.IMPORTED, MetadataField.SOURCE to Provenance.IMPORTED),
        )
        val merged = base().merge(imported)
        assertEquals(merged.identifier, base().identifier, "the identifier is never replaced")
        assertEquals(merged.title, "Imported")
        assertEquals(merged.source.isbn, "9780000000002")
        assertEquals(merged.provenanceOf(MetadataField.TITLES), Provenance.IMPORTED)
        assertEquals(merged.date, "2026-12-08", "a field the incoming metadata lacks is kept")
        assertEquals(merged.languages, listOf("en"))
    }

    @Test
    fun sourceIsMergedPartByPart() {
        val current = base().copy(source = SourceInfo(isbn = "9780306406157", publisher = "Harper"))
        val incoming = base().copy(source = SourceInfo(date = "1851"))
        assertEquals(current.merge(incoming).source, SourceInfo(isbn = "9780306406157", publisher = "Harper", date = "1851"))
    }

    @Test
    fun mergeNeverOverwritesAStrongerSource() {
        val edited = base().copy(titles = listOf(Title("Typed by user"))).withProvenance(MetadataField.TITLES, Provenance.USER)
        val lookup = base().copy(titles = listOf(Title("From lookup")), creators = listOf(Creator("Looked Up")))
            .withProvenance(MetadataField.TITLES, Provenance.LOOKUP)
            .withProvenance(MetadataField.CREATORS, Provenance.LOOKUP)
        val merged = edited.merge(lookup)
        assertEquals(merged.title, "Typed by user")
        assertEquals(merged.provenanceOf(MetadataField.TITLES), Provenance.USER)
        assertEquals(merged.creators, listOf(Creator("Looked Up")))
    }

    @Test
    fun userValuesReplaceEarlierUserValues() {
        val first = base().copy(rights = "old").withProvenance(MetadataField.RIGHTS, Provenance.USER)
        val second = base().copy(rights = "new").withProvenance(MetadataField.RIGHTS, Provenance.USER)
        assertEquals(first.merge(second).rights, "new")
    }

    @Test
    fun mergeOnlyTakesChosenFields() {
        val lookup = base().copy(titles = listOf(Title("T")), publisher = "P")
            .withProvenance(MetadataField.TITLES, Provenance.LOOKUP)
            .withProvenance(MetadataField.PUBLISHER, Provenance.LOOKUP)
        val merged = base().merge(lookup, setOf(MetadataField.PUBLISHER))
        assertTrue(merged.titles.isEmpty())
        assertEquals(merged.publisher, "P")
    }

    @Test
    fun mergeAddsOnlyNewExtras() {
        val current = base().copy(extra = listOf(ExtraMeta("a11y:producer", "Kept")))
        val incoming = base().copy(extra = listOf(ExtraMeta("a11y:producer", "Ignored"), ExtraMeta("dc:coverage", "Added")))
        assertEquals(current.merge(incoming).extra, listOf(ExtraMeta("a11y:producer", "Kept"), ExtraMeta("dc:coverage", "Added")))
        assertTrue(ExtraMeta("dc:coverage", "x").isDublinCore)
        assertFalse(ExtraMeta("a11y:producer", "x").isDublinCore)
    }

    @Test
    fun brailleLanguageComesFromTheFirstLanguageTable() {
        assertEquals(BookMetadata.brailleLanguageOf("en-ueb-g2.ctb"), "en-Brai")
        assertEquals(BookMetadata.brailleLanguageOf("us-table.dis,es-g1.ctb"), "es-Brai", "display tables are skipped")
        assertEquals(BookMetadata.brailleLanguageOf("C:\\bb\\quotesTables\\UEB-quotes-double.cti, /x/UEB-bb-exceptions.ctb,en-ueb-g1.ctb"), "en-Brai")
        assertEquals(BookMetadata.brailleLanguageOf("chr-us-g1.ctb"), "chr-Brai")
        assertNull(BookMetadata.brailleLanguageOf("nemeth.ctb"))
    }

    @Test
    fun defaultLanguageFollowsTheTableButNeverReplacesAChosenOne() {
        val fresh = BookMetadata.create(emptyList(), clock, uuid)
        assertEquals(fresh.withDefaultLanguage("en-ueb-g2.ctb").languages, listOf("en-Brai"))
        assertEquals(fresh.withDefaultLanguage("en-ueb-g2.ctb").withDefaultLanguage("es-g2.ctb").languages, listOf("es-Brai"))
        val chosen = fresh.copy(languages = listOf("fr-Brai")).withProvenance(MetadataField.LANGUAGES, Provenance.USER)
        assertEquals(chosen.withDefaultLanguage("en-ueb-g2.ctb").languages, listOf("fr-Brai"))
        assertEquals(fresh.withDefaultLanguage("nemeth.ctb"), fresh, "no language table, nothing changes")
    }

    @Test
    fun defaultsGiveTitleFromFileNameAndUnknownCreator() {
        val fresh = BookMetadata.create(emptyList(), clock, uuid)
        val filled = fresh.withDefaults("Chapter 5")
        assertEquals(filled.titles, listOf(Title("Chapter 5", titleType = "main")))
        assertEquals(filled.creators, listOf(Creator("Unknown")))
        assertEquals(filled.provenanceOf(MetadataField.TITLES), Provenance.DEFAULT)
        assertTrue(filled.validate().none { it.severity == Severity.ERROR }, "a book with defaults is valid")
        assertEquals(filled.withDefaults("Moby Dick").title, "Moby Dick", "a default title follows the file name")
        assertEquals(filled.withDefaults(null).title, "Chapter 5")
    }

    @Test
    fun defaultsNeverReplaceRealValues() {
        val imported = BookMetadata.create(emptyList(), clock, uuid)
            .merge(BookMetadata("", titles = listOf(Title("Real Title")), creators = listOf(Creator("Real Author")),
                provenance = mapOf(MetadataField.TITLES to Provenance.IMPORTED, MetadataField.CREATORS to Provenance.IMPORTED)))
        assertEquals(imported.withDefaults("file name"), imported)
        val defaulted = BookMetadata.create(emptyList(), clock, uuid).withDefaults("file name")
        val merged = defaulted.merge(imported)
        assertEquals(merged.title, "Real Title", "an import replaces the default title")
        assertEquals(merged.creators, listOf(Creator("Real Author")), "and the Unknown creator")
    }
}
