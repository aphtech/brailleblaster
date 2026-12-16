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

import nu.xom.Attribute
import nu.xom.Element
import org.brailleblaster.metadata.BookMetadata
import org.brailleblaster.metadata.MetadataOpf
import org.brailleblaster.metadata.MetadataProblem
import org.brailleblaster.metadata.Severity
import org.brailleblaster.metadata.SourceInfo
import org.brailleblaster.utils.xml.DC_NS
import org.brailleblaster.utils.xml.OPF_NS
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Values eBraille computes from what is exported, never stored with the book. */
data class ExportValues(
    /** `a11y:brailleCellType`: "6", "8", "6, 8" or "8, 6". */
    val brailleCellType: String,
    /** `a11y:tactileGraphics`: "none" or formats such as "PNG, SVG", most used first. */
    val tactileGraphics: String,
    val clock: Clock = Clock.systemUTC(),
)

/**
 * Writes a book's [BookMetadata] as the `<metadata>` of an eBraille 1.0 package document, and
 * checks that it has everything eBraille requires (eBraille 1.0, §5.3).
 */
object EBrailleOpfMetadata {
    const val FORMAT = "eBraille 1.0"

    /**
     * Prefixes EPUB reserves, which need no `prefix` declaration. Extra metas under any other prefix
     * (BrailleBlaster's own `bb:` among them) are not written.
     */
    private val RESERVED_PREFIXES = setOf("a11y", "dcterms", "marc", "media", "onix", "rendition", "schema", "xsd", "msv", "prism")

    /** Properties this writer computes or writes itself, so a stored copy is never written. */
    private val COMPUTED = setOf(
        "a11y:brailleCellType", "a11y:cellType", "a11y:tactileGraphics", "a11y:dateTranscribed",
        "dcterms:modified", "dc:format", "dc:date",
    ) + setOf(EBrailleMetadata.BRAILLE_SYSTEM, EBrailleMetadata.COMPLETE_TRANSCRIPTION, EBrailleMetadata.PRODUCER)

    /**
     * Problems that stop an eBraille export ([Severity.ERROR]) or that the user should know about.
     * [undescribedImages] is how many of the book's images have no description or alt text.
     */
    fun problems(metadata: BookMetadata, translationTables: String?, undescribedImages: Int = 0): List<MetadataProblem> {
        val book = metadata.withDefaultLanguage(translationTables.orEmpty())
        val ebraille = EBrailleMetadata.from(book)
        return buildList {
            // eBraille requires a creator and a language, which core only warns about
            addAll(book.validate().filterNot { it.field == "creator" || it.field == "language" })
            if (book.creators.none { it.name.isNotBlank() }) add(error("creator", "The book has no author or creator."))
            if (book.languages.none { it.isNotBlank() }) add(error("language", "The book has no language."))
            if (book.dateCopyrighted.isNullOrBlank()) add(error("dateCopyrighted", "The book has no copyright date (Book tab)."))
            if (ebraille.producers.isEmpty()) add(error("producer", "The book has no producer: who made this braille edition (eBraille tab)."))
            if (ebraille.completeTranscription == null) add(error("completeTranscription", "Say whether this is a complete transcription (eBraille tab)."))
            if (ebraille.brailleSystems.isEmpty() && EBrailleMetadata.brailleSystemOf(translationTables) == null) {
                add(error("brailleSystem", "The braille system is not known from the translation table; enter it (eBraille tab)."))
            }
            if (undescribedImages > 0 && ebraille.completeTranscription == true) {
                val images = if (undescribedImages == 1) "1 image has" else "$undescribedImages images have"
                add(MetadataProblem("completeTranscription", Severity.WARNING,
                    "$images no description, yet this is marked a complete transcription (eBraille tab)."))
            }
            if (book.source.isbn.isNullOrBlank() && !book.source.isEmpty) {
                add(MetadataProblem("source", Severity.WARNING, "The print book's publisher and date are written only with its ISBN."))
            }
        }
    }

    private fun error(field: String, message: String) = MetadataProblem(field, Severity.ERROR, message)

    /** The book's languages, each as a braille language tag (`en-US` becomes `en-Brai-US`). */
    fun languages(metadata: BookMetadata, translationTables: String?): List<String> =
        metadata.withDefaultLanguage(translationTables.orEmpty()).languages
            .map { it.trim() }.filter { it.isNotEmpty() }
            .map { brailleLanguageTag(it) }.distinct()

    /** [tag] with the Braille script subtag: `en` -> `en-Brai`, `en-Latn-US` -> `en-Brai-US`. */
    fun brailleLanguageTag(tag: String): String {
        val parts = tag.split('-', '_').filter { it.isNotEmpty() }
        if (parts.isEmpty()) return tag
        val rest = parts.drop(1)
        val hasScript = rest.firstOrNull()?.let { it.length == 4 && it.all(Char::isLetter) } == true
        return (listOf(parts[0], "Brai") + if (hasScript) rest.drop(1) else rest).joinToString("-")
    }

    /**
     * The `<metadata>` element of the eBraille package document. [problems] should be empty of
     * errors first; a missing value is left out, never invented.
     */
    fun write(metadata: BookMetadata, translationTables: String?, values: ExportValues): Element {
        val ebraille = EBrailleMetadata.from(metadata)
        val now = Instant.now(values.clock).truncatedTo(ChronoUnit.SECONDS)
        val book = metadata.withDefaultLanguage(translationTables.orEmpty()).copy(
            languages = languages(metadata, translationTables),
            // dc:date is the date of this eBraille: kept when the user set one, else today
            date = null,
            // eBraille values must not be empty, and the source's refinements need a dc:source to refine
            source = if (metadata.source.isbn.isNullOrBlank()) SourceInfo() else metadata.source,
            extra = metadata.extra.filter { isWritable(it.property) },
            provenance = emptyMap(),
        )
        val element = MetadataOpf.write(book)
        val date = metadata.date?.takeIf { BookMetadata.isW3cDate(it) } ?: LocalDate.ofInstant(now, java.time.ZoneOffset.UTC).toString()
        val systems = ebraille.brailleSystems.ifEmpty { listOfNotNull(EBrailleMetadata.brailleSystemOf(translationTables)) }
        buildList {
            add(dc("date", date))
            add(dc("format", FORMAT))
            add(meta("dcterms:modified", DateTimeFormatter.ISO_INSTANT.format(now)))
            systems.forEach { add(meta(EBrailleMetadata.BRAILLE_SYSTEM, it)) }
            add(meta("a11y:brailleCellType", values.brailleCellType))
            ebraille.completeTranscription?.let { add(meta(EBrailleMetadata.COMPLETE_TRANSCRIPTION, it.toString())) }
            ebraille.producers.forEach { add(meta(EBrailleMetadata.PRODUCER, it)) }
            add(meta("a11y:tactileGraphics", values.tactileGraphics))
        }.forEach { element.appendChild(it) }
        removeEmptyAndOrphans(element)
        return element
    }

    private fun isWritable(property: String): Boolean {
        if (property in COMPUTED) return false
        val prefix = property.substringBefore(':', missingDelimiterValue = "")
        // No prefix: EPUB's default vocabulary (role, file-as, title-type, ...)
        return prefix.isEmpty() || prefix == "dc" || prefix in RESERVED_PREFIXES
    }

    /** eBraille needs every value non-empty, and a refinement needs the element it refines. */
    private fun removeEmptyAndOrphans(metadata: Element) {
        metadata.childElements.filter { it.value.isBlank() }.forEach { it.detach() }
        val ids = metadata.childElements.mapNotNull { it.getAttributeValue("id") }.toSet()
        metadata.childElements
            .filter { e -> e.getAttributeValue("refines")?.removePrefix("#")?.let { it !in ids } == true }
            .forEach { it.detach() }
    }

    private fun dc(name: String, value: String) = Element("dc:$name", DC_NS).apply { appendChild(value) }

    private fun meta(property: String, value: String) = Element("meta", OPF_NS).apply {
        addAttribute(Attribute("property", property))
        appendChild(value)
    }
}
