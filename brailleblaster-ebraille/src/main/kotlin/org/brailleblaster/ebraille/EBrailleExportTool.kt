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

import nu.xom.Document
import org.brailleblaster.archiver2.Archiver2
import org.brailleblaster.archiver2.BBZArchiver
import org.brailleblaster.ebraille.bbx2html.BBX2HTML
import org.brailleblaster.metadata.BookMetadata
import org.brailleblaster.metadata.MetadataProblem
import org.brailleblaster.metadata.Severity
import org.brailleblaster.metadata.ui.MetadataTool
import org.brailleblaster.perspectives.mvc.menu.BBSelectionData
import org.brailleblaster.perspectives.mvc.menu.TopMenu
import org.brailleblaster.tools.ExportMenuTool
import org.brailleblaster.tools.MenuTool
import org.brailleblaster.tools.SubMenuModule
import org.brailleblaster.utd.ITranslationEngine
import org.brailleblaster.wordprocessor.BBFileDialog
import org.eclipse.swt.SWT
import org.eclipse.swt.widgets.MessageBox
import org.slf4j.LoggerFactory
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.Path
import kotlin.io.path.nameWithoutExtension

internal fun createEbraille(
    outputPath: Path,
    docs: List<Document>,
    metadata: BookMetadata,
    engine: ITranslationEngine,
    images: ImageLocator = ImageLocator.NONE,
) {
    val language = EBrailleOpfMetadata.languages(metadata, engine.brailleSettings?.mainTranslationTable).firstOrNull()
    val html = docs.map { BBX2HTML.convertBbxToHtml(it, title = metadata.title, language = language) }
    EBraillePackager.createEbraillePackage(outputPath, html, metadata, engine, images)
}

/** The book's metadata: what its BBZ keeps, or defaults for a file that is not a BBZ. */
internal fun bookMetadataOf(archiver: Archiver2): BookMetadata =
    (archiver as? BBZArchiver)?.metadata ?: BookMetadata.create().withDefaults(archiver.path.nameWithoutExtension)

/** Finds an image source as an absolute file, or next to the book's BBX (inside its BBZ). */
internal fun imageLocatorOf(archiver: Archiver2) = ImageLocator { source ->
    listOf(source, URLDecoder.decode(source, StandardCharsets.UTF_8)).distinct().firstNotNullOfOrNull { candidate ->
        runCatching {
            val path = Paths.get(candidate)
            if (path.isAbsolute) path else archiver.resolveSibling(path)
        }.getOrNull()?.takeIf { Files.isRegularFile(it) }
    }
}

/** Errors first, one per line. */
internal fun List<MetadataProblem>.describe(): String =
    sortedBy { it.severity }.joinToString("\n") { (if (it.severity == Severity.WARNING) "Warning: " else "") + it.message }

object EBrailleExportTool : MenuTool {
    private val log = LoggerFactory.getLogger(EBrailleExportTool::class.java)
    override val topMenu = TopMenu.FILE
    override val title = "Export to eBraille"

    override fun onRun(bbData: BBSelectionData) {
        val manager = bbData.manager
        val shell = bbData.wpManager.shell
        val archiver = manager.archiver
        val engine = manager.document.engine
        val metadata = bookMetadataOf(archiver)
        val errors = EBrailleOpfMetadata.problems(metadata, engine.brailleSettings?.mainTranslationTable)
            .filter { it.severity == Severity.ERROR }
        if (errors.isNotEmpty()) {
            val answer = MessageBox(shell, SWT.ICON_WARNING or SWT.YES or SWT.NO).apply {
                text = title
                message = "eBraille needs more about this book before it can be exported:\n\n" +
                    errors.describe() + "\n\nOpen Edit > Metadata to fill it in now?"
            }.open()
            if (answer == SWT.YES) MetadataTool.onRun(bbData)
            return
        }
        val file = BBFileDialog(
            shell, SWT.SAVE, suggestedFileName = archiver.path.nameWithoutExtension + ".ebrl",
            filterNames = arrayOf("eBraille files"), filterExtensions = arrayOf("*.ebrl"),
        ).open() ?: return
        try {
            createEbraille(Path(file), listOf(manager.doc), metadata, engine, imageLocatorOf(archiver))
        } catch (e: Exception) {
            log.error("eBraille export to {} failed", file, e)
            MessageBox(shell, SWT.ICON_ERROR or SWT.OK).apply {
                text = title
                message = "The eBraille file could not be written: ${e.message}"
            }.open()
        }
    }
}

object ExportSubMenu : SubMenuModule {
    override val topMenu = ExportMenuTool.topMenu
    override val text = ExportMenuTool.text
    override val subMenuItems = listOf(EBrailleExportTool)
}
