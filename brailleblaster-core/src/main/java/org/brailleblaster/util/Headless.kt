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
package org.brailleblaster.util

/**
 * True while a command line export runs. The document is still opened through
 * [org.brailleblaster.wordprocessor.WPManager] so it is translated and formatted exactly as in the
 * editor, but no window or dialog is shown: messages are logged and printed instead, and any
 * question that would need an answer takes the choice that leaves the user's files untouched.
 */
object Headless {
    @Volatile
    @JvmStatic
    var active: Boolean = false
}
