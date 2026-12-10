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

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.brailleblaster.AppProperties
import org.brailleblaster.metadata.Isbn
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale
import java.util.concurrent.CompletableFuture

/** One edition of a book as Open Library describes it. */
data class BookRecord(
    val title: String?,
    val authors: List<String> = emptyList(),
    val publisher: String? = null,
    /** The publish date as Open Library gives it ("June 30, 1981", "12/7/2010", "2003"). */
    val publishDate: String? = null,
    val publishYear: Int? = null,
    val isbns: List<String> = emptyList(),
    /** Open Library's key for the edition ("/books/OL9669708M"), or the work's when there is no edition. */
    val key: String? = null,
) {
    /** [publishDate] as YYYY-MM-DD, YYYY-MM or YYYY, falling back to [publishYear]; null when neither is usable. */
    val w3cPublishDate: String? get() = PublishDates.toW3c(publishDate) ?: publishYear?.toString()

    /** The year of publication, used as the copyright year. */
    val year: String? get() = w3cPublishDate?.take(4)
}

sealed interface LookupResult {
    /** [records] are the matching editions, the best match first. */
    data class Found(val records: List<BookRecord>) : LookupResult
    data object NotFound : LookupResult
    data class Error(val message: String) : LookupResult
}

/** Reads Open Library's search.json reply. */
object OpenLibraryParser {
    /**
     * Every edition in [json] (works without editions count as one), with editions listing [isbn]
     * first. Throws when [json] is not a search reply.
     */
    fun parse(json: String, isbn: String? = null): List<BookRecord> {
        val docs = JsonParser.parseString(json).asJsonObject.array("docs")
        val records = docs.filterIsInstance<JsonObject>().flatMap { work ->
            val editions = work.getAsJsonObject("editions")?.array("docs").orEmpty().filterIsInstance<JsonObject>()
            if (editions.isEmpty()) listOf(record(work, work)) else editions.map { record(it, work) }
        }.filter { it.title != null || it.authors.isNotEmpty() }
        val wanted = isbn?.let { Isbn.normalize(it) }?.let { setOfNotNull(it, Isbn.toIsbn13(it)) }.orEmpty()
        return records.sortedByDescending { r -> r.isbns.any { (Isbn.normalize(it) ?: it) in wanted || Isbn.toIsbn13(it) in wanted } }
    }

    /** An edition, falling back to its work for the title and authors. */
    private fun record(edition: JsonObject, work: JsonObject) = BookRecord(
        title = titleOf(edition) ?: titleOf(work),
        authors = edition.strings("author_name").ifEmpty { work.strings("author_name") },
        publisher = edition.strings("publisher").firstOrNull(),
        publishDate = edition.strings("publish_date").firstOrNull(),
        publishYear = edition.array("publish_year").firstNotNullOfOrNull { runCatching { it.asInt }.getOrNull() },
        isbns = edition.strings("isbn"),
        key = edition.string("key") ?: work.string("key"),
    )

    private fun titleOf(o: JsonObject): String? = o.string("title")?.let { title ->
        o.string("subtitle")?.let { "$title: $it" } ?: title
    }

    private fun JsonObject.array(name: String): List<JsonElement> = (get(name) as? JsonArray)?.toList().orEmpty()

    private fun JsonObject.string(name: String): String? =
        get(name)?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.takeIf { it.isNotEmpty() }

    private fun JsonObject.strings(name: String): List<String> = when (val e = get(name)) {
        is JsonArray -> e.mapNotNull { it.takeIf { x -> x.isJsonPrimitive }?.asString?.trim()?.takeIf { s -> s.isNotEmpty() } }
        null -> emptyList()
        else -> listOfNotNull(string(name))
    }
}

/** Turns Open Library's free-form publish dates into W3C dates. */
object PublishDates {
    private fun pattern(p: String) = DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(p).toFormatter(Locale.ENGLISH)

    private val DAYS = listOf("MMMM d, uuuu", "MMM d, uuuu", "MMM. d, uuuu", "d MMMM uuuu", "d MMM uuuu", "M/d/uuuu", "uuuu-MM-dd", "uuuu/MM/dd").map(::pattern)
    private val MONTHS = listOf("MMMM uuuu", "MMM uuuu", "MMM. uuuu", "uuuu-MM").map(::pattern)
    private val YEAR = Regex("""(?<!\d)(1[5-9]\d\d|20\d\d)(?!\d)""")

    /** [text] as YYYY-MM-DD, YYYY-MM or YYYY, or null when it has no year. */
    fun toW3c(text: String?): String? {
        val t = text?.trim()?.trimEnd('.')?.takeIf { it.isNotEmpty() } ?: return null
        DAYS.firstNotNullOfOrNull { f -> runCatching { LocalDate.parse(t, f) }.getOrNull() }?.let { return it.format(DateTimeFormatter.ISO_LOCAL_DATE) }
        MONTHS.firstNotNullOfOrNull { f -> runCatching { YearMonth.parse(t, f) }.getOrNull() }?.let { return it.toString() }
        return YEAR.find(t)?.groupValues?.get(1)
    }
}

/**
 * Looks a book up on Open Library by ISBN. Only the ISBN is sent.
 * [transport] does the HTTP GET; tests replace it.
 */
class OpenLibraryClient(private val transport: Transport = HttpTransport()) {
    /** An HTTP GET that completes with the status code and body, or completes exceptionally. */
    fun interface Transport {
        fun get(uri: URI): CompletableFuture<Pair<Int, String>>
    }

    /** Looks [isbnText] up. The future never completes exceptionally: failures are [LookupResult.Error]. */
    fun lookup(isbnText: String): CompletableFuture<LookupResult> {
        val isbn = Isbn.normalize(isbnText)
            ?: return CompletableFuture.completedFuture(LookupResult.Error("\"${isbnText.trim()}\" is not a valid ISBN-10 or ISBN-13."))
        val future = try {
            transport.get(searchUri(isbn))
        } catch (e: Exception) {
            CompletableFuture.failedFuture(e)
        }
        return future.handle { response, error ->
            when {
                error != null -> LookupResult.Error("Open Library could not be reached: ${describe(error)}")
                response.first != 200 -> LookupResult.Error("Open Library answered with HTTP status ${response.first}.")
                else -> try {
                    OpenLibraryParser.parse(response.second, isbn)
                        .let { if (it.isEmpty()) LookupResult.NotFound else LookupResult.Found(it) }
                } catch (_: Exception) {
                    LookupResult.Error("Open Library sent a reply that could not be read.")
                }
            }
        }
    }

    private fun describe(error: Throwable): String {
        val cause = generateSequence(error) { it.cause }.last()
        return when (cause) {
            is java.net.http.HttpTimeoutException -> "it did not answer in time."
            is java.net.ConnectException, is java.nio.channels.UnresolvedAddressException -> "check the internet connection."
            else -> cause.message ?: cause.javaClass.simpleName
        }
    }

    companion object {
        private const val SEARCH_URL = "https://openlibrary.org/search.json"
        private const val FIELDS = "key,title,subtitle,author_name,editions,editions.key,editions.title,editions.subtitle," +
            "editions.author_name,editions.publisher,editions.publish_date,editions.publish_year,editions.isbn"

        fun searchUri(isbn: String): URI = URI.create(
            "$SEARCH_URL?isbn=${URLEncoder.encode(isbn, StandardCharsets.UTF_8)}&fields=${URLEncoder.encode(FIELDS, StandardCharsets.UTF_8)}"
        )
    }

    /** [Transport] over [HttpClient], with a [timeout] for connecting and for the reply. */
    class HttpTransport(private val timeout: Duration = Duration.ofSeconds(15)) : Transport {
        private val client: HttpClient by lazy {
            HttpClient.newBuilder().connectTimeout(timeout).followRedirects(HttpClient.Redirect.NORMAL).build()
        }

        override fun get(uri: URI): CompletableFuture<Pair<Int, String>> {
            val request = HttpRequest.newBuilder(uri)
                .timeout(timeout)
                // A generic client name: nothing about the user or the book but the ISBN in the URL
                .header("User-Agent", "BrailleBlaster/${AppProperties.version}")
                .header("Accept", "application/json")
                .GET().build()
            return client.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                .thenApply { it.statusCode() to it.body() }
        }
    }
}
