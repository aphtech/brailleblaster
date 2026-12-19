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
import org.brailleblaster.testrunners.TestXMLUtils;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import static org.brailleblaster.perspectives.braille.document.FindReplaceBotHelper.replaceAndReplaceAllAgree;
import static org.brailleblaster.perspectives.braille.document.FindReplaceBotHelper.startSearch;
import static org.testng.Assert.assertTrue;

/**
 * The capitalization of the replacement, through Replace and Replace All. Without Match Case it follows
 * the found text, as in Word: all capitals, a first capital, or as typed. Typed capitals are kept.
 */
@GuiTest
public class FindReplaceCaseSensitiveTest {
    private static final String PHRASE = "RepLaced tExt";
    private static final String WORD = "nEwWord";

    @BeforeMethod
    public void forgetSearches() {
        SavedSearches.clear();
    }

    @DataProvider
    public Object[][] cases() {
        return new Object[][]{
                // document text, replacement, Match Case, expected
                {"Test a whole phrase", PHRASE, false, "RepLaced tExt"},
                {"test a whole phrase", PHRASE, false, "RepLaced tExt"},
                {"TEST A WHOLE PHRASE", PHRASE, false, "REPLACED TEXT"},
                {"Testword", WORD, false, "NEwWord"},
                {"testword", WORD, false, "nEwWord"},
                {"TESTWORD", WORD, false, "NEWWORD"},
                {"Testword", WORD, true, "nEwWord"},
                {"TESTWORD", WORD, true, "nEwWord"},
        };
    }

    @Test(dataProvider = "cases")
    public void replacementCapitalization(String text, String replacement, boolean matchCase, String expected) {
        String result = replaceAndReplaceAllAgree(
                TestXMLUtils.generateBookDoc("", "<p>" + text + "</p>"),
                bb -> startSearch(bb, text, replacement, matchCase));
        assertTrue(result.startsWith(expected + " |"), result);
    }
}
