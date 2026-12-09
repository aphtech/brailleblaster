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

object BbzPackageIO {
    /** Named so it cannot be mistaken for, or clash with, an OPF that came with an imported book. */
    const val PACKAGE_FILE = "/bbz-package.opf"
    const val BBX_PROPERTY = "bbx"
    /** Marks an image BrailleBlaster copied in, which it may remove once the book no longer uses it. */
    const val STORED_IMAGE_PROPERTY = "bb-image"
    private const val VERSION_ATTRIBUTE = "bb:packageVersion"

    private val SKIPPED = setOf(PACKAGE_FILE, BBZArchiver.LOCATION_FILE)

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

    /** The package in [zipFS], or null when the BBZ was saved by a release without package files. */
    fun read(zipFS: FileSystem): BbzPackage? = zipFS.getPath(PACKAGE_FILE)
        .takeIf { Files.exists(it) }
        ?.let { fromDocument(XMLHandler().load(it, "")) }

    fun write(zipFS: FileSystem, pkg: BbzPackage) {
        Files.newOutputStream(
            zipFS.getPath(PACKAGE_FILE),
            StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING
        ).use { XMLHandler().save(toDocument(pkg), it) }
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
