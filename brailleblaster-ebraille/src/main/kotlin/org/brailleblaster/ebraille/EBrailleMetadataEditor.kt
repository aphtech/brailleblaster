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

import org.brailleblaster.metadata.BookMetadata
import org.brailleblaster.metadata.ui.MetadataEditorExtension
import org.eclipse.swt.SWT
import org.eclipse.swt.accessibility.AccessibleAdapter
import org.eclipse.swt.accessibility.AccessibleEvent
import org.eclipse.swt.layout.GridData
import org.eclipse.swt.widgets.Combo
import org.eclipse.swt.widgets.Composite
import org.eclipse.swt.widgets.Control
import org.eclipse.swt.widgets.Label
import org.eclipse.swt.widgets.Text

/** The eBraille tab of Edit > Metadata: the values eBraille needs that core does not model. */
class EBrailleMetadataEditor : MetadataEditorExtension {
    override val title = "eBraille"

    override fun createSection(parent: Composite, metadata: BookMetadata): MetadataEditorExtension.Section {
        val start = EBrailleMetadata.from(metadata)
        val producers = lines(parent, "Producers, one per line:", start.producers)
        val complete = Combo(labelled(parent, "Complete transcription:"), SWT.DROP_DOWN or SWT.READ_ONLY).apply {
            setItems(*COMPLETE_CHOICES)
            select(when (start.completeTranscription) { null -> 0; true -> 1; false -> 2 })
            layoutData = GridData(SWT.FILL, SWT.CENTER, true, false)
            accessibleName(this, "Complete transcription")
        }
        val systems = lines(parent, "Braille systems, most used first, one per line (empty: from the translation table):", start.brailleSystems)
        Label(parent, SWT.NONE)
        Label(parent, SWT.WRAP).apply {
            text = "Common braille systems: " + EBrailleMetadata.COMMON_BRAILLE_SYSTEMS.joinToString(", ")
            layoutData = GridData(SWT.FILL, SWT.CENTER, true, false).apply { widthHint = 400 }
        }

        return object : MetadataEditorExtension.Section {
            override fun invalidValues(): List<String> = emptyList()

            override fun applyTo(metadata: BookMetadata): BookMetadata = EBrailleMetadata(
                brailleSystems = systems.lines(),
                completeTranscription = when (complete.selectionIndex) { 1 -> true; 2 -> false; else -> null },
                producers = producers.lines(),
            ).applyTo(metadata)
        }
    }

    private fun Text.lines(): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

    /** Adds the label in the label column and returns [parent] for the control. */
    private fun labelled(parent: Composite, label: String): Composite {
        Label(parent, SWT.NONE).apply {
            text = label
            layoutData = GridData(SWT.BEGINNING, SWT.TOP, false, false)
        }
        return parent
    }

    private fun lines(parent: Composite, label: String, values: List<String>): Text =
        Text(labelled(parent, label), SWT.BORDER or SWT.MULTI or SWT.V_SCROLL).apply {
            text = values.joinToString("\n")
            layoutData = GridData(SWT.FILL, SWT.FILL, true, false).apply { heightHint = 60 }
            accessibleName(this, label)
            // Tab moves to the next control, as in a single-line box
            addTraverseListener { e -> if (e.detail == SWT.TRAVERSE_TAB_NEXT || e.detail == SWT.TRAVERSE_TAB_PREVIOUS) e.doit = true }
        }

    private fun accessibleName(control: Control, name: String) {
        control.accessible.addAccessibleListener(object : AccessibleAdapter() {
            override fun getName(e: AccessibleEvent) {
                e.result = name
            }
        })
    }

    private companion object {
        val COMPLETE_CHOICES = arrayOf("Not set", "Yes", "No")
    }
}
