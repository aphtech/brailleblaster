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
import org.brailleblaster.utd.matchers.INodeMatcher
import org.brailleblaster.utd.properties.EmphasisType
import org.brailleblaster.utils.xom.childNodes

/**
 * A production note the publisher marked optional (`<prodnote render="optional">`) is a note about the print
 * book, such as "Image is spanning on 2 Pages". It becomes a transcriber's note, written as the "7-5" style
 * with transcriber's note indicators, the way an image's alt text is.
 *
 * A note in an image goes after the image, as alt text does, so it isn't taken for the image's description.
 * A production note without `render="optional"` is left alone: in an image group it is the description.
 */
class OptionalProdnoteImportFixer : AbstractFixer() {
    override fun fix(matchedNode: Node) {
        BBX.CONTAINER.PRODNOTE.assertIsA(matchedNode)
        val note = matchedNode as Element
        val notes = note.childNodes.toList().map { if (BBX.BLOCK.isA(it)) transcriberNote(it as Element) else it.also(Node::detach) }
        val (parent, index) = note.placeAfterImage()
        note.detach()
        notes.reversed().forEach { parent.insertChild(it, index) }
    }

    /** Where the notes go: in place of the production note, or after the image holding it. */
    private fun Element.placeAfterImage(): Pair<Element, Int> {
        val image = generateSequence(parent as? Element) { it.parent as? Element }.lastOrNull { BBX.CONTAINER.IMAGE.isA(it) }
            ?: return (parent as Element).let { it to it.indexOf(this) }
        // An image in a block can't be followed by a block inside it: the notes go after the block
        val after = (image.parent as Element).takeIf { BBX.BLOCK.isA(it) } ?: image
        val parent = after.parent as Element
        return parent to parent.indexOf(after) + 1
    }

    private fun transcriberNote(block: Element): Element = BBX.BLOCK.STYLE.create(STYLE).apply {
        block.getAttributeValue("id")?.let { addAttribute(nu.xom.Attribute("id", it)) }
        appendChild(BBX.INLINE.EMPHASIS.create(EmphasisType.TRANS_NOTE).apply {
            block.childNodes.toList().forEach { it.detach(); appendChild(it) }
        })
        block.detach()
    }

    class Matcher : INodeMatcher {
        override fun isMatch(node: Node, namespaces: NamespaceMap): Boolean =
            BBX.CONTAINER.PRODNOTE.isA(node) && (node as Element).getAttributeValue("render") == "optional"
    }

    companion object {
        const val STYLE = "7-5"
    }
}
