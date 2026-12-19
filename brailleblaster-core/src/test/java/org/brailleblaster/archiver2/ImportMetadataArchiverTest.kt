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

import org.brailleblaster.metadata.MetadataField
import org.brailleblaster.metadata.Provenance
import org.testng.Assert.assertEquals
import org.testng.Assert.assertNotNull
import org.testng.annotations.Test
import java.net.URI
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path

/** Importing a book fills the BBZ's metadata from the source. */
class ImportMetadataArchiverTest {
    private val nimasDir: Path = Path.of(javaClass.getResource("/nimasbaseline")!!.toURI())

    /** Builds a zip from (name in zip, file on disk) pairs. */
    private fun zip(suffix: String, entries: List<Pair<String, Path>>): Path {
        val file = Files.createTempFile("import-", suffix).also { Files.delete(it) }
        FileSystems.newFileSystem(URI.create("jar:" + file.toUri()), mapOf("create" to "true")).use { fs ->
            entries.forEach { (name, source) ->
                val target = fs.getPath(name)
                target.parent?.let { Files.createDirectories(it) }
                Files.copy(source, target)
            }
        }
        return file
    }

    @Test
    fun nimasXmlFillsMetadataFromItsHead() {
        ArchiverFactory.load(nimasDir.resolve("NIMASXMLGtDepJan2009_valid3.xml")).use { archiver ->
            val meta = (archiver as BBZArchiver).metadata
            assertEquals(meta.title, "Valentin Haüy - the father of the education for the blind")
            assertEquals(meta.source.publisher, "TPB")
            assertEquals(meta.provenanceOf(MetadataField.TITLES), Provenance.IMPORTED)
        }
    }

    @Test
    fun nimasZipPrefersItsOpf() {
        val file = zip(".zip", listOf(
            "Ch24GtDep.opf" to nimasDir.resolve("Ch24GtDep.opf"),
            "NIMASXMLGtDepJan2009.xml" to nimasDir.resolve("NIMASXMLGtDepJan2009_valid3.xml"),
        ))
        try {
            ArchiverFactory.load(file).use { archiver ->
                val meta = (archiver as BBZArchiver).metadata
                assertEquals(meta.title, "Chapter 24: The Great Depression")
                assertEquals(meta.subjects, listOf("Social Studies"))
                assertEquals(meta.source.publisher, "TPB", "the OPF says N/A, so the head's publisher stays")
            }
        } finally {
            Files.deleteIfExists(file)
        }
    }

    @Test
    fun epubMetadataIsReadFromItsPackage() {
        val file = zip(".epub", listOf(
            "OEBPS/content.opf" to Path.of(javaClass.getResource("/epubbaseline/multi-title-metadata.opf")!!.toURI()),
        ))
        try {
            val meta = PandocArchiverLoader.epubMetadata(file)
            assertNotNull(meta)
            assertEquals(meta!!.title, "Moby-Dick")
            assertEquals(meta.creators.map { it.name }, listOf("Herman Melville"))
        } finally {
            Files.deleteIfExists(file)
        }
    }
}
