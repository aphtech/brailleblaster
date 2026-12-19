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

import org.brailleblaster.archiver2.BbzPackageIO
import org.brailleblaster.ebraille.bbx2html.IMAGE_ALT_ATTRIBUTE
import org.brailleblaster.ebraille.bbx2html.IMAGE_DESCRIBED_ATTRIBUTE
import org.brailleblaster.ebraille.bbx2html.IMAGE_SOURCE_ATTRIBUTE
import org.slf4j.LoggerFactory
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

/** Finds the file for an image source as the BBX gives it, or null when there is none. */
fun interface ImageLocator {
    fun locate(source: String): Path?

    companion object {
        val NONE = ImageLocator { null }
    }
}

/** A file copied into the package as it is. */
data class FileItem(
    override val path: String,
    override val mediaType: String,
    val file: Path,
    override val includeInSpine: Boolean = false,
    override val properties: String? = null,
) : PackageItem {
    override fun write(output: OutputStream) {
        Files.copy(file, output)
    }
}

/**
 * Turns the `img` elements [org.brailleblaster.ebraille.bbx2html.BBX2HTML] writes into image files
 * in the package: each image is stored once under [IMAGES_DIR], its `src` points at it, and its
 * alt text is set. An image that cannot be found, or whose format eBraille does not allow, is
 * left out and logged; the export goes on.
 */
internal class EBrailleImages(private val locator: ImageLocator, private val brailleOf: (String) -> String) {
    private val byHash = mutableMapOf<String, FileItem>()
    private val bySource = mutableMapOf<String, FileItem?>()
    private val usedPaths = mutableSetOf<String>()
    /** Every image reference, once per `img`, for counting formats. */
    private val references = mutableListOf<FileItem>()

    val items: List<FileItem> get() = byHash.values.toList()

    /** Formats of the stored images, most used first, as `a11y:tactileGraphics` lists them. */
    val tactileGraphics: String
        get() = references.mapNotNull { TACTILE_FORMATS[it.mediaType] }
            .groupingBy { it }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .joinToString(", ") { it.key }
            .ifEmpty { "none" }

    fun process(doc: XHtmlItem) {
        val docDir = doc.path.substringBeforeLast('/', "")
        doc.document.select("img[$IMAGE_SOURCE_ATTRIBUTE]").forEach { img ->
            val source = img.attr(IMAGE_SOURCE_ATTRIBUTE)
            val item = bySource.getOrPut(source) { store(source) }
            if (item == null) {
                img.remove()
                return@forEach
            }
            references += item
            img.attr("src", relativeHref(docDir, item.path))
            img.attr("alt", when {
                img.hasAttr(IMAGE_ALT_ATTRIBUTE) -> brailleOf(img.attr(IMAGE_ALT_ATTRIBUTE))
                img.hasAttr(IMAGE_DESCRIBED_ATTRIBUTE) -> ""
                else -> brailleOf("image")
            })
            listOf(IMAGE_SOURCE_ATTRIBUTE, IMAGE_ALT_ATTRIBUTE, IMAGE_DESCRIBED_ATTRIBUTE).forEach { img.removeAttr(it) }
        }
    }

    private fun store(source: String): FileItem? {
        if (REMOTE.containsMatchIn(source)) {
            log.warn("Image {} is not a file in the book; eBraille does not allow remote images, so it is left out", source)
            return null
        }
        val file = runCatching { locator.locate(source) }.getOrNull()?.takeIf { Files.isRegularFile(it) }
        if (file == null) {
            log.warn("Image {} was not found, so it is left out of the eBraille", source)
            return null
        }
        val mediaType = BbzPackageIO.mediaTypeOf(file)
        if (mediaType !in ALLOWED_TYPES) {
            log.warn("Image {} is {}, which eBraille does not allow, so it is left out", source, mediaType)
            return null
        }
        return byHash.getOrPut(sha256(file)) { FileItem(freePath(file), mediaType, file) }
    }

    private fun freePath(file: Path): String {
        val name = file.fileName.toString().replace(Regex("[^A-Za-z0-9._-]"), "_")
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        return generateSequence(1) { it + 1 }
            .map { n -> "$IMAGES_DIR/" + if (n == 1) name else "$base-$n$ext" }
            .first { usedPaths.add(it.lowercase()) }
    }

    companion object {
        private val log = LoggerFactory.getLogger(EBrailleImages::class.java)

        const val IMAGES_DIR = "ebraille/images"

        private val REMOTE = Regex("^(https?|ftp|data):", RegexOption.IGNORE_CASE)

        /** Image types of the EPUB 3 core media types, which eBraille uses. */
        private val ALLOWED_TYPES = setOf("image/jpeg", "image/png", "image/svg+xml", "image/gif", "image/webp")

        /** The formats `a11y:tactileGraphics` can name. */
        private val TACTILE_FORMATS = mapOf("image/jpeg" to "JPG", "image/png" to "PNG", "image/svg+xml" to "SVG", "application/pdf" to "PDF")

        /** [target] (a package path) relative to the folder [fromDir] (a package path, "" for the root). */
        fun relativeHref(fromDir: String, target: String): String {
            val from = fromDir.split('/').filter { it.isNotEmpty() }
            val to = target.split('/').filter { it.isNotEmpty() }
            val common = from.zip(to).takeWhile { (a, b) -> a == b }.size
            return (List(from.size - common) { ".." } + to.drop(common)).joinToString("/")
        }

        private fun sha256(file: Path): String =
            MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)).joinToString("") { "%02x".format(it) }
    }
}
