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
package org.brailleblaster.archiver2

import org.brailleblaster.bbx.BBX
import org.brailleblaster.bbx.fixers2.ImportFixerCommon
import org.testng.Assert.assertEquals
import org.testng.Assert.assertFalse
import org.testng.Assert.assertTrue
import org.testng.annotations.AfterMethod
import org.testng.annotations.BeforeMethod
import org.testng.annotations.Test
import java.net.URI
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/** A BBZ holds the images its book refers to. */
class ImageStorageArchiverTest {
    private val engine = ImportFixerCommon.UTD_ENGINE
    private val nimasXml: Path = Path.of(javaClass.getResource("/nimasbaseline/NIMASXMLGtDepJan2009_valid3.xml")!!.toURI())
    private lateinit var tempDir: Path

    @BeforeMethod
    fun setUp() {
        tempDir = Files.createTempDirectory("bbz-img-")
    }

    @AfterMethod
    fun tearDown() {
        tempDir.toFile().deleteRecursively()
    }

    private fun assertAllImagesResolve(archiver: BBZArchiver) {
        val sources = BbzResources.imageElements(archiver.bbxDocument).map { BbzResources.sourceOf(it)!! }
        assertTrue(sources.isNotEmpty())
        sources.forEach { assertTrue(Files.exists(archiver.resolveSibling(Paths.get(it))), "$it is in the BBZ") }
    }

    private fun zipEntries(file: Path): List<String> =
        FileSystems.newFileSystem(URI.create("jar:" + file.toUri()), emptyMap<String, Any>()).use { fs ->
            Files.walk(fs.getPath("/")).use { s -> s.filter { Files.isRegularFile(it) }.map { it.toString() }.sorted().toList() }
        }

    @Test
    fun nimasXmlImportStoresItsImages() {
        val saved = tempDir.resolve("saved.bbz")
        (ArchiverFactory.load(nimasXml) as BBZArchiver).use { archiver ->
            assertAllImagesResolve(archiver)
            archiver.saveAs(saved, archiver.bbxDocument, engine, emptySet())
        }
        // Reopened from a folder that has no images beside it
        (ArchiverFactory.load(saved) as BBZArchiver).use { assertAllImagesResolve(it) }
        val entries = zipEntries(saved)
        assertTrue(entries.containsAll(listOf("/images/U04C24/Ch24icon.jpg", "/images/U04C24/p010-001.jpg")), entries.toString())
        val manifest = FileSystems.newFileSystem(URI.create("jar:" + saved.toUri()), emptyMap<String, Any>()).use { BbzPackageIO.read(it)!!.manifest }
        assertEquals(manifest.filter { it.mediaType == "image/jpeg" }.size, 6)
    }

    @Test
    fun epubImportStoresItsImagesAndMetadata() {
        val epub = tempDir.resolve("picture.epub")
        Files.copy(Path.of(javaClass.getResource("/org/brailleblaster/archiver2/picture.epub")!!.toURI()), epub)
        val saved = tempDir.resolve("picture.bbz")
        (ArchiverFactory.load(epub) as BBZArchiver).use { archiver ->
            assertAllImagesResolve(archiver)
            val source = BbzResources.sourceOf(BbzResources.imageElements(archiver.bbxDocument).single())!!
            assertTrue(source.startsWith("images/"), source)
            assertEquals(archiver.metadata.title, "Picture Book")
            assertEquals(archiver.metadata.source.isbn, "9780306406157")
            archiver.saveAs(saved, archiver.bbxDocument, engine, emptySet())
        }
        Files.delete(epub)
        (ArchiverFactory.load(saved) as BBZArchiver).use { assertAllImagesResolve(it) }
    }

    @Test
    fun imagePlaceholdersAreStoredAndCanBeOpened() {
        val outside = Files.createTempFile("placeholder-", ".png").also { Files.writeString(it, "P") }
        try {
            val file = tempDir.resolve("placeholder.bbz")
            val placeholder = BBX.BLOCK.IMAGE_PLACEHOLDER.create().apply {
                addAttribute(nu.xom.Attribute("utd:skipLines", org.brailleblaster.utils.xml.UTD_NS, "3"))
                addAttribute(nu.xom.Attribute("utd:src", org.brailleblaster.utils.xml.UTD_NS, outside.toString()))
            }
            val doc = BBX.newDocument().apply { rootElement.appendChild(placeholder) }
            BBZArchiver.createNewBBZ(file, doc).use { archiver ->
                assertEquals(BbzResources.fileForViewing(archiver, outside.toString()), outside, "before saving, the original file")
                archiver.save(file, archiver.bbxDocument, engine, emptySet())
                val source = BbzResources.placeholderSourceOf(placeholder)!!
                assertTrue(source.startsWith("images/"), source)
                val viewed = BbzResources.fileForViewing(archiver, source)!!
                assertEquals(Files.readString(viewed), "P", "after saving, a copy of the stored image")
            }
        } finally {
            Files.deleteIfExists(outside)
        }
    }

    @Test
    fun savingPicksUpImagesBesideTheBbz() {
        Files.createDirectories(tempDir.resolve("pics"))
        Files.writeString(tempDir.resolve("pics/a.png"), "A")
        val file = tempDir.resolve("old.bbz")
        val doc = BBX.newDocument().apply {
            rootElement.appendChild(BBX.SPAN.IMAGE.create().also { BBX.SPAN.IMAGE.ATTRIB_SOURCE.set(it, "pics/a.png") })
        }
        BBZArchiver.createNewBBZ(file, doc).use { archiver ->
            archiver.save(file, archiver.bbxDocument, engine, emptySet())
            assertAllImagesResolve(archiver)
        }
        assertTrue("/pics/a.png" in zipEntries(file))
    }

    @Test
    fun absoluteImagePathsAreStoredAndRewrittenOnSave() {
        val outside = Files.createTempFile("outside-", ".png").also { Files.writeString(it, "B") }
        try {
            val file = tempDir.resolve("abs.bbz")
            val image = BBX.SPAN.IMAGE.create().also { BBX.SPAN.IMAGE.ATTRIB_SOURCE.set(it, outside.toString()) }
            val doc = BBX.newDocument().apply { rootElement.appendChild(image) }
            BBZArchiver.createNewBBZ(file, doc).use { archiver ->
                archiver.save(file, archiver.bbxDocument, engine, emptySet())
                assertAllImagesResolve(archiver)
            }
            val source = BbzResources.sourceOf(image)!!
            assertTrue(source.startsWith("images/"), source)
            assertFalse(Paths.get(source).isAbsolute)
            assertTrue("/$source" in zipEntries(file))
        } finally {
            Files.deleteIfExists(outside)
        }
    }
}
