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
package org.brailleblaster.util.ui

import org.brailleblaster.BBIni
import org.brailleblaster.archiver2.Archiver2
import org.brailleblaster.archiver2.BBZArchiver
import org.brailleblaster.archiver2.BbzPackageIO
import org.brailleblaster.util.Headless
import org.brailleblaster.utils.localization.LocaleHandler.Companion.getDefault
import org.eclipse.swt.SWT
import org.eclipse.swt.widgets.MessageBox
import org.eclipse.swt.widgets.Shell

/**
 * Tells the user when the book properties file in a BBZ could not be read, usually after it was
 * edited outside BrailleBlaster. Does nothing for any other file.
 */
object BbzPackageNotice {
    @JvmStatic
    fun showIfUnreadable(shell: Shell?, archiver: Archiver2) {
        val problem = (archiver as? BBZArchiver)?.packageProblem ?: return
        if (Headless.active || shell == null || shell.isDisposed || BBIni.debugging) return
        MessageBox(shell, SWT.ICON_WARNING or SWT.OK).apply {
            text = getDefault()["BookProperties.title"]
            message = message(archiver.path.fileName.toString(), problem)
        }.open()
    }

    fun message(fileName: String, problem: String): String = String.format(
        getDefault()["BookProperties.unreadable"],
        BbzPackageIO.PACKAGE_FILE.removePrefix("/"), fileName, problem, BbzPackageIO.INVALID_PACKAGE_FILE.removePrefix("/"),
    )
}
