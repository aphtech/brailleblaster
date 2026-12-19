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

import org.brailleblaster.GuiTest;
import org.brailleblaster.search.SavedSearches;
import org.brailleblaster.testrunners.BBTestRunner;
import org.brailleblaster.testrunners.TestXMLUtils;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import static org.brailleblaster.perspectives.braille.document.FindReplaceBotHelper.*;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertTrue;

/** A non-breaking space is its own character: a space in the Find text doesn't match it */
@GuiTest
public class FindReplaceNonBreakingSpaceTest {
    private static final String NBSP = " ";
    private static final String REGULAR = "Unit 1";
    private static final String NON_BREAKING = "Unit" + NBSP + "1";
    private static final String PHRASE = "Testing across multiple words.";
    private static final String NB_PHRASE = PHRASE.replace(" ", NBSP);

    @BeforeMethod
    public void forgetSearches() {
        SavedSearches.clear();
    }

    @DataProvider
    public Object[][] cases() {
        return new Object[][]{
                // document text, find, replace
                {NON_BREAKING, NON_BREAKING, REGULAR},
                {REGULAR, REGULAR, NON_BREAKING},
                {PHRASE, PHRASE, NB_PHRASE},
                {NB_PHRASE, NB_PHRASE, PHRASE},
        };
    }

    @Test(dataProvider = "cases")
    public void replaceSpaces(String text, String find, String replace) {
        String result = replaceAndReplaceAllAgree(
                TestXMLUtils.generateBookDoc("", "<p>" + text + "</p>"),
                bb -> startSearch(bb, find, replace, false));
        assertTrue(result.startsWith(replace + " |"), result);
    }

    @Test
    public void spaceDoesNotFindNonBreakingSpace() {
        BBTestRunner bb = new BBTestRunner(TestXMLUtils.generateBookDoc("", "<p>" + NON_BREAKING + "</p>"));
        startSearch(bb, REGULAR, "", false);
        clickFind(bb);
        assertTrue(searchEnded(), "nothing should be found");
        assertEquals(bb.textViewTools.widget.getSelectionCount(), 0);
    }
}
