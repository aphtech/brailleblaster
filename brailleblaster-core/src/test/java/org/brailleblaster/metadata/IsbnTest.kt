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

import org.testng.Assert.assertEquals
import org.testng.Assert.assertNull
import org.testng.annotations.Test

class IsbnTest {
    @Test
    fun normalizesValidIsbns() {
        assertEquals(Isbn.normalize("978-0-306-40615-7"), "9780306406157")
        assertEquals(Isbn.normalize("urn:isbn:9780306406157"), "9780306406157")
        assertEquals(Isbn.normalize("ISBN 0-306-40615-2"), "0306406152")
        assertEquals(Isbn.normalize("ISBN-13: 978 0 306 40615 7"), "9780306406157")
        assertEquals(Isbn.normalize("0-8044-2957-x"), "080442957X")
    }

    @Test
    fun rejectsInvalidIsbns() {
        listOf("", "978-0-306-40615-8", "0-306-40615-3", "12345", "urn:uuid:1b8e6c0a", "1234567890123", "97803064061X7")
            .forEach { assertNull(Isbn.normalize(it), it) }
    }

    @Test
    fun convertsIsbn10ToIsbn13() {
        assertEquals(Isbn.toIsbn13("0-306-40615-2"), "9780306406157")
        assertEquals(Isbn.toIsbn13("080442957X"), "9780804429573")
        assertEquals(Isbn.toIsbn13("9780306406157"), "9780306406157")
        assertNull(Isbn.toIsbn13("not an isbn"))
    }
}
