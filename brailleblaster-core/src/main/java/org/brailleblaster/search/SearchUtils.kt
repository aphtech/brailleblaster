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

import nu.xom.Element
import nu.xom.Node
import nu.xom.Text
import org.brailleblaster.bbx.BBX
import org.brailleblaster.bbx.findBlockOrNull
import org.brailleblaster.math.mathml.MathModuleUtils
import org.brailleblaster.perspectives.braille.Manager
import org.brailleblaster.perspectives.mvc.modules.misc.StylesMenuModule
import org.brailleblaster.search.SearchCriteria.*
import org.brailleblaster.utd.internal.xml.XMLHandler
import org.brailleblaster.utd.internal.xml.shallowcopy
import org.brailleblaster.utd.internal.xml.splitNode
import org.brailleblaster.utd.properties.EmphasisType
import org.brailleblaster.utd.properties.UTDElements
import org.brailleblaster.utd.utils.stripUTDRecursive
import org.brailleblaster.utils.xom.childNodes
import org.brailleblaster.util.Notify
import org.brailleblaster.util.Notify.notify
import java.util.EnumSet
import java.util.regex.Pattern

object SearchUtils {
    //TODO: What is the full list of containers we want?
    val CONTAINERS: List<String> = listOf("Box", "Full Box", "Color Box", "Color Full Box")

    //From Styles List:
    //"Incidental Note with Heading","Incidental Note without Heading", "Footnote", "Alphabetic Division",
    //"Attribution", "Color Box", "Source Citation", "Color Full Box", "Guide Word"};
    //From BBX.java:
    //subTypes = ImmutableList.of(LIST, DONT_SPLIT, TABLE, TABLE_ROW, TABLETN, DOUBLE_SPACE, BOX, IMAGE, PRODNOTE,
    //NOTE, PROSE, STYLE, TPAGE, TPAGE_SECTION, TPAGE_CATEGORY, VOLUME_TOC, VOLUME, FALLBACK, OTHER,
    //CAPTION, BLOCKQUOTE, DEFAULT, NUMBER_LINE, MATRIX, TEMPLATE, SPATIAL_GRID,CONNECTING_CONTAINER);
    @JvmStatic
    fun isContainerStyle(s: String): Boolean {
        for (container in CONTAINERS) {
            if (s == container) {
                return true
            }
        }
        return false
    }

    /**
     * Finds every match of the Find text (or, with [matchReplace], the Replace With text) in [viewString],
     * using the Match Case and Whole Word settings of [click]. See [phrasePattern] for how the text is matched.
     */
    @JvmStatic
    fun matchPhrase(viewString: String, click: Click, matchReplace: Boolean): MatchObject =
        matchPhrase(
            viewString,
            requireNotNull(if (matchReplace) click.settings.replaceString else click.settings.findString),
            click.settings.isFindCaseSensitive,
            click.settings.isWholeWord
        )

    @JvmStatic
    fun matchPhrase(viewString: String, phrase: String, matchCase: Boolean, wholeWord: Boolean): MatchObject =
        MatchObject(viewString).apply {
            phrasePattern(phrase, matchCase, wholeWord)?.let { pattern ->
                pattern.matcher(viewString).results().forEach { add(StartEndPair(it.start(), it.end())) }
            }
        }

    // A run of white space, an apostrophe, or a run of any other text. \s is ASCII white space only, so a
    // non-breaking space in the Find text is literal text.
    private val PHRASE_TOKEN = Regex("(\\s+)|(['’])|[^\\s'’]+")
    private const val WORD_CHAR = """[\p{L}\p{M}\p{N}_]"""

    /**
     * The pattern for finding [phrase] as literal text. Any run of white space in [phrase] matches any run of
     * white space, and a straight or curly apostrophe matches either one. Without [matchCase] capitalization is
     * ignored. With [wholeWord] the match can't have a letter, digit or underscore just before or after it; this
     * works next to punctuation, where `\b` does not. Returns null for empty [phrase].
     */
    @JvmStatic
    fun phrasePattern(phrase: String, matchCase: Boolean, wholeWord: Boolean): Pattern? {
        if (phrase.isEmpty()) return null
        val body = PHRASE_TOKEN.findAll(phrase).joinToString("") { token ->
            when {
                token.groups[1] != null -> "\\s+"
                token.groups[2] != null -> "['’]"
                else -> Pattern.quote(token.value)
            }
        }
        val regex = if (wholeWord) "(?<!$WORD_CHAR)(?:$body)(?!$WORD_CHAR)" else body
        val flags = if (matchCase) 0 else Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE
        return Pattern.compile(regex, flags)
    }

    /**
     * The text to put in place of [matched] when replacing it with [replacement], the Replace With text as
     * the user typed it. Used by both Replace and Replace All, like Microsoft Word:
     * - With [matchCase], [replacement] is used exactly as typed.
     * - Otherwise, if [matched] has two or more letters and they are all capitals, [replacement] is made all
     *   capitals.
     * - Otherwise, if the first letter of [matched] is a capital, the first letter of [replacement] is made a
     *   capital, unless a digit comes before it.
     * - Otherwise [replacement] is used exactly as typed.
     *
     * Letters are only ever made capitals; a capital the user typed is never lowercased.
     */
    @JvmStatic
    fun matchReplaceCase(matched: String, replacement: String, matchCase: Boolean): String {
        if (matchCase) return replacement
        val letters = matched.filter { it.isUpperCase() || it.isLowerCase() || it.isTitleCase() }
        return when {
            letters.isEmpty() -> replacement
            letters.length > 1 && letters.all { it.isUpperCase() } -> replacement.uppercase()
            letters.first().isUpperCase() || letters.first().isTitleCase() -> capitalizeFirstLetter(replacement)
            else -> replacement
        }
    }

    private fun capitalizeFirstLetter(text: String): String {
        val i = text.indexOfFirst { it.isLetterOrDigit() }
        return if (i < 0 || !text[i].isLetter()) text
        else text.substring(0, i) + text[i].titlecase() + text.substring(i + 1)
    }

    /**
     * [text] with each of [matches] replaced by [replacement], its capitalization following that match as
     * [matchReplaceCase] describes. With a null [replacement] each match is kept as it is.
     */
    @JvmStatic
    fun replaceMatches(text: String, matches: List<StartEndPair>, replacement: String?, matchCase: Boolean): String =
        replaceMatchesWithRanges(text, matches, replacement, matchCase).first

    /**
     * Like [replaceMatches], and also returns where each replaced match is in the new text, so formatting
     * can be put on just those parts.
     */
    fun replaceMatchesWithRanges(
        text: String, matches: List<StartEndPair>, replacement: String?, matchCase: Boolean
    ): Pair<String, List<StartEndPair>> {
        val ranges = ArrayList<StartEndPair>()
        val result = buildString {
            var last = 0
            matches.sortedBy { it.start }.forEach { pair ->
                append(text, last, pair.start)
                val matched = text.substring(pair.start, pair.end)
                val inserted = replacement?.let { matchReplaceCase(matched, it, matchCase) } ?: matched
                ranges += StartEndPair(length, length + inserted.length)
                append(inserted)
                last = pair.end
            }
            append(text, last, text.length)
        }
        return result to ranges
    }

    /**
     * @param node
     * @return This method will check the node to make sure the attributes are a
     * match to the search criteria.
     */
    @JvmStatic
    fun checkCorrectAttributes(node: Node, click: Click): Boolean {
        //System.out.println("SearchUtils.checkCorrectAttributes");
        if (node !is Text) {
            return false
        }
        if (isBraille(node)) {
            return false
        }
        if (XMLHandler.ancestorVisitorElement(node) { n: Element -> n.localName == "head" } != null) {
            return false
        }
        val ele = node.parent as Element
        //System.out.println("Checking UTD attributes: emphasis, styles, containers.");
        return utdEmphasis(ele, click) && utdStyles(node, click) && utdContainer(ele, click)
    }

    fun hasFindCriteria(search: Click): Boolean {
        return search.settings.findHasText() || search.settings.findHasAttributes()
    }

    //Helper for utdActions
    internal fun makeEnumFromList(inputList: List<EmphasisFormatting>, isNegated: Boolean): EnumSet<EmphasisType> {
        val es = EnumSet.noneOf(EmphasisType::class.java)

        for (ef in inputList) {
            if (ef.isNot == isNegated) {
                es.add(ef.emphasis)
            }
        }

        return es
    }

    //Really the Styles and the Containers are both in the "overrideStyle" portion of the XML.
    // Only the Container node has a container name in that field, its children do not.
    //Might not be so hard to adapt the style finder...
    // but I kind of prefer the clear split between the methods here and in the menu.
    internal fun utdContainer(ele: Element, so: Click): Boolean {
        if (so.settings.findHasContainer()) {
            //Containers are really the element's parent; hierarchy is Section->Container->Blocks
            if (!BBX.CONTAINER.isA(ele.parent)) {
                return false
            }

            //System.out.println("Potential match for element " + ele);
            val n = ele.parent as Element
            for (cf in so.settings.findContainerFormatting) {
                if (ele.getAttributeValue("utd-style") != null) {
                    val rs = n.getAttributeValue("utd-style") == cf.name
                    return cf.isNot xor rs
                } else if (n.getAttributeValue("overrideStyle") != null) {
                    val rs = n.getAttributeValue("overrideStyle") == cf.name
                    return cf.isNot xor rs
                }
            }
            //If no definite matches, return false
            return false
        }
        //If no containers are specified, every element is a valid match
        return true
    }

    //Return true if the element emphasis matches, false otherwise
    //Emphasis replacement doesn't actually happen here - it's just a check for the emphasis in the element
    internal fun utdEmphasis(ele: Element?, so: Click): Boolean {
        if (so.settings.findHasEmphasis()) { //Confirm that we have criteria in the emphasis list
            if (!BBX.INLINE.EMPHASIS.isA(ele)) { //Double check that the current element has an inline emphasis
                return false
            }
            val emphasisBits = BBX.INLINE.EMPHASIS.ATTRIB_EMPHASIS[ele]
            val findEmphasis = makeEnumFromList(so.settings.findEmphasisFormatting, false)
            val findNegatedEmphasis = makeEnumFromList(so.settings.findEmphasisFormatting, true)

            return emphasisBits.containsAll(findEmphasis) && emphasisBits
                .none { o: EmphasisType -> findNegatedEmphasis.contains(o) }
        }
        //if there are no emphasis criteria to look for, every element is a valid match
        return true
    }

    internal fun utdStyles(node: Node, click: Click): Boolean {
        if (!click.settings.findHasStyle()) {
            return true //If there are no style criteria, every element is a potential match
        }
        try {
            //Grab an element that matches the stylesFormatting
            val parent = XMLHandler.ancestorVisitorElement(
                node
            ) { n -> hasStyles(n, click.settings.findStyleFormatting) }
            if (parent != null) {
                //if the element is not null after checking the criteria, it's probably valid
                return true
            }
        } catch (_: NullPointerException) {
            throw SearchException(
                """Null pointer thrown searching for "${click.settings.findString}" with styles: ${
                    click.settings.printStyleFormatting(
                        click.settings.findStyleFormatting
                    )
                }
On node $node"""
            )
        }
        //Styles either haven't matched or something went wrong
        return false
    }

    internal fun hasStyles(el: Element, sfl: List<StyleFormatting>): Boolean {
        //System.out.println("SearchUtils.hasStyles");
        if (BBX.BLOCK.isA(el)) { //Blocks only, no containers
            for (sf in sfl) {
                val utdStyle = el.getAttributeValue("utd-style")
                if (utdStyle != null) {
                    val rs = utdStyle == sf.style
                    return sf.isNot xor rs
                } else {
                    val overrideStyle = el.getAttributeValue("overrideStyle")
                    if (overrideStyle != null) {
                        val rs = overrideStyle == sf.style
                        return sf.isNot xor rs
                    }
                }
            }
        }
        return false
    }

    internal fun isUneditable(node: Node): Boolean {
        return XMLHandler.ancestorVisitor(node) { n: Node? -> BBX.CONTAINER.TABLE.isA(n) } != null || MathModuleUtils.isMath(
            node
        )
    }

    @JvmStatic
    fun checkUneditable(node: Node): Boolean {
        if (isUneditable(node)) {
            if (isUneditable(node)) {
                notify(
                    """
                        Text is part of an uneditable element.
                        Please use the table editor and/or math editor to edit these instances.
                        """.trimIndent(),
                    Notify.ALERT_SHELL_NAME
                )
                return true
            }
        }
        return false
    }

    @JvmStatic
    fun isBraille(node: Node): Boolean {
        var curNode = node
        val doc = curNode.document
        while (curNode !== doc) {
            if (UTDElements.BRL.isA(curNode)) {
                return true
            }
            curNode = curNode.parent
        }
        return false
    }

    internal fun addEmphasisNoViews(node: Text, start: Int, end: Int, et: EnumSet<EmphasisType>?): EmphasisReturn {
        val nodesWithEmpty =
            node.splitNode(start, end)
        val splitTextNode: MutableList<Text> = ArrayList()
        var index = 0

        for (text in nodesWithEmpty) {
            if (text.value.isNotEmpty()) {
                splitTextNode.add(text)
            } else {
                text.detach()
            }
        }

        if (splitTextNode.size == 1) {
            wrapNewInEmphasis(et, splitTextNode[0])
        } else if (splitTextNode.size == 2) {
            if (start == 0) {
                wrapNewInEmphasis(et, splitTextNode[0])
            } else {
                index = 1
                wrapNewInEmphasis(et, splitTextNode[1])
            }
        } else if (splitTextNode.size == 3) {
            index = 1
            wrapNewInEmphasis(et, splitTextNode[1])
        }

        return EmphasisReturn(splitTextNode, index)
    }

    internal fun wrapNewInEmphasis(et: EnumSet<EmphasisType>?, node: Text): Node {
        val newEmphasisWrapper = BBX.INLINE.EMPHASIS.create(et)
        val parent = node.parent
        val index = parent.indexOf(node)
        node.detach()
        newEmphasisWrapper.appendChild(node)
        parent.insertChild(newEmphasisWrapper, index)
        return node
    }

    /**
     * Changes the emphasis of [node] only. When the node shares its emphasis element with other text, the
     * element is split first, so the rest keeps the emphasis it had.
     */
    internal fun modifyEmphasis(node: Node, ef: List<EmphasisFormatting>) {
        val addEmphasisEnum = makeEnumFromList(ef, false)
        val removeEmphasisEnum = makeEnumFromList(ef, true)
        isolateInEmphasis(node)
        val element = node.parent
        if (element is Element) {
            if (BBX.INLINE.EMPHASIS.isA(element)) {
                val existingEnum = BBX.INLINE.EMPHASIS.ATTRIB_EMPHASIS[element]
                //System.out.println("Modifying emphasis...");
                existingEnum.removeAll(removeEmphasisEnum)
                existingEnum.addAll(addEmphasisEnum)

                // all unwanted emphasis removed from enum set
                if (existingEnum.isEmpty()) {
                    // we removed the only emphasis, get rid of the wrapper
                    val pn = element.parent as Element
                    pn.stripUTDRecursive()
                    node.detach()
                    pn.replaceChild(element, node)
                } else {
                    // reset the modified emphasis
                    BBX.INLINE.EMPHASIS.ATTRIB_EMPHASIS[element] = existingEnum
                }
                //System.out.println("Modification complete.");
                //BBX.INLINE.EMPHASIS.ATTRIB_EMPHASIS.set(element, addEmphasisEnum);
            } else {
                wrapNewInEmphasis(addEmphasisEnum, node as Text)
            }
        }
    }

    /**
     * When [node] is in an emphasis element with other children, moves the children before and after it
     * into copies of the element, so [node] is the only child of its own element.
     */
    private fun isolateInEmphasis(node: Node) {
        val element = node.parent as? Element ?: return
        if (!BBX.INLINE.EMPHASIS.isA(element) || element.childCount == 1) {
            return
        }
        val parent = element.parent
        //The braille of the element is out of date once it is split
        (parent as? Element)?.stripUTDRecursive()
        val at = element.indexOf(node)
        val before = (0 until at).map { element.getChild(it) }
        val after = (at + 1 until element.childCount).map { element.getChild(it) }
        fun moveToCopy(children: List<Node>, index: Int) {
            if (children.isEmpty()) return
            val copy = element.shallowcopy()
            children.forEach { it.detach(); copy.appendChild(it) }
            parent.insertChild(copy, index)
        }
        moveToCopy(after, parent.indexOf(element) + 1)
        moveToCopy(before, parent.indexOf(element))
    }

    /** The part of a text node that a match covers, from [from] to [to] in the node's text */
    class NodePart(val node: Text, val from: Int, val to: Int)

    /**
     * Replaces a match that can run across several text nodes, given as the part of each node it covers,
     * in document order. The inserted text goes in the first node, where the match starts, and the
     * matched text is cut from the others, so each node keeps its own formatting.
     *
     * [onEdit] is told of each change: the node, where the changed text ended before the change, and how
     * much longer the node got.
     *
     * @return the first node and where the inserted text is in it
     */
    internal fun replaceParts(
        parts: List<NodePart>, inserted: String, onEdit: (Text, Int, Int) -> Unit = { _, _, _ -> }
    ): Pair<Text, StartEndPair> {
        parts.forEachIndexed { i, part ->
            val put = if (i == 0) inserted else ""
            val value = part.node.value
            part.node.value = value.substring(0, part.from) + put + value.substring(part.to)
            onEdit(part.node, part.to, put.length - (part.to - part.from))
        }
        val first = parts.first()
        return first.node to StartEndPair(first.from, first.from + inserted.length)
    }

    /**
     * Takes [text] out of the document when replacing left it empty, along with emphasis that has nothing
     * left in it. Returns the block it was in, or [text] when it isn't empty.
     */
    internal fun removeIfEmpty(text: Text): Node {
        if (text.value.isNotEmpty() || text.parent == null) {
            return text
        }
        val block = text.findBlockOrNull() ?: return text
        block.stripUTDRecursive()
        var parent = text.parent
        text.detach()
        while (parent is Element && BBX.INLINE.EMPHASIS.isA(parent) && parent.childCount == 0) {
            val up = parent.parent
            parent.detach()
            parent = up
        }
        return block
    }

    /**
     * Splits [text] at the edges of [ranges] and returns the pieces that the ranges cover, one for each
     * range that isn't empty.
     */
    internal fun splitAtRanges(text: Text, ranges: List<StartEndPair>): List<Text> {
        val wanted = ranges.filter { it.end > it.start }
        if (wanted.isEmpty()) {
            return emptyList()
        }
        val cuts = wanted.flatMap { listOf(it.start, it.end) }.filter { it in 1 until text.value.length }
            .distinct().sorted()
        if (cuts.isEmpty()) {
            return listOf(text)
        }
        val pieces = text.splitNode(*cuts.toIntArray())
        val starts = pieces.runningFold(0) { offset, piece -> offset + piece.value.length }
        return pieces.filterIndexed { i, _ -> wanted.any { it.start == starts[i] } }
    }

    /**
     * @param modifiedNodes
     * @return clean-up method to remove any empty <INLINE bb:emphasis = "">
    </INLINE> */
    internal fun cleanEmptyInlineAttributes(modifiedNodes: List<Node>): List<Node> {
        val newNodes: MutableList<Node> = ArrayList()
        val toDelete: MutableList<Node> = ArrayList()
        modifiedNodes.forEach { e: Node ->
            e.childNodes.forEach { child: Node ->
                if (BBX.INLINE.EMPHASIS.isA(e) && BBX.INLINE.EMPHASIS.ATTRIB_EMPHASIS[e as Element].isEmpty()) {
                    val childText = Text(child.value)
                    val parent = e.parent
                    parent.insertChild(childText, parent.indexOf(e))
                    newNodes.add(childText)
                    toDelete.add(e)
                } else {
                    newNodes.add(e)
                }
            }
        }
        for (node in toDelete) {
            node.detach()
        }
        return newNodes
    }

    @JvmStatic
    fun inTable(m: Manager): Boolean {
        return m.mapList.current.isReadOnly
    }

    internal fun removeContainer(list: List<Node>, replaceRemoveContainerString: String, m: Manager) {
        when (replaceRemoveContainerString) {
            "Box", "Full Box", "Color Box", "Color Full Box" -> {
                val box = XMLHandler.ancestorVisitor(list[0]) { node: Node? -> BBX.CONTAINER.BOX.isA(node) }
                if (box != null) {
                    m.simpleManager.getModule(StylesMenuModule::class.java)!!.applyStyle(
                        m.document.engine.styleDefinitions.getStyleByName(replaceRemoveContainerString)!!,
                        box, box
                    )
                }
            }

            "Poetic Stanza" -> { //This style is hidden in the other menus. Keep this code just in case.
                val stanza = XMLHandler.ancestorVisitor(
                    list[0]
                ) { n: Node? -> n is Element && n.getAttributeValue("utd-style") != null && n.getAttributeValue("utd-style") == "Poetic Stanza" }
                if (stanza != null) {
                    XMLHandler.unwrapElement(stanza as Element)
                }
            }

            "List Tag" -> {
                val lnode = XMLHandler.ancestorVisitor(list[0]) { node: Node? -> BBX.CONTAINER.LIST.isA(node) }
                if (lnode != null) {
                    XMLHandler.unwrapElement(lnode as Element)
                }
            }

            else -> println("Unknown container type $replaceRemoveContainerString was not removed")
        }
    }

    internal fun addContainer(list: List<Node>, replaceAddContainerString: String, m: Manager) {
        when (replaceAddContainerString) {
            "Box", "Full Box", "Color Box", "Color Full Box" -> {
                val box = XMLHandler.ancestorVisitor(list[0]) { node: Node? -> BBX.CONTAINER.BOX.isA(node) }
                if (box == null) {
                    m.simpleManager.getModule(StylesMenuModule::class.java)!!.applyStyle(
                        m.document.engine.styleDefinitions.getStyleByName(replaceAddContainerString)!!,
                        list[0], list[list.size - 1]
                    )
                }
            }

            "Poetic Stanza" -> { //This style is hidden in the other menus. Keep this code just in case.
                val stanza = XMLHandler.ancestorVisitor(
                    list[0]
                ) { n: Node? -> (n is Element) && n.getAttributeValue("utd-style") != null && n.getAttributeValue("utd-style") == "Poetic Stanza" }
                if (stanza == null) {
                    m.simpleManager.getModule(StylesMenuModule::class.java)!!.applyStyle(
                        m.document.engine.styleDefinitions.getStyleByName(replaceAddContainerString)!!,
                        list[0], list[list.size - 1]
                    )
                }
            }

            "List Tag" -> {
                val lnode = XMLHandler.ancestorVisitor(list[0]) { node: Node? -> BBX.CONTAINER.LIST.isA(node) }
                if (lnode == null) {
                    m.simpleManager.getModule(StylesMenuModule::class.java)!!.applyStyle(
                        m.document.engine.styleDefinitions.getStyleByName(replaceAddContainerString)!!,
                        list[0], list[list.size - 1]
                    )
                }
            }

            else -> println("Unknown container type $replaceAddContainerString was not added")
        }
    }

    internal fun changeContainer(list: List<Node>, cl: List<ContainerFormatting>, m: Manager) {
        //Turns out it's not this simple.

        for (cf in cl) {
            if (cf.isNot) {
                removeContainer(list, cf.name, m)
            } else {
                addContainer(list, cf.name, m)
            }
        }
    }

    class EmphasisReturn(val nodes: List<Text>, val index: Int)

    class MatchObject internal constructor(val view: String) {
        val indices: ArrayList<StartEndPair> = ArrayList()
        var currentIndex: Int = 0

        val isFirstHalf: Boolean
            get() {
                val index = indices[currentIndex].start
                val viewSize = view.length
                return index < viewSize / 2
            }

        fun hasNext(): Boolean {
            return currentIndex < indices.size
        }

        fun add(indexMatch: StartEndPair) {
            indices.add(indexMatch)
        }

        val next: StartEndPair
            get() {
                currentIndex++
                return indices[currentIndex - 1]
            }
    }

    class StartEndPair internal constructor(@JvmField val start: Int, @JvmField val end: Int)
}
