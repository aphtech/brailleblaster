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

import nu.xom.Node
import nu.xom.Text
import org.brailleblaster.utd.internal.xml.FastXPath
import org.brailleblaster.utd.internal.xml.splitNode

/**
 * @param forward true to collect the nodes after the start node, false for the
 * nodes before it (nearest first). The start node, when it matches, comes first.
 */
class DOMControl(private val click: Click, forward: Boolean = true) {
    val possiblesCorrectAttributes: MutableList<Node> = click.initialView.mapElement.node.let { start ->
        val others = if (forward) FastXPath.following(start) else FastXPath.preceding(start).asSequence()
        (sequenceOf(start) + others.filterIsInstance<Text>())
            .filter { SearchUtils.checkCorrectAttributes(it, click) }
            .toMutableList()
    }

    fun searchNoView(array: List<Node>): String {
        return array.joinToString(separator = "") { "${it.value} " }
    }

    fun searchNoViewNoSpaces(array: List<Node>): String {
        return array.joinToString(separator = "") { it.value }
    }

    fun split(theNode: Node, nodeStart: Int, nodeEnd: Int, selectionStart: Int, selectionEnd: Int): Node {
        val toReturn: Node
        val n = theNode as Text
        toReturn = if (nodeStart == selectionStart) {
            if (nodeEnd == selectionEnd) {
                n
            } else {
                val list = n.splitNode(
                    selectionEnd - nodeStart
                )
                list[0]
            }
        } else {
            val list: List<Text> = if (nodeEnd == selectionEnd) {
                n.splitNode(
                    selectionStart - nodeStart
                )
            } else {
                n.splitNode(
                    selectionStart - nodeStart,
                    selectionEnd - nodeStart
                )
            }
            list[1]
        }
        return toReturn
    }
}
