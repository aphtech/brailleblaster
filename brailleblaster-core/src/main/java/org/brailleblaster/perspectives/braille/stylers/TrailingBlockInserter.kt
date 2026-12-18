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
package org.brailleblaster.perspectives.braille.stylers

import nu.xom.Attribute
import nu.xom.Element
import nu.xom.Node
import org.brailleblaster.bbx.BBX
import org.brailleblaster.bbx.findBlockOrNull
import org.brailleblaster.bbx.fixers2.LiveFixer
import org.brailleblaster.perspectives.braille.Manager
import org.brailleblaster.perspectives.braille.mapping.elements.TextMapElement
import org.brailleblaster.perspectives.braille.messages.Sender
import org.brailleblaster.perspectives.mvc.events.ModifyEvent
import org.brailleblaster.util.PILCROW

/**
 * Creates a block after the last block of the document, holding a pilcrow that the user overwrites by typing.
 * The caller decides where the caret goes and whether a page break applies.
 */
object TrailingBlockInserter {
    @JvmStatic
    fun findLastBlock(manager: Manager): Element {
        var lastTME = manager.mapList.findPreviousNonWhitespace(manager.mapList.size - 1)
        var lastBlock: Element? = null
        // Skip trailing TMEs outside any block, e.g. a bottom box line whose brl follows the box container
        while (lastTME != null) {
            lastBlock = lastTME.node.findBlockOrNull()
            if (lastBlock != null) break
            lastTME = manager.mapList.findPreviousNonWhitespace(manager.mapList.indexOf(lastTME) - 1)
        }
        return lastBlock ?: throw RuntimeException("Could not find last block")
    }

    /**
     * Appends the pilcrow block after [lastBlock] and returns its TME.
     */
    @JvmStatic
    fun appendPilcrowBlock(manager: Manager, lastBlock: Element): TextMapElement {
        //Break out of containers. See RT 6603
        var block = lastBlock
        var blockParent: Node? = block.parent
        while (BBX.CONTAINER.isA(blockParent)) {
            block = blockParent as Element
            blockParent = block.parent
        }

        // Reusing a box's style would draw a new box around the placeholder block.
        // Reusing an image placeholder's style would make the new text block a placeholder too.
        val lastStyle = block
            .takeUnless { BBX.CONTAINER.BOX.isA(it) || BBX.BLOCK.IMAGE_PLACEHOLDER.isA(it) }
            ?.getAttributeValue("utd-style")
        val newBlock = if (lastStyle != null) {
            val style = manager.simpleManager.utdManager.getBaseStyle(lastStyle, block)
            BBX.BLOCK.STYLE.create(style)
        } else {
            BBX.BLOCK.DEFAULT.create()
        }
        newBlock.addAttribute(Attribute(LiveFixer.NEWPAGE_PLACEHOLDER_ATTRIB, "true"))
        newBlock.appendChild(PILCROW)
        block.parent.appendChild(newBlock)

        manager.stopFormatting()
        manager.simpleManager.dispatchEvent(ModifyEvent(Sender.NO_SENDER, true, block, newBlock))

        return manager.mapList.getPrevious(manager.mapList.size - 1, true)
    }
}
