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
import org.eclipse.swt.widgets.Composite
import java.util.ServiceLoader

/**
 * Adds a section of its own to the Book Properties dialog, for values a feature module keeps in
 * [BookMetadata.extra] (for example eBraille's producer and braille system). Found with
 * [ServiceLoader]: register an implementation in
 * `META-INF/services/org.brailleblaster.metadata.ui.BookPropertiesExtension`.
 *
 * Without any extension the dialog shows only the general book fields.
 */
interface BookPropertiesExtension {
    /** The section's heading, for example "eBraille". */
    val title: String

    /**
     * Creates the section's controls in [parent], filled from [metadata]. Returns the section;
     * the dialog calls [Section.applyTo] on OK, in the order the extensions were loaded.
     */
    fun createSection(parent: Composite, metadata: BookMetadata): Section

    interface Section {
        /** Problems that stop OK, each shown to the user as a sentence. */
        fun invalidValues(): List<String> = emptyList()

        /** [metadata] with this section's values written into it. */
        fun applyTo(metadata: BookMetadata): BookMetadata
    }

    companion object {
        fun all(): List<BookPropertiesExtension> =
            ServiceLoader.load(BookPropertiesExtension::class.java).toList()
    }
}
