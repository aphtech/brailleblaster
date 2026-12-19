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
package org.brailleblaster.ebraille.bbx2html

import nu.xom.Element
import nu.xom.Node
import nu.xom.Text
import org.brailleblaster.bbx.BBX
import org.brailleblaster.ebraille.asciiToEbraille
import org.brailleblaster.utd.internal.xml.FastXPath
import org.brailleblaster.utd.properties.EmphasisType
import org.brailleblaster.utd.properties.UTDElements
import org.brailleblaster.utils.xml.UTD_NS
import org.brailleblaster.utils.xom.childNodes

internal fun Element.processContent(): Collection<org.jsoup.nodes.Node> = when {
    UTDElements.BRL.isA(this) || isTableBrl(this) -> processBrl()
    BBX.SPAN.PAGE_NUM.isA(this) -> listOf(this.processPageNum())
    BBX.SPAN.IMAGE.isA(this) -> listOfNotNull(imageElement()) + childNodes.flatMap { it.processContent() }
    BBX.INLINE.LINK.isA(this) -> processLink()
    BBX.INLINE.MATHML.isA(this) -> listOf(this.processMathML())
    BBX.INLINE.EMPHASIS.isA(this) -> processEmphasis()
    BBX.SPAN.PROSE_LINE_NUMBER.isA(this) || BBX.SPAN.POEM_LINE_NUMBER.isA(this) -> listOfNotNull(lineNumberElement())
    noteTarget(this) != null -> listOf(processNoteReference())
    isSourceLink(this) -> listOf(processSourceLink())
    isTocEntryPage() -> listOf(processTocPage())
    // A span with a print book id holds it, in case a link points there; resolveSourceIds drops it if not
    getAttributeValue("id") != null && BBX.SPAN.isA(this) ->
        listOf(org.jsoup.nodes.Element("span").appendChildren(childNodes.flatMap { it.processContent() }).withSourceId(this))
    else -> childNodes.flatMap { it.processContent() }
}

/** A link from the print book (`a href`), which import keeps as a span with its `href`. */
private fun isSourceLink(element: Element): Boolean =
    BBX.SPAN.OTHER.isA(element) && BBX._ATTRIB_ORIGINAL_ELEMENT.getOptional(element).orElse(null) == "a" &&
        !element.getAttributeValue("href").isNullOrBlank()

private fun Element.processSourceLink(): org.jsoup.nodes.Element =
    org.jsoup.nodes.Element("a").attr("href", getAttributeValue("href").trim())
        .appendChildren(childNodes.flatMap { it.processContent() })
        .withSourceId(this)

/** The id of the note a note reference points at, or null for anything else. */
private fun noteTarget(element: Element): String? = element.takeIf { BBX.SPAN.NOTEREF.isA(it) }
    ?.let { it.getAttributeValue("idref") ?: it.getAttributeValue("href") }
    ?.trim()?.removePrefix("#")?.takeIf { it.isNotEmpty() }

private fun Element.processNoteReference(): org.jsoup.nodes.Element =
    org.jsoup.nodes.Element("a").attr("href", "#" + noteTarget(this)).attr("role", "doc-noteref")
        .appendChildren(childNodes.flatMap { it.processContent() })
        .withSourceId(this)

/**
 * Braille that formatting adds to fit one braille page: the stylesheet draws the guide dots to fit the
 * reader's line, and line numbers are written where they belong in the text.
 */
private val PAGE_LAYOUT_BRAILLE = listOf("guideWord", "runningHead", "guideDots", "lineNumber")

private fun isExcludeBrlOnly(node: Node): Boolean = node is Element && UTDElements.BRLONLY.isA(node) && node.getAttributeValue("type") in PAGE_LAYOUT_BRAILLE

private fun Element.processBrl(): List<org.jsoup.nodes.Node> = listOf(org.jsoup.nodes.TextNode(asciiToEbraille(this.childNodes.filter {
    !(UTDElements.BRL_PAGE_NUM.isA(it) || UTDElements.PRINT_PAGE_NUM.isA(it) || isExcludeBrlOnly(it))
}.joinToString(separator = "") { it.value })))

/** A link made in BrailleBlaster: an internal one names its target's link id (a bookmark). */
private fun Element.processLink(): Collection<org.jsoup.nodes.Element> = processParagraph(tag = "a", attributes = mapOf("href" to if (BBX.INLINE.LINK.IS_EXTERNAL.get(this)) {
    BBX.INLINE.LINK.ATTRIB_HREF.get(this)
} else {
    "#" + BBX.INLINE.LINK.ATTRIB_HREF.get(this).removePrefix("#")
}))

private fun isTableBrl(node: Node): Boolean = node is Element && node.namespaceURI == UTD_NS && node.localName == "tablebrl"

internal fun Node.processContent(): Collection<org.jsoup.nodes.Node> = when(this) {
    is Element -> this.processContent()
    else -> listOf()
}

/** The element for each kind of emphasis, outermost first when a text has several. */
private val EMPHASIS_ELEMENTS: List<Pair<EmphasisType, () -> org.jsoup.nodes.Element>> = listOf(
    EmphasisType.TRANS_NOTE to { element("span", TRANSCRIBER_NOTE) },
    EmphasisType.NO_CONTRACT to { element("span", "grade-1") },
    EmphasisType.BOLD to { element("strong") },
    EmphasisType.ITALICS to { element("em") },
    EmphasisType.UNDERLINE to { element("em", "underline") },
    EmphasisType.SCRIPT to { element("em", "script") },
    EmphasisType.TRANS_1 to { element("em", "trans1") },
    EmphasisType.TRANS_2 to { element("em", "trans2") },
    EmphasisType.TRANS_3 to { element("em", "trans3") },
    EmphasisType.TRANS_4 to { element("em", "trans4") },
    EmphasisType.TRANS_5 to { element("em", "trans5") },
)

private fun element(tag: String, cssClass: String? = null) =
    org.jsoup.nodes.Element(tag).apply { cssClass?.let { attr("class", it) } }

/** Emphasised text, in one element for each kind it has. Untranslated text (NO_TRANSLATE) is no emphasis. */
private fun Element.processEmphasis(): Collection<org.jsoup.nodes.Node> {
    val types = BBX.INLINE.EMPHASIS.ATTRIB_EMPHASIS.getOptional(this).orElse(null).orEmpty()
    val elements = EMPHASIS_ELEMENTS.filter { (type, _) -> type in types }.map { (_, create) -> create() }
        // A link may point at the text even when it has no element of its own
        .ifEmpty { listOfNotNull(element("span").takeIf { getAttributeValue("id") != null }) }
    val content: Collection<org.jsoup.nodes.Node> = childNodes.flatMap { it.processContent() }
    return elements.foldRight(content) { outer, inner -> listOf(outer.appendChildren(inner)) }
        .also { it.firstOrNull()?.withSourceId(this) }
}

private fun Element.processMathML(): org.jsoup.nodes.Element = org.jsoup.nodes.Element("span").attr("class", "math").appendChildren(childNodes.flatMap { it.processContent() })

private const val ASCII_BRAILLE_DIGITS = "jabcdefghi"

/** A print line number in ASCII braille, for one that translation left no braille for. */
private fun brailleLineNumber(print: String): String =
    if (print.isNotEmpty() && print.all { it in '0'..'9' }) print.map { ASCII_BRAILLE_DIGITS[it - '0'] }.joinToString("", prefix = "#")
    else print

/**
 * A line number, as the standard has it: an empty `span` whose `aria-label` is the number in braille, which
 * the stylesheet puts in the right margin. A prose number keeps its braille itself. A poem number's is on its
 * line, as a number or, for lettered lines, a letter.
 */
internal fun Element.lineNumberElement(): org.jsoup.nodes.Element? {
    val translated = FastXPath.descendant(this).filterIsInstance<Element>().filter { UTDElements.BRL.isA(it) }
        .joinToString(separator = "") { it.value }
    val print = getAttributeValue("printLineNum") ?: childNodes.filterIsInstance<Text>().joinToString("") { it.value }.trim()
    val onLine = (parent as? Element)?.takeIf { BBX.SPAN.POEM_LINE_NUMBER.isA(this) }
        ?.getAttributeValue(if (print.toIntOrNull() != null) "linenum" else "lineletter")
    val braille = listOf(getAttributeValue("linenum"), onLine, translated, brailleLineNumber(print))
        .firstOrNull { !it.isNullOrBlank() } ?: return null
    return element("span", "linenum").attr("aria-label", asciiToEbraille(braille.trim()))
}
