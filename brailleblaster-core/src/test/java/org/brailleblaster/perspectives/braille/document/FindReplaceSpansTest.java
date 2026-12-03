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

import static org.brailleblaster.perspectives.braille.document.FindReplaceBotHelper.startSearch;

import java.io.File;

import org.brailleblaster.GuiTest;
import org.brailleblaster.testrunners.TestXMLUtils;
import org.brailleblaster.utd.internal.xml.XMLHandler;
import org.testng.Assert;
import org.testng.annotations.Test;

import nu.xom.Document;

@GuiTest
public class FindReplaceSpansTest {
    private final Document TEST_FILE = TestXMLUtils.generateBookDoc("",
            "<p>" + "<strong>" + "M" +
                    "<span class='smallcaps'>" + "R" + "</span>" +
                    ". F" + "<span class='smallcaps'>" + "RANK" + "</span>" +
                    "</strong>" + "</p>"
    );
    private final File MATH_SPANS = (new File("src/test/resources/org/brailleblaster/printView/weird_spans.xml"));

    /** A match that runs across spans is replaced, by Replace and Replace All alike */
    @Test
    public void findSmallCaps() {
        String result = FindReplaceBotHelper.replaceAndReplaceAllAgree(TEST_FILE,
                bb -> startSearch(bb, "Mr. Frank", "Success", false));
        Assert.assertTrue(result.startsWith("SUCCESS |"), result);
    }

    /** "?___" runs from the question into the blank's span, in four paragraphs */
    @Test
    public void findMathSpans() {
        String result = FindReplaceBotHelper.replaceAndReplaceAllAgree(new XMLHandler().load(MATH_SPANS.toPath()),
                bb -> startSearch(bb, "?___", "? ___", false));
        Assert.assertTrue(result.contains("median weight? ___"), result);
        String text = result.substring(0, result.indexOf(" | emphasis"));
        Assert.assertEquals(text.split(java.util.regex.Pattern.quote("? ___"), -1).length - 1, 4, result);
    }

    /** The text before and after the match keeps its emphasis; the inserted text takes the emphasis of where the match starts */
    @Test
    public void matchAcrossEmphasisKeepsTheRest() {
        String result = FindReplaceBotHelper.replaceAndReplaceAllAgree(
                TestXMLUtils.generateBookDoc("", "<p>a the <strong>cat sat</strong> b</p>"),
                bb -> startSearch(bb, "the cat", "dog", false));
        Assert.assertTrue(result.startsWith("a dog sat b | emphasis [ sat:[BOLD]]"), result);
    }
}
