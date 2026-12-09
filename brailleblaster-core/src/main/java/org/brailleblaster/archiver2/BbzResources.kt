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
import org.brailleblaster.utd.internal.xml.FastXPath
import org.brailleblaster.utils.xml.UTD_NS
import org.slf4j.LoggerFactory
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.nio.file.FileSystem
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.security.MessageDigest

/**
 * What [BbzResources.copyImagesIn] did. [missing] lists sources that could not be found anywhere;
 * [stored] lists the zip paths (`/images/a.png`) of the files it copied in.
 */
data class ImageCopyReport(
    val copied: List<String>,
    val rewritten: Map<String, String>,
    val missing: List<String>,
    val stored: List<String> = emptyList(),
)

/**
 * Keeps the images a BBX refers to inside its BBZ.
 *
 * - A relative source without `..` (`images/U04/p2.jpg`) is copied to the same path next to the BBX
 *   in the zip, so the BBX does not change and older releases still find the image.
 * - Any other source (an absolute path, a `file:` URL, a path with `..`) is copied under
 *   [IMAGES_DIR] and the image's source is rewritten to the new relative path.
 * - Web and `data:` URLs are left alone.
 *
 * Both image elements (`bb:source`) and image placeholders (`utd:src`, which the placeholder dialog
 * fills with an absolute path) are handled.
 */
object BbzResources {
    private val log = LoggerFactory.getLogger(BbzResources::class.java)

    const val IMAGES_DIR = "/images"

    /** Every image element in [doc] that has a source. */
    fun imageElements(doc: Document): List<Element> = FastXPath.descendant(doc).filterIsInstance<Element>()
        .filter { (BBX.SPAN.IMAGE.isA(it) || BBX.CONTAINER.IMAGE.isA(it)) && sourceOf(it) != null }
        .toList()

    fun sourceOf(element: Element): String? = BBX.SPAN.IMAGE.ATTRIB_SOURCE.getAttribute(element)?.value?.takeIf { it.isNotBlank() }

    /** Image placeholders, which keep their image path in `utd:src`. */
    fun placeholderElements(doc: Document): List<Element> = FastXPath.descendant(doc).filterIsInstance<Element>()
        .filter { BBX.BLOCK.IMAGE_PLACEHOLDER.isA(it) && placeholderSourceOf(it) != null }
        .toList()

    /**
     * A file on disk for [source] that another program can open: the file itself when it is an
     * existing absolute path, otherwise a temporary copy of the image stored in the BBZ.
     */
    fun fileForViewing(archiver: Archiver2, source: String): Path? {
        runCatching { Paths.get(source) }.getOrNull()
            ?.takeIf { it.isAbsolute && Files.isRegularFile(it) }
            ?.let { return it }
        val stored = runCatching { archiver.resolveSibling(Paths.get(source)) }.getOrNull()
            ?.takeIf { Files.isRegularFile(it) } ?: return null
        if (stored.fileSystem == java.nio.file.FileSystems.getDefault()) return stored
        val ext = stored.fileName.toString().substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        return Files.createTempFile("bb-image-", ext).also {
            it.toFile().deleteOnExit()
            Files.copy(stored, it, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }
    }

    fun placeholderSourceOf(element: Element): String? = element.getAttributeValue("src", UTD_NS)?.takeIf { it.isNotBlank() }

    /** One attribute that names an image file. */
    private class ImageRef(val source: String, val rewrite: (String) -> Unit)

    private fun references(doc: Document): List<ImageRef> =
        imageElements(doc).map { e -> ImageRef(sourceOf(e)!!) { BBX.SPAN.IMAGE.ATTRIB_SOURCE.set(e, it) } } +
            placeholderElements(doc).map { e -> ImageRef(placeholderSourceOf(e)!!) { e.getAttribute("src", UTD_NS).value = it } }

    /**
     * Copies into [zipFS] every image of [doc] that is not already there. Relative sources are
     * looked up in [searchDirs], in order; the directories may be on any file system.
     */
    fun copyImagesIn(doc: Document, zipFS: FileSystem, bbxPath: Path, searchDirs: List<Path>): ImageCopyReport {
        val bbxDir = bbxPath.toAbsolutePath().parent ?: zipFS.getPath("/")
        val copied = mutableListOf<String>()
        val rewritten = mutableMapOf<String, String>()
        val missing = mutableListOf<String>()
        val stored = mutableListOf<String>()
        // Images already under IMAGES_DIR, by content, filled the first time an image goes there
        val byHash by lazy { existingImagesByHash(zipFS) }

        references(doc).groupBy { it.source }.forEach { (source, refs) ->
            if (isRemote(source)) return@forEach
            val inPlace = inPlaceTarget(source, bbxDir)
            if (inPlace != null && Files.exists(inPlace)) return@forEach

            val file = locate(source, searchDirs)
            if (file == null) {
                missing += source
                return@forEach
            }
            val target = inPlace ?: imagesTarget(file, zipFS, byHash)
            if (!Files.exists(target)) {
                target.parent?.let { Files.createDirectories(it) }
                Files.copy(file, target)
                copied += source
                stored += target.toAbsolutePath().normalize().toString()
            }
            if (inPlace == null) {
                byHash.putIfAbsent(sha256(target), target)
                val href = bbxDir.relativize(target).joinToString("/")
                refs.forEach { it.rewrite(href) }
                rewritten[source] = href
            }
        }
        if (missing.isNotEmpty()) log.warn("Images not found, not stored in the BBZ: {}", missing)
        return ImageCopyReport(copied, rewritten, missing, stored)
    }

    /** Zip paths (`/images/a.png`) of every image [doc] refers to inside the zip. */
    fun referencedZipPaths(doc: Document, bbxPath: Path): Set<String> {
        val bbxDir = bbxPath.toAbsolutePath().parent ?: bbxPath.fileSystem.getPath("/")
        return references(doc).mapNotNull { zipPathOf(it.source, bbxDir) }.toSet()
    }

    /**
     * Removes from [zipFS] the files of [storedByBB] that [doc] no longer refers to. Only files that
     * BrailleBlaster copied in are candidates, so images that came with a NIMAS zip are never removed.
     * Each removed file is moved into [keepDir], at its path relative to the BBX, so an undo that
     * brings the reference back finds it again on the next save. Returns the removed zip paths.
     */
    fun removeUnreferenced(doc: Document, zipFS: FileSystem, bbxPath: Path, storedByBB: Set<String>, keepDir: Path): List<String> {
        val referenced = referencedZipPaths(doc, bbxPath)
        val bbxDir = bbxPath.toAbsolutePath().parent ?: zipFS.getPath("/")
        return (storedByBB - referenced)
            .map { zipFS.getPath(it) }
            .filter { Files.isRegularFile(it) }
            .onEach { file ->
                val kept = bbxDir.relativize(file).fold(keepDir) { dir, part -> dir.resolve(part.toString()) }
                runCatching {
                    kept.parent?.let { Files.createDirectories(it) }
                    Files.copy(file, kept, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                }.onFailure { log.warn("Could not keep a copy of {} before removing it", file, it) }
                Files.delete(file)
                deleteEmptyParents(file.parent)
            }
            .map { it.toString() }
            .also { if (it.isNotEmpty()) log.info("Removed images the book no longer uses: {}", it) }
    }

    private tailrec fun deleteEmptyParents(dir: Path?) {
        if (dir == null || dir.parent == null) return
        val empty = Files.list(dir).use { it.findFirst().isEmpty }
        if (!empty) return
        Files.delete(dir)
        deleteEmptyParents(dir.parent)
    }

    /** Where a relative [source] lives in the zip, or null when it is remote, absolute or outside the zip. */
    private fun zipPathOf(source: String, bbxDir: Path): String? {
        if (isRemote(source) || source.startsWith("/") || source.startsWith("\\") || source.contains(':')) return null
        val resolved = source.split('/', '\\').filter { it.isNotEmpty() && it != "." }
            .fold(bbxDir) { dir, part -> dir.resolve(part) }.normalize()
        return resolved.toString().takeUnless { it.startsWith("/..") || it == ".." }
    }

    private fun isRemote(source: String) =
        Regex("^(https?|ftp|data):", RegexOption.IGNORE_CASE).containsMatchIn(source)

    /** Where a safe relative source lives in the zip, or null when it must go under [IMAGES_DIR]. */
    private fun inPlaceTarget(source: String, bbxDir: Path): Path? {
        if (source.startsWith("/") || source.startsWith("\\") || source.contains(':')) return null
        val parts = source.split('/', '\\')
        if (parts.any { it == ".." }) return null
        return parts.filter { it.isNotEmpty() && it != "." }.fold(bbxDir) { dir, part -> dir.resolve(part) }
    }

    private fun locate(source: String, searchDirs: List<Path>): Path? {
        val decoded = runCatching { URLDecoder.decode(source, StandardCharsets.UTF_8) }.getOrDefault(source)
        val absolute = listOf(source, decoded).firstNotNullOfOrNull { candidate ->
            runCatching {
                if (candidate.startsWith("file:", ignoreCase = true)) Paths.get(URI(candidate))
                else Paths.get(candidate).takeIf { it.isAbsolute }
            }.getOrNull()
        }
        if (absolute != null) return absolute.takeIf { Files.isRegularFile(it) }
        return searchDirs.asSequence()
            .flatMap { dir -> listOf(source, decoded).asSequence().map { runCatching { dir.resolve(it) }.getOrNull() } }
            .filterNotNull()
            .firstOrNull { Files.isRegularFile(it) }
    }

    /** A free path under [IMAGES_DIR] for [file], or the existing copy of the same image. */
    private fun imagesTarget(file: Path, zipFS: FileSystem, byHash: Map<String, Path>): Path {
        byHash[sha256(file)]?.let { return it }
        val dir = zipFS.getPath(IMAGES_DIR)
        val name = file.fileName.toString().replace(Regex("[^A-Za-z0-9._-]"), "_")
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        return generateSequence(1) { it + 1 }
            .map { n -> dir.resolve(if (n == 1) name else "$base-$n$ext") }
            .first { !Files.exists(it) }
    }

    private fun existingImagesByHash(zipFS: FileSystem): MutableMap<String, Path> {
        val dir = zipFS.getPath(IMAGES_DIR)
        if (!Files.isDirectory(dir)) return mutableMapOf()
        return Files.list(dir).use { files -> files.filter { Files.isRegularFile(it) }.toList() }
            .associateByTo(mutableMapOf()) { sha256(it) }
    }

    private fun sha256(file: Path): String =
        MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)).joinToString("") { "%02x".format(it) }
}
