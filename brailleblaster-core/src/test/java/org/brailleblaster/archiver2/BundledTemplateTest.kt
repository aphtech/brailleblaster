/*
 * Copyright (C) 2025 American Printing House for the Blind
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

import org.brailleblaster.BBIni
import org.testng.Assert.assertFalse
import org.testng.Assert.assertNull
import org.testng.Assert.assertTrue
import org.testng.annotations.Test
import java.nio.file.Paths

/**
 * The blank document opened when BrailleBlaster starts with no file is a bundled template with an
 * old stored format version. It must not be reported as a file converted from an older release.
 */
class BundledTemplateTest {
    private val blankTemplate = BBIni.programDataPath.resolve(Paths.get("xmlTemplates", "blankTemplate.bbz"))

    @Test
    fun blankTemplateIsNotConverted() {
        assertTrue(LegacyImports.isBundledTemplate(blankTemplate))
        ArchiverFactory.load(blankTemplate).use { archiver ->
            assertNull(LegacyImports.takeReport(archiver))
            assertFalse(archiver.isImported)
            assertNull(archiver.newPath)
        }
    }

    @Test
    fun filesOutsideTemplatesAreNotBundled() {
        assertFalse(LegacyImports.isBundledTemplate(Paths.get("blankTemplate.bbz")))
        assertFalse(LegacyImports.isBundledTemplate(BBIni.programDataPath.resolve("blankTemplate.bbz")))
    }
}
