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

import org.brailleblaster.bbx.BBX
import org.brailleblaster.bbx.fixers2.ImportFixerCommon
import org.brailleblaster.metadata.BookMetadata
import org.brailleblaster.metadata.Creator
import org.brailleblaster.metadata.MetadataField
import org.brailleblaster.metadata.Provenance
import org.brailleblaster.metadata.Title
import org.testng.Assert.assertEquals
import org.testng.Assert.assertFalse
import org.testng.Assert.assertNotNull
import org.testng.Assert.assertTrue
import org.testng.annotations.Test
import java.net.URI
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path

/** The package file is written on save and read back on open. */
class BbzPackageArchiverTest {
    private val engine = ImportFixerCommon.UTD_ENGINE

    private fun tempBbz(prefix: String): Path = Files.createTempFile(prefix, ".bbz").also { Files.delete(it) }

    private fun <T> withTemp(prefix: String, block: (Path) -> T): T {
        val file = tempBbz(prefix)
        try {
            return block(file)
        } finally {
            if (Files.exists(file) && ZipHandles.has(file)) ZipHandles.close(file)
            Files.deleteIfExists(file)
        }
    }

    private fun load(file: Path): BBZArchiver = ArchiverFactory.load(file) as BBZArchiver

    /** Reads the package straight from the zip, without BrailleBlaster's handle cache. */
    private fun packageIn(file: Path): BbzPackage? =
        FileSystems.newFileSystem(URI.create("jar:" + file.toUri()), emptyMap<String, Any>()).use { BbzPackageIO.read(it) }

    @Test
    fun newBbzSavesAndReopensMetadata() = withTemp("pkg-new-") { file ->
        val metadata = BookMetadata.create(listOf("en")).copy(titles = listOf(Title("A Book")), creators = listOf(Creator("Ann Author")))
            .withProvenance(MetadataField.TITLES, Provenance.USER)
        BBZArchiver.createNewBBZ(file, BBX.newDocument()).use { archiver ->
            archiver.metadata = metadata
            archiver.save(file, archiver.bbxDocument, engine, emptySet())
        }
        val pkg = packageIn(file)
        assertNotNull(pkg)
        // The default language follows the translation table
        val saved = metadata.copy(languages = listOf("en-Brai"))
        assertEquals(pkg!!.metadata, saved)
        assertEquals(pkg.manifest.map { it.href to it.properties }, listOf("document.bbx" to "bbx"))
        load(file).use { assertEquals(it.metadata, saved) }
    }

    @Test
    fun aLanguageTheUserChoseIsKept() = withTemp("pkg-lang-") { file ->
        val metadata = BookMetadata.create().copy(languages = listOf("fr-Brai"))
            .withProvenance(MetadataField.LANGUAGES, Provenance.USER)
        BBZArchiver.createNewBBZ(file, BBX.newDocument()).use { archiver ->
            archiver.metadata = metadata
            archiver.save(file, archiver.bbxDocument, engine, emptySet())
        }
        assertEquals(packageIn(file)!!.metadata.languages, listOf("fr-Brai"))
    }

    @Test
    fun aBookWithoutMetadataGetsDefaultsThatFollowTheFileName() = withTemp("pkg-defaults-") { file ->
        withTemp("pkg-renamed-") { dest ->
            val source = Files.createTempFile("Chapter 5-", ".txt")
            try {
                Files.writeString(source, "Some text.")
                BBZArchiver.createImportedBBZ(source, file, BBX.newDocument()).use { archiver ->
                    assertEquals(archiver.metadata.title, source.fileName.toString().removeSuffix(".txt"))
                    assertEquals(archiver.metadata.creators.map { it.name }, listOf("Unknown"))
                    archiver.saveAs(dest, archiver.bbxDocument, engine, emptySet())
                }
                val saved = packageIn(dest)!!.metadata
                assertEquals(saved.title, dest.fileName.toString().removeSuffix(".bbz"), "Save As renames a default title")
                assertTrue(saved.validate().none { it.severity == org.brailleblaster.metadata.Severity.ERROR })
            } finally {
                Files.deleteIfExists(source)
            }
        }
    }

    @Test
    fun unreadablePackageOpensWithDefaultsAndIsKeptOnSave() = withTemp("pkg-broken-") { file ->
        BBZArchiver.createNewBBZ(file, BBX.newDocument()).use { it.save(file, it.bbxDocument, engine, emptySet()) }
        val broken = "<package>not closed"
        FileSystems.newFileSystem(URI.create("jar:" + file.toUri()), emptyMap<String, Any>()).use {
            Files.writeString(it.getPath("/bbz-package.opf"), broken)
        }
        load(file).use { archiver ->
            assertNotNull(archiver.packageProblem, "the book still opens, with the problem noted")
            assertTrue(archiver.metadata.validate().none { it.severity == org.brailleblaster.metadata.Severity.ERROR })
            archiver.save(file, archiver.bbxDocument, engine, emptySet())
            assertEquals(archiver.packageProblem, null)
        }
        FileSystems.newFileSystem(URI.create("jar:" + file.toUri()), emptyMap<String, Any>()).use { zip ->
            assertEquals(Files.readString(zip.getPath("/bbz-package.opf.invalid")), broken, "hand edits can be recovered")
            assertTrue(BbzPackageIO.check(zip) is PackageCheck.Valid)
            assertFalse(BbzPackageIO.read(zip)!!.manifest.any { it.href.endsWith(".invalid") })
        }
    }

    @Test
    fun manifestListsBrfAndPefWhenSaved() = withTemp("pkg-brf-") { file ->
        BBZArchiver.createNewBBZ(file, BBX.newDocument()).use { archiver ->
            archiver.save(file, archiver.bbxDocument, engine,
                setOf(BBZArchiver.BBZSaveOptions.IncludeBRF, BBZArchiver.BBZSaveOptions.IncludePEF))
        }
        assertEquals(packageIn(file)!!.manifest.map { it.href }, listOf("document.bbx", "document.brf", "document.pef"))
    }

    @Test
    fun bbzWithoutPackageKeepsItsIdentifierAcrossSaves() = withTemp("pkg-old-") { file ->
        Files.copy(Path.of(javaClass.getResource("/org/brailleblaster/printView/pasteAfterDirectTranslation.bbz")!!.toURI()), file)
        assertEquals(packageIn(file), null, "fixture was saved before package files existed")

        val identifier = load(file).use { archiver ->
            archiver.save(file, archiver.bbxDocument, engine, emptySet())
            archiver.metadata.identifier
        }
        assertEquals(packageIn(file)!!.metadata.identifier, identifier)
        load(file).use { archiver ->
            assertEquals(archiver.metadata.identifier, identifier)
            archiver.save(file, archiver.bbxDocument, engine, emptySet())
        }
        assertEquals(packageIn(file)!!.metadata.identifier, identifier, "a second save keeps the identifier")
    }

    @Test
    fun imagesTheBookStopsUsingAreRemovedOnSave() = withTemp("pkg-img-") { file ->
        val dir = Files.createTempDirectory("pkg-img-src-")
        try {
            val pics = listOf("a.png", "b.png").map { name -> dir.resolve(name).also { Files.writeString(it, name) } }
            val doc = BBX.newDocument()
            val images = pics.map { pic ->
                BBX.SPAN.IMAGE.create().also {
                    BBX.SPAN.IMAGE.ATTRIB_SOURCE.set(it, pic.toString())
                    doc.rootElement.appendChild(it)
                }
            }
            BBZArchiver.createNewBBZ(file, doc).use { archiver ->
                archiver.save(file, doc, engine, emptySet())
            }
            assertEquals(packageIn(file)!!.manifest.filter { it.properties == "bb-image" }.map { it.href },
                listOf("images/a.png", "images/b.png"))
            // Reopened, the package says which images BrailleBlaster stored
            load(file).use { archiver ->
                val image = BbzResources.imageElements(archiver.bbxDocument).single { BbzResources.sourceOf(it) == "images/b.png" }
                image.detach()
                archiver.save(file, archiver.bbxDocument, engine, emptySet())
            }
            assertEquals(packageIn(file)!!.manifest.map { it.href }, listOf("document.bbx", "images/a.png"))
            assertEquals(images.map { BbzResources.sourceOf(it) }, listOf("images/a.png", "images/b.png"), "sources were rewritten on save")
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun saveAsCarriesMetadataToTheNewFile() = withTemp("pkg-src-") { file ->
        withTemp("pkg-dest-") { dest ->
            val metadata = BookMetadata.create().copy(titles = listOf(Title("Moved")), creators = listOf(Creator("Ann Author")))
                .withProvenance(MetadataField.TITLES, Provenance.USER)
            BBZArchiver.createNewBBZ(file, BBX.newDocument()).use { archiver ->
                archiver.metadata = metadata
                archiver.save(file, archiver.bbxDocument, engine, emptySet())
                archiver.saveAs(dest, archiver.bbxDocument, engine, emptySet())
                assertEquals(archiver.path, dest)
            }
            assertEquals(packageIn(dest)!!.metadata, metadata.copy(languages = listOf("en-Brai")))
            assertFalse(ZipHandles.has(dest))
            assertTrue(Files.exists(dest))
        }
    }
}
