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

import nu.xom.Document
import nu.xom.Element
import org.brailleblaster.utd.internal.xml.FastXPath
import org.brailleblaster.utils.xml.DC_NS
import org.brailleblaster.utils.xml.OPF_NS

/**
 * Reads a source book's metadata (EPUB/NIMAS OPF, or the `meta name="dc:..."` entries of a DTBook
 * or BBX head) as [BookMetadata] with [Provenance.IMPORTED].
 *
 * The source describes the print book, so its identifier, publisher and date go into
 * [BookMetadata.source]; the braille edition keeps its own identifier. The result is meant to be
 * merged into existing metadata: `BookMetadata.create().merge(imported)`.
 */
object MetadataImport {
    private const val PLACEHOLDER_ID = ""

    /** Metadata from an OPF package document, version 2 (NIMAS, `dc-metadata`) or 3 (EPUB). */
    fun fromOpf(opf: Document): BookMetadata {
        val metadata = FastXPath.descendant(opf).filterIsInstance<Element>().firstOrNull { it.localName == "metadata" }
            ?: return empty()
        val flat = Element("metadata", OPF_NS)
        FastXPath.descendant(metadata).filterIsInstance<Element>()
            .mapNotNull { e ->
                when {
                    e.namespaceURI == DC_NS -> e.copy()
                    e.localName != "meta" -> null
                    e.getAttributeValue("property") != null -> e.copy()
                    // OPF 2 / NIMAS x-metadata: <meta name="DCTERMS.date.dateCopyrighted" content="2004"/>
                    e.getAttributeValue("name").equals("DCTERMS.date.dateCopyrighted", ignoreCase = true) ->
                        e.getAttributeValue("content")?.let { propertyMeta("dcterms:dateCopyrighted", it) }
                    else -> null
                }
            }
            .forEach { flat.appendChild(it) }
        return fromFlatOpf(flat)
    }

    private fun propertyMeta(property: String, value: String) = Element("meta", OPF_NS).apply {
        addAttribute(nu.xom.Attribute("property", property))
        appendChild(value)
    }

    /** NIMAS files often say "N/A" instead of leaving a field out. */
    private fun isPlaceholder(value: String) = value.isBlank() || value.trim().equals("N/A", ignoreCase = true)

    /** Metadata from the `<meta name="dc:Title" content="..."/>` entries of a DTBook or BBX head. */
    fun fromHeadMetas(doc: Document): BookMetadata {
        val metas = FastXPath.descendant(doc).filterIsInstance<Element>()
            .filter { it.localName == "meta" && (it.parent as? Element)?.localName == "head" }
            .mapNotNull { meta ->
                val name = meta.getAttributeValue("name") ?: return@mapNotNull null
                val content = meta.getAttributeValue("content")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                name.takeIf { it.startsWith("dc:", ignoreCase = true) }?.let { it.substring(3).lowercase() to content }
            }.toList()
        if (metas.isEmpty()) return empty()
        val flat = Element("metadata", OPF_NS).apply {
            metas.forEach { (name, content) -> appendChild(Element("dc:$name", DC_NS).apply { appendChild(content) }) }
        }
        return fromFlatOpf(flat)
    }

    /**
     * Metadata from a DOCX's `docProps/core.xml`: the title and description only. Word fills
     * `dc:creator` with the name of whoever made the file, usually the transcriber, not the book's
     * author, so it is not read.
     */
    fun fromDocxCoreProperties(core: Document): BookMetadata {
        val wanted = setOf("title", "description")
        val flat = Element("metadata", OPF_NS)
        FastXPath.descendant(core).filterIsInstance<Element>()
            .filter { it.namespaceURI == DC_NS && it.localName in wanted && it.value.isNotBlank() }
            .forEach { flat.appendChild(Element("dc:${it.localName}", DC_NS).apply { appendChild(it.value.trim()) }) }
        return fromFlatOpf(flat)
    }

    private fun empty() = BookMetadata(identifier = PLACEHOLDER_ID)

    private fun fromFlatOpf(flat: Element): BookMetadata {
        flat.childElements.filter { isPlaceholder(it.value) }.forEach { it.detach() }
        val read = MetadataOpf.read(flat) { PLACEHOLDER_ID }
        val identifiers = listOf(read.identifier) + read.extra.filter { it.property == "dc:identifier" }.map { it.value }
        // A DTBook head names the print book's ISBNs as plain dc:Source values (scheme="ISBN"), often both forms
        val sources = read.extra.filter { it.property == "dc:source" }.map { it.value }
        val isbns = (identifiers + sources).mapNotNull { Isbn.normalize(it) }
        val dates = read.extra.filter { it.property == "dc:date" }.map { it.value }
        val source = SourceInfo(
            isbn = (isbns.firstOrNull { it.length == 13 } ?: isbns.firstOrNull()) ?: read.source.isbn,
            publisher = read.publisher ?: read.source.publisher,
            date = (listOfNotNull(read.date) + dates).firstOrNull { BookMetadata.isW3cDate(it) } ?: read.source.date,
        )
        val imported = BookMetadata(
            identifier = PLACEHOLDER_ID,
            titles = read.titles.filter { it.value.isNotBlank() },
            creators = read.creators.filter { it.name.isNotBlank() },
            languages = read.languages.filter { it.isNotBlank() },
            dateCopyrighted = read.dateCopyrighted?.takeIf { BookMetadata.isW3cDate(it) },
            source = source,
            rights = read.rights,
            subjects = read.subjects.filter { it.isNotBlank() },
            description = read.description,
        )
        return MetadataField.entries.filter { imported.hasValue(it) }
            .fold(imported) { acc, field -> acc.withProvenance(field, Provenance.IMPORTED) }
    }
}
