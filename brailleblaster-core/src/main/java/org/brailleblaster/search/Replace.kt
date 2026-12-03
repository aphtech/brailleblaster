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
package org.brailleblaster.search

import nu.xom.Element
import nu.xom.Node
import nu.xom.Text
import org.brailleblaster.bbx.BBX
import org.brailleblaster.bbx.findBlock
import org.brailleblaster.perspectives.braille.Manager
import org.brailleblaster.perspectives.braille.mapping.elements.TextMapElement
import org.brailleblaster.perspectives.braille.messages.Sender
import org.brailleblaster.perspectives.braille.stylers.StyleHandler
import org.brailleblaster.perspectives.mvc.events.ModifyEvent
import org.eclipse.swt.graphics.Point

class Replace {

    var replaceClickCount = 0
    var doExtraFind = false

    fun replace(m: Manager, click: Click): Boolean {
        //println("Replace.replace; clickCount:" + replaceClickCount)
        replaceClickCount++
        val domCon = DOMControl(click)
        val viewCon = ViewControl(m, click)

        //println("Selected text size: " + m.text.selectedText.size)

        val node: Node? = viewCon.checkToReplaceCurrent()

        if (node != null) {
            //println("Node is not null")
            if (!SearchUtils.checkUneditable(node)) {
                //println("Node is editable")
                replaceControl(m, click, domCon, viewCon)

                //Tell the manager the document has changed - but haven't we done this already?
                m.waitForFormatting(true)

                //Update the view state and click object
                val end = viewCon.currentViewState
                click.replaced = end
                //I'm not sure that SavedSearches actually works as expected
                SavedSearches.addToMemory(click)

                //Using find() here advances the text selection. It's stupid but it works.
                val fm = Find()
                if (doExtraFind) {
                    //Equally stupid is this solution: performing an extra find() when replacing the same case-sensitive word
                    fm.find(m, click, domCon, viewCon)
                    doExtraFind = false
                }

                return fm.find(m, click, domCon, viewCon)
            } else {
                return false
            }
        } else {
            //println("Node is null, returning false")
            return false
        }
    }


    //The "Brains" of the replace function. Deals with calculating text positions and all that horrible stuff.
    private fun replaceControl(m: Manager, click: Click, domCon: DOMControl, viewCon: ViewControl) {
        val selection: Point = m.textView.selection
        val array: Array<TextMapElement> = m.mapList.getElementsOneByOne(selection.x, selection.y).toTypedArray()
        val acrossNodes = array.size > 1
        val nodeList: MutableList<Node> = ArrayList()
        //println("ReplaceControl initialized")

        val replaceString = click.settings.replaceString
        if (!replaceString.isNullOrEmpty()) {
            var n: Node
            var nodeStart: Int
            var nodeEnd: Int
            var selectionStart: Int
            var selectionEnd: Int

            if (acrossNodes) {
                n = viewCon.acrossNodeReplace(array, selection.x, selection.y)
                nodeStart = selection.x
                selectionStart = nodeStart
                nodeEnd = selection.y
                selectionEnd = nodeEnd
            } else {
                n = array[0].node
                nodeStart = array[0].getStart(m.mapList)
                nodeEnd = array[0].getEnd(m.mapList)
                selectionStart = selection.x
                selectionEnd = selection.y
            }

            val viewText: String = m.textView.getText(nodeStart, nodeEnd - 1)
            //Same capitalization rule as Replace All, worked out from the text being replaced
            val inserted = SearchUtils.matchReplaceCase(
                m.textView.selectionText, replaceString, click.settings.isFindCaseSensitive
            )
            //When the inserted text is itself a match, Find would select it again; skip past it
            doExtraFind = SearchUtils.matchPhrase(inserted, click, false).hasNext()
            var before = viewText.take(selectionStart - nodeStart)
            val textWithControlChars = before.length
            //Strip out windows newlines
            before = before
                .replace("\n".toRegex(), "")
                .replace("\r".toRegex(), "")

            val textNoControlChars = before.length
            val controlCharsBeforeText = textWithControlChars - textNoControlChars
            //Strip out windows newlines
            val after = viewText.substring(selectionEnd - nodeStart)
                .replace("\n".toRegex(), "")
                .replace("\r".toRegex(), "")

            (n as Text).value = before + inserted + after

            val oldLength = selectionEnd - selectionStart
            val newLength: Int = inserted.length
            selectionEnd = selectionEnd - controlCharsBeforeText + (newLength - oldLength)
            selectionStart = nodeStart + before.length

            if (click.settings.replaceHasAttributes()) {
                n = domCon.split(n, nodeStart, nodeEnd, selectionStart, selectionEnd)
            }

            if (n is Text && n.value.isEmpty()) {
                n = n.findBlock()
            }

            nodeList.add(n)
        } else {
            //println("replace has no text")
            for (textMapElement in array) {
                nodeList.add(textMapElement.node)
            }
        }

        if (click.settings.replaceHasEmphasis()) {
            //println("replaceHasEmphasis")
            for (node in nodeList) {
                SearchUtils.modifyEmphasis(node, click.settings.replaceEmphasisFormatting)
            }
        }

        click.settings.replaceStyleFormatting?.let {
            //println("replaceHasStyle")
            for (value in nodeList) {
                var node: Node? = value.parent
                while (node != null && !BBX.BLOCK.isA(node)) {
                    node = node.parent
                }
                //Might consider modifying this method to be "changeStyle" instead, as that's all you can really do:
                // change one style from another
                if (node != null) {
                    StyleHandler.addStyle(node as Element, it.style, m)
                }
            }
        }

        if (click.settings.replaceHasContainer()) {
            //Containers are currently disabled in the replace menu, as some can't be changed from one to another.
            //println("replaceHasContainer")
            SearchUtils.changeContainer(nodeList, click.settings.replaceContainerFormatting, m)
        }

        m.simpleManager.dispatchEvent(ModifyEvent(Sender.SEARCH, nodeList, true))
    }
}