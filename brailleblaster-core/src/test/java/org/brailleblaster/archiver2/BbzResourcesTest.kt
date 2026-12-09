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

import nu.xom.Document
import nu.xom.Element
import org.brailleblaster.bbx.BBX
import org.testng.Assert.assertEquals
import org.testng.Assert.assertTrue
import org.testng.annotations.AfterMethod
import org.testng.annotations.BeforeMethod
import org.testng.annotations.Test
import java.net.URI
import java.nio.file.FileSystem
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path

class BbzResourcesTest {
    private val nimasDir: Path = Path.of(javaClass.getResource("/nimasbaseline")!!.toURI())
    private lateinit var tempDir: Path
    private lateinit var zipFile: Path
    private lateinit var zip: FileSystem

    @BeforeMethod
    fun setUp() {
        tempDir = Files.createTempDirectory("bbz-res-")
        zipFile = tempDir.resolve("book.bbz")
        zip = FileSystems.newFileSystem(URI.create("jar:" + zipFile.toUri()), mapOf("create" to "true"))
    }

    @AfterMethod
    fun tearDown() {
        zip.close()
        tempDir.toFile().deleteRecursively()
    }

    private fun docWith(vararg sources: String): Pair<Document, List<Element>> {
        val doc = BBX.newDocument()
        val images = sources.mapIndexed { i, src ->
            (if (i % 2 == 0) BBX.SPAN.IMAGE.create() else BBX.CONTAINER.IMAGE.create()).also {
                BBX.SPAN.IMAGE.ATTRIB_SOURCE.set(it, src)
                doc.rootElement.appendChild(it)
            }
        }
        return doc to images
    }

    private fun file(name: String, content: String): Path =
        tempDir.resolve(name).also { it.parent?.let(Files::createDirectories); Files.writeString(it, content) }

    private fun zipFiles(): List<String> = Files.walk(zip.getPath("/")).use { s ->
        s.filter { Files.isRegularFile(it) }.map { it.toString() }.sorted().toList()
    }

    private val bbx get() = zip.getPath("/document.bbx")

    @Test
    fun relativeImagesAreCopiedToTheSamePath() {
        val (doc, images) = docWith("images/U04C24/p002-001.jpg", "images/U04C24/Ch24icon.jpg")
        val report = BbzResources.copyImagesIn(doc, zip, bbx, listOf(nimasDir))
        assertEquals(zipFiles(), listOf("/images/U04C24/Ch24icon.jpg", "/images/U04C24/p002-001.jpg"))
        assertEquals(report.copied.size, 2)
        assertEquals(report.rewritten, emptyMap<String, String>())
        assertEquals(images.map { BbzResources.sourceOf(it) }, listOf("images/U04C24/p002-001.jpg", "images/U04C24/Ch24icon.jpg"), "the BBX is unchanged")
        assertEquals(Files.size(zip.getPath("/images/U04C24/p002-001.jpg")), Files.size(nimasDir.resolve("images/U04C24/p002-001.jpg")))
    }

    @Test
    fun imagesAlreadyInTheZipAreLeftAlone() {
        Files.createDirectories(zip.getPath("/images"))
        Files.writeString(zip.getPath("/images/a.png"), "inside")
        val (doc, _) = docWith("images/a.png")
        val report = BbzResources.copyImagesIn(doc, zip, bbx, listOf(tempDir))
        assertEquals(report, ImageCopyReport(emptyList(), emptyMap(), emptyList()))
        assertEquals(Files.readString(zip.getPath("/images/a.png")), "inside")
    }

    @Test
    fun absolutePathsGoUnderImagesAndAreRewritten() {
        val a = file("pics/photo one.png", "A")
        val (doc, images) = docWith(a.toString(), a.toString())
        val report = BbzResources.copyImagesIn(doc, zip, bbx, emptyList())
        assertEquals(zipFiles(), listOf("/images/photo_one.png"))
        assertEquals(images.map { BbzResources.sourceOf(it) }, listOf("images/photo_one.png", "images/photo_one.png"))
        assertEquals(report.rewritten, mapOf(a.toString() to "images/photo_one.png"))
    }

    @Test
    fun fileUrlsAndParentPathsAreRewritten() {
        val a = file("a.png", "A")
        file("sub/x.txt", "")
        val (doc, images) = docWith(a.toUri().toString(), "../a.png")
        BbzResources.copyImagesIn(doc, zip, bbx, listOf(tempDir.resolve("sub")))
        assertEquals(zipFiles(), listOf("/images/a.png"), "both point at the same image, stored once")
        assertEquals(images.map { BbzResources.sourceOf(it) }, listOf("images/a.png", "images/a.png"))
    }

    @Test
    fun sameNameDifferentContentGetsANewName() {
        val a = file("one/pic.png", "A")
        val b = file("two/pic.png", "B")
        val (doc, images) = docWith(a.toString(), b.toString())
        BbzResources.copyImagesIn(doc, zip, bbx, emptyList())
        assertEquals(zipFiles(), listOf("/images/pic-2.png", "/images/pic.png"))
        assertEquals(images.map { BbzResources.sourceOf(it) }, listOf("images/pic.png", "images/pic-2.png"))
    }

    @Test
    fun sameContentAsAnImageAlreadyStoredIsReused() {
        Files.createDirectories(zip.getPath("/images"))
        Files.writeString(zip.getPath("/images/old.png"), "A")
        val (doc, images) = docWith(file("new.png", "A").toString())
        BbzResources.copyImagesIn(doc, zip, bbx, emptyList())
        assertEquals(zipFiles(), listOf("/images/old.png"))
        assertEquals(BbzResources.sourceOf(images[0]), "images/old.png")
    }

    @Test
    fun missingAndRemoteImages() {
        val (doc, images) = docWith("images/nowhere.png", "https://example.com/a.png", "data:image/png;base64,AAAA")
        val report = BbzResources.copyImagesIn(doc, zip, bbx, listOf(tempDir))
        assertEquals(report.missing, listOf("images/nowhere.png"))
        assertTrue(zipFiles().isEmpty())
        assertEquals(BbzResources.sourceOf(images[1]), "https://example.com/a.png")
    }

    @Test
    fun encodedRelativeSourceKeepsItsSpelling() {
        file("images/my pic.png", "A")
        val (doc, _) = docWith("images/my%20pic.png")
        BbzResources.copyImagesIn(doc, zip, bbx, listOf(tempDir))
        assertEquals(zipFiles(), listOf("/images/my%20pic.png"), "stored where the viewer will look for it")
    }

    @Test
    fun storedListsTheFilesCopiedIn() {
        file("images/rel.png", "R")
        val (doc, _) = docWith(file("abs.png", "A").toString(), "images/rel.png")
        val report = BbzResources.copyImagesIn(doc, zip, bbx, listOf(tempDir))
        assertEquals(report.stored.sorted(), listOf("/images/abs.png", "/images/rel.png"))
    }

    @Test
    fun unreferencedImagesCopiedInAreRemovedAndKept() {
        val (doc, images) = docWith(file("a.png", "A").toString(), file("b.png", "B").toString())
        val stored = BbzResources.copyImagesIn(doc, zip, bbx, emptyList()).stored.toSet()
        images[1].detach()
        val keep = tempDir.resolve("kept")
        val removed = BbzResources.removeUnreferenced(doc, zip, bbx, stored, keep)
        assertEquals(removed, listOf("/images/b.png"))
        assertEquals(zipFiles(), listOf("/images/a.png"))
        assertEquals(Files.readString(keep.resolve("images/b.png")), "B", "kept so an undo can bring it back")

        // Undo puts the reference back; the next save finds the kept copy
        doc.rootElement.appendChild(images[1])
        BbzResources.copyImagesIn(doc, zip, bbx, listOf(keep))
        assertEquals(zipFiles(), listOf("/images/a.png", "/images/b.png"))
    }

    @Test
    fun imagesNotCopiedInByBrailleBlasterAreNeverRemoved() {
        Files.createDirectories(zip.getPath("/images"))
        Files.writeString(zip.getPath("/images/publisher.jpg"), "P")
        val (doc, _) = docWith()
        assertEquals(BbzResources.removeUnreferenced(doc, zip, bbx, emptySet(), tempDir.resolve("kept")), emptyList<String>())
        assertEquals(zipFiles(), listOf("/images/publisher.jpg"))
    }

    @Test
    fun emptyFoldersAreRemovedWithTheirLastImage() {
        file("images/sub/a.png", "A")
        val (doc, images) = docWith("images/sub/a.png")
        val stored = BbzResources.copyImagesIn(doc, zip, bbx, listOf(tempDir)).stored.toSet()
        images[0].detach()
        BbzResources.removeUnreferenced(doc, zip, bbx, stored, tempDir.resolve("kept"))
        assertTrue(!Files.exists(zip.getPath("/images")))
    }

    @Test
    fun parentRelativeReferencesCount() {
        val (doc, _) = docWith(file("a.png", "A").toString())
        val inFolder = zip.getPath("/book/doc.bbx")
        val stored = BbzResources.copyImagesIn(doc, zip, inFolder, emptyList()).stored.toSet()
        assertEquals(BbzResources.referencedZipPaths(doc, inFolder), setOf("/images/a.png"))
        assertEquals(BbzResources.removeUnreferenced(doc, zip, inFolder, stored, tempDir.resolve("kept")), emptyList<String>())
    }

    @Test
    fun bbxInAFolder() {
        val a = file("a.png", "A")
        file("rel/b.png", "B")
        val (doc, images) = docWith(a.toString(), "rel/b.png")
        BbzResources.copyImagesIn(doc, zip, zip.getPath("/book/doc.bbx"), listOf(tempDir))
        assertEquals(zipFiles(), listOf("/book/rel/b.png", "/images/a.png"))
        assertEquals(BbzResources.sourceOf(images[0]), "../images/a.png")
    }
}
