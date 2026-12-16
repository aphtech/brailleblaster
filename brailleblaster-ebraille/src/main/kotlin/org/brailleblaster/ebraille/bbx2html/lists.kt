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
import org.brailleblaster.ebraille.ListItem
import org.brailleblaster.ebraille.toHtml
import org.brailleblaster.utd.internal.xml.FastXPath
import org.brailleblaster.utd.properties.UTDElements
import org.brailleblaster.utils.xml.BB_NS
import org.brailleblaster.utils.xml.UTD_NS
import org.brailleblaster.utils.xom.childNodes
import org.jsoup.nodes.Node

/**
 * Blocks that belong together in one list. BrailleBlaster saves most of them as separate blocks, each with
 * its own style ("T3-5" is a second level contents entry), with or without a list around them.
 *
 * [cssClass] is the class the eBraille tagging best practices (2.12) reserve for the list.
 */
internal enum class ListGroup(val tag: String, val cssClass: String?, private val stylePattern: Regex?) {
    /** A list with no purpose of its own. */
    NORMAL("ul", null, null),
    TOC("ol", "toc", Regex("""T(\d+)-\d+""")),
    EXERCISE("ul", "exercise", Regex("""E(\d+)-\d+|Exercise Item""")),
    INDEX("ul", "index", Regex("""I(\d+)-\d+""")),
    GLOSSARY("dl", "glossary", Regex("""G(\d+)-\d+|Base Glossary Term""")),
    POETRY("ul", "poetry", Regex("""P(\d+)-\d+""")),

    /** A whole stanza in one block: a list of its own, so a blank line stays between stanzas. */
    STANZA("ul", "poetry", Regex("Poetic Stanza")),

    /** Notes collected at the end of the book. Not a list, but they go in one section. */
    ENDNOTES("section", null, null);

    fun matches(styleName: String): Boolean = stylePattern?.matches(styleName) == true

    /** The nesting level a style of this group stands for: its first line starts in cell 1, 3, 5... */
    fun levelOf(styleName: String): Int? =
        stylePattern?.matchEntire(styleName)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { (it - 1) / 2 }

    fun createContainer(level: Int): org.jsoup.nodes.Element = org.jsoup.nodes.Element(tag).apply {
        if (this@ListGroup == NORMAL) attr("style", "list-style-type: none")
        if (level == 0) cssClass?.let { addClass(it) }
    }
}

private val MARGIN_GROUPS = mapOf(
    BBX.MarginType.TOC to ListGroup.TOC,
    BBX.MarginType.EXERCISE to ListGroup.EXERCISE,
    BBX.MarginType.INDEX to ListGroup.INDEX,
)

/** The style translation resolved and the style saved on the element: formatting a poem replaces the first. */
private val Element.styleNames: List<String>
    get() = listOfNotNull(getAttributeValue(UTDElements.UTD_STYLE_ATTRIB), BBX._ATTRIB_OVERRIDE_STYLE.getOptional(this).orElse(null))

/** The group a block's own style or margin type puts it in, or null. */
internal fun Element.listGroup(): ListGroup? = when {
    isEndnote() -> ListGroup.ENDNOTES
    !BBX.BLOCK.isA(this) || style in HEADING_STYLES -> null
    else -> ListGroup.entries.firstOrNull { group -> styleNames.any(group::matches) }
        ?: takeIf { BBX.BLOCK.MARGIN.isA(it) }
            ?.let { BBX.BLOCK.MARGIN.ATTRIB_MARGIN_TYPE.getOptional(it).orElse(null) }?.let(MARGIN_GROUPS::get)
}

private fun Element.levelIn(group: ListGroup): Int =
    styleNames.firstNotNullOfOrNull(group::levelOf)
        ?: takeIf { BBX.BLOCK.MARGIN.isA(it) }?.let { BBX.BLOCK.MARGIN.ATTRIB_INDENT.getOptional(it).orElse(null) }
        ?: getAttributeValue("itemLevel", BB_NS)?.toIntOrNull()
        ?: 0

/**
 * A list item with what sits between it and the next item: page numbers, images and other blocks that
 * import left in the list. HTML allows only items straight inside a list, so they join the item before them.
 */
private class ListEntry(val item: Element, val following: MutableList<Element> = mutableListOf())

/** Neighbouring blocks of one [group], or one other element when there is no group. */
private class Run(val group: ListGroup?, first: Element) {
    val entries = mutableListOf(ListEntry(first))

    /** Page numbers after the last entry: they join it only if the list goes on after them. */
    val pages = mutableListOf<Element>()

    fun add(item: Element) {
        entries.last().following += pages
        pages.clear()
        entries += ListEntry(item)
    }
}

/** A block import made only to hold a page number, which needs no paragraph of its own. */
private fun Element.onlyPageNum(): Element? =
    childElements.filterNot { it.namespaceURI == UTD_NS }.singleOrNull()
        ?.takeIf { BBX.BLOCK.DEFAULT.isA(this) && BBX.SPAN.PAGE_NUM.isA(it) }

private fun Element.isPage(): Boolean = BBX.BLOCK.PAGE_NUM.isA(this) || onlyPageNum() != null

/**
 * Splits siblings into runs. [itemGroup] is the group of a list item with no group of its own, when these are
 * a list's children: what follows such an item and is in no group itself belongs to the item.
 */
private fun Iterable<Element>.runs(itemGroup: ListGroup?): List<Run> = buildList {
    for (child in this@runs.filterNot { it.namespaceURI == UTD_NS }) {
        val group = child.listGroup() ?: itemGroup?.takeIf { BBX.BLOCK.LIST_ITEM.isA(child) }
        val run = lastOrNull()?.takeIf { it.group != null }
        when {
            run != null && group == run.group && group != ListGroup.STANZA -> run.add(child)
            run != null && group == null && itemGroup != null && BBX.BLOCK.LIST_ITEM.isA(run.entries.last().item) ->
                run.entries.last().following += child
            run != null && group == null && child.isPage() -> run.pages += child
            else -> add(Run(group, child))
        }
    }
}

/** Siblings as HTML, with those that make up a list in one list. */
internal fun Iterable<Element>.processSiblings(): List<Node> = runs(itemGroup = null).flatMap { run ->
    val group = run.group ?: return@flatMap run.entries.single().item.processElement()
    run.entries.map { it.item }.withPoemLines(run.toHtml(group)) + run.pages.flatMap { it.processElement() }
}

/** A list container's children, most of which are its items. */
internal fun Element.processList(): List<Node> {
    val itemGroup = when (BBX.CONTAINER.LIST.ATTRIB_LIST_TYPE.get(this)) {
        BBX.ListType.DEFINITION -> ListGroup.GLOSSARY
        BBX.ListType.POEM, BBX.ListType.POEM_LINE_GROUP -> ListGroup.POETRY
        else -> ListGroup.NORMAL
    }
    val nodes = childElements.runs(itemGroup).flatMap { run ->
        val group = run.group ?: return@flatMap run.entries.single().item.processListLead()
        run.toHtml(group) + run.pages.flatMap { it.processListContent() }
    }
    // The stanzas of a poem are lists in a list: only the outer one holds the line numbers
    return if (generateSequence(parent as? Element) { it.parent as? Element }.any { BBX.ListType.POEM.isA(it) }) nodes
    else listOf(this).withPoemLines(nodes)
}

/** [nodes], inside a `div` for line numbered poetry when the poem they are made from has line numbers. */
private fun List<Element>.withPoemLines(nodes: List<Node>): List<Node> =
    if (nodes.isNotEmpty() && any { e -> FastXPath.descendant(e).any { BBX.SPAN.POEM_LINE_NUMBER.isA(it) } }) {
        listOf(org.jsoup.nodes.Element("div").addClass("linenum").addClass("poetry").appendChildren(nodes))
    } else nodes

/** Something import left in a list that isn't an item: a page number, an image or a block. */
private fun Element.processListContent(): Collection<Node> =
    onlyPageNum()?.let { listOf(it.processPageNum()) } ?: processElement()

/**
 * What is in a list but belongs to no item, written outside it. A list's own heading (`hd` in the print
 * book) names the list, so it is a paragraph, not a heading of the book's structure.
 */
private fun Element.processListLead(): Collection<Node> =
    if (BBX._ATTRIB_ORIGINAL_ELEMENT.getOptional(this).orElse(null) == "hd") processParagraph() else processListContent()

private fun Run.processEndnotes(): List<Node> = entries.flatMap { entry ->
    listOfNotNull(
        entry.item.processChildren().takeIf { it.isNotEmpty() }
            ?.let { org.jsoup.nodes.Element("div").appendChildren(it).withSourceId(entry.item) }
    ) + entry.following.flatMap { it.processListContent() }
}.takeIf { it.isNotEmpty() }
    ?.let { listOf(org.jsoup.nodes.Element("section").attr("role", "doc-endnotes").appendChildren(it)) }
    .orEmpty()

private fun Run.toHtml(group: ListGroup): List<Node> {
    if (group == ListGroup.ENDNOTES) return processEndnotes()
    val levels = entries.map { it.item.levelIn(group) }
    val depths = if (group == ListGroup.NORMAL) levels else nestingDepths(levels)
    val list = entries.zip(depths) { entry, depth -> ListItem(entry, depth) }.toHtml(
        level = 0,
        containerFactory = group::createContainer,
    ) { withFollowing(it.element, group) }
    if (group == ListGroup.GLOSSARY) list.repairDefinitionLists()
    return listOfNotNull(list.takeIf { it.childrenSize() > 0 })
}

/** Keeps definition lists valid: each starts with a term, and a nested one is in a definition. */
private fun org.jsoup.nodes.Element.repairDefinitionLists() {
    select("dl").mapNotNull { it.firstElementChild() }.filter { it.normalName() == "dd" }.forEach { it.tagName("dt") }
    select("dt > dl").forEach { nested ->
        val definition = org.jsoup.nodes.Element("dd")
        nested.parent()!!.after(definition)
        definition.appendChild(nested)
    }
}

/**
 * How deep each item is nested, counting only the levels in use above it: a list that starts with a second
 * level entry, or skips a level, needs no empty items to hold its entries.
 */
internal fun nestingDepths(levels: List<Int>): List<Int> {
    val open = ArrayDeque<Int>()
    return levels.map { level ->
        while (open.isNotEmpty() && open.last() >= level) open.removeLast()
        open.addLast(level)
        open.size - 1
    }
}

/**
 * The items made from [entry], with what follows it at the end of the last. An entry with no text still gets
 * an element to hold what follows it.
 */
private fun withFollowing(entry: ListEntry, group: ListGroup): Collection<org.jsoup.nodes.Element> {
    val following = entry.following.flatMap { it.processListContent() }
    val items = when (group) {
        ListGroup.GLOSSARY -> entry.item.processGlossaryEntry()
        ListGroup.TOC -> entry.item.processTocEntry()
        else -> entry.item.processParagraph(tag = "li")
    }.ifEmpty {
        if (following.isEmpty()) listOf() else listOf(org.jsoup.nodes.Element(if (group.tag == "dl") "dd" else "li"))
    }
    items.firstOrNull()?.withSourceId(entry.item)
    // A contents entry lays its title and page number out side by side: a div keeps a page break off that line
    if (following.isNotEmpty()) items.lastOrNull()?.appendChildren(
        if (group == ListGroup.TOC) listOf(org.jsoup.nodes.Element("div").appendChildren(following)) else following
    )
    return items
}

/** Marks the page number in a contents entry until [processTocEntry] puts it after the title. */
private const val TOC_PAGE = "data-bb-toc-page"

private fun Element.isTocPage(): Boolean =
    getAttributeValue("toc-type", UTD_NS) == "page" || "TOC Page" in styleNames

/** Whether this is the page number of a contents entry. */
internal fun Element.isTocEntryPage(): Boolean = BBX.SPAN.isA(this) && isTocPage() &&
    generateSequence(parent as? Element) { it.parent as? Element }.firstOrNull { BBX.BLOCK.isA(it) }?.listGroup() == ListGroup.TOC

internal fun Element.processTocPage(): org.jsoup.nodes.Element =
    org.jsoup.nodes.Element("span").attr(TOC_PAGE, "").appendChildren(childNodes.flatMap { it.processContent() })

/** A contents entry: its title and its page number, each in a `span`. The stylesheet draws the guide dots. */
private fun Element.processTocEntry(): Collection<org.jsoup.nodes.Element> = processParagraph(tag = "li").onEach { li ->
    val pages = li.select("[$TOC_PAGE]").toList()
    pages.forEach { it.removeWithEmptyParents(li) }
    if (pages.isEmpty()) return@onEach
    val title = li.childNodes().toList()
    if (title.isNotEmpty()) {
        li.appendChild(org.jsoup.nodes.Element("span").appendChildren(title))
        li.appendText(" ")
    }
    li.appendChild(org.jsoup.nodes.Element("span").appendChildren(pages.flatMap { it.childNodes().toList() }))
}

/** Removes this node, and the elements in [root] that held nothing else. */
internal fun Node.removeWithEmptyParents(root: org.jsoup.nodes.Element) {
    val parent = parent() as? org.jsoup.nodes.Element
    remove()
    if (parent != null && parent !== root && parent.childNodeSize() == 0) parent.removeWithEmptyParents(root)
}
