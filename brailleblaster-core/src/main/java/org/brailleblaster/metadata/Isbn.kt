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
package org.brailleblaster.metadata

/** ISBN parsing and checking. */
object Isbn {
    private val PREFIX = Regex("""^(urn:isbn:|isbn(-1[03])?:?)\s*""", RegexOption.IGNORE_CASE)

    /**
     * The ISBN in [text] without spaces, hyphens or prefixes ("urn:isbn:", "ISBN", "ISBN-13:"), with
     * a capital X, or null when it is not a valid ISBN-10 or ISBN-13.
     */
    fun normalize(text: String): String? {
        val digits = text.trim().replace(PREFIX, "").replace(Regex("[\\s-]"), "").uppercase()
        return digits.takeIf { isValid10(it) || isValid13(it) }
    }

    /** [text] as a valid ISBN-13, converting an ISBN-10, or null when it is not a valid ISBN. */
    fun toIsbn13(text: String): String? {
        val isbn = normalize(text) ?: return null
        if (isbn.length == 13) return isbn
        val body = "978" + isbn.take(9)
        return body + checkDigit13(body)
    }

    private fun isValid10(s: String): Boolean =
        Regex("""\d{9}[\dX]""").matches(s) &&
            s.mapIndexed { i, c -> (10 - i) * (if (c == 'X') 10 else c.digitToInt()) }.sum() % 11 == 0

    private fun isValid13(s: String): Boolean =
        Regex("""97[89]\d{10}""").matches(s) && checkDigit13(s.take(12)) == s.last().digitToInt()

    private fun checkDigit13(first12: String): Int =
        (10 - first12.mapIndexed { i, c -> c.digitToInt() * (if (i % 2 == 0) 1 else 3) }.sum() % 10) % 10
}
