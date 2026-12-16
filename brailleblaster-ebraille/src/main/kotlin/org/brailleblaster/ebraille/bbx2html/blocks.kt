/*
 * Copyright (C) 2025-2026 American Printing House for the Blind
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
package org.brailleblaster.ebraille.bbx2html

import nu.xom.Element
import org.brailleblaster.bbx.BBX
import org.brailleblaster.ebraille.asciiToEbraille
import org.brailleblaster.utils.xml.BB_NS
import org.brailleblaster.utils.xml.UTD_NS
import org.brailleblaster.utils.xom.childNodes

internal fun Element.processBlock(): Collection<org.jsoup.nodes.Element> = when (BBX.BLOCK.getSubType(this)) {
    BBX.BLOCK.STYLE -> processStyle()
    BBX.BLOCK.LIST_ITEM -> processParagraph(tag = "li")
    BBX.BLOCK.PAGE_NUM -> listOf(processPageNum())
    BBX.BLOCK.IMAGE_PLACEHOLDER -> listOfNotNull(placeholderImageElement()) + processParagraph()
    BBX.BLOCK.DEFAULT, BBX.BLOCK.MARGIN -> processStyle()
    else -> processParagraph()
}

private fun Element.processLinkId(supplier: () -> org.jsoup.nodes.Element): org.jsoup.nodes.Element =
    supplier().also { elem ->
        BBX.BLOCK.LINKID.getOptional(this).ifPresent { elem.id(it) }
    }

internal fun Element.processPageNum(): org.jsoup.nodes.Element =
    processLinkId {
        org.jsoup.nodes.Element("span").attr("role", "doc-pagebreak").apply {
            val brl = getFirstChildElement("brl", UTD_NS)
            attr("aria-label", brl.getAttributeValue("printPage").orEmpty().ifEmpty { "-" })
            appendText(asciiToEbraille(brl.getAttributeValue("printPageBrl").orEmpty().ifEmpty { "\u2824" }))
        }.withSourceId(this)
    }

/** The braille heading style that import gives each print heading element. */
private val IMPORTED_HEADING_STYLES = mapOf(
    "h1" to "Centered Heading", "bridgehead" to "Centered Heading",
    "h2" to "Cell 5 Heading", "hd" to "Cell 5 Heading",
) + (3..8).associate { "h$it" to "Cell 7 Heading" }

private val LEVEL_SECTION = Regex("""level([1-8])""")

/**
 * The HTML heading level of a heading imported from a print book and still in the style import gave it.
 * Braille has only three heading styles, so `h3` to `h8` share one: the print element keeps the book's
 * own levels. A generic heading (`hd`) sits one level below the `levelN` section it is in. Null for a
 * heading made or restyled in BrailleBlaster, which takes its level from its style.
 */
private fun Element.printHeadingLevel(): Int? {
    val element = BBX._ATTRIB_ORIGINAL_ELEMENT.getOptional(this).orElse(null) ?: return null
    if (element !in IMPORTED_HEADING_STYLES || IMPORTED_HEADING_STYLES[element] != style) return null
    return when (element) {
        "h1", "bridgehead" -> 1
        "hd" -> generateSequence(parent as? Element) { it.parent as? Element }
            .firstNotNullOfOrNull { a -> BBX._ATTRIB_ORIGINAL_ELEMENT.getOptional(a).orElse(null)?.let { LEVEL_SECTION.matchEntire(it) } }
            ?.let { it.groupValues[1].toInt() + 1 } ?: 2
        else -> element.removePrefix("h").toInt()
    }.coerceAtMost(6)
}

/** The styles of headings, with the HTML heading of each. */
private val HEADING_TAGS = mapOf(
    "Centered Heading" to "h1", "Cell 5 Heading" to "h2", "Cell 7 Heading" to "h3",
    "TOC Centered Heading" to "h1", "TOC Centered Heading NB" to "h1",
    "TOC Cell 5 Heading" to "h2", "TOC Cell 7 Heading" to "h3",
    "TPage Heading" to "h1", "Special Symbol Heading" to "h2",
)
internal val HEADING_STYLES: Set<String> = HEADING_TAGS.keys

internal const val FOOTNOTE_ROLE = "doc-footnote"

// The class the eBraille tagging best practices reserve for a transcriber's note, on a span or a div
internal const val TRANSCRIBER_NOTE = "transcriber-note"

/** The one emphasis this block holds, when it is a transcriber's note: a block that is a note all through. */
private fun Element.onlyTranscriberNote(): Element? = childElements.singleOrNull()
    ?.takeIf { childNodes.all { it is Element || it.value.isBlank() } && BBX.INLINE.EMPHASIS.isA(it) }
    ?.takeIf { it.getAttributeValue("emphasis", BB_NS) == "TRANS_NOTE" }

private fun Element.processStyle(): Collection<org.jsoup.nodes.Element> = printHeadingLevel()?.let { processParagraph(tag = "h$it") }
    ?: onlyTranscriberNote()?.let { note -> note.processParagraph(tag = "div", attributes = mapOf("class" to TRANSCRIBER_NOTE)) }
    ?: HEADING_TAGS[style]?.let { processParagraph(tag = it) }
    ?: when (style) {
    "Blocked Text" -> processParagraph(tag = "p", attributes = mapOf("class" to "left-justified"))
    "Centered Text" -> processParagraph(tag = "p", attributes = mapOf("class" to "centered"))
    "1-1", "Blocked Text Skip" -> processParagraph(attributes = mapOf("class" to "left-aligned"))
    "1-3" -> processParagraph(attributes = mapOf("class" to "hanging"))
    "Directions", "Directions 7-5" -> processParagraph(attributes = mapOf("class" to "directions"))
    "Footnote" -> processParagraph(attributes = if (isInNote()) mapOf() else mapOf("role" to FOOTNOTE_ROLE))
    "Line Number" -> listOfNotNull(lineNumberElement())
    "TRNote", "Transcriber Notes TPage Element" ->
        transcriberNote(processParagraph()).filterIsInstance<org.jsoup.nodes.Element>()
    else -> processParagraph()
}

/** Whether a note around this block has the note's role already. */
private fun Element.isInNote(): Boolean =
    generateSequence(parent as? Element) { it.parent as? Element }.any { BBX.CONTAINER.NOTE.isA(it) }

internal fun Element.processParagraph(
    tag: String = "p",
    attributes: Map<String, String> = mapOf()
): Collection<org.jsoup.nodes.Element> {
    val content = childNodes.flatMap { it.processContent() }
    return if (content.isNotEmpty()) {
        listOf(processLinkId {
            org.jsoup.nodes.Element(tag).apply {
                for ((k, v) in attributes) {
                    attr(k, v)
                }
            }.appendChildren(content)
        })
    } else {
        listOf()
    }
}

private sealed interface DefinitionListItem {
    data class Term(val element: Element) : DefinitionListItem
    data class Definition(val elements: List<Element>) : DefinitionListItem
}

internal fun Element.processDefinitionListItem(): List<org.jsoup.nodes.Element> =
    childElements.fold(listOf<DefinitionListItem>()) { acc, element ->
        if (BBX.SPAN.DEFINITION_TERM.isA(element)) {
            acc + DefinitionListItem.Term(element)
        } else {
            val prev = acc.lastOrNull()
            if (prev is DefinitionListItem.Definition) {
                acc.dropLast(1) + DefinitionListItem.Definition(prev.elements + element)
            } else {
                acc + DefinitionListItem.Definition(listOf(element))
            }
        }
    }.flatMap {
        when (it) {
            is DefinitionListItem.Term -> it.element.processParagraph(tag = "dt")
            is DefinitionListItem.Definition -> listOf(
                org.jsoup.nodes.Element("dd")
                .appendChildren(it.elements.flatMap { e -> e.processContent() })
            )
        }
    }.also { it.firstOrNull()?.let { elem -> processLinkId { elem } } }

/**
 * A glossary entry's terms and definitions. In a definition list the terms are marked. A glossary style
 * outside one may start with a guide word instead, and a block of the term style is all term.
 */
internal fun Element.processGlossaryEntry(): List<org.jsoup.nodes.Element> {
    val children = childElements
    val guideWords = children.takeWhile { BBX.SPAN.GUIDEWORD.isA(it) }
    return when {
        style == "Base Glossary Term" -> processParagraph(tag = "dt").toList()
        guideWords.isEmpty() || children.any { BBX.SPAN.DEFINITION_TERM.isA(it) } ->
            processDefinitionListItem().filter { it.childNodeSize() > 0 }
        else -> (guideWords.flatMap { it.processParagraph(tag = "dt") } + listOfNotNull(
            children.drop(guideWords.size).flatMap { it.processContent() }.takeIf { it.isNotEmpty() }
                ?.let { org.jsoup.nodes.Element("dd").appendChildren(it) }
        )).also { items -> items.firstOrNull()?.let { processLinkId { it } } }
    }
}
