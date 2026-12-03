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

/**
 * When we need changes to persist between instances of the search dialog, and
 * to read/write from settings files.  Hoping to factor this out so we can move
 * away from the .prop file without changing other code.
 */
object SavedSearches {
    @JvmField
    val findSavedSearches: ArrayList<String> = ArrayList()
    @JvmField
    val replaceSavedSearches: ArrayList<String> = ArrayList()
    private val memory = mutableListOf<Click>()
    @JvmField
    var lastSettings: SearchCriteria? = null

    /**
     * A copy of the settings of the last find that found something. F3 and Shift+F3
     * repeat it; null until a find succeeds.
     */
    @JvmStatic
    var lastFind: SearchCriteria? = null
        private set

    @JvmStatic
    fun addToMemory(click: Click) {
        memory.add(click)
        remember(click.settings)
    }

    /** Record a successful find, so F3 / Shift+F3 can repeat it. */
    @JvmStatic
    fun recordFind(criteria: SearchCriteria) {
        lastFind = criteria.copy()
        remember(criteria)
    }

    private fun remember(criteria: SearchCriteria) {
        criteria.findString?.let { if (it !in findSavedSearches) findSavedSearches.add(it) }
        criteria.replaceString?.let { if (it !in replaceSavedSearches) replaceSavedSearches.add(it) }
        lastSettings = criteria
    }

    @JvmStatic
    val lastMemory: Click?
        get() = memory.lastOrNull()

    @JvmStatic
    fun findSize(): Int {
        return findSavedSearches.size
    }

    @JvmStatic
    fun replaceSize(): Int {
        return replaceSavedSearches.size
    }

    /** Forget every search. The state is global, so tests use this to start clean. */
    @JvmStatic
    fun clear() {
        findSavedSearches.clear()
        replaceSavedSearches.clear()
        memory.clear()
        lastSettings = null
        lastFind = null
    }
}
