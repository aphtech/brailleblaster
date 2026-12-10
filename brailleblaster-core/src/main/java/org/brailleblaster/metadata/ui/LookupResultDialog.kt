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

import org.brailleblaster.metadata.lookup.BookRecord
import org.brailleblaster.utils.localization.LocaleHandler.Companion.getDefault
import org.brailleblaster.utils.swt.EasySWT
import org.eclipse.swt.SWT
import org.eclipse.swt.layout.GridData
import org.eclipse.swt.layout.GridLayout
import org.eclipse.swt.layout.RowLayout
import org.eclipse.swt.widgets.Button
import org.eclipse.swt.widgets.Composite
import org.eclipse.swt.widgets.Group
import org.eclipse.swt.widgets.Label
import org.eclipse.swt.widgets.Shell
import org.eclipse.swt.widgets.List as SwtList

/**
 * Shows the editions a lookup found. The user picks one and ticks the values to take; [onUse]
 * gets them. Cancel, or closing the window, changes nothing.
 */
class LookupResultDialog(
    parent: Shell,
    private val records: List<BookRecord>,
    private val current: MetadataForm,
    private val onUse: (BookRecord, Set<LookupField>) -> Unit,
) {
    private val shell = Shell(parent, SWT.DIALOG_TRIM or SWT.APPLICATION_MODAL or SWT.RESIZE)
    private val results: SwtList
    private val boxes = mutableMapOf<LookupField, Button>()

    init {
        shell.text = localeHandler["Metadata.lookup.resultsTitle"]
        shell.layout = GridLayout(1, false)

        Label(shell, SWT.WRAP).apply {
            text = localeHandler["Metadata.lookup.resultsIntro"].format(records.size)
            layoutData = GridData(SWT.FILL, SWT.CENTER, true, false).apply { widthHint = 500 }
        }
        Label(shell, SWT.NONE).text = localeHandler["Metadata.lookup.results"]
        results = SwtList(shell, SWT.BORDER or SWT.SINGLE or SWT.V_SCROLL).apply {
            setItems(*records.map(::summary).toTypedArray())
            layoutData = GridData(SWT.FILL, SWT.FILL, true, true).apply { heightHint = 100; widthHint = 500 }
            select(0)
            addSelectionListener(EasySWT.makeSelectedListener { showRecord() })
        }

        val values = Group(shell, SWT.NONE).apply {
            text = localeHandler["Metadata.lookup.valuesToUse"]
            layout = GridLayout(1, false)
            layoutData = GridData(SWT.FILL, SWT.FILL, true, false)
        }
        LookupField.entries.forEach { field ->
            boxes[field] = Button(values, SWT.CHECK).apply {
                layoutData = GridData(SWT.FILL, SWT.CENTER, true, false).apply { widthHint = 500 }
            }
        }

        Composite(shell, SWT.NONE).apply {
            layout = RowLayout().apply { center = true }
            layoutData = GridData(SWT.END, SWT.CENTER, false, false)
            val use = Button(this, SWT.PUSH).apply {
                text = localeHandler["Metadata.lookup.use"]
                addSelectionListener(EasySWT.makeSelectedListener { useSelected() })
            }
            Button(this, SWT.PUSH).apply {
                text = localeHandler["Metadata.lookup.keep"]
                addSelectionListener(EasySWT.makeSelectedListener { shell.close() })
            }
            shell.defaultButton = use
        }

        showRecord()
        shell.pack()
        shell.open()
        results.setFocus()
    }

    private fun selected(): BookRecord? = results.selectionIndex.takeIf { it >= 0 }?.let { records[it] }

    /** One checkbox per value of the selected edition, ticked when the edition has it. */
    private fun showRecord() {
        val record = selected() ?: return
        boxes.forEach { (field, box) ->
            val value = field.valueIn(record)
            val now = field.valueIn(current).ifEmpty { localeHandler["Metadata.lookup.empty"] }
            box.text = localeHandler["Metadata.lookup.value"].format(label(field), value ?: localeHandler["Metadata.lookup.none"], now)
            box.isEnabled = value != null
            box.selection = value != null && value != field.valueIn(current)
        }
        shell.layout(true, true)
    }

    private fun useSelected() {
        val record = selected() ?: return
        val fields = boxes.filter { (_, box) -> box.isEnabled && box.selection }.keys
        shell.close()
        if (fields.isNotEmpty()) onUse(record, fields)
    }

    private fun summary(r: BookRecord): String = listOfNotNull(
        r.title,
        r.authors.joinToString(", ").ifEmpty { null },
        listOfNotNull(r.publisher, r.w3cPublishDate).joinToString(", ").ifEmpty { null },
    ).joinToString(" — ")

    private fun label(field: LookupField): String = localeHandler["Metadata.lookup.field.${field.name}"]

    companion object {
        private val localeHandler = getDefault()
    }
}
