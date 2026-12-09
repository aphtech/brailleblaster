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
import org.testng.Assert.assertTrue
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

    private fun writeRaw(zip: FileSystem, text: String, charset: java.nio.charset.Charset = Charsets.UTF_8) =
        Files.write(zip.getPath("/bbz-package.opf"), text.toByteArray(charset))

    @Test
    fun packageFileIsIndentedOneElementPerLine() = withZip { zip ->
        BbzPackageIO.write(zip, BbzPackage(metadata, listOf(ManifestItem("item-1", "document.bbx", "application/xml"))))
        val lines = Files.readAllLines(zip.getPath("/bbz-package.opf"))
        assertTrue(lines.size > 8, "one element per line, not one long line: $lines")
        assertTrue(lines.any { it.startsWith("    <dc:title") }, "metadata children are indented: $lines")
        assertTrue(lines.any { it.trim() == "<dc:title id=\"title-1\">A Book</dc:title>" }, "text-only elements stay on one line: $lines")
        assertTrue(BbzPackageIO.check(zip) is PackageCheck.Valid)
    }

    @Test
    fun handEditedPackageIsRead() = withZip { zip ->
        BbzPackageIO.write(zip, BbzPackage(metadata))
        val edited = Files.readString(zip.getPath("/bbz-package.opf"))
            .replace(">A Book</dc:title>", ">\n        An Edited Book\n      </dc:title>\n    <!-- changed by hand -->")
        writeRaw(zip, edited)
        assertEquals(BbzPackageIO.read(zip)!!.metadata.title, "An Edited Book")
    }

    @Test
    fun declaredEncodingIsHonoured() = withZip { zip ->
        BbzPackageIO.write(zip, BbzPackage(metadata.copy(titles = listOf(Title("Café")))))
        val text = Files.readString(zip.getPath("/bbz-package.opf")).replace("encoding=\"UTF-8\"", "encoding=\"ISO-8859-1\"")
        writeRaw(zip, text, Charsets.ISO_8859_1)
        assertEquals(BbzPackageIO.read(zip)!!.metadata.title, "Café")
    }

    @Test
    fun malformedPackageIsInvalidWithItsLine() = withZip { zip ->
        BbzPackageIO.write(zip, BbzPackage(metadata))
        writeRaw(zip, Files.readString(zip.getPath("/bbz-package.opf")).replace("</dc:title>", "</dc:titel>"))
        val result = BbzPackageIO.check(zip)
        assertTrue(result is PackageCheck.Invalid, "$result")
        assertTrue((result as PackageCheck.Invalid).problem.contains("line "), result.problem)
        assertNull(BbzPackageIO.read(zip))
    }

    @Test
    fun wrongRootOrNoMetadataIsInvalid() = withZip { zip ->
        writeRaw(zip, "<package/>")
        assertTrue((BbzPackageIO.check(zip) as PackageCheck.Invalid).problem.contains("not an OPF <package>"))
        writeRaw(zip, """<package xmlns="http://www.idpf.org/2007/opf" version="3.0"><manifest/></package>""")
        assertTrue((BbzPackageIO.check(zip) as PackageCheck.Invalid).problem.contains("no <metadata>"))
    }

    @Test
    fun missingPackageIsMissing() = withZip { zip ->
        assertEquals(BbzPackageIO.check(zip), PackageCheck.Missing)
    }

    @Test
    fun linesFitAnEditorAndLongValuesSurviveWrapping() = withZip { zip ->
        val long = metadata.copy(
            titles = listOf(Title("A Rather Long Title for a Book About Whales, Ships and the People Who Sailed Them")),
            description = List(40) { "word$it" }.joinToString(" "),
        )
        BbzPackageIO.write(zip, BbzPackage(long, listOf(ManifestItem("item-1", "document.bbx", "application/vnd.brailleblaster.bbx+xml", "bbx"))))
        val lines = Files.readAllLines(zip.getPath("/bbz-package.opf"))
        // XOM wraps text at spaces; only tags with long unbreakable parts (namespace URIs, the
        // urn:uuid, media types) may run past the width
        val tooLong = lines.filter { it.length > BbzPackageIO.LINE_WIDTH }
        assertTrue(tooLong.none { it.contains("word") || it.contains("Whales") }, "only markup runs long: $tooLong")
        assertTrue(lines.none { it.contains("word39") && it.contains("word0 ") }, "the description is wrapped")
        assertTrue(lines.filter { it.contains("word") }.all { it.length <= BbzPackageIO.LINE_WIDTH })
        assertEquals(BbzPackageIO.read(zip)!!.metadata, long, "wrapping does not change any value")
    }
}
