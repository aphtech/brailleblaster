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
package org.brailleblaster.utd.actions

import nu.xom.Element
import nu.xom.Node
import nu.xom.Text
import org.brailleblaster.utd.ITranslationEngine
import org.brailleblaster.utd.internal.xml.FastXPath
import org.brailleblaster.utd.properties.BrailleTableType
import org.brailleblaster.utd.properties.UTDElements
import org.brailleblaster.utd.utils.TextTranslator
import org.brailleblaster.utils.braille.BrailleUnicodeConverter

/**
 * Superscript text (`sup` in a print book). It is translated with the text around it, so contractions and
 * numbers read across it as in print; then [ScriptLevels] puts the UEB level indicators into its braille.
 */
class SuperscriptAction : GenericAction()

/** Subscript text (`sub` in a print book), as [SuperscriptAction]. */
class SubscriptAction : GenericAction()

/**
 * UEB level indicators (Rules of Unified English Braille 3.24) for superscript and subscript text: the
 * superscript indicator ⠔ or the subscript indicator ⠢ before it, and grouping indicators ⠣…⠜ around it when
 * it is more than one item (a number, a letter or a symbol), as in K₍eq₎. A number in it starts with its own
 * numeric indicator, so 10²³ reads `#aj9#bc`.
 *
 * Other braille codes (EBAE, and Nemeth books' literary text) are left as they were: their rules differ.
 */
internal object ScriptLevels {
    private const val SUPERSCRIPT = "9"
    private const val SUBSCRIPT = "5"
    private const val GROUP_OPEN = "<"
    private const val GROUP_CLOSE = ">"
    private const val NUMERIC = "#"

    /** On a script's first brl once its indicators are in; a new translation makes a new brl without it. */
    private const val MARKED = "scriptLevel"

    private val ACTIONS = mapOf(
        SuperscriptAction::class.java.simpleName to SUPERSCRIPT,
        SubscriptAction::class.java.simpleName to SUBSCRIPT,
    )

    private val NUMBER = Regex("""\d[\d.,]*""")

    /** Marks raised or lowered only by print convention, which braille writes on the base line. */
    private val IGNORED = Regex("""[®™©]+""")

    /** Adds the level indicators to the braille of every superscript and subscript in [block], just translated. */
    fun apply(block: Node, tableType: BrailleTableType, context: ITranslationEngine) {
        if (block !is Element) return
        val settings = context.brailleSettings
        if (!TextTranslator.isUebLiterary(tableType, tableType.getTableName(settings))) return
        val cell: (String) -> String =
            if (settings.isUseAsciiBraille) { s -> s } else { s -> BrailleUnicodeConverter.asciiToUnicodeLouis(s) }
        FastXPath.descendantOrSelf(block).filterIsInstance<Element>()
            .mapNotNull { e -> e.getAttributeValue(UTDElements.UTD_ACTION_ATTRIB)?.let { ACTIONS[it] }?.let { e to it } }
            .toList()
            .forEach { (script, indicator) -> mark(script, indicator, cell) }
    }

    private fun mark(script: Element, indicator: String, cell: (String) -> String) {
        // The print text: the brl elements translation added hold braille
        val text = FastXPath.descendant(script).filterIsInstance<Text>()
            .filter { t -> generateSequence(t.parent as? Element) { it.parent as? Element }.takeWhile { it != script }.none { UTDElements.BRL.isA(it) } }
            .joinToString("") { it.value }.trim()
        if (text.isEmpty() || IGNORED.matches(text)) return
        val brls = FastXPath.descendant(script).filterIsInstance<Element>().filter { UTDElements.BRL.isA(it) }.toList()
        val first = brls.firstOrNull { it.value.isNotEmpty() } ?: return
        // A table translates its cells inside its own block: a script is marked once per translation
        if (first.getAttribute(MARKED) != null) return
        first.addAttribute(nu.xom.Attribute(MARKED, "true"))
        val last = brls.last { it.value.isNotEmpty() }
        val oneItem = text.length == 1 || NUMBER.matches(text)
        // Digits continuing a number before the script were translated without their numeric indicator
        val numeric = if (text.first().isDigit() && !first.value.startsWith(cell(NUMERIC))) NUMERIC else ""
        val before = cell(indicator + (if (oneItem) "" else GROUP_OPEN) + numeric)
        prepend(first, before)
        if (!oneItem) append(last, cell(GROUP_CLOSE))
    }

    /** Puts [cells] at the start of [brl], each mapped to the print character its first cell was. */
    private fun prepend(brl: Element, cells: String) {
        val textNode = brl.getChild(0) as? Text ?: return
        textNode.value = cells + textNode.value
        brl.getAttribute("index")?.let { index ->
            val values = index.value.trim().split(' ').filter { it.isNotEmpty() }
            val firstIndex = values.firstOrNull() ?: "0"
            index.value = (List(cells.length) { firstIndex } + values).joinToString(" ")
        }
    }

    /** Puts [cells] at the end of [brl], each mapped to the print character its last cell was. */
    private fun append(brl: Element, cells: String) {
        val textNode = brl.getChild(brl.childCount - 1) as? Text ?: return
        textNode.value = textNode.value + cells
        brl.getAttribute("index")?.let { index ->
            val values = index.value.trim().split(' ').filter { it.isNotEmpty() }
            val lastIndex = values.lastOrNull() ?: "0"
            index.value = (values + List(cells.length) { lastIndex }).joinToString(" ")
        }
    }
}
