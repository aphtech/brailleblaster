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
import org.brailleblaster.utd.utils.stripUTDRecursive
import org.eclipse.swt.graphics.Point

class Replace {

    var replaceClickCount = 0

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
                val resumeAt = replaceControl(m, click, domCon, viewCon)

                //Tell the manager the document has changed - but haven't we done this already?
                m.waitForFormatting(true)
                //Find Next starts after the replaced text, so it never finds what was just inserted or kept
                resumeAt?.let { m.textView.setSelection(it.coerceIn(0, m.textView.charCount)) }

                //Update the view state and click object
                val end = viewCon.currentViewState
                click.replaced = end
                //I'm not sure that SavedSearches actually works as expected
                SavedSearches.addToMemory(click)

                //Find the next match from the cursor, with search state made after replacing: the old
                //state still lists the nodes that replacing split or removed
                val next = Click(click.settings, end, true)
                return Find().find(m, next, DOMControl(next), ViewControl(m, next))
            } else {
                return false
            }
        } else {
            //println("Node is null, returning false")
            return false
        }
    }


    /**
     * The "Brains" of the replace function. Replaces the selected match and returns the view offset
     * just after the replaced text, where Find Next should continue (null to leave the cursor alone).
     */
    private fun replaceControl(m: Manager, click: Click, domCon: DOMControl, viewCon: ViewControl): Int? {
        val selection: Point = m.textView.selection
        val array: Array<TextMapElement> = m.mapList.getElementsOneByOne(selection.x, selection.y).toTypedArray()
        val acrossNodes = array.size > 1
        val nodeList: MutableList<Node> = ArrayList()
        var resumeAt: Int? = null

        val replaceString = click.settings.replaceString.orEmpty()
        if (replaceString.isEmpty() && click.settings.replaceHasAttributes()) {
            //Replacing formatting only: keep the text, and format just the matched part of each node
            nodeList += splitToSelection(m, array, selection, domCon)
            resumeAt = selection.y
        } else if (click.settings.findHasText() || replaceString.isNotEmpty()) {
            //With an empty Replace With box and no formatting this deletes the match, like Replace All
            //Same capitalization rule as Replace All, worked out from the text being replaced
            val inserted = if (replaceString.isEmpty()) "" else SearchUtils.matchReplaceCase(
                m.textView.selectionText, replaceString, click.settings.isFindCaseSensitive
            )
            val n: Text
            val before: String
            val after: String
            if (acrossNodes) {
                //The nodes are joined, and the match is a node of its own
                n = viewCon.acrossNodeReplace(array, selection.x, selection.y) as Text
                before = ""
                after = ""
            } else {
                //The text around the match comes from the node: the view can leave out or add white space
                n = array[0].node as Text
                val start = array[0].getStart(m.mapList)
                val to = printLength(m, start, selection.y).coerceAtMost(n.value.length)
                val from = printLength(m, start, selection.x).coerceAtMost(to)
                before = n.value.substring(0, from)
                after = n.value.substring(to)
            }
            n.value = before + inserted + after

            var result: Node = n
            if (click.settings.replaceHasAttributes() && inserted.isNotEmpty()) {
                result = domCon.split(n, 0, n.value.length, before.length, before.length + inserted.length)
            }
            if (result is Text && result.value.isEmpty()) {
                result = result.findBlock()
            }
            nodeList.add(result)
            resumeAt = selection.x + inserted.length
        } else {
            //Nothing to replace with: the dialog refuses this, so nothing changes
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

        //Reformat the changed text from scratch, as Replace All does, so both give the same braille
        nodeList.forEach { node -> (node as? Element ?: node.parent as? Element)?.stripUTDRecursive() }
        m.simpleManager.dispatchEvent(ModifyEvent(Sender.SEARCH, nodeList, true))
        return resumeAt
    }

    /**
     * Splits each text node in the selection at the selection's edges, and returns the selected pieces.
     * The view can show line breaks inside a node's text, so view offsets are counted without them.
     */
    private fun splitToSelection(
        m: Manager, array: Array<TextMapElement>, selection: Point, domCon: DOMControl
    ): List<Node> = array.mapNotNull { tme ->
        val node = tme.node as? Text ?: return@mapNotNull null
        val start = tme.getStart(m.mapList)
        val end = tme.getEnd(m.mapList)
        val from = printLength(m, start, maxOf(selection.x, start))
        val to = printLength(m, start, minOf(selection.y, end)).coerceAtMost(node.value.length)
        if (from >= to) null else domCon.split(node, 0, node.value.length, from, to)
    }

    private fun printLength(m: Manager, start: Int, pos: Int): Int =
        if (pos <= start) 0 else m.textView.getText(start, pos - 1).count { it != '\r' && it != '\n' }
}
