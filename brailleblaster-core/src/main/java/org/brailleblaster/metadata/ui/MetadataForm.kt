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
import org.brailleblaster.metadata.Isbn
import org.brailleblaster.metadata.MetadataField
import org.brailleblaster.metadata.MetadataProblem
import org.brailleblaster.metadata.Provenance
import org.brailleblaster.metadata.Severity
import org.brailleblaster.metadata.SourceInfo
import org.brailleblaster.metadata.Title

/**
 * The values the Metadata dialog edits, as plain text. It knows nothing about SWT, so the
 * editing rules are tested without a display.
 *
 * [applyTo] writes back only the fields the user changed, and marks each of them as coming from
 * the user, so a later import or lookup will not replace them.
 */
data class MetadataForm(
    val titles: List<String> = emptyList(),
    val creators: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    val date: String = "",
    val dateCopyrighted: String = "",
    val isbn: String = "",
    val sourcePublisher: String = "",
    val sourceDate: String = "",
    val publisher: String = "",
    val rights: String = "",
    val subjects: List<String> = emptyList(),
    val description: String = "",
) {
    /**
     * The metadata with this form's changes, compared with what [from] gave for [original]. A changed
     * field is marked as coming from the user, unless it still holds the value a lookup put there
     * ([lookedUp], from [withLookup]); then it is marked as coming from the lookup.
     */
    fun applyTo(original: BookMetadata, lookedUp: Map<MetadataField, Any> = emptyMap()): BookMetadata {
        val before = from(original)
        return MetadataField.entries
            .filter { normalized(before.valueOf(it)) != normalized(valueOf(it)) }
            .fold(original) { acc, field ->
                val source = lookedUp[field]?.takeIf { normalized(it) == normalized(valueOf(field)) }
                    ?.let { Provenance.LOOKUP } ?: Provenance.USER
                setter(field)(acc).withProvenance(field, source)
            }
    }

    /** The form's value for [field], as [applyTo] compares it. */
    fun valueOf(field: MetadataField): Any = when (field) {
        MetadataField.TITLES -> titles
        MetadataField.CREATORS -> creators
        MetadataField.LANGUAGES -> languages
        MetadataField.DATE -> date
        MetadataField.DATE_COPYRIGHTED -> dateCopyrighted
        MetadataField.SOURCE -> listOf(isbn, sourcePublisher, sourceDate)
        MetadataField.PUBLISHER -> publisher
        MetadataField.RIGHTS -> rights
        MetadataField.SUBJECTS -> subjects
        MetadataField.DESCRIPTION -> description
    }

    private fun setter(field: MetadataField): (BookMetadata) -> BookMetadata = when (field) {
        MetadataField.TITLES -> { m -> m.copy(titles = titlesFor(m.titles)) }
        MetadataField.CREATORS -> { m -> m.copy(creators = creatorsFor(m.creators)) }
        MetadataField.LANGUAGES -> { m -> m.copy(languages = clean(languages)) }
        MetadataField.DATE -> { m -> m.copy(date = date.trim().ifEmpty { null }) }
        MetadataField.DATE_COPYRIGHTED -> { m -> m.copy(dateCopyrighted = dateCopyrighted.trim().ifEmpty { null }) }
        MetadataField.SOURCE -> { m ->
            m.copy(source = SourceInfo(
                isbn = isbn.trim().let { Isbn.normalize(it) ?: it }.ifEmpty { null },
                publisher = sourcePublisher.trim().ifEmpty { null },
                date = sourceDate.trim().ifEmpty { null },
            ))
        }
        MetadataField.PUBLISHER -> { m -> m.copy(publisher = publisher.trim().ifEmpty { null }) }
        MetadataField.RIGHTS -> { m -> m.copy(rights = rights.trim().ifEmpty { null }) }
        MetadataField.SUBJECTS -> { m -> m.copy(subjects = clean(subjects)) }
        MetadataField.DESCRIPTION -> { m -> m.copy(description = description.trim().ifEmpty { null }) }
    }

    /**
     * Values that cannot be saved as typed: dates that are not W3C dates and an ISBN with a wrong
     * check digit. Missing fields are not here; they are reported by [problems] and may be filled later.
     */
    fun invalidValues(): List<MetadataProblem> = buildList {
        listOf(
            "Date of this edition" to date,
            "Copyright date" to dateCopyrighted,
            "Print publication date" to sourceDate,
        ).filter { (_, value) -> value.isNotBlank() && !BookMetadata.isW3cDate(value) }
            .forEach { (name, value) ->
                add(MetadataProblem(name, Severity.ERROR, "$name \"${value.trim()}\" is not in the form YYYY, YYYY-MM or YYYY-MM-DD."))
            }
        if (isbn.isNotBlank() && Isbn.normalize(isbn) == null) {
            add(MetadataProblem("ISBN", Severity.ERROR, "ISBN \"${isbn.trim()}\" is not a valid ISBN-10 or ISBN-13."))
        }
    }

    /** Everything worth telling the user about: invalid values, then missing fields. */
    fun problems(original: BookMetadata): List<MetadataProblem> {
        val invalid = invalidValues()
        val invalidFields = setOf("date", "dateCopyrighted", "source date")
        return invalid + applyTo(original).validate().filterNot { it.field in invalidFields }
    }

    private fun titlesFor(existing: List<Title>): List<Title> = clean(titles).mapIndexed { i, value ->
        // Keep the language and title type of a title the user did not retype
        existing.firstOrNull { it.value == value } ?: Title(value, titleType = "main".takeIf { i == 0 && existing.isEmpty() })
    }

    private fun creatorsFor(existing: List<Creator>): List<Creator> = clean(creators).map { name ->
        existing.firstOrNull { it.name == name } ?: Creator(name)
    }

    companion object {
        fun from(meta: BookMetadata) = MetadataForm(
            titles = meta.titles.map { it.value },
            creators = meta.creators.map { it.name },
            languages = meta.languages,
            date = meta.date.orEmpty(),
            dateCopyrighted = meta.dateCopyrighted.orEmpty(),
            isbn = meta.source.isbn.orEmpty(),
            sourcePublisher = meta.source.publisher.orEmpty(),
            sourceDate = meta.source.date.orEmpty(),
            publisher = meta.publisher.orEmpty(),
            rights = meta.rights.orEmpty(),
            subjects = meta.subjects,
            description = meta.description.orEmpty(),
        )

        private fun clean(values: List<String>) = values.map { it.trim() }.filter { it.isNotEmpty() }

        private fun normalized(value: Any): Any = when (value) {
            is String -> value.trim()
            is List<*> -> value.map { if (it is String) it.trim() else it }.filter { it != "" }
            else -> value
        }
    }
}
