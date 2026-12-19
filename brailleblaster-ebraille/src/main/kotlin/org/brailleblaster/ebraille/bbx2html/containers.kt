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
import org.brailleblaster.utils.xml.UTD_NS
import org.jsoup.nodes.Node

internal fun Element.processContainer(): Collection<Node> = when (BBX.CONTAINER.getSubType(this)) {
    BBX.CONTAINER.BOX -> listOf(if (style == "Sidebar") processSidebar() else processBox())
    BBX.CONTAINER.LIST -> processList()
    BBX.CONTAINER.TABLETN -> processTableNote()
    BBX.CONTAINER.TABLE -> processTable()
    BBX.CONTAINER.IMAGE -> listOf(processImageGroup())
    BBX.CONTAINER.PRODNOTE -> transcriberNote(processChildren())
    BBX.CONTAINER.NOTE -> wrap(processChildren(), "div") { attr("role", FOOTNOTE_ROLE) }
    BBX.CONTAINER.PROSE -> wrap(processChildren(), "div") { addClass("linenum").addClass("prose") }
    else -> processChildren()
}

private fun Element.processBox(): org.jsoup.nodes.Element {
    val (boxSymbol, cssClass) = when (style) {
        "Full Box" -> "\u283f" to "full-box"
        else -> "\u2836" to "box"
    }
    return org.jsoup.nodes.Element("div").addClass(cssClass).attr("type", boxSymbol).appendChildren(processChildren())
        .also { if (cssClass == "box") it.markNemethBox() }
}

/** BrailleBlaster's Sidebar style has no box lines, so it is no box. */
private fun Element.processSidebar(): org.jsoup.nodes.Element =
    org.jsoup.nodes.Element("aside").appendChildren(processChildren())

/** An image group: its image, when it has one of its own, then its description and caption. */
private fun Element.processImageGroup(): org.jsoup.nodes.Element =
    org.jsoup.nodes.Element("figure").appendChildren(listOfNotNull(imageElement()) + processChildren())

/**
 * A table: its caption, then its header rows in `thead`, its body rows in `tbody` and its footer rows in
 * `tfoot`, as HTML orders them. Header rows are the rows imported from the print book's `thead`; a table
 * without any takes them from its stairstep or linear transcriber's note. When there are none and the cells
 * don't say whether they were `th` or `td`, the first row of a simple or listed table holds column headings,
 * unless they are turned off.
 */
private fun Element.processTable(): List<org.jsoup.nodes.Element> =
    if (getAttributeValue("tableCopy", UTD_NS) == "true") {
        listOf()
    } else {
        val tableFormat = getAttributeValue("format")
        val rows = childElements.filter { BBX.CONTAINER.TABLE_ROW.isA(it) }
        val rowsOf = { type: BBX.TableRowType -> rows.filter { it.rowType == type } }
        val headRows = rowsOf(BBX.TableRowType.HEAD).processTableRows(headerCells = true).ifEmpty { headerRowFromTableNote(this) }
        // A table imported with th and td cells says which are headings: only a table without them takes its
        // column headings from its braille format
        val cellsAreKnown = rows.flatMap { it.childElements }
            .any { BBX._ATTRIB_ORIGINAL_ELEMENT.getOptional(it).orElse(null) in listOf("th", "td") }
        val firstRowIsHeading = headRows.isEmpty() && !cellsAreKnown && when (tableFormat) {
            "simple" -> getAttributeValue("columnHeading") != "false"
            "listed" -> true
            else -> false
        }
        val bodyRows = rowsOf(BBX.TableRowType.NORMAL).let { body ->
            body.take(1).processTableRows(headerCells = firstRowIsHeading) + body.drop(1).processTableRows()
        }
        listOf(
            org.jsoup.nodes.Element("table").also {
                if (tableFormat in listOf("listed", "stairstep", "linear")) {
                    it.attr("class", tableFormat)
                }
            }.appendChildren(
                listOfNotNull(
                    processCaption(),
                    tableSection("thead", headRows),
                    tableSection("tbody", bodyRows),
                    tableSection("tfoot", rowsOf(BBX.TableRowType.FOOT).processTableRows()),
                )
            )
        )
    }

private val Element.rowType: BBX.TableRowType
    get() = BBX.CONTAINER.TABLE_ROW.ATTRIB_ROW_TYPE.getOptional(this).orElse(BBX.TableRowType.NORMAL)

private fun tableSection(tag: String, rows: List<org.jsoup.nodes.Element>): org.jsoup.nodes.Element? =
    rows.takeIf { it.isNotEmpty() }?.let { org.jsoup.nodes.Element(tag).appendChildren(it) }

/**
 * The table's caption, from the caption containers it holds. A caption of one paragraph keeps only that
 * paragraph's content (and its id), so the caption reads as the table's title.
 */
private fun Element.processCaption(): org.jsoup.nodes.Element? =
    childElements.filter { BBX.CONTAINER.CAPTION.isA(it) }.flatMap { it.processChildren() }
        .takeIf { it.isNotEmpty() }
        ?.let { content ->
            val only = content.singleOrNull() as? org.jsoup.nodes.Element
            org.jsoup.nodes.Element("caption").apply {
                if (only != null && only.normalName() == "p" && only.attributes().all { it.key == "id" }) {
                    only.id().takeIf { it.isNotEmpty() }?.let { id(it) }
                    appendChildren(only.childNodes().toList())
                } else {
                    appendChildren(content)
                }
            }
        }

/** The spans a cell was imported with. Only spans over more than one row or column are written. */
private val SPAN_ATTRIBUTES = listOf("rowspan", "colspan")

/**
 * Rows of cells. A cell imported as a `th` or `td` stays one, even in a header row; any other cell is a
 * header cell when [headerCells] says so.
 */
private fun Iterable<Element>.processTableRows(headerCells: Boolean = false): List<org.jsoup.nodes.Element> = map { r ->
    org.jsoup.nodes.Element("tr").appendChildren(r.childElements.filter { BBX.BLOCK.TABLE_CELL.isA(it) }
        .map { c ->
            val isHeader = when (BBX._ATTRIB_ORIGINAL_ELEMENT.getOptional(c).orElse(null)) {
                "th" -> true
                "td" -> false
                else -> headerCells
            }
            org.jsoup.nodes.Element(if (isHeader) "th" else "td").apply {
                SPAN_ATTRIBUTES.forEach { name ->
                    c.getAttributeValue(name)?.trim()?.toIntOrNull()?.takeIf { it > 1 }?.let { attr(name, it.toString()) }
                }
            }.appendChildren(c.processContent()).withSourceId(c)
        })
}

/** The element next to this one, past the braille formatting elements between them. */
private fun Element.neighbour(step: Int): Element? {
    val siblings = (parent as? Element)?.childElements?.filterNot { it.namespaceURI == UTD_NS } ?: return null
    return siblings.getOrNull(siblings.indexOfFirst { it === this } + step)
}

/** The headings in a table's transcriber's note: the blocks that hold them, and one element per heading. */
private data class NoteHeadings(val blocks: List<Element>, val cells: List<Element>)

/**
 * The column headings a stairstep or linear [table] has in this transcriber's note. A stairstep note has one
 * block for each, after its first; a linear note has them all in its last block, each in a span.
 */
private fun Element.headingsFor(table: Element): NoteHeadings {
    val blocks = childElements.filter { BBX.BLOCK.isA(it) }
    val styled = blocks.filter { it.style == "Table TN Heading" }
    return when {
        styled.isNotEmpty() -> NoteHeadings(styled, styled)
        table.getAttributeValue("format") == "stairstep" -> blocks.drop(1).let { NoteHeadings(it, it) }
        else -> blocks.takeLast(1).filter { b -> b.childElements.any { BBX.SPAN.OTHER.isA(it) } }
            .let { last -> NoteHeadings(last, last.flatMap { it.childElements }.filter { BBX.SPAN.OTHER.isA(it) }) }
    }
}

/** Whether this table's column headings are in its transcriber's note: it has no heading rows of its own. */
private fun Element.takesHeadingsFromNote(): Boolean = BBX.CONTAINER.TABLE.isA(this) &&
    getAttributeValue("format") in listOf("stairstep", "linear") &&
    childElements.none { BBX.CONTAINER.TABLE_ROW.isA(it) && it.rowType == BBX.TableRowType.HEAD }

private fun headerRowFromTableNote(table: Element): List<org.jsoup.nodes.Element> =
    table.neighbour(-1)?.takeIf { BBX.CONTAINER.TABLETN.isA(it) && table.takesHeadingsFromNote() }
        ?.headingsFor(table)?.cells.orEmpty()
        .map { org.jsoup.nodes.Element("th").appendChildren(it.processContent()) }
        .takeIf { it.isNotEmpty() }
        ?.let { listOf(org.jsoup.nodes.Element("tr").appendChildren(it)) }
        .orEmpty()

/** A table's transcriber's note, without the column headings that go in the table itself. */
private fun Element.processTableNote(): Collection<Node> {
    val headings = neighbour(1)?.takeIf { it.takesHeadingsFromNote() }?.let { headingsFor(it).blocks }.orEmpty()
    return transcriberNote(childElements.filterNot { child -> headings.any { it === child } }.processSiblings())
}

/** [content] in a transcriber's note, unless it is made of transcriber's notes already. */
internal fun transcriberNote(content: Collection<Node>): Collection<Node> =
    if (content.all { it is org.jsoup.nodes.Element && it.normalName() == "div" && it.hasClass(TRANSCRIBER_NOTE) }) content
    else listOf(org.jsoup.nodes.Element("div").addClass(TRANSCRIBER_NOTE).appendChildren(content))

/** [content] in a new [tag] element set up by [setUp], or nothing when there is no content. */
private fun wrap(content: Collection<Node>, tag: String, setUp: org.jsoup.nodes.Element.() -> Unit = {}): Collection<Node> =
    if (content.isEmpty()) listOf() else listOf(org.jsoup.nodes.Element(tag).apply(setUp).appendChildren(content))

private val ENDNOTE_CLASSES = setOf("endnote", "endnotes", "rearnote", "rearnotes")

/** Whether this is a note the print book collects at its end: its class says so, or it is in the rear matter. */
internal fun Element.isEndnote(): Boolean {
    if (!BBX.CONTAINER.NOTE.isA(this)) return false
    val classes = getAttributeValue("class").orEmpty().split(' ')
    return when {
        classes.any(ENDNOTE_CLASSES::contains) -> true
        "footnote" in classes -> false
        else -> generateSequence(parent as? Element) { it.parent as? Element }
            .any { BBX._ATTRIB_ORIGINAL_ELEMENT.getOptional(it).orElse(null) == "rearmatter" }
    }
}

private const val NEMETH_BEGIN = "⠸⠩"
private const val NEMETH_END = "⠸⠱"

/**
 * Makes this a Nemeth box when one Nemeth passage fills it. The standard puts that passage's begin and end
 * indicators in the box lines, where the stylesheet draws them, so they leave the text.
 */
private fun org.jsoup.nodes.Element.markNemethBox() {
    val texts = nodeStream(org.jsoup.nodes.TextNode::class.java).toList().filterNot { it.isBlank }
    val text = texts.joinToString(separator = "") { it.wholeText }.trim()
    val isOnePassage = text.startsWith(NEMETH_BEGIN) && text.lastIndexOf(NEMETH_BEGIN) == 0 &&
        text.endsWith(NEMETH_END) && text.indexOf(NEMETH_END) == text.length - NEMETH_END.length
    if (!isOnePassage || !texts.first().wholeText.trimStart().startsWith(NEMETH_BEGIN) || !texts.last().wholeText.trimEnd().endsWith(NEMETH_END)) return
    addClass("nemeth")
    texts.first().let { it.text(it.wholeText.trimStart().removePrefix(NEMETH_BEGIN).trimStart()) }
    texts.last().let { it.text(it.wholeText.trimEnd().removeSuffix(NEMETH_END).trimEnd()) }
    setOf(texts.first(), texts.last()).filter { it.wholeText.isEmpty() }.forEach { it.removeWithEmptyParents(this) }
}
