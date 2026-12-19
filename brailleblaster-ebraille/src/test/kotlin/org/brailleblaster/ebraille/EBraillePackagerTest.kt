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

import nu.xom.Builder
import nu.xom.Document
import org.brailleblaster.ebraille.bbx2html.IMAGE_SOURCE_ATTRIBUTE
import org.brailleblaster.metadata.BookMetadata
import org.brailleblaster.metadata.Creator
import org.brailleblaster.metadata.Title
import org.brailleblaster.utils.xml.OPF_NS
import org.jsoup.Jsoup
import org.testng.Assert.assertEquals
import org.testng.Assert.assertNotNull
import org.testng.Assert.assertNull
import org.testng.Assert.assertTrue
import org.testng.annotations.AfterMethod
import org.testng.annotations.BeforeMethod
import org.testng.annotations.Test
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipFile
import kotlin.io.path.writeBytes

class EBraillePackagerTest {
    private lateinit var dir: Path
    private lateinit var out: Path

    private val metadata = EBrailleMetadata(completeTranscription = true, producers = listOf("APH")).applyTo(
        BookMetadata(
            identifier = "urn:uuid:1",
            titles = listOf(Title("Sample")),
            creators = listOf(Creator("Author")),
            dateCopyrighted = "2004",
        )
    )

    @BeforeMethod
    fun setUp() {
        dir = Files.createTempDirectory("ebraille-test")
        out = dir.resolve("book.ebrl")
        dir.resolve("pic.png").writeBytes(byteArrayOf(1, 2, 3))
        dir.resolve("copy of pic.png").writeBytes(byteArrayOf(1, 2, 3))
        dir.resolve("other.jpg").writeBytes(byteArrayOf(4, 5))
        dir.resolve("scan.tif").writeBytes(byteArrayOf(6))
    }

    @AfterMethod
    fun tearDown() {
        dir.toFile().deleteRecursively()
    }

    private val locator = ImageLocator { source -> dir.resolve(source) }

    private fun img(source: String, described: Boolean = false) =
        """<img $IMAGE_SOURCE_ATTRIBUTE="$source"${if (described) " data-bb-described=\"true\"" else ""}/>"""

    private fun export(vararg bodies: String) {
        val docs = bodies.map { Jsoup.parse("<html><head><title>t</title></head><body>$it</body></html>") }
        EBraillePackager.createEbraillePackage(out, docs, metadata, mockTranslationEngine(), locator)
    }

    @Test
    fun imagesAreStoredListedAndLinked() {
        export("<p>⠁</p>" + img("pic.png", described = true) + img("other.jpg") + img("pic.png"))
        ZipFile(out.toFile()).use { zip ->
            assertNotNull(zip.getEntry("ebraille/images/pic.png"))
            assertNotNull(zip.getEntry("ebraille/images/other.jpg"))
            assertEquals(zip.getInputStream(zip.getEntry("ebraille/images/pic.png")).readBytes().toList(), listOf<Byte>(1, 2, 3))

            val manifest = opf(zip).rootElement.getFirstChildElement("manifest", OPF_NS)
            val types = manifest.childElements.associate { it.getAttributeValue("href") to it.getAttributeValue("media-type") }
            assertEquals(types["ebraille/images/pic.png"], "image/png")
            assertEquals(types["ebraille/images/other.jpg"], "image/jpeg")

            val imgs = html(zip, "ebraille/document0.html").select("img")
            assertEquals(imgs.map { it.attr("src") }, listOf("images/pic.png", "images/other.jpg", "images/pic.png"))
            // A described image has empty alt text, since its description follows it as text
            assertEquals(imgs[0].attr("alt"), "")
            assertEquals(imgs[1].attr("alt"), "⠭")
            assertTrue(imgs.none { it.hasAttr(IMAGE_SOURCE_ATTRIBUTE) })
            assertEquals(meta(zip, "a11y:tactileGraphics"), "PNG, JPG")
        }
    }

    @Test
    fun theSameImageIsStoredOnce() {
        export(img("pic.png"), img("copy of pic.png"))
        ZipFile(out.toFile()).use { zip ->
            assertEquals(zip.entries().toList().count { it.name.startsWith("ebraille/images/") }, 1)
            assertEquals(html(zip, "ebraille/document1.html").select("img").attr("src"), "images/pic.png")
        }
    }

    @Test
    fun missingRemoteAndUnsupportedImagesAreLeftOut() {
        export(img("gone.png") + img("https://example.com/a.png") + img("scan.tif") + "<p>⠁</p>")
        ZipFile(out.toFile()).use { zip ->
            assertTrue(zip.entries().toList().none { it.name.startsWith("ebraille/images/") })
            assertEquals(html(zip, "ebraille/document0.html").select("img").size, 0)
            assertEquals(meta(zip, "a11y:tactileGraphics"), "none")
        }
    }

    @Test
    fun cellTypeComesFromTheBraille() {
        assertEquals(brailleCellTypeOf(listOf(Jsoup.parse("<p>⠁⠃</p>"))), "6")
        assertEquals(brailleCellTypeOf(listOf(Jsoup.parse("<p>⡁⣃</p>"))), "8")
        assertEquals(brailleCellTypeOf(listOf(Jsoup.parse("<p>⠁⠃⡁</p>"))), "6, 8")
        assertEquals(brailleCellTypeOf(listOf(Jsoup.parse("<p>⠁⡁⡃</p>"))), "8, 6")
        assertEquals(brailleCellTypeOf(listOf(Jsoup.parse("<p>no braille</p>"))), "6")
    }

    @Test
    fun pageListHasThePrintPageInTheTitle() {
        export("""<span role="doc-pagebreak" aria-label="12">⠼⠁⠃</span>""")
        ZipFile(out.toFile()).use { zip ->
            val link = html(zip, "index.html").selectFirst("nav[role=doc-pagelist] a")
            assertNotNull(link)
            assertEquals(link!!.attr("title"), "12")
            assertEquals(link.text(), "⠼⠁⠃")
            assertEquals(html(zip, "index.html").selectFirst("html")!!.attr("lang"), "en-Brai")
        }
    }

    @Test
    fun noPageListWithoutPages() {
        export("<p>⠁</p>")
        ZipFile(out.toFile()).use { zip ->
            assertNull(html(zip, "index.html").selectFirst("nav[role=doc-pagelist]"))
        }
    }

    @Test
    fun mimetypeIsFirstStoredAndHasNoExtraFields() {
        export("<p>⠁</p>")
        ZipFile(out.toFile()).use { zip ->
            val first = zip.entries().nextElement()
            assertEquals(first.name, "mimetype")
            assertEquals(first.method, java.util.zip.ZipEntry.STORED)
            assertNull(first.extra)
        }
        // The local header's extra field length, which ZipFile does not show
        val bytes = Files.readAllBytes(out)
        assertEquals((bytes[28].toInt() and 0xFF) or ((bytes[29].toInt() and 0xFF) shl 8), 0)
        assertEquals(String(bytes, 30, 8, Charsets.US_ASCII), "mimetype")
    }

    @Test
    fun relativeHrefs() {
        assertEquals(EBrailleImages.relativeHref("ebraille", "ebraille/images/a.png"), "images/a.png")
        assertEquals(EBrailleImages.relativeHref("", "ebraille/images/a.png"), "ebraille/images/a.png")
        assertEquals(EBrailleImages.relativeHref("ebraille/vol2", "ebraille/images/a.png"), "../images/a.png")
    }

    @Test
    fun noLegacyMetadata() {
        export("<p>⠁</p>")
        ZipFile(out.toFile()).use { zip ->
            assertNull(meta(zip, "a11y:cellType"))
            assertNull(meta(zip, "a11y:dateTranscribed"))
            assertEquals(meta(zip, "a11y:brailleCellType"), "6")
            val spine = opf(zip).rootElement.getFirstChildElement("spine", OPF_NS).childElements.map { it.getAttributeValue("idref") }
            val nav = opf(zip).rootElement.getFirstChildElement("manifest", OPF_NS).childElements.first { it.getAttributeValue("properties") == "nav" }
            assertTrue(nav.getAttributeValue("id") !in spine, "The entry page should not be in the spine")
            assertEquals(spine.size, 1)
        }
    }

    private fun opf(zip: ZipFile): Document = zip.getInputStream(zip.getEntry("package.opf")).use { Builder().build(it) }

    private fun meta(zip: ZipFile, property: String): String? = opf(zip).rootElement.getFirstChildElement("metadata", OPF_NS)
        .childElements.firstOrNull { it.getAttributeValue("property") == property }?.value

    private fun html(zip: ZipFile, path: String) = Jsoup.parse(zip.getInputStream(zip.getEntry(path)).use { it.readBytes().toString(Charsets.UTF_8) })
}
