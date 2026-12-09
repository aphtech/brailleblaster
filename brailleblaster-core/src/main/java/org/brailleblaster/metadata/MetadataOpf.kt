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

import nu.xom.Attribute
import nu.xom.Element
import org.brailleblaster.utils.xml.DC_NS
import org.brailleblaster.utils.xml.OPF_NS

/**
 * Converts [BookMetadata] to and from an OPF 3 `<metadata>` element.
 *
 * Every entry the reader does not model is kept as [ExtraMeta] and written back, so metadata added
 * by other modules or tools survives a round trip. Refinements of titles, creators and the source
 * are re-pointed at the ids the writer gives those elements.
 */
object MetadataOpf {
    const val UNIQUE_IDENTIFIER_ID = "bookid"
    const val SOURCE_ID = "src"
    const val PROVENANCE_PROPERTY = "bb:provenance"
    private val WHITE_SPACE = Regex("""\s+""")

    /** OPF `prefix` declaration for the properties this writer uses that OPF does not predefine. */
    const val PREFIXES = "bb: http://brailleblaster.org/ns/package#"

    private const val XML_NS = "http://www.w3.org/XML/1998/namespace"
    private const val ISBN_URN = "urn:isbn:"
    private const val DATE_COPYRIGHTED = "dcterms:dateCopyrighted"
    private const val MODIFIED = "dcterms:modified"

    fun write(meta: BookMetadata): Element = Element("metadata", OPF_NS).apply {
        addNamespaceDeclaration("dc", DC_NS)
        writeElements(meta).forEach { appendChild(it) }
    }

    private fun writeElements(meta: BookMetadata): List<Element> = buildList {
        add(dc("identifier", meta.identifier, id = UNIQUE_IDENTIFIER_ID))
        meta.titles.forEachIndexed { i, title ->
            val id = "title-${i + 1}"
            add(dc("title", title.value, id = id, lang = title.lang))
            title.titleType?.let { add(meta("title-type", it, refines = id)) }
        }
        meta.creators.forEachIndexed { i, creator ->
            val id = "creator-${i + 1}"
            add(dc("creator", creator.name, id = id))
            creator.role?.let { add(meta("role", it, refines = id, scheme = "marc:relators")) }
            creator.fileAs?.let { add(meta("file-as", it, refines = id)) }
        }
        meta.languages.forEach { add(dc("language", it)) }
        meta.date?.let { add(dc("date", it)) }
        meta.dateCopyrighted?.let { add(meta(DATE_COPYRIGHTED, it)) }
        if (!meta.source.isEmpty) {
            // The package file keeps a source without an ISBN (publisher/date only) as an empty dc:source.
            add(dc("source", meta.source.isbn?.let { ISBN_URN + it } ?: "", id = SOURCE_ID))
            meta.source.publisher?.let { add(meta("dcterms:publisher", it, refines = SOURCE_ID)) }
            meta.source.date?.let { add(meta("dcterms:date", it, refines = SOURCE_ID)) }
        }
        meta.publisher?.let { add(dc("publisher", it)) }
        meta.rights?.let { add(dc("rights", it)) }
        meta.subjects.forEach { add(dc("subject", it)) }
        meta.description?.let { add(dc("description", it)) }
        meta.extra.forEach { extra ->
            add(
                if (extra.isDublinCore) dc(extra.property.removePrefix("dc:"), extra.value, id = extra.id)
                else meta(extra.property, extra.value, refines = extra.refines, id = extra.id, scheme = extra.scheme)
            )
        }
        meta.provenance.filterValues { it != Provenance.DEFAULT }
            .takeIf { it.isNotEmpty() }
            ?.let { map -> add(meta(PROVENANCE_PROPERTY, map.entries.joinToString(" ") { (f, p) -> "${f.name.lowercase()}=${p.name.lowercase()}" })) }
    }

    /**
     * Reads a `<metadata>` element. When it has no identifier, [newIdentifier] supplies one.
     * Only direct children are read; OPF 2 `meta name=... content=...` entries are ignored.
     */
    fun read(metadata: Element, newIdentifier: () -> String = { BookMetadata.newIdentifier() }): BookMetadata {
        val reader = Reader(metadata.childElements.toList())
        return reader.read(newIdentifier)
    }

    private class Reader(private val elements: List<Element>) {
        private val used = mutableSetOf<Element>()
        /** Original id -> id the writer will give the element, for re-pointing extra refinements. */
        private val idMap = mutableMapOf<String, String>()

        private val metas = elements.filter { it.localName == "meta" && it.getAttributeValue("property") != null }

        private fun dcAll(name: String) = elements.filter { it.namespaceURI == DC_NS && it.localName.equals(name, ignoreCase = true) }

        private fun refinement(id: String?, property: String): String? =
            id?.let { metas.firstOrNull { m -> m.getAttributeValue("refines") == "#$id" && m.getAttributeValue("property") == property } }
                ?.also { used += it }?.let { clean(it.value) }

        private fun topMeta(property: String): Element? =
            metas.firstOrNull { it.getAttributeValue("property") == property && it.getAttributeValue("refines") == null }

        private fun take(e: Element): String = clean(e.value).also { used += e }

        private fun mapId(e: Element, newId: String) {
            e.getAttributeValue("id")?.let { idMap[it] = newId }
        }

        fun read(newIdentifier: () -> String): BookMetadata {
            val identifiers = dcAll("identifier")
            val identifier = (identifiers.firstOrNull { it.getAttributeValue("id") == UNIQUE_IDENTIFIER_ID } ?: identifiers.firstOrNull())
                ?.also { mapId(it, UNIQUE_IDENTIFIER_ID) }?.let { take(it) }?.takeIf { it.isNotBlank() }

            val titles = dcAll("title").mapIndexed { i, e ->
                mapId(e, "title-${i + 1}")
                Title(take(e), e.getAttributeValue("lang", XML_NS), refinement(e.getAttributeValue("id"), "title-type"))
            }
            val creators = dcAll("creator").mapIndexed { i, e ->
                mapId(e, "creator-${i + 1}")
                val id = e.getAttributeValue("id")
                Creator(take(e), refinement(id, "role"), refinement(id, "file-as"))
            }
            val source = dcAll("source").firstOrNull { clean(it.value).let { v -> v.isEmpty() || v.startsWith(ISBN_URN, ignoreCase = true) } }
                ?.let { e ->
                    mapId(e, SOURCE_ID)
                    val id = e.getAttributeValue("id")
                    SourceInfo(
                        isbn = take(e).let { if (it.length > ISBN_URN.length) it.substring(ISBN_URN.length) else null },
                        publisher = refinement(id, "dcterms:publisher"),
                        date = refinement(id, "dcterms:date"),
                    )
                } ?: SourceInfo()

            val meta = BookMetadata(
                identifier = identifier ?: newIdentifier(),
                titles = titles,
                creators = creators,
                languages = dcAll("language").map { take(it) },
                date = dcAll("date").firstOrNull()?.let { take(it) },
                dateCopyrighted = topMeta(DATE_COPYRIGHTED)?.let { take(it) },
                source = source,
                publisher = dcAll("publisher").firstOrNull()?.let { take(it) },
                rights = dcAll("rights").firstOrNull()?.let { take(it) },
                subjects = dcAll("subject").map { take(it) },
                description = dcAll("description").firstOrNull()?.let { take(it) },
                provenance = topMeta(PROVENANCE_PROPERTY)?.let { parseProvenance(take(it)) } ?: emptyMap(),
            )
            topMeta(MODIFIED)?.let { used += it } // computed when exporting, never stored
            return meta.copy(extra = extras())
        }

        private fun extras(): List<ExtraMeta> = elements
            .filter { it !in used }
            .mapNotNull { e ->
                when {
                    e.namespaceURI == DC_NS -> ExtraMeta("dc:${e.localName.lowercase()}", clean(e.value), id = e.getAttributeValue("id"))
                    e in metas -> ExtraMeta(
                        property = e.getAttributeValue("property"),
                        value = clean(e.value),
                        refines = e.getAttributeValue("refines")?.removePrefix("#")?.let { idMap[it] ?: it },
                        id = e.getAttributeValue("id"),
                        scheme = e.getAttributeValue("scheme"),
                    )
                    else -> null
                }
            }

        /**
         * A value with its white space collapsed: a package file wraps long values onto several
         * lines, and editors re-indent them, so line breaks and indentation are not part of a value.
         */
        private fun clean(value: String): String = value.trim().replace(WHITE_SPACE, " ")

        private fun parseProvenance(value: String): Map<MetadataField, Provenance> = value.split(' ')
            .mapNotNull { pair ->
                val (f, p) = pair.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
                val field = MetadataField.entries.firstOrNull { it.name.equals(f, ignoreCase = true) }
                val source = Provenance.entries.firstOrNull { it.name.equals(p, ignoreCase = true) }
                if (field != null && source != null) field to source else null
            }.toMap()
    }

    private fun dc(name: String, value: String, id: String? = null, lang: String? = null) = Element("dc:$name", DC_NS).apply {
        id?.let { addAttribute(Attribute("id", it)) }
        lang?.let { addAttribute(Attribute("xml:lang", XML_NS, it)) }
        appendChild(value)
    }

    private fun meta(property: String, value: String, refines: String? = null, id: String? = null, scheme: String? = null) =
        Element("meta", OPF_NS).apply {
            addAttribute(Attribute("property", property))
            refines?.let { addAttribute(Attribute("refines", "#$it")) }
            id?.let { addAttribute(Attribute("id", it)) }
            scheme?.let { addAttribute(Attribute("scheme", it)) }
            appendChild(value)
        }
}
