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
package org.brailleblaster.ebraille

import org.jsoup.Jsoup
import org.testng.Assert.assertEquals
import org.testng.annotations.Test

class NavigationHtmlTest {
    private fun contentsList(body: String): org.jsoup.nodes.Element {
        val doc = XHtmlItem("document0.html", Jsoup.parse("<html><body>$body</body></html>"))
        return NavigationHtml.createNavigationHtml(listOf(doc), title = "Sample", translationEngine = mockTranslationEngine())
            .selectFirst("nav[role=doc-toc] > ol")!!
    }

    private fun contents(body: String): List<String> = contentsList(body).select("li > a").map { it.text() }

    /** EPUB allows only list items that start with a link or a label. */
    @Test
    fun skippedHeadingLevelsMakeNoEmptyEntries() {
        val list = contentsList("<h2>Preface</h2><h1>Chapter</h1><h3>Section</h3><h2>Review</h2>")
        assertEquals(list.select("li").filter { it.firstElementChild()?.normalName() != "a" }.size, 0)
        assertEquals(list.select("> li > a").map { it.text() }, listOf("Preface", "Chapter"))
        assertEquals(list.select("> li > ol > li > a").map { it.text() }, listOf("Section", "Review"))
    }

    @Test
    fun bookWithoutHeadingsHasOneEntry() {
        assertEquals(contentsList("<p>Text</p>").html(), "<li><a href=\"document0.html\">⠭</a></li>")
    }

    @Test
    fun headingsInBoxesAreLeftOut() {
        val headings = contents(
            "<h1>Chapter</h1><div class=\"box\"><h3>Key Equation</h3></div>" +
                "<div class=\"full-box\"><h3>Lab</h3><div class=\"box\"><h4>Step</h4></div></div><h2>Section</h2>"
        )
        assertEquals(headings, listOf("Chapter", "Section"))
    }

    @Test
    fun headingsInOtherDivsStay() {
        assertEquals(contents("<div class=\"boxes\"><h1>Chapter</h1></div>"), listOf("Chapter"))
    }
}
