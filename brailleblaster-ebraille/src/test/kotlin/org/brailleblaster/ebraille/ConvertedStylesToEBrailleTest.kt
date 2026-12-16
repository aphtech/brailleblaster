/*
 * Copyright (C) 2025-2026 American Printing House for the Blind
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

import org.brailleblaster.BBIni
import org.brailleblaster.archiver2.ArchiverFactory
import org.brailleblaster.metadata.BookMetadata
import org.brailleblaster.metadata.Creator
import org.brailleblaster.metadata.Title
import org.brailleblaster.settings.UTDManager
import org.brailleblaster.utils.BBData
import org.brailleblaster.utils.PropertyFileManager
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.testng.Assert.assertEquals
import org.testng.Assert.assertTrue
import org.testng.annotations.AfterClass
import org.testng.annotations.BeforeClass
import org.testng.annotations.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.zip.ZipFile

/**
 * A document with each style that has markup in the eBraille tagging best practices, translated and formatted as
 * BrailleBlaster does and saved as an .ebrl file. What is checked is the HTML in that file.
 */
class ConvertedStylesToEBrailleTest {
    private lateinit var dir: Path
    private lateinit var html: Document

    @BeforeClass
    fun export() {
        BBIni.bootDialogsEnabled = false
        BBIni.initialize(
            listOf(), BBData.brailleblasterPath, BBData.userDataPath,
            object : PropertyFileManager(BBData.getBrailleblasterPath("programData", "settings", "user_settings.properties")) {
                // Tests must not change the user's settings
                override fun save() {}
            }
        )
        BBIni.setTestData(Files.createTempFile("bbTest", "recent_documents"))

        dir = Files.createTempDirectory("ebraille-styles")
        val book = dir.resolve("book.bbx")
        javaClass.getResourceAsStream("/org/brailleblaster/ebraille/converted-styles.bbx")!!
            .use { Files.copy(it, book, StandardCopyOption.REPLACE_EXISTING) }
        val bbx = ArchiverFactory.load(book).bbxDocument
        val engine = UTDManager().apply { loadEngineFromDoc(bbx, "bbx") }.engine
        val metadata = EBrailleMetadata(completeTranscription = true, producers = listOf("APH")).applyTo(
            BookMetadata(
                identifier = "urn:uuid:7f5b2c1e-3d4a-4b6c-8e9f-0a1b2c3d4e5f", titles = listOf(Title("Styles")), creators = listOf(Creator("Author")), dateCopyrighted = "2004",
            )
        )
        val out = dir.resolve("book.ebrl")
        createEbraille(out, listOf(engine.translateAndFormatDocument(bbx)), metadata, engine)
        html = ZipFile(out.toFile()).use { zip ->
            Jsoup.parse(zip.getInputStream(zip.getEntry("ebraille/document0.html")).use { it.readBytes().toString(Charsets.UTF_8) })
        }
    }

    @AfterClass(alwaysRun = true)
    fun tearDown() {
        dir.toFile().deleteRecursively()
    }

    @Test
    fun eachStyleIsInTheFile() {
        val expected = listOf(
            "span.grade-1", "span.transcriber-note", "strong > em", "strong > em.underline", "aside > p", "div.box.nemeth",
            "table.stairstep > thead th", "table.linear > thead th", "div.linenum.poetry ul.poetry ul span.linenum",
            "ol.toc > li > ol > li > span + span", "p.directions", "ul.exercise ul > li", "ul.index > li", "p.left-aligned",
            "p.hanging", "div.transcriber-note > p", "a[role=doc-noteref]", "div[role=doc-footnote]", "p[role=doc-footnote]",
            "section[role=doc-endnotes] > div[id]", "div.linenum.prose > p > span.linenum", "dl.glossary > dd > dl > dt",
        )
        assertEquals(expected.filter { html.select(it).isEmpty() }, listOf<String>())
    }

    /** No value of our own: the tagging best practices reserve each of these. */
    @Test
    fun classesAndRolesAreReserved() {
        val classes = setOf(
            "left-aligned", "directions", "hanging", "box", "nemeth", "grade-1", "underline", "linenum", "prose", "poetry",
            "exercise", "glossary", "index", "toc", "linear", "stairstep", "transcriber-note",
        )
        val roles = setOf("doc-noteref", "doc-footnote", "doc-endnotes", "doc-pagebreak")
        assertEquals(html.body().select("[class]").flatMap { it.classNames() }.toSet() - classes, setOf<String>())
        assertEquals(html.body().select("[role]").map { it.attr("role") }.toSet() - roles, setOf<String>())
    }

    @Test
    fun linksAndListsAreValid() {
        val ids = html.select("[id]").map { it.id() }
        assertEquals(ids.size, ids.toSet().size, "Each id is used once")
        assertEquals(html.select("a[href^=#]").map { it.attr("href").drop(1) }.filter { it !in ids }, listOf<String>())
        assertTrue(html.select("ul, ol").all { list -> list.children().isNotEmpty() && list.children().all { it.normalName() == "li" } })
        assertTrue(html.select("dl").all { it.firstElementChild()?.normalName() == "dt" })
        assertTrue(html.select("[data-bb-toc-page]").isEmpty())
    }

    @Test
    fun lineNumbersAreEmptyWithBrailleLabels() {
        assertEquals(html.select("span.linenum").map { it.attr("aria-label") }, listOf("⠼⠑", "⠼⠋", "⠼⠁⠙", "⠼⠁⠑"))
        assertTrue(html.select("span.linenum").all { it.childNodeSize() == 0 })
    }
}
