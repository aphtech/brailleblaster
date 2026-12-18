/*
 * Copyright (C) 2025 American Printing House for the Blind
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
package org.brailleblaster.perspectives.braille.ui

import nu.xom.Element
import org.brailleblaster.BBIni
import org.brailleblaster.perspectives.braille.mapping.elements.ImagePlaceholderTextMapElement
import org.brailleblaster.perspectives.braille.mapping.interfaces.Uneditable
import org.brailleblaster.perspectives.braille.messages.Sender
import org.brailleblaster.perspectives.braille.stylers.ImagePlaceholderHandler
import org.brailleblaster.perspectives.mvc.XMLNodeCaret
import org.brailleblaster.perspectives.mvc.events.XMLCaretEvent
import org.brailleblaster.perspectives.mvc.menu.BBSelectionData
import org.brailleblaster.utils.OS
import org.brailleblaster.utils.localization.LocaleHandler.Companion.getDefault
import org.brailleblaster.utils.os
import org.brailleblaster.utils.swt.EasyListeners
import org.brailleblaster.utils.swt.EasySWT
import org.brailleblaster.utils.xml.UTD_NS
import org.eclipse.swt.SWT
import org.eclipse.swt.events.KeyEvent
import org.eclipse.swt.events.SelectionAdapter
import org.eclipse.swt.events.SelectionEvent
import org.eclipse.swt.layout.GridData
import org.eclipse.swt.layout.GridLayout
import org.eclipse.swt.widgets.*
import kotlin.math.floor

class ImagePlaceholder(bbData: BBSelectionData) {
    val parent = bbData.manager.wpManager.shell
    var shell: Shell
    val manager = bbData.manager
    var linesText: Text
    var cancelButton: Button
    var submitButton: Button
    var insertImageButton: Button
    var pathLabel: Label
    var altTextText: Text
    var imageList: org.eclipse.swt.widgets.List
    var imageNodes = mutableListOf<Element>()
    var lines: Int? = null
    var closeListener: Listener? = null
    var linesPerPage: Int = floor(
        manager.document.engine.pageSettings.drawableHeight /
                manager.document.engine.brailleSettings.cellType.height.toDouble()
    ).toInt()
    var imagePath: String? = null
    val localeHandler = getDefault()

    init {
        //Check for existing placeholder and set lines and path accordingly
        val isImage = manager.mapList.current is ImagePlaceholderTextMapElement
        if (isImage){
            try {
                val cur = manager.mapList.current.nodeParent
                //println("Current image placeholder element: ${cur.toXML()}")
                lines = cur.getAttributeValue("skipLines", UTD_NS).toInt()
                imagePath = cur.getAttributeValue("src", UTD_NS)
            }
            catch (_: Exception){
                //println("Error retrieving existing image placeholder attributes: ${e.message}")
                lines = null
                imagePath = null
            }
        }

        shell = Shell(parent, SWT.RESIZE or SWT.CLOSE or SWT.APPLICATION_MODAL)
        shell.text = "Insert Image Placeholder"
        EasySWT.addEscapeCloseListener(shell)

        imageList = List(shell, SWT.BORDER or SWT.V_SCROLL or SWT.SINGLE)
        getImageList().forEach {
            imageList.add(it)
        }
        val gdList = GridData()
        gdList.widthHint = 420
        gdList.heightHint = 200
        gdList.grabExcessVerticalSpace = true
        gdList.grabExcessHorizontalSpace = true
        imageList.layoutData = gdList

        val layout = GridLayout(2, false)
        shell.layout = layout
        val linesLabel = Label(shell, SWT.NONE)
        linesLabel.text = "Number of lines (<$linesPerPage):"
        linesLabel.layoutData = GridData(SWT.FILL, SWT.BEGINNING, true, false, 2, 1)
        linesText = Text(shell, SWT.SINGLE or SWT.BORDER)
        if (lines != null) {
            linesText.text = lines.toString()
        }
        val gd = GridData(GridData.FILL_HORIZONTAL or GridData.GRAB_HORIZONTAL)
        gd.horizontalSpan = 2
        gd.widthHint = 100

        pathLabel = Label(shell, SWT.NONE)
        if (imagePath != null)
            pathLabel.text = "Path: $imagePath"
        else
            pathLabel.text = "No image selected"
        pathLabel.layoutData = GridData(SWT.FILL, SWT.BEGINNING, true, false, 2, 1)

        insertImageButton = Button(shell, SWT.PUSH)
        insertImageButton.text = "Select Image"
        insertImageButton.layoutData = gd

        val altTextLabel = Label(shell, SWT.NONE)
        altTextLabel.text = "Alt Text:"
        val gd2 = GridData(GridData.FILL_HORIZONTAL or GridData.GRAB_HORIZONTAL)
        gd2.horizontalSpan = 2
        gd2.heightHint = 100

        altTextText = Text(shell, SWT.MULTI or SWT.BORDER or SWT.V_SCROLL or SWT.WRAP)
        altTextText.layoutData = gd2
        if (isImage){
            altTextText.text = manager.mapList.current.nodeParent.getAttributeValue("alt", UTD_NS) ?: ""
        }

        submitButton = Button(shell, SWT.PUSH)
        if (isImage){
            submitButton.text = "Update"
        }
        else{
            submitButton.text = "Insert"
        }

        cancelButton = Button(shell, SWT.PUSH)
        cancelButton.text = "Cancel"
        addListeners(bbData)
        shell.pack()
        shell.open()
    }

    private fun addListeners(bbData: BBSelectionData) {
        shell.addListener(SWT.Close, Listener {
            //imagePath = null
            //lines = null
            //println("Closing image placeholder dialog")
        }.also { closeListener = it })

        imageList.addListener(SWT.MouseDoubleClick){
            val index = imageList.selectionIndex
            if (index != -1 && index < imageNodes.size) {
                val selectedNode = imageNodes[index]
                bbData.manager.simpleManager.dispatchEvent(XMLCaretEvent(Sender.GO_TO_PAGE, XMLNodeCaret(selectedNode)))
                shell.forceFocus()
                refreshValues(selectedNode)
                shell.redraw()
                imageList.deselectAll()
            }
        }

        cancelButton.addSelectionListener(object : SelectionAdapter() {
            override fun widgetSelected(e: SelectionEvent) {
                //Change nothing, just close.
                //lines = null
                //imagePath = null
                //println("Cancelling image placeholder dialog")
                shell.close()
            }
        })
        submitButton.addSelectionListener(object : SelectionAdapter() {
            override fun widgetSelected(e: SelectionEvent) {
                submit()
            }
        })

        linesText.addListener(SWT.Verify) { e: Event ->
            val string = e.text
            val chars = CharArray(string.length)
            string.toCharArray(chars, 0, 0, chars.size)
            for (aChar in chars) {
                if ((aChar !in '0'..'9') && e.keyCode != SWT.CR.code) {
                    e.doit = false
                    return@addListener
                }
            }
        }
        insertImageButton.addSelectionListener(object : SelectionAdapter() {
            override fun widgetSelected(e: SelectionEvent) {
                retrieveImagePath()
            }
        })
        EasyListeners.keyPress(linesText) { e: KeyEvent ->
            if (e.keyCode == SWT.CR.code || e.keyCode == SWT.KEYPAD_CR) {
                submit()
            }
        }
    }

    private fun submit() {
        //Three cases:
        //New placeholder with lines and path
        //Modify existing placeholder's lines and/or path
        //Nothing entered / invalid input - do nothing
        //Likewise, cancelling the dialog should do nothing if on an existing placeholder.
        val altText = altTextText.text

        if (manager.isEmptyDocument){
            manager.notify(localeHandler["emptyDocMenuWarning"])
            return
        }
        // Tell the user what to fix instead of failing on a missing or bad value
        val problems = inputProblems(linesText.text, linesPerPage, imagePath, altText)
        if (problems.isNotEmpty()) {
            manager.notify(problems.joinToString("\n") { it.message })
            when (problems.first().field) {
                Field.LINES -> linesText.setFocus()
                Field.IMAGE -> insertImageButton.setFocus()
                Field.ALT_TEXT -> altTextText.setFocus()
            }
            return
        }
        lines = linesText.text.trim().toInt()
        val lines = lines!!
        val imagePath = imagePath!!
        if (manager.mapList.current is ImagePlaceholderTextMapElement) {
            //println("Updating existing image placeholder")
            ImagePlaceholderHandler(manager, manager.viewInitializer, manager.mapList)
                .updateImagePlaceholder(lines, imagePath, altText)
        }
        else if (manager.mapList.current !is Uneditable){
            //println("Inserting new image placeholder")
            ImagePlaceholderHandler(manager, manager.viewInitializer, manager.mapList)
                .insertNewImagePlaceholder(lines, imagePath, altText)
        }
        else{
            manager.notify("An image placeholder cannot go at the cursor. Move the cursor into the text and try again.")
            return
        }

        shell.removeListener(SWT.Close, closeListener)
        shell.close()
    }

    private fun retrieveImagePath() {
        val dialog = FileDialog(shell, SWT.OPEN)
        dialog.setFilterExtensions("*.jpg;*.jpeg;*.pdf;*.png;*.svg")
        var filterPath: String? = "/"
        val updates = BBIni.propertyFileManager.getProperty("lastFileLocation")
        if (updates != null) {
            filterPath = updates
        }
        if (OS.Windows == os) {
            filterPath = System.getProperty("user.home", "c:\\")
        }
        dialog.filterPath = filterPath
        val imagePath = dialog.open()
        if (imagePath != null) {
            pathLabel.text = "Path: $imagePath"
            pathLabel.redraw()
            this.imagePath = imagePath
        }
    }

    private fun refreshValues(node: Element) {
        println("Current image placeholder element: ${node.toXML()}")
        lines = node.getAttributeValue("skipLines", UTD_NS)?.toIntOrNull()
        linesText.text = lines?.toString() ?: ""
        imagePath = node.getAttributeValue("src", UTD_NS)
        pathLabel.text = "Path: $imagePath"
        altTextText.text = node.getAttributeValue("alt", UTD_NS) ?: ""
        submitButton.text = "Update"
    }

    private fun getImageList(): List<String> {
        //Find all ImagePlaceholder elements in the document
        //Other xpath queries weren't working, so look for the skipLines attribute instead - only ImagePlaceholder elements have it
        //This one worked for the Bookmarks tool, so use it again.
        val xpath = """//*[@*[local-name() = 'skipLines']]"""
        val results = manager.simpleManager.doc.query(xpath).toList()
        println("Found ${results.size} image placeholders in document.")
        imageNodes = results.map{
            it as Element
        } as MutableList<Element>
        //One row per placeholder, in the same order as imageNodes so the selected index finds the node
        return imageNodes.map {
            listLabel(
                src = it.getAttributeValue("src", UTD_NS),
                lines = it.getAttributeValue("skipLines", UTD_NS),
                altText = it.getAttributeValue("alt", UTD_NS)
            )
        }
    }

    enum class Field { LINES, IMAGE, ALT_TEXT }

    data class InputProblem(val field: Field, val message: String)

    companion object {
        /**
         * What is wrong with the dialog's values, in the order of the fields, so the user can be
         * told what to fix. Empty when an image placeholder can be inserted. Lines must be fewer
         * than [linesPerPage] so the image fits on one page.
         */
        fun inputProblems(linesText: String, linesPerPage: Int, imagePath: String?, altText: String?): List<InputProblem> = buildList {
            val maxLines = linesPerPage - 1
            val lines = linesText.trim().toIntOrNull()
            when {
                linesText.isBlank() ->
                    add(InputProblem(Field.LINES, "Type the number of blank lines the image needs in Number of lines."))
                lines == null || lines < 1 || lines > maxLines ->
                    add(InputProblem(Field.LINES, "Number of lines must be a whole number from 1 to $maxLines so the image fits on one page."))
            }
            if (imagePath.isNullOrBlank()) add(InputProblem(Field.IMAGE, "Choose an image with the Select Image button."))
            if (altText.isNullOrBlank()) add(InputProblem(Field.ALT_TEXT, "Type a description of the image in Alt Text."))
        }

        /** Longest alt text shown in the image list before it is cut off with an ellipsis. */
        const val LIST_ALT_TEXT_MAX = 60

        /**
         * One row of the image list: file name, the number of lines the placeholder uses, and its
         * alt text. Missing values get a placeholder so the row still identifies the image.
         */
        fun listLabel(src: String?, lines: String?, altText: String?): String {
            val fileName = src.orEmpty().substringAfterLast('\\').substringAfterLast('/')
                .ifBlank { "No image" }
            val lineText = lines?.takeIf { it.isNotBlank() }?.let { "$it lines" } ?: "? lines"
            val alt = altText.orEmpty().replace(Regex("\\s+"), " ").trim()
                .let { if (it.length > LIST_ALT_TEXT_MAX) it.take(LIST_ALT_TEXT_MAX - 3).trimEnd() + "..." else it }
                .ifBlank { "no alt text" }
            return "$fileName | $lineText | $alt"
        }
    }
}
