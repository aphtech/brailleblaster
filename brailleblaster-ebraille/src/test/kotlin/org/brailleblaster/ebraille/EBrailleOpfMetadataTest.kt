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

import nu.xom.Element
import org.brailleblaster.metadata.BookMetadata
import org.brailleblaster.metadata.Creator
import org.brailleblaster.metadata.ExtraMeta
import org.brailleblaster.metadata.MetadataField
import org.brailleblaster.metadata.Provenance
import org.brailleblaster.metadata.Severity
import org.brailleblaster.metadata.SourceInfo
import org.brailleblaster.metadata.Title
import org.brailleblaster.utils.xml.DC_NS
import org.testng.Assert.assertEquals
import org.testng.Assert.assertTrue
import org.testng.annotations.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class EBrailleOpfMetadataTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-09T15:30:45.123Z"), ZoneOffset.UTC)
    private val values = ExportValues("6", "none", clock)
    private val table = "UEB-quotes-double.cti,en-ueb-g2.ctb"

    private val complete = EBrailleMetadata(completeTranscription = true, producers = listOf("APH")).applyTo(
        BookMetadata(
            identifier = "urn:uuid:1",
            titles = listOf(Title("Sample", titleType = "main")),
            creators = listOf(Creator("Author One", role = "aut")),
            dateCopyrighted = "2004",
            source = SourceInfo(isbn = "9780132027793", publisher = "Pearson", date = "2004"),
            provenance = mapOf(MetadataField.TITLES to Provenance.USER),
        )
    )

    @Test
    fun completeBookHasNoErrors() {
        assertEquals(EBrailleOpfMetadata.problems(complete, table), emptyList<Any>())
    }

    @Test
    fun undescribedImagesInACompleteTranscriptionAreAWarning() {
        val problems = EBrailleOpfMetadata.problems(complete, table, undescribedImages = 3)
        assertEquals(problems.map { it.field to it.severity }, listOf("completeTranscription" to Severity.WARNING))
        assertTrue(problems.single().message.startsWith("3 images have no description"), problems.single().message)
    }

    @Test
    fun undescribedImagesInAnIncompleteTranscriptionAreFine() {
        val incomplete = EBrailleMetadata(completeTranscription = false, producers = listOf("APH")).applyTo(complete)
        assertEquals(EBrailleOpfMetadata.problems(incomplete, table, undescribedImages = 3), emptyList<Any>())
    }

    @Test
    fun missingValuesAreErrors() {
        val fields = EBrailleOpfMetadata.problems(BookMetadata(identifier = "urn:uuid:1"), "nemeth.ctb")
            .filter { it.severity == Severity.ERROR }.map { it.field }.toSet()
        assertEquals(fields, setOf("title", "creator", "language", "dateCopyrighted", "producer", "completeTranscription", "brailleSystem"))
    }

    @Test
    fun writesEveryRequiredValue() {
        val m = EBrailleOpfMetadata.write(complete, table, values)
        assertEquals(dc(m, "identifier"), listOf("urn:uuid:1"))
        assertEquals(dc(m, "title"), listOf("Sample"))
        assertEquals(dc(m, "creator"), listOf("Author One"))
        assertEquals(dc(m, "language"), listOf("en-Brai"))
        assertEquals(dc(m, "format"), listOf("eBraille 1.0"))
        assertEquals(dc(m, "date"), listOf("2026-12-09"))
        assertEquals(meta(m, "dcterms:modified"), listOf("2026-12-09T15:30:45Z"))
        assertEquals(meta(m, "dcterms:dateCopyrighted"), listOf("2004"))
        assertEquals(meta(m, "a11y:brailleSystem"), listOf("UEB grade2"))
        assertEquals(meta(m, "a11y:brailleCellType"), listOf("6"))
        assertEquals(meta(m, "a11y:completeTranscription"), listOf("true"))
        assertEquals(meta(m, "a11y:producer"), listOf("APH"))
        assertEquals(meta(m, "a11y:tactileGraphics"), listOf("none"))
        assertEquals(dc(m, "source"), listOf("urn:isbn:9780132027793"))
        assertEquals(meta(m, "dcterms:publisher"), listOf("Pearson"))
        assertEquals(meta(m, "role"), listOf("aut"))
    }

    @Test
    fun leavesOutWhatEBrailleDoesNotDefine() {
        val book = complete.copy(extra = complete.extra + listOf(
            ExtraMeta("a11y:cellType", "6"), ExtraMeta("a11y:dateTranscribed", "1970"),
            ExtraMeta("nimas:sourceEdition", "1"), ExtraMeta("dcterms:modified", "2000-01-01T00:00:00Z"),
        ))
        val m = EBrailleOpfMetadata.write(book, table, values)
        val properties = m.childElements.mapNotNull { it.getAttributeValue("property") }
        assertTrue(properties.none { it.startsWith("bb:") || it.startsWith("nimas:") }, properties.toString())
        assertTrue("a11y:cellType" !in properties && "a11y:dateTranscribed" !in properties, properties.toString())
        assertEquals(meta(m, "dcterms:modified"), listOf("2026-12-09T15:30:45Z"))
    }

    @Test
    fun sourceWithoutIsbnIsLeftOut() {
        val m = EBrailleOpfMetadata.write(complete.copy(source = SourceInfo(publisher = "Pearson")), table, values)
        assertEquals(dc(m, "source"), emptyList<String>())
        assertEquals(meta(m, "dcterms:publisher"), emptyList<String>())
    }

    @Test
    fun storedValuesWinOverDerivedOnes() {
        val book = EBrailleMetadata(listOf("UEB grade1", "UEB grade2"), false, listOf("APH")).applyTo(complete)
            .copy(date = "2025-01-02", languages = listOf("en-US"))
            .withProvenance(MetadataField.LANGUAGES, Provenance.IMPORTED)
        val m = EBrailleOpfMetadata.write(book, table, values)
        assertEquals(meta(m, "a11y:brailleSystem"), listOf("UEB grade1", "UEB grade2"))
        assertEquals(meta(m, "a11y:completeTranscription"), listOf("false"))
        assertEquals(dc(m, "date"), listOf("2025-01-02"))
        assertEquals(dc(m, "language"), listOf("en-Brai-US"))
    }

    @Test
    fun brailleLanguageTags() {
        assertEquals(EBrailleOpfMetadata.brailleLanguageTag("en"), "en-Brai")
        assertEquals(EBrailleOpfMetadata.brailleLanguageTag("en-US"), "en-Brai-US")
        assertEquals(EBrailleOpfMetadata.brailleLanguageTag("en-Latn-US"), "en-Brai-US")
        assertEquals(EBrailleOpfMetadata.brailleLanguageTag("en-Brai"), "en-Brai")
        assertEquals(EBrailleOpfMetadata.brailleLanguageTag("fr_CA"), "fr-Brai-CA")
    }

    private fun dc(m: Element, name: String) = m.childElements.filter { it.namespaceURI == DC_NS && it.localName == name }.map { it.value }

    private fun meta(m: Element, property: String) = m.childElements.filter { it.getAttributeValue("property") == property }.map { it.value }
}
