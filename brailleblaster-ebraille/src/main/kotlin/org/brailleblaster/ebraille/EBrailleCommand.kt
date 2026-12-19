/*
 * Copyright (C) 2026 American Printing House for the Blind
 * Copyright (C) 2026 Michael Whapples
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

import org.brailleblaster.Main
import org.brailleblaster.cli.BaseBrailleExportCommand
import org.brailleblaster.ebraille.bbx2html.undescribedImages
import org.brailleblaster.metadata.BookMetadata
import org.brailleblaster.metadata.Severity
import org.brailleblaster.spi.Exporter
import picocli.CommandLine
import java.nio.file.Path

private const val CMD_NAME = "ebraille"
private const val DESCRIPTION = "Create an eBraille"

@CommandLine.Command(name = CMD_NAME, description = [DESCRIPTION])
class EBrailleCommand : BaseBrailleExportCommand(), Exporter {
    override val id = CMD_NAME
    override val description = DESCRIPTION

    @CommandLine.Parameters(paramLabel = "<input-file>", index = "0", description = ["The input file"])
    lateinit var inputFile: Path

    @CommandLine.Parameters(paramLabel = "<output-file>", index = "1", description = ["The output file to create"])
    lateinit var outputFile: Path

    @CommandLine.Option(names = ["--producer"], paramLabel = "<name>", description = ["Who made the braille edition (repeat for several); replaces the book's"])
    var producers: List<String> = emptyList()

    @CommandLine.Option(names = ["--braille-system"], paramLabel = "<code>", description = ["eBraille braille code, such as \"UEB grade2\" (repeat for several, most used first); replaces the book's"])
    var brailleSystems: List<String> = emptyList()

    @CommandLine.Option(names = ["--complete-transcription"], paramLabel = "<true|false>", arity = "1", description = ["Whether the book is transcribed in full"])
    var completeTranscription: Boolean? = null

    @CommandLine.Option(names = ["--copyright-date"], paramLabel = "<date>", description = ["Copyright date of the print book: YYYY, YYYY-MM or YYYY-MM-DD"])
    var copyrightDate: String? = null

    /** The book's metadata with the values given on the command line in place of its own. */
    internal fun withOptions(metadata: BookMetadata): BookMetadata {
        val stored = EBrailleMetadata.from(metadata)
        val ebraille = EBrailleMetadata(
            brailleSystems = brailleSystems.ifEmpty { stored.brailleSystems },
            completeTranscription = completeTranscription ?: stored.completeTranscription,
            producers = producers.ifEmpty { stored.producers },
        )
        val dated = copyrightDate?.let { metadata.copy(dateCopyrighted = it.trim()) } ?: metadata
        return ebraille.applyTo(dated)
    }

    override fun call(): Int {
        return Main.start(inputFile, brailleProfile = brailleProfile, headless = true) {
            try {
                val manager = it.currentManager
                if (manager != null && !manager.isDefaultFile) {
                    manager.checkForUpdatedViews()
                    manager.waitForFormatting(true)
                    val engine = manager.document.engine
                    val metadata = withOptions(bookMetadataOf(manager.archiver))
                    val problems = EBrailleOpfMetadata.problems(metadata, engine.brailleSettings?.mainTranslationTable, undescribedImages(manager.doc))
                    if (problems.any { p -> p.severity == Severity.ERROR }) {
                        println("Cannot create the eBraille:")
                        println(problems.describe())
                        println("Give the missing values with --copyright-date, --producer, --complete-transcription and --braille-system, or in BrailleBlaster with Edit > Metadata.")
                        1
                    } else {
                        problems.takeIf { p -> p.isNotEmpty() }?.let { p -> println(p.describe()) }
                        createEbraille(outputFile, listOf(manager.doc), metadata, engine, imageLocatorOf(manager.archiver))
                        manager.isDocumentEdited = false
                        0
                    }
                } else {
                    println("Unable to open file")
                    1
                }
            } catch (e: Throwable) {
                println("Unable to convert file: ${e.message}")
                1
            } finally {
                if (!it.isClosed()) {
                    it.close()
                }
            }
        }
    }
}