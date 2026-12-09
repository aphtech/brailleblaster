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
package org.brailleblaster.metadata.ui

import org.brailleblaster.archiver2.BBZArchiver
import org.brailleblaster.perspectives.mvc.menu.BBSelectionData
import org.brailleblaster.perspectives.mvc.menu.TopMenu
import org.brailleblaster.tools.MenuToolModule
import org.brailleblaster.utils.localization.LocaleHandler.Companion.getDefault
import org.eclipse.swt.SWT
import org.eclipse.swt.widgets.MessageBox

/** Edit > Metadata (Alt+Enter): edits the metadata saved in the book's BBZ. */
object MetadataTool : MenuToolModule {
    private val localeHandler = getDefault()
    override val topMenu = TopMenu.EDIT
    /** Alt+Enter, the Windows key for an item's properties; free in BrailleBlaster. */
    override val accelerator = SWT.MOD3 or SWT.CR.code
    override val title: String = localeHandler["EditModule.metadata"]

    override fun onRun(bbData: BBSelectionData) {
        val manager = bbData.manager
        val shell = bbData.wpManager.shell
        val archiver = manager.archiver as? BBZArchiver
        if (archiver == null) {
            MessageBox(shell, SWT.ICON_INFORMATION or SWT.OK).apply {
                text = localeHandler["Metadata.title"]
                message = localeHandler["Metadata.notBbz"]
            }.open()
            return
        }
        MetadataDialog(shell, archiver.metadata) { edited ->
            archiver.metadata = edited
            // Not part of undo: the change is kept until the next save, like a settings change
            manager.isDocumentEdited = true
        }
    }
}
