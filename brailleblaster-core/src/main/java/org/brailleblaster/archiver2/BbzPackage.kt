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

import nu.xom.Attribute
import nu.xom.Document
import nu.xom.Element
import org.brailleblaster.metadata.BookMetadata
import org.brailleblaster.metadata.MetadataOpf
import org.brailleblaster.utd.internal.xml.XMLHandler
import org.brailleblaster.utils.xml.BB_NS
import org.brailleblaster.utils.xml.OPF_NS
import java.nio.file.FileSystem
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.io.path.extension
import kotlin.io.path.isRegularFile

/** One file in a BBZ. [href] is relative to the root of the zip, without a leading slash. */
data class ManifestItem(val id: String, val href: String, val mediaType: String, val properties: String? = null)

/**
 * The package file of a BBZ: the book's metadata and a list of every file in the zip.
 *
 * It is an OPF 3 package document stored at [BbzPackageIO.PACKAGE_FILE]. `bbx_location` stays the
 * authority for where the BBX is, so older BrailleBlaster releases can still open the file.
 */
data class BbzPackage(val metadata: BookMetadata, val manifest: List<ManifestItem> = emptyList()) {
    companion object {
        /** Version of the BBZ layout written by this release. */
        const val VERSION = 1
    }
}

/** What [BbzPackageIO.check] found in a BBZ. */
sealed interface PackageCheck {
    /** The BBZ was saved by a release without package files. */
    data object Missing : PackageCheck
    data class Valid(val pkg: BbzPackage) : PackageCheck
    /** The file is there but cannot be used; [problem] says why, with the line and column when known. */
    data class Invalid(val problem: String) : PackageCheck
}

object BbzPackageIO {
    /** Named so it cannot be mistaken for, or clash with, an OPF that came with an imported book. */
    const val PACKAGE_FILE = "/bbz-package.opf"
    const val BBX_PROPERTY = "bbx"
    /** Line width of the package file, so it reads well in any text editor. */
    const val LINE_WIDTH = 78
    /** Marks an image BrailleBlaster copied in, which it may remove once the book no longer uses it. */
    const val STORED_IMAGE_PROPERTY = "bb-image"
    private const val VERSION_ATTRIBUTE = "bb:packageVersion"

    /** Where an unreadable package file is kept when the BBZ is saved, so hand edits are not lost. */
    const val INVALID_PACKAGE_FILE = "$PACKAGE_FILE.invalid"

    private val SKIPPED = setOf(PACKAGE_FILE, INVALID_PACKAGE_FILE, BBZArchiver.LOCATION_FILE)

    private val MEDIA_TYPES = mapOf(
        "bbx" to "application/vnd.brailleblaster.bbx+xml",
        "xml" to "application/xml",
        "opf" to "application/oebps-package+xml",
        "html" to "text/html",
        "xhtml" to "application/xhtml+xml",
        "css" to "text/css",
        "png" to "image/png",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "gif" to "image/gif",
        "svg" to "image/svg+xml",
        "webp" to "image/webp",
        "tif" to "image/tiff",
        "tiff" to "image/tiff",
        "bmp" to "image/bmp",
        "brf" to "application/x-brf",
        "pef" to "application/x-pef+xml",
    )

    fun mediaTypeOf(path: Path): String = MEDIA_TYPES[path.extension.lowercase()] ?: "application/octet-stream"

    fun toDocument(pkg: BbzPackage): Document {
        val root = Element("package", OPF_NS).apply {
            addAttribute(Attribute("version", "3.0"))
            addAttribute(Attribute("unique-identifier", MetadataOpf.UNIQUE_IDENTIFIER_ID))
            addAttribute(Attribute("prefix", MetadataOpf.PREFIXES))
            addAttribute(Attribute(VERSION_ATTRIBUTE, BB_NS, BbzPackage.VERSION.toString()))
            appendChild(MetadataOpf.write(pkg.metadata))
            appendChild(Element("manifest", OPF_NS).apply {
                pkg.manifest.forEach { item ->
                    appendChild(Element("item", OPF_NS).apply {
                        addAttribute(Attribute("id", item.id))
                        addAttribute(Attribute("href", item.href))
                        addAttribute(Attribute("media-type", item.mediaType))
                        item.properties?.let { addAttribute(Attribute("properties", it)) }
                    })
                }
            })
        }
        return Document(root)
    }

    fun fromDocument(doc: Document): BbzPackage {
        val root = doc.rootElement
        val metadata = root.getFirstChildElement("metadata", OPF_NS)?.let { MetadataOpf.read(it) } ?: BookMetadata.create()
        val manifest = root.getFirstChildElement("manifest", OPF_NS)?.getChildElements("item", OPF_NS)
            ?.map { ManifestItem(it.getAttributeValue("id"), it.getAttributeValue("href"), it.getAttributeValue("media-type"), it.getAttributeValue("properties")) }
            .orEmpty()
        return BbzPackage(metadata, manifest)
    }

    /** The package in [zipFS], or null when there is none or it cannot be read (see [check]). */
    fun read(zipFS: FileSystem): BbzPackage? = (check(zipFS) as? PackageCheck.Valid)?.pkg

    /**
     * Reads and checks the package file in [zipFS]. The file may have been edited by hand, so it
     * must be well-formed XML with an OPF `<package>` root and a `<metadata>` element.
     */
    fun check(zipFS: FileSystem): PackageCheck {
        val file = zipFS.getPath(PACKAGE_FILE)
        if (!Files.exists(file)) return PackageCheck.Missing
        return try {
            check(Files.readAllBytes(file))
        } catch (e: java.io.IOException) {
            PackageCheck.Invalid("The file could not be read: ${e.message}")
        }
    }

    /** Checks the bytes of a package file; see [check]. */
    fun check(bytes: ByteArray): PackageCheck {
        val doc = try {
            // From the bytes, so the parser honours the encoding an outside editor declared
            nu.xom.Builder().build(bytes.inputStream())
        } catch (e: Exception) {
            return PackageCheck.Invalid(describe(e))
        }
        val root = doc.rootElement
        if (root.localName != "package" || root.namespaceURI != OPF_NS) {
            return PackageCheck.Invalid("The root element is <${root.qualifiedName}>, not an OPF <package> in the namespace $OPF_NS.")
        }
        if (root.getFirstChildElement("metadata", OPF_NS) == null) {
            return PackageCheck.Invalid("The <package> element has no <metadata> element.")
        }
        return try {
            PackageCheck.Valid(fromDocument(doc))
        } catch (e: Exception) {
            PackageCheck.Invalid("The metadata could not be read: ${e.message}")
        }
    }

    /** The parser's message, with its line and column, from the exception XMLHandler wraps it in. */
    private fun describe(e: Exception): String {
        val parsing = generateSequence<Throwable>(e) { it.cause }.filterIsInstance<nu.xom.ParsingException>().firstOrNull()
        return when {
            parsing == null -> "It is not well-formed XML: ${e.message}"
            parsing.lineNumber > 0 ->
                "It is not well-formed XML (line ${parsing.lineNumber}, column ${parsing.columnNumber}): ${parsing.message?.substringBefore(" at line ")}"
            else -> "It is not well-formed XML: ${parsing.message}"
        }
    }

    /**
     * Writes [pkg] as an indented OPF file wrapped at [LINE_WIDTH] characters, so it is easy to read
     * and edit by hand. The output is checked before it replaces the file in the zip.
     */
    fun write(zipFS: FileSystem, pkg: BbzPackage) {
        val bytes = java.io.ByteArrayOutputStream().also { out ->
            nu.xom.Serializer(out, "UTF-8").apply {
                indent = 2
                // XOM wraps at white space, so long values span lines; MetadataOpf collapses it on read
                maxLength = LINE_WIDTH
                lineSeparator = "\n"
            }.write(toDocument(pkg))
        }.toByteArray()
        val written = check(bytes)
        kotlin.check(written is PackageCheck.Valid) { "BrailleBlaster made a package file it cannot read: ${(written as PackageCheck.Invalid).problem}" }
        Files.write(
            zipFS.getPath(PACKAGE_FILE), bytes,
            StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING
        )
    }

    /** Zip paths (`/images/a.png`) of the files [pkg] marks as copied in by BrailleBlaster. */
    fun storedImages(pkg: BbzPackage?): Set<String> = pkg?.manifest.orEmpty()
        .filter { it.properties?.split(' ')?.contains(STORED_IMAGE_PROPERTY) == true }
        .map { "/" + it.href }
        .toSet()

    /**
     * Lists every file in [zipFS] except the package file and `bbx_location`, marking the BBX and
     * the images in [storedImages] (zip paths of files BrailleBlaster copied in).
     */
    fun scanManifest(zipFS: FileSystem, bbxPath: Path, storedImages: Set<String> = emptySet()): List<ManifestItem> {
        val bbx = bbxPath.toAbsolutePath().normalize().toString()
        return Files.walk(zipFS.getPath("/")).use { paths ->
            paths.filter { it.isRegularFile() }
                .map { it.toAbsolutePath().normalize() }
                .filter { it.toString() !in SKIPPED && OPFUtils.pathNotHiddenOrInHiddenDirectory(it) }
                .sorted()
                .toList()
        }.mapIndexed { i, path ->
            ManifestItem(
                id = "item-${i + 1}",
                href = path.toString().removePrefix("/"),
                mediaType = mediaTypeOf(path),
                properties = when (path.toString()) {
                    bbx -> BBX_PROPERTY
                    in storedImages -> STORED_IMAGE_PROPERTY
                    else -> null
                },
            )
        }
    }
}
