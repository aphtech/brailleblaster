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

import org.brailleblaster.metadata.BookMetadata
import org.brailleblaster.metadata.Creator
import org.brailleblaster.metadata.SourceInfo
import org.brailleblaster.metadata.Title
import org.testng.Assert.assertEquals
import org.testng.Assert.assertNull
import org.testng.annotations.Test
import java.net.URI
import java.nio.file.FileSystem
import java.nio.file.FileSystems
import java.nio.file.Files

class BbzPackageIOTest {
    private val metadata = BookMetadata(
        identifier = "urn:uuid:00000000-0000-4000-8000-000000000001",
        titles = listOf(Title("A Book")),
        creators = listOf(Creator("Ann Author")),
        languages = listOf("en"),
        source = SourceInfo(isbn = "9780000000048"),
    )

    private fun <T> withZip(block: (FileSystem) -> T): T {
        val file = Files.createTempFile("pkg-", ".zip").also { Files.delete(it) }
        try {
            return FileSystems.newFileSystem(URI.create("jar:" + file.toUri()), mapOf("create" to "true")).use(block)
        } finally {
            Files.deleteIfExists(file)
        }
    }

    @Test
    fun missingPackageReadsAsNull() = withZip { zip ->
        assertNull(BbzPackageIO.read(zip))
    }

    @Test
    fun packageRoundTrips() = withZip { zip ->
        val pkg = BbzPackage(metadata, listOf(
            ManifestItem("item-1", "document.bbx", "application/vnd.brailleblaster.bbx+xml", "bbx"),
            ManifestItem("item-2", "images/a.png", "image/png"),
        ))
        BbzPackageIO.write(zip, pkg)
        assertEquals(BbzPackageIO.read(zip), pkg)
        val root = BbzPackageIO.toDocument(pkg).rootElement
        assertEquals(root.getAttributeValue("unique-identifier"), "bookid")
        assertEquals(root.getAttributeValue("packageVersion", org.brailleblaster.utils.xml.BB_NS), "1")
    }

    @Test
    fun scanListsEveryFileButThePackageAndLocationFile() = withZip { zip ->
        listOf("/bbx_location", "/bbz-package.opf", "/document.bbx", "/images/b.JPG", "/images/a.png", "/book.opf", "/document.brf", "/data.bin")
            .forEach { name ->
                zip.getPath(name).parent?.let { Files.createDirectories(it) }
                Files.writeString(zip.getPath(name), "x")
            }
        val items = BbzPackageIO.scanManifest(zip, zip.getPath("/document.bbx"))
        assertEquals(items.map { it.href }, listOf("book.opf", "data.bin", "document.bbx", "document.brf", "images/a.png", "images/b.JPG"))
        assertEquals(items.map { it.mediaType }, listOf(
            "application/oebps-package+xml", "application/octet-stream", "application/vnd.brailleblaster.bbx+xml",
            "application/x-brf", "image/png", "image/jpeg",
        ))
        assertEquals(items.filter { it.properties == "bbx" }.map { it.href }, listOf("document.bbx"))
        assertEquals(items.map { it.id }.toSet().size, items.size, "ids are unique")
    }

    @Test
    fun storedImagesAreMarkedAndReadBack() = withZip { zip ->
        listOf("/document.bbx", "/images/mine.png", "/images/publisher.png").forEach { name ->
            zip.getPath(name).parent?.let { Files.createDirectories(it) }
            Files.writeString(zip.getPath(name), "x")
        }
        val items = BbzPackageIO.scanManifest(zip, zip.getPath("/document.bbx"), setOf("/images/mine.png"))
        assertEquals(items.filter { it.properties == "bb-image" }.map { it.href }, listOf("images/mine.png"))
        assertEquals(BbzPackageIO.storedImages(BbzPackage(BookMetadata.create(), items)), setOf("/images/mine.png"))
    }
}
