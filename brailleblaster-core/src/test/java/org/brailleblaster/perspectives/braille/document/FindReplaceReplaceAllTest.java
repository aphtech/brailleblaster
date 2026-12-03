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
import static org.testng.Assert.assertEquals;

import java.io.File;
import java.util.Arrays;
import java.util.EnumSet;

import org.brailleblaster.TestGroups;
import org.brailleblaster.TestUtils;
import org.brailleblaster.bbx.BBX;
import org.brailleblaster.search.SavedSearches;
import org.brailleblaster.search.SearchConstants;
import org.brailleblaster.testrunners.BBTestRunner;
import org.brailleblaster.testrunners.ViewTestRunner;
import org.brailleblaster.testrunners.TestXMLUtils;
import org.brailleblaster.utd.properties.EmphasisType;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swtbot.swt.finder.SWTBot;
import org.eclipse.swtbot.swt.finder.widgets.SWTBotCheckBox;
import org.eclipse.swtbot.swt.finder.widgets.SWTBotShell;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import nu.xom.Document;
import nu.xom.Element;

@GuiTest
public class FindReplaceReplaceAllTest {
    private static final Logger log = LoggerFactory.getLogger(FindReplaceReplaceAllTest.class);
    private final Document multiples = TestXMLUtils.generateBookDoc("", "<p>" + "word " + "word " + "word " + "word"
            + "</p>" + "<p>" + "word " + "word " + "word " + "word" + "</p>");

    private final Document emphasis = TestXMLUtils.generateBookDoc("", "<p>" + "word " + "bold " + "word " + "bold"
            + "</p>" + "<p>" + "word " + "bold " + "word " + "bold" + "</p>");

    private final Document style = TestXMLUtils.generateBookDoc("", "<p>" + "word " + "Caption " + "word " + "Caption"
            + "</p>" + "<p>" + "word " + "Caption " + "word " + "Caption" + "</p>");

    private final Document caseSensitive = TestXMLUtils.generateBookDoc("",
            "<p>" + "word " + "WORD " + "Word" + "</p>");

    private final Document oneLetter = TestXMLUtils.generateBookDoc("", "<p>" + "aAaAaA" + "</p>");

    private final Document mixedCase = TestXMLUtils.generateBookDoc("",
            "<p>" + "THE cat. The dog. the bird." + "</p>");

    private final Document alreadyBold = TestXMLUtils.generateBookDoc("",
            "<strong>" + "bold" + "</strong>" + "<strong>" + "bold" + "</strong>");

    /** Searches are remembered across the whole session; start each test without one */
    @BeforeMethod
    public void forgetSearches() {
        SavedSearches.clear();
    }

    @Test
    public void basicReplaceAll() {
        BBTestRunner bb = new BBTestRunner(multiples);
        FindReplaceBotHelper.openDialog(bb);
        SWTBot bot = bb.activeShell().bot();
        bot = FindAndReplaceTest.cleanSettings(bot, bb);
        bot.comboBox(0).setText("word");
        bot.comboBox(1).setText("success");
        FindReplaceBotHelper.clickReplaceAll(bb);
        String text = bb.textViewTools.getTextStripped();
        log.debug("Log Replaced Text " + text);
        TestUtils.getInnerSection(bb).textChildCount(2).child(0).nextChildIsText("success success success success");
    }

    // Disabled: the Formatting dialog no longer has list(2) for emphasis; the test needs updating for the current dialog
    @Test(enabled = false)
    public void replaceAllWithEmphasis() {
        BBTestRunner bb = new BBTestRunner(emphasis);
        FindReplaceBotHelper.openDialog(bb);
        SWTBot bot = bb.activeShell().bot();
        bot = FindAndReplaceTest.cleanSettings(bot, bb);
        FindReplaceBotHelper.clickFormatting(bb);
        bot = TestUtils.refreshReturnActiveBot(bb);
        bot.list(2).select("BOLD");
        FindReplaceBotHelper.modifyReplace(bb);
        FindReplaceBotHelper.done(bb);
        bot = TestUtils.refreshReturnActiveBot(bb);
        bot.comboBox(0).setText("bold");
        bot.comboBox(1).setText("");
        FindReplaceBotHelper.clickReplaceAll(bb);
        String text = bb.textViewTools.getTextStripped();
        log.debug("Log Replaced Text " + text);

        TestUtils.getInnerSection(bb).textChildCount(8).child(1).child(1).isInlineEmphasis(EmphasisType.BOLD);
    }

    // Disabled: "Caption" is not in the Formatting dialog's list(0); the test needs updating for the current dialog
    @Test(enabled = false)
    public void replaceAllWithStyles() {
        BBTestRunner bb = new BBTestRunner(style);
        FindReplaceBotHelper.openDialog(bb);
        SWTBot bot = bb.activeShell().bot();
        bot = FindAndReplaceTest.cleanSettings(bot, bb);
        FindReplaceBotHelper.clickFormatting(bb);
        bot = TestUtils.refreshReturnActiveBot(bb);
        bot.list(0).select("Caption");
        FindReplaceBotHelper.modifyReplace(bb);
        FindReplaceBotHelper.done(bb);
        bot = TestUtils.refreshReturnActiveBot(bb);
        bot.comboBox(0).setText("caption");
        bot.comboBox(1).setText("");
        FindReplaceBotHelper.clickReplaceAll(bb);
        String text = bb.textViewTools.getTextStripped();
        log.debug("Log Replaced Text " + text);

        TestUtils.getInnerSection(bb).textChildCount(2).child(0).hasOverrideStyle("Caption");
    }

    // Disabled: "Caption" is not in the Formatting dialog's list(0); the test needs updating for the current dialog
    @Test(enabled = false)
    public void replaceAllStylesAndEmphasis() {
        BBTestRunner bb = new BBTestRunner(multiples);
        FindReplaceBotHelper.openDialog(bb);
        SWTBot bot = bb.activeShell().bot();
        bot = FindAndReplaceTest.cleanSettings(bot, bb);
        FindReplaceBotHelper.clickFormatting(bb);
        bot = TestUtils.refreshReturnActiveBot(bb);
        bot.list(0).select("Caption");
        bot = TestUtils.refreshReturnActiveBot(bb);
        bot.list(2).select("BOLD");
        FindReplaceBotHelper.modifyReplace(bb);
        FindReplaceBotHelper.done(bb);
        bot = TestUtils.refreshReturnActiveBot(bb);
        bot.comboBox(0).setText("word");
        bot.comboBox(1).setText("");
        FindReplaceBotHelper.clickReplaceAll(bb);
        String text = bb.textViewTools.getTextStripped();
        log.debug("Log Replaced Text " + text);

        TestUtils.getInnerSection(bb).textChildCount(14).child(0).hasOverrideStyle("Caption").child(0)
                .isInlineEmphasis(EmphasisType.BOLD);
    }

    /** Match Case: only "word" matches, and the replacement goes in as typed */
    @Test
    public void replaceAllCaseSensitive() {
        assertEquals(replaceAllText(caseSensitive, "word", "suCcess", true), "suCcess WORD Word");
    }

    /** No Match Case: the replacement follows each match; typed capitals are kept */
    @Test
    public void replaceAllNotCaseSensitive() {
        assertEquals(replaceAllText(caseSensitive, "word", "suCcess", false), "suCcess SUCCESS SuCcess");
    }

    /*
     * RT 4613 test
     */
    @Test
    public void replaceAllCaseSensitiveOneLetter() {
        assertEquals(replaceAllText(oneLetter, "a", "b", true), "bAbAbA");
    }

    /** A single capital letter counts as a first capital, so "A" gives "B" (and "an" would give "An") */
    @Test
    public void replaceAllNotCaseSensitiveOneLetter() {
        assertEquals(replaceAllText(oneLetter, "a", "b", false), "bBbBbB");
    }

    /** Replace three times and Replace All give the same text, as in Word */
    @Test
    public void replaceAndReplaceAllAgree() {
        String expected = "MCDONALD cat. McDonald dog. McDonald bird.";
        assertEquals(replaceAllText(mixedCase, "the", "McDonald", false), expected);
        assertEquals(replaceText(mixedCase, "the", "McDonald", false, 3), expected);
    }

    @Test
    public void replaceAndReplaceAllAgreeWithMatchCase() {
        String expected = "THE cat. The dog. McDonald bird.";
        assertEquals(replaceAllText(mixedCase, "the", "McDonald", true), expected);
        assertEquals(replaceText(mixedCase, "the", "McDonald", true, 1), expected);
    }

    /** Replacing "the" with "The" must move on to the next match each time, not find the inserted text again */
    @Test
    public void replaceWithSameWordMovesOn() {
        assertEquals(replaceText(mixedCase, "the", "The", false, 3), "THE cat. The dog. The bird.");
    }

    /** Replace All doesn't change the Replace With text it was given */
    @Test
    public void replaceAllKeepsReplaceWithText() {
        BBTestRunner bb = new BBTestRunner(mixedCase);
        startSearch(bb, "the", "McDonald", false);
        FindReplaceBotHelper.clickReplaceAll(bb);
        closeReplaceAllNotice(bb);
        assertEquals(FindAndReplaceTest.replaceBox(bb).getText(), "McDonald");
        assertEquals(bb.textViewTools.getTextStripped(), "MCDONALD cat. McDonald dog. McDonald bird.");
    }

    private static void startSearch(BBTestRunner bb, String find, String replace, boolean matchCase) {
        FindReplaceBotHelper.openDialog(bb);
        // The dialog keeps Match Case between tests: set it, don't toggle it
        SWTBotCheckBox matchCaseBox = bb.activeShell().bot().checkBox(SearchConstants.MATCH_CASE);
        if (matchCase) {
            matchCaseBox.select();
        } else {
            matchCaseBox.deselect();
        }
        FindAndReplaceTest.findBox(bb).setText(find);
        FindAndReplaceTest.replaceBox(bb).setText(replace);
    }

    private static String replaceAllText(Document doc, String find, String replace, boolean matchCase) {
        BBTestRunner bb = new BBTestRunner(doc);
        startSearch(bb, find, replace, matchCase);
        FindReplaceBotHelper.clickReplaceAll(bb);
        closeReplaceAllNotice(bb);
        return bb.textViewTools.getTextStripped();
    }

    /** Clicks OK in the untitled "Replace All complete" notice, which isn't always the newest window */
    private static void closeReplaceAllNotice(BBTestRunner bb) {
        ViewTestRunner.doPendingSWTWork();
        Shell notice = Arrays.stream(Display.getCurrent().getShells())
                .filter(shell -> !shell.isDisposed() && shell.isVisible() && shell.getText().isEmpty()
                        && shell != bb.wpManager.getShell())
                .findFirst()
                .orElseThrow(() -> new AssertionError("Replace All should show how many were replaced"));
        new SWTBotShell(notice).bot().button(SearchConstants.OK).click();
        ViewTestRunner.doPendingSWTWork();
    }

    /** Find Next, then Replace [times] times */
    private static String replaceText(Document doc, String find, String replace, boolean matchCase, int times) {
        BBTestRunner bb = new BBTestRunner(doc);
        startSearch(bb, find, replace, matchCase);
        FindReplaceBotHelper.clickFind(bb);
        for (int i = 0; i < times; i++) {
            FindReplaceBotHelper.clickReplace(bb);
        }
        return bb.textViewTools.getTextStripped();
    }

    // Disabled: the Formatting dialog no longer has list(2) for emphasis; the test needs updating for the current dialog
    @Test(enabled = false)
    public void RT5279makeBoldIntoItalicsAndRemoveBold() {
        BBTestRunner bb = new BBTestRunner(alreadyBold);
        FindReplaceBotHelper.openDialog(bb);
        SWTBot bot = bb.activeShell().bot();
        bot = FindAndReplaceTest.cleanSettings(bot, bb);
        FindReplaceBotHelper.clickFormatting(bb);

        bot = TestUtils.refreshReturnActiveBot(bb);
        bot.list(2).select("BOLD");
        FindReplaceBotHelper.modifyFind(bb);

        bot = TestUtils.refreshReturnActiveBot(bb);
        bot.list(2).select("ITALICS");
        FindReplaceBotHelper.addTextAttributes(bb);
        FindReplaceBotHelper.modifyReplace(bb);
        FindReplaceBotHelper.removeTextAttributes(bb);

        bot = TestUtils.refreshReturnActiveBot(bb);
        bot.list(2).select("BOLD");

        FindReplaceBotHelper.modifyReplace(bb);
        FindReplaceBotHelper.done(bb);

        bot = TestUtils.refreshReturnActiveBot(bb);
        bot.comboBox(0).setText("");
        bot.comboBox(1).setText("");
        FindReplaceBotHelper.clickReplaceAll(bb);

        String afterXml = TestXMLUtils.toXMLnoNS(bb.getDoc().getRootElement());
        log.debug("Log Replaced Text for Emphasis" + afterXml);

        TestUtils.getFirstSectionChild(bb).child(0).isInlineEmphasis(EmphasisType.ITALICS);
        Assert.assertEquals(
                BBX.INLINE.EMPHASIS.ATTRIB_EMPHASIS
                        .get((Element) bb.getDoc().getChild(0).getChild(1).getChild(0).getChild(0)),
                EnumSet.of(EmphasisType.ITALICS));
        Assert.assertFalse(BBX.INLINE.EMPHASIS.ATTRIB_EMPHASIS
                .get((Element) bb.getDoc().getChild(0).getChild(1).getChild(0).getChild(0))
                .contains((EmphasisType.BOLD)));
    }

}
