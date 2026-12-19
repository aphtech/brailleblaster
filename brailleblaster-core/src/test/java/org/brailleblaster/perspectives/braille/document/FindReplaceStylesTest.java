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

import static org.brailleblaster.perspectives.braille.document.FindReplaceBotHelper.addFindStyle;
import static org.brailleblaster.perspectives.braille.document.FindReplaceBotHelper.addReplaceStyle;
import static org.brailleblaster.perspectives.braille.document.FindReplaceBotHelper.openFormatting;
import static org.brailleblaster.perspectives.braille.document.FindReplaceBotHelper.replaceAndReplaceAllAgree;
import static org.brailleblaster.perspectives.braille.document.FindReplaceBotHelper.startSearch;

import org.brailleblaster.GuiTest;
import org.brailleblaster.testrunners.TestXMLUtils;
import org.testng.Assert;
import org.testng.annotations.Test;

import nu.xom.Document;

/**
 * Replacing styles. Each test runs Replace and Replace All and checks they give the same result. Containers,
 * such as boxes, can't be chosen under Replace With, so they aren't tested here.
 */
@GuiTest
public class FindReplaceStylesTest {
    private final String regP = "This is a regular paragraph.";
    private final String cHead = "We made this a centered heading.";
    private final Document TEST_FILE = TestXMLUtils.generateBookDoc("", "<p>" + regP + "</p>");
    private final Document alreadyHeading = TestXMLUtils.generateBookDoc("",
            "<h1>" + regP + "</h1>" + "<h1>" + regP + "</h1>");

    @Test
    public void makeHeading() {
        String result = replaceAndReplaceAllAgree(TEST_FILE, bb -> {
            startSearch(bb, regP, cHead, false);
            openFormatting(bb);
            addReplaceStyle(bb, "Heading 1");
        });
        Assert.assertTrue(result.startsWith(cHead + " | emphasis [] | styles [" + cHead + ":Centered Heading]"), result);
    }

    /** No Find text, Find Heading 1: the text of each heading is replaced */
    @Test
    public void findNoTextThenReplace() {
        String result = replaceAndReplaceAllAgree(alreadyHeading, bb -> {
            startSearch(bb, "", cHead, false);
            openFormatting(bb);
            addFindStyle(bb, "Heading 1");
        });
        // The headings keep their style; only the text changes
        Assert.assertTrue(result.contains("styles [" + cHead + ":Centered Heading, " + cHead + ":Centered Heading]"), result);
    }
}
