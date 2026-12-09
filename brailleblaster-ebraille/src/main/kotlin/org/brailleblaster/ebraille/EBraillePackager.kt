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

import nu.xom.Element
import nu.xom.Serializer
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.Zip64Mode
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.brailleblaster.metadata.BookMetadata
import org.brailleblaster.utd.ITranslationEngine
import org.brailleblaster.utd.UTDTranslationEngine
import org.jsoup.nodes.Document
import java.io.OutputStream
import java.nio.channels.FileChannel
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.time.Clock
import java.util.zip.CRC32

private const val OPF_PATH = "package.opf"

object EBraillePackager {
    private val RESOURCE_ITEMS = buildList {
        javaClass.getResource("/org/brailleblaster/ebraille/css/default.css")?.let {
            add(ResourceItem("ebraille/css/default.css", it, "text/css"))
        }
    }

    /**
     * Writes an eBraille file to [outPath] from content documents made by
     * [org.brailleblaster.ebraille.bbx2html.BBX2HTML]. The package metadata comes from [metadata];
     * images are found with [images].
     */
    fun createEbraillePackage(
        outPath: Path,
        docs: List<Document>,
        metadata: BookMetadata,
        translationEngine: ITranslationEngine = UTDTranslationEngine(),
        images: ImageLocator = ImageLocator.NONE,
        clock: Clock = Clock.systemUTC(),
    ) {
        val tables = translationEngine.brailleSettings?.mainTranslationTable
        val title = metadata.title ?: BookMetadata.UNTITLED
        val language = EBrailleOpfMetadata.languages(metadata, tables).firstOrNull()
        val docItems = docs.mapIndexed { i, doc -> XHtmlItem("ebraille/document${i}.html", doc) }
        val imageStore = EBrailleImages(images) { translateToBraille(it, translationEngine) }
        docItems.forEach { imageStore.process(it) }
        // eBraille 1.0 §8.2: the primary entry page should not be in the spine
        val navDoc = XHtmlItem("index.html", NavigationHtml.createNavigationHtml(docItems, title = title, translationEngine = translationEngine, language = language), includeInSpine = false, properties = "nav")
        val packageItems = docItems + RESOURCE_ITEMS + imageStore.items + navDoc
        val values = ExportValues(brailleCellTypeOf(docs), imageStore.tactileGraphics, clock)
        packageDocument(outPath, packageItems, EBrailleOpfMetadata.write(metadata, tables, values))
    }

    private fun packageDocument(outPath: Path, packageItems: List<PackageItem>, metadata: Element) {
        ZipArchiveOutputStream(FileChannel.open(outPath, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)).use { zos ->
            // eBraille files are small; Zip64 fields would only add extras readers may reject
            zos.setUseZip64(Zip64Mode.Never)
            zos.writeMimetype()
            zos.writeItems(packageItems)
            zos.writeOpf(packageItems, metadata)
            zos.writeContainer()
            zos.closeArchiveEntry()
        }
    }
}

private const val BRAILLE_PATTERNS = 0x2800
private const val DOTS_7_8 = 0xC0

/**
 * `a11y:brailleCellType` from the braille in [docs]: "6" when no cell uses dots 7 or 8, "8" when
 * every cell does, otherwise both, the more used first.
 */
internal fun brailleCellTypeOf(docs: List<Document>): String {
    val cells = docs.flatMap { doc -> doc.text().filter { it.code in BRAILLE_PATTERNS..BRAILLE_PATTERNS + 0xFF }.toList() }
    val eightDot = cells.count { (it.code - BRAILLE_PATTERNS) and DOTS_7_8 != 0 }
    val sixDot = cells.size - eightDot
    return when {
        eightDot == 0 -> "6"
        sixDot == 0 -> "8"
        eightDot > sixDot -> "8, 6"
        else -> "6, 8"
    }
}

private const val MIMETYPE_DATA = "application/epub+zip"

private fun createXomSerializer(output: OutputStream, encoding: String = "UTF-8", indent: Int = 4): Serializer = Serializer(output, encoding).apply { this.indent = indent }

/**
 * The first entry, stored uncompressed and with no extra fields (OCF). Its size and CRC are set
 * first, so the zip library adds no Zip64 field.
 */
private fun ZipArchiveOutputStream.writeMimetype() {
    val data = MIMETYPE_DATA.toByteArray(Charsets.US_ASCII)
    putArchiveEntry(ZipArchiveEntry("mimetype").apply {
        method = ZipArchiveEntry.STORED
        size = data.size.toLong()
        crc = CRC32().apply { update(data) }.value
    })
    write(data)
}

private fun ZipArchiveOutputStream.writeItems(items: List<PackageItem>) {
    for (item in items) {
        putArchiveEntry(ZipArchiveEntry(item.path))
        item.write(this)
    }
}

private fun ZipArchiveOutputStream.writeOpf(docItems: List<PackageItem>, metadata: Element) {
    putArchiveEntry(ZipArchiveEntry(OPF_PATH))
    createXomSerializer(this).write(createOpf(docItems, metadata))
}

private fun ZipArchiveOutputStream.writeContainer(opfPath: String = OPF_PATH) {
    putArchiveEntry(ZipArchiveEntry("META-INF/container.xml"))
    createXomSerializer(this).write(createContainerXml(opfPath))
}