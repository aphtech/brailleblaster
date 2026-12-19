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
package org.brailleblaster.metadata.lookup

import org.testng.Assert.assertEquals
import org.testng.Assert.assertNull
import org.testng.Assert.assertTrue
import org.testng.annotations.Test
import java.net.URI
import java.net.http.HttpTimeoutException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

class OpenLibraryTest {
    private fun fixture(name: String): String =
        javaClass.getResourceAsStream("/org/brailleblaster/metadata/openlibrary/$name")!!.use { it.readBytes().toString(Charsets.UTF_8) }

    private fun client(status: Int = 200, body: String = "", error: Throwable? = null, seen: MutableList<URI> = mutableListOf()) =
        OpenLibraryClient { uri ->
            seen += uri
            if (error != null) CompletableFuture.failedFuture(error) else CompletableFuture.completedFuture(status to body)
        }

    private fun OpenLibraryClient.result(isbn: String) = lookup(isbn).get(5, TimeUnit.SECONDS)

    @Test
    fun parsesAnEdition() {
        val records = OpenLibraryParser.parse(fixture("found-9780306406157.json"), "0-306-40615-2")
        assertEquals(records.size, 1)
        val r = records.single()
        assertEquals(r.title, "Error-Correction Coding for Digital Communications (Applications of Communications Theory)")
        assertEquals(r.authors, listOf("George C. Clark", "George C. Clark Jr.", "J. Bibb Cain"))
        assertEquals(r.publisher, "Springer")
        assertEquals(r.publishDate, "June 30, 1981")
        assertEquals(r.w3cPublishDate, "1981-06-30")
        assertEquals(r.year, "1981")
        assertEquals(r.key, "/books/OL9669708M")
    }

    @Test
    fun severalWorksAreAllReturnedWithTheExactIsbnFirst() {
        val records = OpenLibraryParser.parse(fixture("several-9781111111113.json"), "9781111111113")
        assertTrue(records.size > 1, records.toString())
        assertTrue("9781111111113" in records.first().isbns, records.first().toString())
    }

    @Test
    fun editionFallsBackToItsWork() {
        val json = """{"docs":[{"key":"/works/W1","title":"Work Title","subtitle":"A Subtitle","author_name":["Ann"],
            "editions":{"docs":[{"key":"/books/M1","publisher":["Pub"],"publish_year":[1999]}]}}]}"""
        val r = OpenLibraryParser.parse(json).single()
        assertEquals(r.title, "Work Title: A Subtitle")
        assertEquals(r.authors, listOf("Ann"))
        assertEquals(r.w3cPublishDate, "1999")
    }

    @Test
    fun publishDates() {
        assertEquals(PublishDates.toW3c("June 30, 1981"), "1981-06-30")
        assertEquals(PublishDates.toW3c("Jun 3, 1981"), "1981-06-03")
        assertEquals(PublishDates.toW3c("12/7/2010"), "2010-12-07")
        assertEquals(PublishDates.toW3c("March 2004"), "2004-03")
        assertEquals(PublishDates.toW3c("2003"), "2003")
        assertEquals(PublishDates.toW3c("c1998."), "1998")
        assertEquals(PublishDates.toW3c("2001-05-17"), "2001-05-17")
        assertNull(PublishDates.toW3c("n.d."))
        assertNull(PublishDates.toW3c(null))
    }

    @Test
    fun onlyTheIsbnIsSent() {
        val seen = mutableListOf<URI>()
        client(body = fixture("notfound.json"), seen = seen).result("ISBN 0-306-40615-2")
        val uri = seen.single()
        assertEquals(uri.host, "openlibrary.org")
        assertTrue(uri.rawQuery.startsWith("isbn=0306406152&fields="), uri.toString())
    }

    @Test
    fun found() {
        val result = client(body = fixture("found-9780306406157.json")).result("9780306406157")
        assertTrue(result is LookupResult.Found && result.records.single().publisher == "Springer", result.toString())
    }

    @Test
    fun notFound() {
        assertEquals(client(body = fixture("notfound.json")).result("9780306406157"), LookupResult.NotFound)
    }

    @Test
    fun invalidIsbnIsNotSent() {
        val seen = mutableListOf<URI>()
        val result = client(seen = seen).result("0-306-40615-3")
        assertTrue(result is LookupResult.Error, result.toString())
        assertTrue(seen.isEmpty())
    }

    @Test
    fun timeoutHttpErrorAndBadJsonAreErrors() {
        val timeout = client(error = HttpTimeoutException("timed out")).result("9780306406157")
        assertTrue(timeout is LookupResult.Error && "in time" in timeout.message, timeout.toString())
        val http = client(status = 503).result("9780306406157")
        assertTrue(http is LookupResult.Error && "503" in http.message, http.toString())
        val bad = client(body = "<html>not json</html>").result("9780306406157")
        assertTrue(bad is LookupResult.Error, bad.toString())
    }
}
