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
import nu.xom.Element
import org.brailleblaster.utils.xml.DC_NS
import org.brailleblaster.utils.xml.OPF_NS
import org.testng.Assert.assertEquals
import org.testng.Assert.assertTrue
import org.testng.annotations.Test
import java.io.StringReader

class MetadataOpfTest {
    private val full = BookMetadata(
        identifier = "urn:uuid:00000000-0000-4000-8000-000000000001",
        titles = listOf(Title("Moby-Dick", titleType = "main"), Title("or, the Whale", titleType = "subtitle"), Title("Le Cachalot", lang = "fr")),
        creators = listOf(Creator("Herman Melville", role = "aut", fileAs = "Melville, Herman"), Creator("Ann Editor")),
        languages = listOf("en", "fr"),
        date = "2026-12-08",
        dateCopyrighted = "1851",
        source = SourceInfo(isbn = "9780000000048", publisher = "Harper", date = "1851-10-18"),
        publisher = "APH",
        rights = "All rights reserved",
        subjects = listOf("Whaling", "Sea stories"),
        description = "A novel.",
        extra = listOf(
            ExtraMeta("a11y:producer", "APH"),
            ExtraMeta("dc:coverage", "19th century"),
            ExtraMeta("alternate-script", "白鯨", refines = "title-1"),
        ),
        provenance = mapOf(MetadataField.TITLES to Provenance.USER, MetadataField.SOURCE to Provenance.LOOKUP),
    )

    private fun reparse(e: Element): Element = Builder().build(StringReader(e.toXML())).rootElement

    @Test
    fun roundTripKeepsEveryField() {
        assertEquals(MetadataOpf.read(reparse(MetadataOpf.write(full))), full)
    }

    @Test
    fun roundTripOfMinimalMetadata() {
        val minimal = BookMetadata(identifier = "urn:uuid:x")
        assertEquals(MetadataOpf.read(reparse(MetadataOpf.write(minimal))), minimal)
    }

    @Test
    fun sourceWithoutIsbnRoundTrips() {
        val meta = BookMetadata(identifier = "id", source = SourceInfo(publisher = "Harper"))
        assertEquals(MetadataOpf.read(reparse(MetadataOpf.write(meta))).source, SourceInfo(publisher = "Harper"))
    }

    @Test
    fun writesOpfElementsAndProperties() {
        val xml = MetadataOpf.write(full)
        assertEquals(xml.namespaceURI, OPF_NS)
        val ids = xml.getChildElements("identifier", DC_NS)
        assertEquals(ids.size(), 1)
        assertEquals(ids[0].getAttributeValue("id"), MetadataOpf.UNIQUE_IDENTIFIER_ID)
        val source = xml.getFirstChildElement("source", DC_NS)
        assertEquals(source.value, "urn:isbn:9780000000048")
        assertEquals(source.getAttributeValue("id"), MetadataOpf.SOURCE_ID)
        val properties = xml.getChildElements("meta", OPF_NS).map { it.getAttributeValue("property") to it.getAttributeValue("refines") }
        assertTrue(("dcterms:dateCopyrighted" to null) in properties, properties.toString())
        assertTrue(("dcterms:publisher" to "#src") in properties, properties.toString())
        assertTrue(("title-type" to "#title-1") in properties, properties.toString())
        assertTrue(("role" to "#creator-1") in properties, properties.toString())
        assertTrue(properties.none { it.first == "dcterms:modified" }, "modified is computed when exporting")
    }

    @Test
    fun readsEpubPackageMetadata() {
        val opf = javaClass.getResourceAsStream("/epubbaseline/multi-title-metadata.opf")!!.use { Builder().build(it) }
        val meta = MetadataOpf.read(opf.rootElement.getFirstChildElement("metadata", OPF_NS)) { "unused" }
        assertEquals(meta.identifier, "urn:isbn:9780000000048", "no bookid, so the first identifier is used")
        assertEquals(meta.titles.map { it.value to it.titleType }, listOf("Moby-Dick" to "main", "or, the Whale" to "subtitle", "Moby Dick, ou le Cachalot Blanc" to "alternate"))
        assertEquals(meta.titles[2].lang, "fr")
        assertEquals(meta.creators, listOf(Creator("Herman Melville")))
        assertEquals(meta.date, "1851-10-18")
        assertEquals(meta.languages, listOf("en"))
        assertEquals(meta.extra, listOf(ExtraMeta("dc:identifier", "urn:uuid:1b8e6c0a-4b1e-4c8a-9b0a-0f1a2b3c4d5e")),
            "the second identifier is kept, modified is dropped")
    }

    @Test
    fun extraRefinementsFollowRenumberedIds() {
        val xml = """
            <metadata xmlns="http://www.idpf.org/2007/opf" xmlns:dc="http://purl.org/dc/elements/1.1/">
              <dc:identifier>urn:uuid:1</dc:identifier>
              <dc:title id="t9">Title</dc:title>
              <meta refines="#t9" property="alternate-script" xml:lang="ja">題</meta>
              <meta property="a11y:producer">APH</meta>
              <meta name="cover" content="img"/>
            </metadata>""".trimIndent()
        val meta = MetadataOpf.read(Builder().build(StringReader(xml)).rootElement)
        assertEquals(meta.extra, listOf(ExtraMeta("alternate-script", "題", refines = "title-1"), ExtraMeta("a11y:producer", "APH")))
    }

    @Test
    fun missingIdentifierIsCreated() {
        val xml = """<metadata xmlns="http://www.idpf.org/2007/opf" xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>T</dc:title></metadata>"""
        assertEquals(MetadataOpf.read(Builder().build(StringReader(xml)).rootElement) { "urn:uuid:new" }.identifier, "urn:uuid:new")
    }

    @Test
    fun unknownProvenanceEntriesAreIgnored() {
        val xml = """<metadata xmlns="http://www.idpf.org/2007/opf"><meta property="bb:provenance">titles=user bogus=user rights=nope</meta></metadata>"""
        val meta = MetadataOpf.read(Builder().build(StringReader(xml)).rootElement) { "id" }
        assertEquals(meta.provenance, mapOf(MetadataField.TITLES to Provenance.USER))
    }
}
