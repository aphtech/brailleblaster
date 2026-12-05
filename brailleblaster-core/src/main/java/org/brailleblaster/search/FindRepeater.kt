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

import org.brailleblaster.perspectives.braille.Manager
import org.brailleblaster.wordprocessor.WPManager
import org.eclipse.swt.SWT
import org.eclipse.swt.widgets.Control
import org.eclipse.swt.widgets.Display
import org.eclipse.swt.widgets.Event
import org.eclipse.swt.widgets.Listener

/**
 * Find Next (F3) and Find Previous (Shift+F3), as in Word: they repeat the last
 * successful find from the current selection, in any tab, with the Find dialog
 * open or closed. They only find, never replace, and do nothing until a find
 * has succeeded.
 */
object FindRepeater {
    private var filterDisplay: Display? = null

    private val keyFilter = Listener { e -> onKey(e) }

    fun findNext(m: Manager) = repeatFind(m, forward = true)

    fun findPrevious(m: Manager) = repeatFind(m, forward = false)

    private fun repeatFind(m: Manager, forward: Boolean) {
        val criteria = SavedSearches.lastFind?.copy()?.also { it.isSearchForward = forward } ?: return
        if (!find(m, criteria)) {
            SearchNotices().endOfDoc(m.wpManager.shell, endOfDocMessage(forward), m)
        }
    }

    /**
     * Search from the current selection: forward from the cursor, backward from
     * the start of the selection.
     */
    fun find(m: Manager, criteria: SearchCriteria): Boolean {
        m.waitForFormatting(true)
        val view = m.textView
        val index = if (criteria.isSearchForward) view.caretOffset else view.selection.x
        val tme = m.mapList.getClosest(index, true)
        if (m.text.currentElement == null) {
            m.text.setCurrentElement(tme.getStart(m.mapList))
        }
        val state = ViewState(index, m.getSection(tme), tme)
        return Find().find(m, Click(criteria, state, false))
    }

    /** The argument [SearchNotices.endOfDoc] expects for the end the search ran into. */
    fun endOfDocMessage(forward: Boolean): String = if (forward) "beginning" else "end"

    /**
     * Listen for F3 and Shift+F3 across the application. Safe to call more than
     * once: the filter is added once per display.
     */
    fun installKeyFilter(display: Display) {
        if (filterDisplay === display && !display.isDisposed) return
        display.addFilter(SWT.KeyDown, keyFilter)
        filterDisplay = display
    }

    private fun onKey(e: Event) {
        if (e.keyCode != SWT.F3) return
        val forward = when (e.stateMask and SWT.MODIFIER_MASK) {
            0 -> true
            SWT.SHIFT -> false
            else -> return
        }
        val wp = WPManager.getInstanceOrNull() ?: return
        val m = wp.getControllerOrNull() ?: return
        //Only the main window and the Find dialog react; other dialogs keep F3 to themselves
        val shell = (e.widget as? Control)?.shell ?: return
        if (shell !== wp.shell && !SearchDialog.isDialogShell(shell)) return
        e.doit = false
        repeatFind(m, forward)
    }
}
