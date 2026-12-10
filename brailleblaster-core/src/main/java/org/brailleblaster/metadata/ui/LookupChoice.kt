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

import org.brailleblaster.metadata.Isbn
import org.brailleblaster.metadata.MetadataField
import org.brailleblaster.metadata.lookup.BookRecord

/** A value a lookup can fill in the Metadata dialog. */
enum class LookupField(val metadataField: MetadataField) {
    TITLE(MetadataField.TITLES),
    AUTHORS(MetadataField.CREATORS),
    PRINT_PUBLISHER(MetadataField.SOURCE),
    PRINT_DATE(MetadataField.SOURCE),
    COPYRIGHT_YEAR(MetadataField.DATE_COPYRIGHTED);

    /** What [record] has for this field, as it would be written into the form; null when nothing. */
    fun valueIn(record: BookRecord): String? = when (this) {
        TITLE -> record.title
        AUTHORS -> record.authors.joinToString("; ").ifEmpty { null }
        PRINT_PUBLISHER -> record.publisher
        PRINT_DATE -> record.w3cPublishDate
        COPYRIGHT_YEAR -> record.year
    }

    /** What [form] has for this field now. */
    fun valueIn(form: MetadataForm): String = when (this) {
        TITLE -> form.titles.firstOrNull().orEmpty()
        AUTHORS -> form.creators.joinToString("; ")
        PRINT_PUBLISHER -> form.sourcePublisher
        PRINT_DATE -> form.sourceDate
        COPYRIGHT_YEAR -> form.dateCopyrighted
    }
}

/**
 * The result of taking [fields] from a looked-up [record] into a form: [form] is what the dialog
 * shows next, still editable, and [lookedUp] holds the looked-up value of each field changed, for
 * [MetadataForm.applyTo].
 */
data class LookupChoice(val form: MetadataForm, val lookedUp: Map<MetadataField, Any>) {
    companion object {
        /**
         * [current] with [fields] taken from [record]. The record's title replaces the main (first)
         * title; its authors replace the creators. [isbn] (the one looked up) goes in the ISBN field
         * when any print source value is taken. Fields the record has no value for are left alone.
         */
        fun apply(current: MetadataForm, record: BookRecord, fields: Set<LookupField>, isbn: String? = null): LookupChoice {
            val taken = fields.filter { it.valueIn(record) != null }.toSet()
            fun has(f: LookupField) = f in taken
            val form = current.copy(
                titles = if (has(LookupField.TITLE)) listOf(record.title!!) + current.titles.drop(1) else current.titles,
                creators = if (has(LookupField.AUTHORS)) record.authors else current.creators,
                sourcePublisher = if (has(LookupField.PRINT_PUBLISHER)) record.publisher!! else current.sourcePublisher,
                sourceDate = if (has(LookupField.PRINT_DATE)) record.w3cPublishDate!! else current.sourceDate,
                dateCopyrighted = if (has(LookupField.COPYRIGHT_YEAR)) record.year!! else current.dateCopyrighted,
                isbn = if (has(LookupField.PRINT_PUBLISHER) || has(LookupField.PRINT_DATE)) {
                    isbn?.let { Isbn.normalize(it) } ?: current.isbn
                } else current.isbn,
            )
            val lookedUp = taken.map { it.metadataField }.distinct().associateWith { form.valueOf(it) }
            return LookupChoice(form, lookedUp)
        }
    }
}
