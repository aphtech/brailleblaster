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
package org.brailleblaster.perspectives.braille.document;

import static org.brailleblaster.perspectives.braille.document.FindReplaceBotHelper.addFindEmphasis;
import static org.brailleblaster.perspectives.braille.document.FindReplaceBotHelper.addReplaceEmphasis;
import static org.brailleblaster.perspectives.braille.document.FindReplaceBotHelper.openFormatting;
import static org.brailleblaster.perspectives.braille.document.FindReplaceBotHelper.replaceAndReplaceAllAgree;
import static org.brailleblaster.perspectives.braille.document.FindReplaceBotHelper.startSearch;

import org.brailleblaster.GuiTest;
import org.brailleblaster.testrunners.TestXMLUtils;
import org.brailleblaster.utd.properties.EmphasisType;
import org.testng.Assert;
import org.testng.annotations.Test;

import nu.xom.Document;

/** Replacing emphasis. Each test runs Replace and Replace All and checks they give the same result. */
@GuiTest
public class FindReplaceEmphasisTest {
    private final String bold = "bold";
    private final String unbold = "unbold";
    private final Document boldMe = TestXMLUtils.generateBookDoc("", "<p>" + unbold + "</p>");
    private final Document unboldMe = TestXMLUtils.generateBookDoc("", "<strong>" + bold + "</strong>");
    private final Document alreadyBold = TestXMLUtils.generateBookDoc("",
            "<strong>" + bold + "</strong>" + "<strong>" + bold + "</strong>");
    private final Document mixedBoldUnbold = TestXMLUtils.generateBookDoc("", "<strong>" + bold + "</strong>" + unbold);

    private static void assertStarts(String result, String expected) {
        Assert.assertTrue(result.startsWith(expected), result);
    }

    @Test
    public void makeBold() {
        assertStarts(replaceAndReplaceAllAgree(boldMe, bb -> {
            startSearch(bb, unbold, bold, false);
            openFormatting(bb);
            addReplaceEmphasis(bb, EmphasisType.BOLD, false);
        }), "bold | emphasis [bold:[BOLD]]");
    }

    @Test
    public void makeUnbold() {
        assertStarts(replaceAndReplaceAllAgree(unboldMe, bb -> {
            startSearch(bb, bold, unbold, false);
            openFormatting(bb);
            addReplaceEmphasis(bb, EmphasisType.BOLD, true);
        }), "unbold | emphasis []");
    }

    /* RT4447 replace with empty text confusion, part 2: an empty Replace With box with Bold keeps the text */
    @Test
    public void boldEmptyTextCombo() {
        assertStarts(replaceAndReplaceAllAgree(boldMe, bb -> {
            startSearch(bb, unbold, "", false);
            openFormatting(bb);
            addReplaceEmphasis(bb, EmphasisType.BOLD, false);
        }), "unbold | emphasis [unbold:[BOLD]]");
    }

    /** No Find text, Find Bold: each bold run is replaced with the Replace With text, and stays bold */
    @Test
    public void findNoTextThenReplace() {
        assertStarts(replaceAndReplaceAllAgree(alreadyBold, bb -> {
            startSearch(bb, "", "success", false);
            openFormatting(bb);
            addFindEmphasis(bb, EmphasisType.BOLD);
        }), "successsuccess | emphasis [success:[BOLD], success:[BOLD]]");
    }

    @Test
    public void makeBoldIntoBoldAndItalics() {
        assertStarts(replaceAndReplaceAllAgree(alreadyBold, bb -> {
            startSearch(bb, bold, "", false);
            openFormatting(bb);
            addReplaceEmphasis(bb, EmphasisType.ITALICS, false);
        }), "boldbold | emphasis [bold:[BOLD, ITALICS], bold:[BOLD, ITALICS]]");
    }

    @Test
    public void RT5279makeBoldIntoItalicsAndRemoveBold() {
        assertStarts(replaceAndReplaceAllAgree(alreadyBold, bb -> {
            startSearch(bb, "", "", false);
            openFormatting(bb);
            addFindEmphasis(bb, EmphasisType.BOLD);
            addReplaceEmphasis(bb, EmphasisType.ITALICS, false);
            addReplaceEmphasis(bb, EmphasisType.BOLD, true);
        }), "boldbold | emphasis [bold:[ITALICS], bold:[ITALICS]]");
    }

    @Test
    public void RT5280makeBoldIntoItalicsAndRemoveBoldInBlock() {
        assertStarts(replaceAndReplaceAllAgree(mixedBoldUnbold, bb -> {
            startSearch(bb, "", "", false);
            openFormatting(bb);
            addFindEmphasis(bb, EmphasisType.BOLD);
            addReplaceEmphasis(bb, EmphasisType.ITALICS, false);
            addReplaceEmphasis(bb, EmphasisType.BOLD, true);
        }), "boldunbold | emphasis [bold:[ITALICS]]");
    }
}
