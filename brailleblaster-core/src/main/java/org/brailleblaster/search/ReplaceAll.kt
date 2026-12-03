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
import nu.xom.XPathContext
import java.util.IdentityHashMap
import org.brailleblaster.bbx.BBX
import org.brailleblaster.bbx.findBlockOrNull
import org.brailleblaster.math.mathml.MathModuleUtils
import org.brailleblaster.perspectives.braille.Manager
import org.brailleblaster.perspectives.braille.messages.Sender
import org.brailleblaster.perspectives.braille.stylers.StyleHandler
import org.brailleblaster.perspectives.mvc.events.ModifyEvent
import org.brailleblaster.search.SearchCriteria.StyleFormatting
import org.brailleblaster.utd.internal.xml.XMLHandler
import org.brailleblaster.utd.utils.TableUtils
import org.brailleblaster.utd.utils.stripUTDRecursive
import org.brailleblaster.utils.xml.UTD_NS

class ReplaceAll(private val man: Manager, private val click: Click) {
    private var numberReplaceAlls = 0
    var tableDoubles: Int = 0
        private set

    //Ideally I'd like this to be a general case of Replace, or for Replace to be a special case of this.
    fun replaceAll(click: Click): Int {
        numberReplaceAlls = 0
        //First add the nodes with matching text to the array
        var nodeArray: List<Node> = replaceAllText()

        for (node in nodeArray) {
            (node.parent as? Element)?.stripUTDRecursive()
        }

        click.settings.replaceStyleFormatting?.let {
            nodeArray = replaceAllStyles(it, nodeArray)
        }

        if (click.settings.replaceHasEmphasis()) {
            nodeArray = replaceAllEmphasis(nodeArray)
        }

        if (click.settings.replaceHasContainer()) {
            //Technically can't replace containers...
            replaceAllContainers(nodeArray)
        }

        if (nodeArray.isEmpty()) {
            return -1
        }

        man.simpleManager.dispatchEvent(ModifyEvent(Sender.SEARCH, nodeArray, true))
        man.waitForFormatting(true)
        return numberReplaceAlls
    }

    /**
     * The text that replaces each match, as the user typed it. Null when only formatting is replaced: the
     * matched text is then kept as it is.
     */
    private val replaceText: String?
        get() = click.settings.replaceString
            .takeUnless { it.isNullOrEmpty() && click.settings.replaceHasAttributes() }

    /** Where the replaced text is in each changed node, so formatting goes on just that text */
    private val replacedRanges = IdentityHashMap<Text, List<SearchUtils.StartEndPair>>()

    private fun replaceAllText(): ArrayList<Node> {
        tableDoubles = 0
        replacedRanges.clear()

        val changed = LinkedHashSet<Text>()
        for (run in textRuns()) {
            val starts = run.runningFold(0) { offset, text -> offset + text.value.length }
            val joined = run.joinToString("") { it.value }
            val matches = matchesIn(joined, run, starts)
            if (matches.isEmpty()) {
                continue
            }
            val table = XMLHandler.ancestorVisitorElement(run[0]) { BBX.CONTAINER.TABLE.isA(it) }
            if (table != null) {
                //Tables are changed in the table editor. Their formatted copy holds the same text, so
                //only the original is counted.
                if (table.getAttribute(TableUtils.ATTRIB_TABLE_COPY, UTD_NS) == null) {
                    tableDoubles += matches.size
                }
                continue
            }
            numberReplaceAlls += matches.size
            //From the last match back, so the positions of the matches before it don't move
            for (match in matches.sortedByDescending { it.start }) {
                val parts = run.indices.filter { starts[it] < match.end && starts[it + 1] > match.start }.map {
                    SearchUtils.NodePart(
                        run[it], maxOf(match.start, starts[it]) - starts[it], minOf(match.end, starts[it + 1]) - starts[it]
                    )
                }
                changed += parts.map { it.node }
                if (replaceText == null) {
                    //Only formatting is replaced: the text stays where it is, and each part is formatted
                    parts.forEach { addRange(it.node, SearchUtils.StartEndPair(it.from, it.to)) }
                    continue
                }
                val matched = joined.substring(match.start, match.end)
                val inserted = SearchUtils.matchReplaceCase(matched, replaceText!!, click.settings.isFindCaseSensitive)
                val (node, range) = SearchUtils.replaceParts(parts, inserted) { text, end, grew ->
                    replacedRanges[text] = replacedRanges[text].orEmpty().map {
                        if (it.start >= end) SearchUtils.StartEndPair(it.start + grew, it.end + grew) else it
                    }
                }
                addRange(node, range)
            }
        }
        return changed.mapTo(ArrayList()) { SearchUtils.removeIfEmpty(it) }
    }

    private fun addRange(text: Text, range: SearchUtils.StartEndPair) {
        replacedRanges[text] = replacedRanges[text].orEmpty() + range
    }

    /**
     * The text nodes that can be searched, in runs that are matched as one text: the nodes next to each
     * other in one block that all have the Find formatting. Braille is skipped; math and other text
     * without the Find formatting end a run.
     */
    private fun textRuns(): List<List<Text>> {
        val xpathContext = XPathContext("dtb", man.doc.rootElement.namespaceURI)
        val texts = man.doc.query("//text()", xpathContext).filterIsInstance<Text>()
        val runs = ArrayList<MutableList<Text>>()
        var lastBlock: Element? = null
        var broken = true
        for (tn in texts) {
            if (SearchUtils.isBraille(tn)) {
                continue
            }
            val searchable = SearchUtils.checkCorrectAttributes(tn, click)
                    && (tn.parent as Element).localName != "doctitle"
                    && !MathModuleUtils.isMath(tn)
            if (!searchable) {
                broken = true
                continue
            }
            val block = tn.findBlockOrNull()
            if (broken || block == null || block !== lastBlock) {
                runs += ArrayList<Text>()
            }
            runs.last() += tn
            lastBlock = block
            broken = false
        }
        return runs
    }

    /**
     * The matches in a run's joined text. With no Find text only the formatting is searched for, so each
     * node of the run is one whole match (unless it is only white space).
     */
    private fun matchesIn(joined: String, run: List<Text>, starts: List<Int>): List<SearchUtils.StartEndPair> =
        if (click.settings.findString.isNullOrEmpty()) {
            run.indices.filter { run[it].value.isNotBlank() }.map { SearchUtils.StartEndPair(starts[it], starts[it + 1]) }
        } else {
            SearchUtils.matchPhrase(
                joined, click.settings.findString!!, click.settings.isFindCaseSensitive, click.settings.isWholeWord
            ).indices
        }

    /** Changes the emphasis of the replaced text only, the same way Replace does */
    private fun replaceAllEmphasis(nodeArray: List<Node>): List<Node> {
        val replaced = nodeArray.filterIsInstance<Text>().flatMap { node ->
            SearchUtils.splitAtRanges(node, replacedRanges[node].orEmpty())
        }
        replaced.forEach { SearchUtils.modifyEmphasis(it, click.settings.replaceEmphasisFormatting) }
        return SearchUtils.cleanEmptyInlineAttributes(replaced.map { it.parent })
    }

    private fun replaceAllContainers(nodeArray: List<Node>) {
        //Turns out it's not this simple.
        SearchUtils.changeContainer(nodeArray, click.settings.replaceContainerFormatting, man)

        /*
    for (Node value : nodeArray) {
      Node node = value.getParent();
      while (node != null && !BBX.CONTAINER.isA(node)) {
        //Keep going until you find the Container node
        node = node.getParent();
      }
      //StyleHandler.addStyle((Element) node, click.getSettings().replaceStyleFormatting.getStyle(), man);
      //Need some way to change Containers...it's not necessarily the same process as styles.
      //newArray.add(value);
    }
     */
    }

    private fun replaceAllStyles(styleFormatting: StyleFormatting, nodeArray: List<Node>): List<Node> {
        val newArray: MutableList<Node> = ArrayList()
        for (value in nodeArray) {
            var node: Node? = value
            while (node != null && !BBX.BLOCK.isA(node)) {
                node = node.parent
            }
            //If the replaceStyleFormatting is not null, change the style on the nodes
            // the style can't be a negative on Replace operations - "Not Body Text" wouldn't make sense.
            if (node != null) {
                StyleHandler.addStyle(node as Element, styleFormatting.style, man)
                newArray.add(value)
            }
        }
        return newArray
    }
}
