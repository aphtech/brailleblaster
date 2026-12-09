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
import org.brailleblaster.metadata.Severity
import org.brailleblaster.utils.localization.LocaleHandler.Companion.getDefault
import org.brailleblaster.utils.swt.EasySWT
import org.eclipse.swt.SWT
import org.eclipse.swt.accessibility.AccessibleAdapter
import org.eclipse.swt.accessibility.AccessibleEvent
import org.eclipse.swt.layout.GridData
import org.eclipse.swt.layout.GridLayout
import org.eclipse.swt.layout.RowLayout
import org.eclipse.swt.widgets.Button
import org.eclipse.swt.widgets.Composite
import org.eclipse.swt.widgets.Control
import org.eclipse.swt.widgets.Label
import org.eclipse.swt.widgets.MessageBox
import org.eclipse.swt.widgets.Shell
import org.eclipse.swt.widgets.TabFolder
import org.eclipse.swt.widgets.TabItem
import org.eclipse.swt.widgets.Text
import org.eclipse.swt.widgets.List as SwtList

/**
 * Settings > Book Properties: edits a copy of the book's [BookMetadata]. [onOk] gets the edited
 * metadata, and is called only when something changed.
 */
class BookPropertiesDialog(
    parent: Shell,
    private val original: BookMetadata,
    private val extensions: List<BookPropertiesExtension> = BookPropertiesExtension.all(),
    private val onOk: (BookMetadata) -> Unit,
) {
    private val shell = Shell(parent, SWT.DIALOG_TRIM or SWT.APPLICATION_MODAL or SWT.RESIZE)
    private val start = BookPropertiesForm.from(original)

    private lateinit var titles: ListEditor
    private lateinit var creators: ListEditor
    private lateinit var languages: ListEditor
    private lateinit var date: Text
    private lateinit var dateCopyrighted: Text
    private lateinit var isbn: Text
    private lateinit var sourcePublisher: Text
    private lateinit var sourceDate: Text
    private lateinit var publisher: Text
    private lateinit var rights: Text
    private lateinit var subjects: ListEditor
    private lateinit var description: Text
    private lateinit var problems: Text
    private val sections = mutableListOf<BookPropertiesExtension.Section>()

    init {
        shell.text = localeHandler["BookProperties.title"]
        shell.layout = GridLayout(1, false)

        val tabs = TabFolder(shell, SWT.NONE).apply { layoutData = GridData(SWT.FILL, SWT.FILL, true, true) }
        tab(tabs, localeHandler["BookProperties.tab.book"]) { page ->
            titles = ListEditor(page, localeHandler["BookProperties.titles"], start.titles)
            creators = ListEditor(page, localeHandler["BookProperties.creators"], start.creators)
            languages = ListEditor(page, localeHandler["BookProperties.languages"], start.languages)
            date = field(page, localeHandler["BookProperties.date"], start.date)
            dateCopyrighted = field(page, localeHandler["BookProperties.dateCopyrighted"], start.dateCopyrighted)
            field(page, localeHandler["BookProperties.identifier"], original.identifier, SWT.READ_ONLY)
        }
        tab(tabs, localeHandler["BookProperties.tab.source"]) { page ->
            isbn = field(page, localeHandler["BookProperties.isbn"], start.isbn)
            sourcePublisher = field(page, localeHandler["BookProperties.sourcePublisher"], start.sourcePublisher)
            sourceDate = field(page, localeHandler["BookProperties.sourceDate"], start.sourceDate)
        }
        tab(tabs, localeHandler["BookProperties.tab.other"]) { page ->
            publisher = field(page, localeHandler["BookProperties.publisher"], start.publisher)
            rights = field(page, localeHandler["BookProperties.rights"], start.rights)
            subjects = ListEditor(page, localeHandler["BookProperties.subjects"], start.subjects)
            description = field(page, localeHandler["BookProperties.description"], start.description, SWT.MULTI or SWT.WRAP or SWT.V_SCROLL)
                .apply { (layoutData as GridData).heightHint = 80 }
        }
        extensions.forEach { ext -> tab(tabs, ext.title) { page -> sections += ext.createSection(page, original) } }

        Label(shell, SWT.NONE).text = localeHandler["BookProperties.problems"]
        problems = field(shell, localeHandler["BookProperties.problems"], "", SWT.READ_ONLY or SWT.MULTI or SWT.WRAP or SWT.V_SCROLL)
            .apply { (layoutData as GridData).heightHint = 60 }

        Composite(shell, SWT.NONE).apply {
            layout = RowLayout().apply { center = true }
            layoutData = GridData(SWT.END, SWT.CENTER, false, false)
            val ok = Button(this, SWT.PUSH).apply { text = localeHandler["BookProperties.ok"] }
            Button(this, SWT.PUSH).apply {
                text = localeHandler["BookProperties.cancel"]
                addSelectionListener(EasySWT.makeSelectedListener { shell.close() })
            }
            ok.addSelectionListener(EasySWT.makeSelectedListener { onOkPressed() })
            shell.defaultButton = ok
        }

        listOf(date, dateCopyrighted, isbn, sourcePublisher, sourceDate, publisher, rights, description)
            .forEach { it.addModifyListener { updateProblems() } }
        listOf(titles, creators, languages, subjects).forEach { it.onChange = ::updateProblems }
        updateProblems()

        EasySWT.setLargeDialogSize(shell)
        shell.open()
    }

    private fun form() = BookPropertiesForm(
        titles = titles.values,
        creators = creators.values,
        languages = languages.values,
        date = date.text,
        dateCopyrighted = dateCopyrighted.text,
        isbn = isbn.text,
        sourcePublisher = sourcePublisher.text,
        sourceDate = sourceDate.text,
        publisher = publisher.text,
        rights = rights.text,
        subjects = subjects.values,
        description = description.text,
    )

    private fun updateProblems() {
        problems.text = form().problems(original).joinToString("\n") { p ->
            (if (p.severity == Severity.ERROR) "" else localeHandler["BookProperties.warningPrefix"] + " ") + p.message
        }.ifEmpty { localeHandler["BookProperties.noProblems"] }
    }

    private fun onOkPressed() {
        val form = form()
        val invalid = form.invalidValues().map { it.message } + sections.flatMap { it.invalidValues() }
        if (invalid.isNotEmpty()) {
            MessageBox(shell, SWT.ICON_WARNING or SWT.OK).apply {
                text = localeHandler["BookProperties.title"]
                message = localeHandler["BookProperties.cannotSave"] + "\n\n" + invalid.joinToString("\n")
            }.open()
            return
        }
        val edited = sections.fold(form.applyTo(original)) { meta, section -> section.applyTo(meta) }
        shell.close()
        if (edited != original) onOk(edited)
    }

    /** One page of the dialog: a label column and a value column. */
    private fun tab(tabs: TabFolder, title: String, build: (Composite) -> Unit) {
        val page = Composite(tabs, SWT.NONE).apply { layout = GridLayout(2, false) }
        build(page)
        TabItem(tabs, SWT.NONE).apply {
            text = title
            control = page
        }
    }

    /** A labelled text box spanning the value column. */
    private fun field(parent: Composite, label: String, value: String, style: Int = SWT.SINGLE): Text {
        if (parent.layout is GridLayout && (parent.layout as GridLayout).numColumns == 2) {
            Label(parent, SWT.NONE).apply { text = label }
        }
        return Text(parent, SWT.BORDER or style).apply {
            text = value
            layoutData = GridData(SWT.FILL, SWT.CENTER, true, false).apply { widthHint = 350 }
            accessibleName(this, label)
        }
    }

    /**
     * A list of values with a text box to type one, and buttons to add, replace, remove and move
     * them. Picking a value in the list copies it to the text box.
     */
    private class ListEditor(parent: Composite, label: String, initial: List<String>) {
        var onChange: () -> Unit = {}
        private val list: SwtList
        private val entry: Text

        val values: List<String> get() = list.items.toList()

        init {
            Label(parent, SWT.NONE).apply {
                text = label
                layoutData = GridData(SWT.LEFT, SWT.TOP, false, false)
            }
            val box = Composite(parent, SWT.NONE).apply {
                layout = GridLayout(2, false).apply { marginWidth = 0; marginHeight = 0 }
                layoutData = GridData(SWT.FILL, SWT.FILL, true, false)
            }
            list = SwtList(box, SWT.BORDER or SWT.SINGLE or SWT.V_SCROLL).apply {
                setItems(*initial.toTypedArray())
                layoutData = GridData(SWT.FILL, SWT.FILL, true, false).apply { heightHint = 50; widthHint = 350 }
                accessibleName(this, label)
            }
            val buttons = Composite(box, SWT.NONE).apply {
                layout = GridLayout(1, true).apply { marginWidth = 0; marginHeight = 0 }
                layoutData = GridData(SWT.LEFT, SWT.TOP, false, false, 1, 2)
            }
            entry = Text(box, SWT.BORDER or SWT.SINGLE).apply {
                layoutData = GridData(SWT.FILL, SWT.CENTER, true, false)
                accessibleName(this, localeHandler["BookProperties.newValue"].format(label))
            }
            list.addSelectionListener(EasySWT.makeSelectedListener {
                list.selectionIndex.takeIf { it >= 0 }?.let { entry.text = list.getItem(it) }
            })
            button(buttons, localeHandler["BookProperties.add"], label) {
                entry.text.trim().takeIf { it.isNotEmpty() }?.let {
                    list.add(it)
                    list.select(list.itemCount - 1)
                    entry.text = ""
                }
            }
            button(buttons, localeHandler["BookProperties.replace"], label) {
                val i = list.selectionIndex
                val value = entry.text.trim()
                if (i >= 0 && value.isNotEmpty()) list.setItem(i, value)
            }
            button(buttons, localeHandler["BookProperties.remove"], label) {
                val i = list.selectionIndex
                if (i >= 0) {
                    list.remove(i)
                    if (list.itemCount > 0) list.select(minOf(i, list.itemCount - 1))
                }
            }
            button(buttons, localeHandler["BookProperties.moveUp"], label) { move(-1) }
            button(buttons, localeHandler["BookProperties.moveDown"], label) { move(1) }
        }

        private fun move(by: Int) {
            val i = list.selectionIndex
            val j = i + by
            if (i < 0 || j !in 0 until list.itemCount) return
            val item = list.getItem(i)
            list.setItem(i, list.getItem(j))
            list.setItem(j, item)
            list.select(j)
        }

        private fun button(parent: Composite, text: String, label: String, action: () -> Unit) {
            Button(parent, SWT.PUSH).apply {
                this.text = text
                layoutData = GridData(SWT.FILL, SWT.CENTER, true, false)
                // The same buttons appear for every list; say which list they act on
                accessibleName(this, "${text.replace("&", "")} ($label)")
                addSelectionListener(EasySWT.makeSelectedListener {
                    action()
                    onChange()
                })
            }
        }
    }

    companion object {
        private val localeHandler = getDefault()

        private fun accessibleName(control: Control, name: String) {
            val spoken = name.replace("&", "")
            control.accessible.addAccessibleListener(object : AccessibleAdapter() {
                override fun getName(e: AccessibleEvent) {
                    if (e.childID == org.eclipse.swt.accessibility.ACC.CHILDID_SELF) e.result = spoken
                }
            })
        }
    }
}
