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

import java.time.Clock
import java.time.LocalDate
import java.util.UUID

/**
 * Where a metadata value came from. Declared in increasing order of precedence: a value never
 * replaces one that came from a higher-precedence source (see [BookMetadata.merge]).
 */
enum class Provenance { DEFAULT, IMPORTED, LOOKUP, USER }

/** The fields of [BookMetadata] that can be merged, edited and tracked individually. */
enum class MetadataField {
    TITLES, CREATORS, LANGUAGES, DATE, DATE_COPYRIGHTED, SOURCE, PUBLISHER, RIGHTS, SUBJECTS, DESCRIPTION
}

/** One `dc:title`: [titleType] is the EPUB `title-type` refinement ("main", "subtitle", ...). */
data class Title(val value: String, val lang: String? = null, val titleType: String? = null)

/** One `dc:creator`: [role] is a MARC relator code ("aut", "ill", ...), [fileAs] the sort form. */
data class Creator(val name: String, val role: String? = null, val fileAs: String? = null)

/** The print book this braille edition was transcribed from. */
data class SourceInfo(val isbn: String? = null, val publisher: String? = null, val date: String? = null) {
    val isEmpty: Boolean get() = isbn.isNullOrBlank() && publisher.isNullOrBlank() && date.isNullOrBlank()
}

/**
 * A metadata entry BrailleBlaster does not model, kept so it survives a load/save round trip.
 * [property] is either a `meta` property ("a11y:producer") or, for Dublin Core elements BrailleBlaster
 * does not model, the qualified element name ("dc:coverage").
 */
data class ExtraMeta(
    val property: String,
    val value: String,
    val refines: String? = null,
    val id: String? = null,
    val scheme: String? = null,
) {
    val isDublinCore: Boolean get() = property.startsWith("dc:")
}

enum class Severity { ERROR, WARNING }

data class MetadataProblem(val field: String, val severity: Severity, val message: String)

/**
 * Bibliographic metadata of one book, held in memory and saved in the BBZ package file.
 *
 * Only general book fields live here. Format-specific values (for example eBraille's
 * `a11y:*` properties) are carried in [extra] by the module that owns them, and values that are
 * computed when exporting (modified time, cell type, ...) are not stored at all.
 *
 * [identifier] identifies this braille edition. It is created once and never replaced by a merge;
 * the print book's ISBN belongs in [source].
 */
data class BookMetadata(
    val identifier: String,
    val titles: List<Title> = emptyList(),
    val creators: List<Creator> = emptyList(),
    val languages: List<String> = emptyList(),
    /** Publication date of this edition (W3CDTF: YYYY, YYYY-MM or YYYY-MM-DD). */
    val date: String? = null,
    /** Copyright date of the source (W3CDTF, a year is enough). */
    val dateCopyrighted: String? = null,
    val source: SourceInfo = SourceInfo(),
    val publisher: String? = null,
    val rights: String? = null,
    val subjects: List<String> = emptyList(),
    val description: String? = null,
    val extra: List<ExtraMeta> = emptyList(),
    val provenance: Map<MetadataField, Provenance> = emptyMap(),
) {
    /** The main title: the first one typed "main", else the first title. */
    val title: String?
        get() = (titles.firstOrNull { it.titleType == "main" } ?: titles.firstOrNull())?.value

    fun provenanceOf(field: MetadataField): Provenance = provenance[field] ?: Provenance.DEFAULT

    fun hasValue(field: MetadataField): Boolean = !accessorOf(field).isEmpty(this)

    /** Returns a copy with [field] marked as coming from [source]. */
    fun withProvenance(field: MetadataField, source: Provenance): BookMetadata =
        copy(provenance = provenance + (field to source))

    /**
     * Fills fields from [incoming], one field at a time. A field is taken when it is in [fields],
     * [incoming] has a value for it, and the incoming provenance is at least as strong as the
     * current one. The identifier is never taken. Extra entries are added when their property is
     * not already present.
     */
    fun merge(incoming: BookMetadata, fields: Set<MetadataField> = MetadataField.entries.toSet()): BookMetadata {
        val merged = fields
            .filter { incoming.hasValue(it) && incoming.provenanceOf(it) >= provenanceOf(it) }
            .fold(this) { acc, field ->
                accessorOf(field).copyFrom(acc, incoming).withProvenance(field, incoming.provenanceOf(field))
            }
        val knownProperties = extra.map { it.property }.toSet()
        return merged.copy(extra = extra + incoming.extra.filterNot { it.property in knownProperties })
    }

    /**
     * Sets [languages] from [translationTables] (UTD's comma-separated main table list) unless the
     * languages came from an import, a lookup or the user. A default is recomputed each time, so it
     * follows a change of translation table.
     */
    fun withDefaultLanguage(translationTables: String): BookMetadata {
        if (provenanceOf(MetadataField.LANGUAGES) != Provenance.DEFAULT) return this
        val language = brailleLanguageOf(translationTables) ?: return this
        return copy(languages = listOf(language))
    }

    /**
     * Fills the fields a valid book needs but no source gave:
     * - the title becomes [defaultTitle] (normally the file name) while the title is still a default,
     *   so it follows the file name until an import, a lookup or the user sets one;
     * - an empty creator list becomes [UNKNOWN_CREATOR].
     *
     * Both stay marked as defaults, so anything better replaces them. A null [defaultTitle] leaves
     * the title alone.
     */
    fun withDefaults(defaultTitle: String?): BookMetadata {
        val titled = defaultTitle?.trim()
            ?.takeIf { it.isNotEmpty() && provenanceOf(MetadataField.TITLES) == Provenance.DEFAULT }
            ?.let { copy(titles = listOf(Title(it, titleType = "main"))) }
            ?: this
        return if (titled.creators.isEmpty()) titled.copy(creators = listOf(Creator(UNKNOWN_CREATOR))) else titled
    }

    /** Problems with the general fields. Format-specific checks belong to the exporter. */
    fun validate(): List<MetadataProblem> = buildList {
        if (identifier.isBlank()) add(MetadataProblem("identifier", Severity.ERROR, "The book has no identifier."))
        if (titles.none { it.value.isNotBlank() }) add(MetadataProblem("title", Severity.ERROR, "The book has no title."))
        if (creators.none { it.name.isNotBlank() }) add(MetadataProblem("creator", Severity.WARNING, "The book has no author or creator."))
        if (languages.none { it.isNotBlank() }) add(MetadataProblem("language", Severity.WARNING, "The book has no language."))
        listOf("date" to date, "dateCopyrighted" to dateCopyrighted, "source date" to source.date)
            .filter { (_, value) -> !value.isNullOrBlank() && !isW3cDate(value) }
            .forEach { (name, value) ->
                add(MetadataProblem(name, Severity.ERROR, "\"$value\" is not a date in the form YYYY, YYYY-MM or YYYY-MM-DD."))
            }
    }

    companion object {
        private val W3C_DATE = Regex("""\d{4}(-\d{2}(-\d{2}(T\d{2}:\d{2}(:\d{2}(\.\d+)?)?(Z|[+-]\d{2}:\d{2}))?)?)?""")

        fun isW3cDate(value: String): Boolean = W3C_DATE.matches(value.trim())

        fun newIdentifier(uuid: UUID = UUID.randomUUID()): String = "urn:uuid:$uuid"

        /** Title of a new book that has not been saved yet. */
        const val UNTITLED = "Untitled"

        /** Creator of a book whose author is not known. */
        const val UNKNOWN_CREATOR = "Unknown"

        /** Case-sensitive: liblouis tables are lowercase, BrailleBlaster's own (`UEB-quotes-double.cti`) are not. */
        private val TABLE_LANGUAGE = Regex("""^([a-z]{2,3})(?:[-_.]|$)""")

        /**
         * The braille language tag (BCP 47, Braille script) for a UTD table list such as
         * `"/abs/UEB-quotes-double.cti,en-ueb-g2.ctb"`: the first table whose file name starts with
         * a lowercase language code gives `en-Brai`. Null when no table names a language.
         */
        fun brailleLanguageOf(translationTables: String): String? = translationTables.split(',')
            .map { it.trim().substringAfterLast('/').substringAfterLast('\\') }
            // Display tables (us-table.dis) map dots to characters and say nothing about the language
            .filterNot { it.endsWith(".dis") }
            .firstNotNullOfOrNull { TABLE_LANGUAGE.find(it)?.groupValues?.get(1) }
            ?.let { "${it.lowercase()}-Brai" }

        /** Metadata for a new book: a fresh identifier, today's date and the given languages. */
        fun create(
            languages: List<String> = emptyList(),
            clock: Clock = Clock.systemUTC(),
            uuid: UUID = UUID.randomUUID(),
        ): BookMetadata = BookMetadata(
            identifier = newIdentifier(uuid),
            languages = languages,
            date = LocalDate.now(clock).toString(),
        )

        private class Accessor(val isEmpty: (BookMetadata) -> Boolean, val copyFrom: (BookMetadata, BookMetadata) -> BookMetadata)

        private val accessors: Map<MetadataField, Accessor> = mapOf(
            MetadataField.TITLES to Accessor({ it.titles.isEmpty() }) { t, s -> t.copy(titles = s.titles) },
            MetadataField.CREATORS to Accessor({ it.creators.isEmpty() }) { t, s -> t.copy(creators = s.creators) },
            MetadataField.LANGUAGES to Accessor({ it.languages.isEmpty() }) { t, s -> t.copy(languages = s.languages) },
            MetadataField.DATE to Accessor({ it.date.isNullOrBlank() }) { t, s -> t.copy(date = s.date) },
            MetadataField.DATE_COPYRIGHTED to Accessor({ it.dateCopyrighted.isNullOrBlank() }) { t, s -> t.copy(dateCopyrighted = s.dateCopyrighted) },
            // Part by part, so a source that only knows the date keeps the ISBN and publisher already known
            MetadataField.SOURCE to Accessor({ it.source.isEmpty }) { t, s ->
                t.copy(source = SourceInfo(
                    isbn = s.source.isbn.takeUnless { it.isNullOrBlank() } ?: t.source.isbn,
                    publisher = s.source.publisher.takeUnless { it.isNullOrBlank() } ?: t.source.publisher,
                    date = s.source.date.takeUnless { it.isNullOrBlank() } ?: t.source.date,
                ))
            },
            MetadataField.PUBLISHER to Accessor({ it.publisher.isNullOrBlank() }) { t, s -> t.copy(publisher = s.publisher) },
            MetadataField.RIGHTS to Accessor({ it.rights.isNullOrBlank() }) { t, s -> t.copy(rights = s.rights) },
            MetadataField.SUBJECTS to Accessor({ it.subjects.isEmpty() }) { t, s -> t.copy(subjects = s.subjects) },
            MetadataField.DESCRIPTION to Accessor({ it.description.isNullOrBlank() }) { t, s -> t.copy(description = s.description) },
        )

        private fun accessorOf(field: MetadataField): Accessor = accessors.getValue(field)
    }
}
