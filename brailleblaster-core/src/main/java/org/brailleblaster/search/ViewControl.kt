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

import nu.xom.*
import org.brailleblaster.bbx.BBX
import org.brailleblaster.bbx.findBlockOrNull
import org.brailleblaster.math.mathml.MathMLElement
import org.brailleblaster.perspectives.braille.Manager
import org.brailleblaster.perspectives.braille.mapping.elements.TableTextMapElement
import org.brailleblaster.perspectives.braille.mapping.elements.TextMapElement
import org.brailleblaster.perspectives.braille.mapping.maps.MapList
import org.brailleblaster.search.SavedSearches.lastMemory
import org.brailleblaster.search.SearchController.Companion.logIt
import org.brailleblaster.search.SearchUtils.checkCorrectAttributes
import org.brailleblaster.search.SearchUtils.checkUneditable
import org.brailleblaster.search.SearchUtils.isBraille
import org.brailleblaster.search.SearchUtils.matchPhrase
import org.brailleblaster.utd.internal.xml.FastXPath
import org.brailleblaster.utd.internal.xml.XMLHandler

class ViewControl(val m: Manager, val click: Click) {
    /**
     * Need to check current element in the case of a user locating a word with
     * find and then pressing replace.
     */
    fun checkToReplaceCurrent(): Node? {
        if (m.textView.selectionText.isEmpty()) {
            return null
        }

        var current = m.mapList.getClosest(m.textView.caretOffset, true).node
        val x = m.textView.selectionRange.x
        val y = m.textView.selectionRange.y + x

        if (checkUneditable(current)) {
            return null
        }
        //A selection across a paragraph break is never a match: Find skips those
        if (!inOneBlock(coveredElements(x, y))) {
            return null
        }

        /*
     * RT 5280 - deal with a cursor between elements -- getClosest will not
     * guarantee the highlighted passage's node will be the one returned.
     * i.e. <p><strong>HI</strong>[cursor here]THERE</p> may return THERE
     * even if your selection is HI
     */
        val allElements = m.getAllTextMapElementsInRange(x, y)
        val array = allElements.toTypedArray()
        if (allElements.isEmpty()) {
            return null
        } else if (allElements.size == 1) {
            current = array[0]!!.node
        } else if (allElements.size == 2) {
            if (x == array[1]!!.getEnd(m.mapList)) {
                current = array[0]!!.node
            } else if (y == array[0]!!.getStart(m.mapList)) {
                current = array[1]!!.node
            } else if (x == array[1]!!.getStart(m.mapList)) {
                current = array[1]!!.node
            }
        }
        if (checkCorrectAttributes(current, click)) {
            //With no Find text, Find highlighted text that has the Find formatting
            if (!click.settings.findHasText() || matchPhrase(m.textView.selectionText, click, false).hasNext()) {
                if (lastMemory != null && lastMemory!!.replaced != null) {
                    if (current == lastMemory!!.replaced!!.mapElement.node) {
                        if (x != lastMemory!!.replaced!!.cursorOffset) {
                            return current
                        }
                    } else {
                        return current
                    }
                }
                return current
            }
        }
        return null
    }

    val currentViewState: ViewState
        get() {
            val index = m.textView.caretOffset
            val mapElement = m.mapList.getClosest(index, true)
            val section = m.getSection(mapElement.node)
            return ViewState(index, section, mapElement)
        }

    fun findNodeAndHighlight(node: Node, forward: Boolean = true) {
        val startSection = click.initialView.section
        val sections = if (forward) startSection until m.sectionList.size else startSection downTo 0
        for (i in sections) {
            val section = m.sectionList[i]
            val list = section.list
            val listSize = list.size
            for (j in 0 until listSize) {
                val mapElement = list[j]
                if (mapElement.node != null && mapElement.node == node) {
                    if (!section.isVisible) {
                        m.useResetSectionMethod(i)
                        m.mapList.setCurrent(0)
                        m.waitForFormatting(true)
                    }
                    //If not finding emphasis...
                    if ((click.settings.findHasStyle() || click.settings.findHasContainer()) && !(click.settings.findHasEmphasis())) {
                        highlightMultipleElements(
                            node, mapElement.getStart(m.mapList),
                            mapElement.getEnd(m.mapList), j, list
                        )
                    } else {
                        m.textView.topIndex = m.textView.getLineAtOffset(mapElement.getStart(m.mapList))
                        m.text.highlight(mapElement.getStart(m.mapList), mapElement.getEnd(m.mapList))
                    }
                    return
                }
            }
        }
    }

    fun highlightMultipleElements(node: Node, start: Int, end: Int, mapIndex: Int, list: MapList) {
        var curEnd = end
        var block: Node? = node
        while (block != null && !BBX.BLOCK.isA(block)) {
            block = block.parent
        }
        if (block == null) {
            logIt("Node unattached to document")
            return
        }
        var siblings: List<Node> = FastXPath.following(node).filterIsInstance<Text>().toList()
        siblings = removeBraille(siblings)
        if (siblings.isNotEmpty()) {
            var unexaminedChildren = true
            var siblingsExamined = 0
            var previous: Node? = node
            while (unexaminedChildren && siblingsExamined < siblings.size) {
                val child = siblings[siblingsExamined]
                if (parentChildRelationship(child, block)) {
                    siblingsExamined++
                } else {
                    unexaminedChildren = false
                    // get map element offset for this last child
                    if (previous != node) {
                        for (j in mapIndex until list.size) {
                            val mapElement = list[j]
                            if (mapElement.node != null) { //Beware the null nodes
                                if (mapElement.node == previous) {
                                    curEnd = mapElement.getEnd(m.mapList)
                                }
                            }
                        }
                    }
                }
                previous = child
            }

            if (unexaminedChildren) {
                SearchController.log.debug("Last child of parent included in sibling text condensation")
                // get map element offset for this last child
                if (previous != node) {
                    for (j in mapIndex until list.size) {
                        val mapElement = list[j]
                        if (mapElement.node == previous) {
                            curEnd = mapElement.getEnd(m.mapList)
                        }
                    }
                }
            }
        }
        m.textView.topIndex = m.textView.getLineAtOffset(start)
        m.text.highlight(start, curEnd)
    }

    private fun removeBraille(siblings: List<Node>): List<Node> {
        return siblings.filterNot { XMLHandler.ancestorElementIs(it) { obj: Element -> isBraille(obj) } }
    }

    private fun parentChildRelationship(child: Node?, block: Node): Boolean {
        var node = child
        while (node != null) {
            if (block == node) {
                return true
            }
            node = node.parent
        }
        return false
    }

    fun findInSection(section: Int, possiblesCorrectAttributes: List<Node?>): Boolean {
        var buffer = 0
        val view: String
        if (section == click.initialView.section) {
            view = m.textView.text.substring(
                m.textView.caretOffset,
                m.textView.charCount
            )
            buffer = m.textView.caretOffset
        } else {
            logIt(" resetting to $section")
            m.useResetSectionMethod(section)
            m.waitForFormatting(true)
            m.mapList.setCurrent(0)
            view = m.textView.text
        }
        val match = matchPhrase(view, click, false)
        while (match.hasNext()) {
            val pair = match.next

            logIt(
                (" looking at match pair " + m.textView.getText(pair.start + buffer, pair.end + buffer)
                        + " at " + pair.start + buffer + ", " + pair.end + buffer)
            )

            if (isAllowedMatch(pair.start + buffer, pair.end + buffer, possiblesCorrectAttributes)) {
                m.textView.topIndex = m.textView.getLineAtOffset(pair.start + buffer)
                logIt(
                    "highlighting match pair " + m.textView.getText(pair.start + buffer, pair.end + buffer)
                )

                m.text.highlight(pair.start + buffer, pair.end + buffer)
                return true
            }
        }
        return false
    }

    /**
     * Highlights the last match in [section] that starts before the cursor. In an
     * earlier section, matches in the later sections loaded with it are skipped.
     */
    fun findInSectionBackward(section: Int, possiblesCorrectAttributes: List<Node?>): Boolean {
        val limit = if (section == click.initialView.section) {
            click.initialView.cursorOffset
        } else {
            logIt(" resetting to $section")
            m.useResetSectionMethod(section)
            m.waitForFormatting(true)
            m.mapList.setCurrent(0)
            m.sectionList.getOrNull(section + 1)
                ?.takeIf { it.isVisible }
                ?.list?.firstOrNull()
                ?.getStart(m.mapList)
                ?: m.textView.charCount
        }
        val pair = matchPhrase(m.textView.text, click, false).indices
            .filter { it.start < limit }
            .lastOrNull { isAllowedMatch(it.start, it.end, possiblesCorrectAttributes) }
            ?: return false
        m.textView.topIndex = m.textView.getLineAtOffset(pair.start)
        m.text.highlight(pair.start, pair.end)
        return true
    }

    /**
     * True when the match is in one paragraph and every node it covers is one that can match. Replace All
     * searches one paragraph at a time, so Find skips matches that cross a paragraph break.
     */
    private fun isAllowedMatch(start: Int, end: Int, possiblesCorrectAttributes: List<Node?>): Boolean =
        coveredElements(start, end).let { covered ->
            inOneBlock(covered) && covered.all {
                possiblesCorrectAttributes.contains(it.node) || it is TableTextMapElement || it is MathMLElement
            }
        }

    /**
     * The map elements the text from [start] to [end] covers. The range lookup also gives the element
     * that ends where the text starts; it isn't part of the text, so it is left out.
     */
    private fun coveredElements(start: Int, end: Int): List<TextMapElement> =
        m.mapList.getElementInSelectedRange(start, end).filter { it.getEnd(m.mapList) > start }

    private fun inOneBlock(elements: List<TextMapElement>): Boolean =
        elements.mapNotNull { it.node?.findBlockOrNull() }.distinct().size <= 1

    fun getNodeFromBeginning(section: Int): List<Node> {
        val array: MutableList<Node> = ArrayList()
        val sectionElement = m.sectionList[section]
        val maplist = sectionElement.list
        for (textMapElement in maplist) {
            if (textMapElement.node != null) {
                array.add(textMapElement.node)
            }
        }
        return array
    }

    val nodeFromCurrent: List<Node>
        get() {
            val array: MutableList<Node> = ArrayList()
            val maplist = m.mapList
            val currentIndex = m.mapList
                .getNodeIndex(m.mapList.getClosest(m.textView.caretOffset, true))
            for (i in currentIndex until maplist.size) {
                if (maplist[i].node != null) {
                    array.add(maplist[i].node)
                }
            }
            return array
        }

    /** The nodes of the loaded view up to and including the one at the cursor. */
    val nodeToCurrent: List<Node>
        get() {
            val currentIndex = m.mapList.getNodeIndex(m.mapList.getClosest(click.initialView.cursorOffset, true))
            return (0..currentIndex).mapNotNull { m.mapList[it].node }
        }
}
