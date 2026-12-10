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
import org.brailleblaster.metadata.Isbn
import org.brailleblaster.metadata.MetadataField
import org.brailleblaster.metadata.lookup.LookupResult
import org.brailleblaster.metadata.lookup.OpenLibraryClient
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
 * Edit > Metadata: edits a copy of the book's [BookMetadata]. [onOk] gets the edited
 * metadata, and is called only when something changed.
 */
class MetadataDialog(
    parent: Shell,
    private val original: BookMetadata,
    private val extensions: List<MetadataEditorExtension> = MetadataEditorExtension.all(),
    private val lookupClient: OpenLibraryClient = OpenLibraryClient(),
    private val onOk: (BookMetadata) -> Unit,
) {
    private val shell = Shell(parent, SWT.DIALOG_TRIM or SWT.APPLICATION_MODAL or SWT.RESIZE)
    private val start = MetadataForm.from(original)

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
    private val sections = mutableListOf<MetadataEditorExtension.Section>()
    private lateinit var lookupButton: Button
    private lateinit var lookupStatus: Label
    /** Values a lookup filled in, for [MetadataForm.applyTo]. */
    private var lookedUp = mapOf<MetadataField, Any>()
    /** Counts lookups, so the answer to a cancelled one is ignored. */
    private var lookupRun = 0
    private var lookingUp = false

    init {
        shell.text = localeHandler["Metadata.title"]
        shell.layout = GridLayout(1, false)

        val tabs = TabFolder(shell, SWT.NONE).apply { layoutData = GridData(SWT.FILL, SWT.FILL, true, true) }
        tab(tabs, localeHandler["Metadata.tab.book"]) { page ->
            titles = ListEditor(page, localeHandler["Metadata.titles"], start.titles)
            creators = ListEditor(page, localeHandler["Metadata.creators"], start.creators)
            languages = ListEditor(page, localeHandler["Metadata.languages"], start.languages)
            date = field(page, localeHandler["Metadata.date"], start.date)
            dateCopyrighted = field(page, localeHandler["Metadata.dateCopyrighted"], start.dateCopyrighted)
            field(page, localeHandler["Metadata.identifier"], original.identifier, SWT.READ_ONLY)
        }
        tab(tabs, localeHandler["Metadata.tab.source"]) { page ->
            isbn = field(page, localeHandler["Metadata.isbn"], start.isbn)
            Label(page, SWT.NONE)
            lookupButton = Button(page, SWT.PUSH).apply {
                text = localeHandler["Metadata.lookup.button"]
                layoutData = GridData(SWT.BEGINNING, SWT.CENTER, false, false)
                addSelectionListener(EasySWT.makeSelectedListener { onLookupPressed() })
            }
            Label(page, SWT.NONE)
            lookupStatus = Label(page, SWT.WRAP).apply {
                layoutData = GridData(SWT.FILL, SWT.CENTER, true, false).apply { widthHint = 350 }
            }
            sourcePublisher = field(page, localeHandler["Metadata.sourcePublisher"], start.sourcePublisher)
            sourceDate = field(page, localeHandler["Metadata.sourceDate"], start.sourceDate)
        }
        tab(tabs, localeHandler["Metadata.tab.other"]) { page ->
            publisher = field(page, localeHandler["Metadata.publisher"], start.publisher)
            rights = field(page, localeHandler["Metadata.rights"], start.rights)
            subjects = ListEditor(page, localeHandler["Metadata.subjects"], start.subjects)
            description = field(page, localeHandler["Metadata.description"], start.description, SWT.MULTI or SWT.WRAP or SWT.V_SCROLL)
                .apply { (layoutData as GridData).heightHint = 80 }
        }
        extensions.forEach { ext -> tab(tabs, ext.title) { page -> sections += ext.createSection(page, original) } }

        Label(shell, SWT.NONE).text = localeHandler["Metadata.problems"]
        problems = field(shell, localeHandler["Metadata.problems"], "", SWT.READ_ONLY or SWT.MULTI or SWT.WRAP or SWT.V_SCROLL)
            .apply { (layoutData as GridData).heightHint = 60 }

        Composite(shell, SWT.NONE).apply {
            layout = RowLayout().apply { center = true }
            layoutData = GridData(SWT.END, SWT.CENTER, false, false)
            val ok = Button(this, SWT.PUSH).apply { text = localeHandler["Metadata.ok"] }
            Button(this, SWT.PUSH).apply {
                text = localeHandler["Metadata.cancel"]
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

    private fun form() = MetadataForm(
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
            (if (p.severity == Severity.ERROR) "" else localeHandler["Metadata.warningPrefix"] + " ") + p.message
        }.ifEmpty { localeHandler["Metadata.noProblems"] }
    }

    private fun onOkPressed() {
        val form = form()
        val invalid = form.invalidValues().map { it.message } + sections.flatMap { it.invalidValues() }
        if (invalid.isNotEmpty()) {
            MessageBox(shell, SWT.ICON_WARNING or SWT.OK).apply {
                text = localeHandler["Metadata.title"]
                message = localeHandler["Metadata.cannotSave"] + "\n\n" + invalid.joinToString("\n")
            }.open()
            return
        }
        val edited = sections.fold(form.applyTo(original, lookedUp)) { meta, section -> section.applyTo(meta) }
        shell.close()
        if (edited != original) onOk(edited)
    }

    /**
     * Looks the ISBN up on Open Library in the background. While it runs the button cancels it.
     * Nothing changes until the user picks a result; the values it fills in stay editable.
     */
    private fun onLookupPressed() {
        if (lookingUp) {
            lookupRun++
            endLookup(localeHandler["Metadata.lookup.cancelled"])
            return
        }
        val typed = isbn.text.trim()
        if (Isbn.normalize(typed) == null) {
            message(SWT.ICON_INFORMATION, localeHandler["Metadata.lookup.needIsbn"])
            isbn.setFocus()
            return
        }
        val run = ++lookupRun
        lookingUp = true
        lookupButton.text = localeHandler["Metadata.lookup.cancel"]
        lookupStatus.text = localeHandler["Metadata.lookup.running"]
        shell.layout(true, true)
        val display = shell.display
        lookupClient.lookup(typed).thenAccept { result ->
            if (!display.isDisposed) display.asyncExec {
                if (shell.isDisposed || run != lookupRun) return@asyncExec
                endLookup("")
                showLookupResult(result, typed)
            }
        }
    }

    private fun endLookup(status: String) {
        lookingUp = false
        lookupButton.text = localeHandler["Metadata.lookup.button"]
        lookupStatus.text = status
        shell.layout(true, true)
    }

    private fun showLookupResult(result: LookupResult, typed: String) {
        when (result) {
            is LookupResult.NotFound -> {
                lookupStatus.text = localeHandler["Metadata.lookup.notFound"].format(typed)
                message(SWT.ICON_INFORMATION, lookupStatus.text)
            }
            is LookupResult.Error -> {
                lookupStatus.text = localeHandler["Metadata.lookup.error"].format(result.message)
                message(SWT.ICON_WARNING, lookupStatus.text)
            }
            is LookupResult.Found -> LookupResultDialog(shell, result.records, form()) { record, fields ->
                val choice = LookupChoice.apply(form(), record, fields, typed)
                showForm(choice.form)
                lookedUp = lookedUp + choice.lookedUp
                lookupStatus.text = localeHandler["Metadata.lookup.applied"]
                updateProblems()
                shell.layout(true, true)
            }
        }
    }

    /** Puts the values a lookup can change back into the controls. */
    private fun showForm(form: MetadataForm) {
        titles.values = form.titles
        creators.values = form.creators
        isbn.text = form.isbn
        sourcePublisher.text = form.sourcePublisher
        sourceDate.text = form.sourceDate
        dateCopyrighted.text = form.dateCopyrighted
    }

    private fun message(icon: Int, text: String) {
        MessageBox(shell, icon or SWT.OK).apply {
            this.text = localeHandler["Metadata.title"]
            message = text
        }.open()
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

        var values: List<String>
            get() = list.items.toList()
            set(value) {
                list.setItems(*value.toTypedArray())
                entry.text = ""
            }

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
                accessibleName(this, localeHandler["Metadata.newValue"].format(label))
            }
            list.addSelectionListener(EasySWT.makeSelectedListener {
                list.selectionIndex.takeIf { it >= 0 }?.let { entry.text = list.getItem(it) }
            })
            button(buttons, localeHandler["Metadata.add"], label) {
                entry.text.trim().takeIf { it.isNotEmpty() }?.let {
                    list.add(it)
                    list.select(list.itemCount - 1)
                    entry.text = ""
                }
            }
            button(buttons, localeHandler["Metadata.replace"], label) {
                val i = list.selectionIndex
                val value = entry.text.trim()
                if (i >= 0 && value.isNotEmpty()) list.setItem(i, value)
            }
            button(buttons, localeHandler["Metadata.remove"], label) {
                val i = list.selectionIndex
                if (i >= 0) {
                    list.remove(i)
                    if (list.itemCount > 0) list.select(minOf(i, list.itemCount - 1))
                }
            }
            button(buttons, localeHandler["Metadata.moveUp"], label) { move(-1) }
            button(buttons, localeHandler["Metadata.moveDown"], label) { move(1) }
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
