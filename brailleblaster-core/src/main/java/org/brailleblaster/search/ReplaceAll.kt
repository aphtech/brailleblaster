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
import org.brailleblaster.perspectives.braille.Manager
import org.brailleblaster.perspectives.braille.messages.Sender
import org.brailleblaster.perspectives.braille.stylers.StyleHandler
import org.brailleblaster.perspectives.mvc.events.ModifyEvent
import org.brailleblaster.search.SearchCriteria.StyleFormatting
import org.brailleblaster.utd.internal.xml.XMLHandler
import org.brailleblaster.utd.utils.stripUTDRecursive

class ReplaceAll(private val man: Manager, private val click: Click) {
    private var numberReplaceAlls = 0
    var tableDoubles: Int = 0
        private set

    //Ideally I'd like this to be a general case of Replace, or for Replace to be a special case of this.
    fun replaceAll(click: Click): Int {
        numberReplaceAlls = 0
        //First add the nodes with matching text to the array
        var nodeArray: List<Node> = replaceAllText()

        if (click.settings.findHasAttributes() && click.settings.replaceHasAttributes()) {
            numberReplaceAlls = nodeArray.size
        }

        for (node in nodeArray) {
            (node.parent as Element).stripUTDRecursive()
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

        val namespace = man.doc.rootElement.namespaceURI
        val xpathContext = XPathContext("dtb", namespace)

        val replaceAllNodes = man.doc.query("//text()", xpathContext)
        val nodeArray = ArrayList<Node>()
        for (i in 0 until replaceAllNodes.size()) {
            val tn = replaceAllNodes[i] as Text
            if (!SearchUtils.checkCorrectAttributes(tn, click)) {
                continue
            }
            if ((tn.parent as Element).localName == "doctitle") {
                continue
            }
            val matches = matchesOf(tn.value, click.settings.findString.orEmpty()).indices
            numberReplaceAlls += matches.size
            if (XMLHandler.ancestorVisitor(tn.parent) { node: Node? -> BBX.CONTAINER.TABLE.isA(node) } != null) {
                tableDoubles += matches.size
                continue
            } else if (SearchUtils.isUneditable(tn) || matches.isEmpty()) {
                continue
            }
            //Every match is worked out from the text before any replacing, each with its own capitalization
            val (text, ranges) =
                SearchUtils.replaceMatchesWithRanges(tn.value, matches, replaceText, click.settings.isFindCaseSensitive)
            tn.value = text
            replacedRanges[tn] = ranges
            nodeArray.add(tn)
        }
        numberReplaceAlls -= tableDoubles
        tableDoubles = (tableDoubles / 2)
        return nodeArray
    }

    /** Changes the emphasis of the replaced text only, the same way Replace does */
    private fun replaceAllEmphasis(nodeArray: List<Node>): List<Node> {
        val replaced = nodeArray.flatMap { node ->
            SearchUtils.splitAtRanges(node as Text, replacedRanges[node].orEmpty())
        }
        replaced.forEach { SearchUtils.modifyEmphasis(it, click.settings.replaceEmphasisFormatting) }
        return SearchUtils.cleanEmptyInlineAttributes(replaced.map { it.parent })
    }

    /**
     * The matches of [phrase] in [text]. With no Find text only the formatting is searched for, so a text
     * node that has the Find formatting is one whole match (unless it is only white space).
     */
    private fun matchesOf(text: String, phrase: String): SearchUtils.MatchObject =
        if (phrase.isEmpty()) {
            SearchUtils.MatchObject(text).apply {
                if (text.isNotBlank()) add(SearchUtils.StartEndPair(0, text.length))
            }
        } else {
            SearchUtils.matchPhrase(text, phrase, click.settings.isFindCaseSensitive, click.settings.isWholeWord)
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
            var node: Node? = value.parent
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
