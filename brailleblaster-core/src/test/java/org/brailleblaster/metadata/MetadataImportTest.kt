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

import nu.xom.Builder
import nu.xom.Document
import org.brailleblaster.utd.internal.xml.XMLHandler
import org.testng.Assert.assertEquals
import org.testng.Assert.assertNull
import org.testng.Assert.assertTrue
import org.testng.annotations.Test
import java.io.StringReader
import java.nio.file.Path

class MetadataImportTest {
    /** Loaded the way the importers load books, without fetching DTDs. */
    private fun resource(name: String): Document =
        XMLHandler().load(Path.of(javaClass.getResource(name)!!.toURI()))

    private fun parse(xml: String): Document = Builder().build(StringReader(xml))

    @Test
    fun nimasOpf2() {
        val meta = MetadataImport.fromOpf(resource("/nimasbaseline/Ch24GtDep.opf"))
        assertEquals(meta.title, "Chapter 24: The Great Depression")
        assertEquals(meta.creators, listOf(Creator("CAST, Inc.")))
        assertEquals(meta.languages, listOf("en"))
        assertEquals(meta.subjects, listOf("Social Studies"))
        assertTrue(meta.rights!!.startsWith("The only legal"))
        assertEquals(meta.dateCopyrighted, "2004", "read from the x-metadata meta")
        assertEquals(meta.source, SourceInfo(date = "2004-12-17"), "N/A publisher is dropped; no ISBN in this file")
        assertEquals(meta.provenanceOf(MetadataField.TITLES), Provenance.IMPORTED)
        assertEquals(meta.provenanceOf(MetadataField.PUBLISHER), Provenance.DEFAULT)
    }

    @Test
    fun epubOpf3() {
        val meta = MetadataImport.fromOpf(resource("/epubbaseline/multi-title-metadata.opf"))
        assertEquals(meta.titles.map { it.titleType }, listOf("main", "subtitle", "alternate"))
        assertNull(meta.source.isbn, "the fixture's urn:isbn has a wrong check digit, so it is not trusted")
        assertEquals(meta.source.date, "1851-10-18")
        assertEquals(meta.extra, emptyList<ExtraMeta>(), "the source's own extra metadata is not carried over")
    }

    @Test
    fun epubIsbnIdentifierBecomesTheSource() {
        val meta = MetadataImport.fromOpf(parse(
            """<package xmlns="http://www.idpf.org/2007/opf"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
              <dc:identifier id="pub-id">urn:isbn:978-0-306-40615-7</dc:identifier><dc:title>T</dc:title>
              <dc:publisher>Print House</dc:publisher></metadata></package>"""
        ))
        assertEquals(meta.source, SourceInfo(isbn = "9780306406157", publisher = "Print House"))
        assertNull(meta.publisher, "the print publisher is not the braille publisher")
    }

    @Test
    fun dtbookHead() {
        val meta = MetadataImport.fromHeadMetas(resource("/nimasbaseline/NIMASXMLGtDepJan2009_valid3.xml"))
        assertEquals(meta.title, "Valentin Haüy - the father of the education for the blind")
        assertEquals(meta.creators, listOf(Creator("Beatrice Christensen Sköld")))
        assertEquals(meta.languages, listOf("en-GB"))
        assertEquals(meta.source, SourceInfo(publisher = "TPB", date = "2006-03-23"))
    }

    @Test
    fun isbnFromDtbookSourceMetas() {
        // The head of a NIMAS chemistry textbook: its ISBNs are dc:Source values, not identifiers
        val meta = MetadataImport.fromHeadMetas(parse(
            """<dtbook><head>
              <meta name="dc:Title" content="Chemistry"/>
              <meta name="dc:Creator" content="Antony C. Wilbraham"/>
              <meta name="dc:Creator" content="Dennis D. Staley"/>
              <meta name="dc:Publisher" content="Pearson Education"/>
              <meta name="dc:Date" content="2012-05-28"/>
              <meta name="dc:Source" scheme="ISBN" content="0132525763"/>
              <meta name="dc:Source" scheme="ISBN" content="9780132525763"/>
            </head></dtbook>"""
        ))
        assertEquals(meta.source, SourceInfo(isbn = "9780132525763", publisher = "Pearson Education", date = "2012-05-28"))
        assertEquals(meta.creators.size, 2)
    }

    @Test
    fun isbnFoundAmongSeveralIdentifiers() {
        val meta = MetadataImport.fromHeadMetas(parse(
            """<dtbook><head><meta name="dc:Identifier" content="C00000"/><meta name="dc:Identifier" content="ISBN 0-306-40615-2"/></head></dtbook>"""
        ))
        assertEquals(meta.source.isbn, "0306406152")
    }

    @Test
    fun nothingToImport() {
        val meta = MetadataImport.fromHeadMetas(parse("<dtbook><head/></dtbook>"))
        assertTrue(meta.titles.isEmpty())
        assertNull(meta.source.isbn)
        val merged = BookMetadata.create().merge(meta)
        assertEquals(merged, BookMetadata.create().copy(identifier = merged.identifier, date = merged.date))
    }

    @Test
    fun mergingKeepsTheBrailleIdentifier() {
        val base = BookMetadata.create()
        val merged = base.merge(MetadataImport.fromOpf(resource("/epubbaseline/multi-title-metadata.opf")))
        assertEquals(merged.identifier, base.identifier)
        assertEquals(merged.title, "Moby-Dick")
    }

    @Test
    fun docxCorePropertiesGiveTitleAndDescriptionButNotTheFilesAuthor() {
        val meta = MetadataImport.fromDocxCoreProperties(parse("""
            <cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties"
                xmlns:dc="http://purl.org/dc/elements/1.1/">
              <dc:title> The Old Man and the Sea </dc:title>
              <dc:description>A short novel</dc:description>
              <dc:creator>transcriber</dc:creator>
              <dc:subject></dc:subject>
            </cp:coreProperties>""".trimIndent()))
        assertEquals(meta.title, "The Old Man and the Sea")
        assertEquals(meta.description, "A short novel")
        assertTrue(meta.creators.isEmpty())
        assertEquals(meta.provenanceOf(MetadataField.TITLES), Provenance.IMPORTED)
    }
}
