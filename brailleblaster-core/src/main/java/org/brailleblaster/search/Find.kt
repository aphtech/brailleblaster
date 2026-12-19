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

import nu.xom.Node
import org.brailleblaster.perspectives.braille.Manager

class Find {

  var clickCount: Int = 0

  /** Searches in the direction set by [SearchCriteria.isSearchForward]. */
  fun find(m: Manager, click: Click): Boolean {
    val forward = click.settings.isSearchForward
    return find(m, click, DOMControl(click, forward), ViewControl(m, click), forward)
  }

  fun find(m: Manager, click: Click, domCon: DOMControl, viewCon: ViewControl, forward: Boolean = true): Boolean {
    clickCount++

    //Further screening for invalid searches
    if (!SearchUtils.hasFindCriteria(click)) {
      return false
    }
    return when {
      !forward -> findBackward(m, click, domCon, viewCon)
      !click.settings.findHasText() -> findFormattingForward(m, click, domCon, viewCon)
      else -> findTextForward(m, click, domCon, viewCon)
    }
  }

  private fun findFormattingForward(m: Manager, click: Click, domCon: DOMControl, viewCon: ViewControl): Boolean {
    val possibles = domCon.possiblesCorrectAttributes
    val start = click.initialView
    //Skip the current node once the cursor has moved past its start
    val correctNode = when {
      possibles.isEmpty() -> null
      !(possibles[0] == start.mapElement.node && start.cursorOffset > start.mapElement.getStart(m.mapList)) ->
        possibles[0]

      else -> possibles.getOrNull(1)
    }
    return highlightNode(correctNode, viewCon, forward = true)
  }

  private fun findTextForward(m: Manager, click: Click, domCon: DOMControl, viewCon: ViewControl): Boolean =
    (click.initialView.section until m.sectionList.size).any { i ->
      // find the section with the first text match. searching
      // by view is way too long, only do it once.
      val array = if (i == click.initialView.section) viewCon.nodeFromCurrent else viewCon.getNodeFromBeginning(i)
      mayMatch(domCon, array, click) && viewCon.findInSection(i, domCon.possiblesCorrectAttributes)
    }

  /**
   * Finds the last match that starts before the cursor (the start of the selection),
   * looking in the current section first and then in each earlier one.
   */
  private fun findBackward(m: Manager, click: Click, domCon: DOMControl, viewCon: ViewControl): Boolean {
    val start = click.initialView
    if (!click.settings.findHasText()) {
      //The current node counts only when it starts before the cursor
      val correctNode = domCon.possiblesCorrectAttributes.firstOrNull { node ->
        node != start.mapElement.node || start.cursorOffset > start.mapElement.getStart(m.mapList)
      }
      return highlightNode(correctNode, viewCon, forward = false)
    }
    return (start.section downTo 0).any { i ->
      val array = if (i == start.section) viewCon.nodeToCurrent else viewCon.getNodeFromBeginning(i)
      mayMatch(domCon, array, click) && viewCon.findInSectionBackward(i, domCon.possiblesCorrectAttributes)
    }
  }

  private fun highlightNode(node: Node?, viewCon: ViewControl, forward: Boolean): Boolean =
    node?.takeIf { it.value.isNotEmpty() }
      ?.let { viewCon.findNodeAndHighlight(it, forward); true }
      ?: false

  /** A cheap check on the section's text, before searching the view. */
  private fun mayMatch(domCon: DOMControl, array: List<Node>, click: Click): Boolean =
    SearchUtils.matchPhrase(domCon.searchNoView(array), click, false).hasNext()
        || SearchUtils.matchPhrase(domCon.searchNoViewNoSpaces(array), click, false).hasNext()
}
