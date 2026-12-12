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
package org.brailleblaster.bbx.fixers

import nu.xom.Element
import nu.xom.Node
import org.brailleblaster.bbx.BBX
import org.brailleblaster.utd.NamespaceMap
import org.brailleblaster.utd.internal.xml.FastXPath
import org.brailleblaster.utd.internal.xml.XMLHandler
import org.brailleblaster.utd.matchers.INodeMatcher

/**
 * A print book's sidebar, imported as a box. Braille boxes nest only one deep: a sidebar holding a sidebar is a
 * full box around a box, and a sidebar deeper than that joins the box it is in. A table cell can't hold a box, so
 * a sidebar in a table gives up its box lines, and so does a sidebar with no text, such as one holding only a
 * picture: there is nothing for box lines to set apart.
 */
class SidebarImportFixer : AbstractFixer() {
    override fun fix(matchedNode: Node) {
        BBX.CONTAINER.BOX.assertIsA(matchedNode)
        val box = matchedNode as Element
        when {
            !box.keepsBoxLines() -> XMLHandler.unwrapElement(box)
            box.boxDepth() == 0 && box.holdsABox() -> BBX._ATTRIB_OVERRIDE_STYLE[box] = FULL_BOX
            else -> BBX._ATTRIB_OVERRIDE_STYLE[box] = BOX
        }
    }

    /** A box this fixer hasn't seen yet: one without box lines. Fixing it gives it some, or unwraps it. */
    class UnstyledBoxMatcher : INodeMatcher {
        override fun isMatch(node: Node, namespaces: NamespaceMap): Boolean =
            BBX.CONTAINER.BOX.isA(node) && !BBX._ATTRIB_OVERRIDE_STYLE.has(node as Element)
    }

    companion object {
        const val BOX = "Box"
        const val FULL_BOX = "Full Box"
        private const val MAX_DEPTH = 2

        private fun Element.ancestors() = generateSequence(parent as? Element) { it.parent as? Element }

        private fun Element.isInTable() = ancestors().any { BBX.CONTAINER.TABLE.isA(it) || BBX.BLOCK.TABLE_CELL.isA(it) }

        /** How many boxes this box is in. */
        private fun Element.boxDepth() = ancestors().count { BBX.CONTAINER.BOX.isA(it) }

        private fun Element.keepsBoxLines() = !isInTable() && boxDepth() < MAX_DEPTH && value.isNotBlank()

        /** Whether a box that keeps its box lines is in this one. */
        private fun Element.holdsABox() = FastXPath.descendant(this).filterIsInstance<Element>()
            .any { BBX.CONTAINER.BOX.isA(it) && it.keepsBoxLines() }
    }
}
