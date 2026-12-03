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
import nu.xom.Document;
import org.brailleblaster.TestUtils;
import org.brailleblaster.search.SavedSearches;
import org.brailleblaster.search.SearchConstants;
import org.brailleblaster.testrunners.BBTestRunner;
import org.brailleblaster.testrunners.DirectKeys;
import org.brailleblaster.testrunners.TestXMLUtils;
import org.brailleblaster.testrunners.ViewTestRunner;
import org.brailleblaster.util.Notify;
import org.brailleblaster.util.Notify.DebugException;
import org.brailleblaster.utd.internal.xml.XMLHandler;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;
import org.eclipse.swtbot.swt.finder.SWTBot;
import org.eclipse.swtbot.swt.finder.widgets.SWTBotCombo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static org.testng.Assert.assertEquals;

@GuiTest
public class FindAndReplaceTest {
    private static final Logger log = LoggerFactory.getLogger(FindAndReplaceTest.class);
    private final Document oddSpacing = TestXMLUtils.generateBookDoc("",
            "<p>" + "Test with" + "</p>" + "<p>" + "odd spacing" + "</p>");
    private final Document basic = TestXMLUtils.generateBookDoc("", "<p>" + "Test with normal spacing" + "</p>");
    private final Document multiples = TestXMLUtils.generateBookDoc("", "<p>" + "word " + "word " + "word " + "word"
            + "</p>" + "<p>" + "word " + "word " + "word " + "word" + "</p>");
    private final Document repeat = TestXMLUtils.generateBookDoc("",
            "<p>" + "word " + "word " + "word " + "word" + "</p>");
    private final Document emptyText = TestXMLUtils.generateBookDoc("",
            "<p>" + "good " + "bad " + "good " + "bad" + "</p>");
    private final Document dollarSign = TestXMLUtils.generateBookDoc("", "<p>" + "More $ more problems" + "</p>");
    private final Document periodTest = TestXMLUtils.generateBookDoc("", "<p>" + "word," + "</p>");
    private final String odd = "Test with odd spacing";
    private final String normal = "Test with normal spacing";
    private final String replaced = "Replaced text";
    private final String question = "?";
    private final Document questionMark = TestXMLUtils.generateBookDoc("",
            "<p>" + "My dad told me to " + question + " everything." + "</p>");

    /** Searches are remembered across the whole session; start each test without one */
    @BeforeMethod
    public void forgetSearches() {
        SavedSearches.clear();
    }

    public enum REPLACE_OUTCOME {
        SUCCESS, END_DOC, EXCEPTION, WRONG_SHELL
    }

    public enum FIND_OUTCOME {
        SUCCESS, END_DOC, WRONG_SHELL
    }

    /*
     * RT#4533 can't find dollar sign
     */
    //@test
    public void dollarSign() {
        BBTestRunner bb = new BBTestRunner(dollarSign);
        FindReplaceBotHelper.openDialog(bb);
        SWTBot bot = bb.activeShell().bot();
        bot = cleanSettings(bot, bb);
        String dollar = "$";
        bot.comboBox(0).setText(dollar);
        FindReplaceBotHelper.clickFind(bb);
        String text = bb.textViewTools.getSelectionStripped();
        assertEquals((text), (dollar));
    }

    /*
     * RT#4533 can't find question mark
     */
    //@test
    public void questionMark() {
        BBTestRunner bb = new BBTestRunner(questionMark);
        FindReplaceBotHelper.openDialog(bb);
        SWTBot bot = bb.activeShell().bot();
        bot = cleanSettings(bot, bb);

        bot.comboBox(0).setText(question);
        FindReplaceBotHelper.clickFind(bb);
        String text = bb.textViewTools.getSelectionStripped();
        assertEquals((text), (question));
    }

    //@test
    public void basicFind() {
        BBTestRunner bb = new BBTestRunner(basic);
        FindReplaceBotHelper.openDialog(bb);
        SWTBot bot = bb.activeShell().bot();

        bot.comboBox(0).setText(normal);
        FindReplaceBotHelper.clickFind(bb);
        String text = bb.textViewTools.getSelectionStripped();
        assertEquals((text), (normal));
    }

    //@test
    public void basicReplace() {
        BBTestRunner bb = new BBTestRunner(basic);
        FindReplaceBotHelper.openDialog(bb);
        SWTBot bot = bb.activeShell().bot();

        bot.comboBox(0).setText(normal);
        bot.comboBox(1).setText(replaced);
        FindReplaceBotHelper.clickReplace(bb);
        FindReplaceBotHelper.clickReplace(bb);
        String text = bb.textViewTools.getTextStripped();
        log.debug("Log Replaced Text " + text);
        assertEquals((text), (replaced));
    }

    //@test
    /*
     * Ticket 4436
     */
    public void findMultiples() {
        BBTestRunner bb = new BBTestRunner(multiples);
        FindReplaceBotHelper.openDialog(bb);
        SWTBot bot = TestUtils.refreshReturnActiveBot(bb);

        bot.comboBox(0).setText("word");
        FindReplaceBotHelper.clickFind(bb);
        int wordCount = 0;
        bot = TestUtils.refreshReturnActiveBot(bb);
        while (bot.getDisplay().getActiveShell().getText().equals(SearchConstants.FIND_REPLACE_SHELL)) {
            wordCount++;
            bot.comboBox(0).setText("word");
            bot = TestUtils.refreshReturnActiveBot(bb);
            FindReplaceBotHelper.clickFind(bb);
            if (wordCount > 8)
                Assert.fail("Too many words");
        }

        assertEquals((wordCount), 8);
    }

    //@test
    public void findOddSpacing() {

        /*
         * The file will force the phrase to go across a line break by making it
         * two text nodes.
         */
        BBTestRunner bb = new BBTestRunner(oddSpacing);
        FindReplaceBotHelper.openDialog(bb);
        SWTBot bot = TestUtils.refreshReturnActiveBot(bb);

        bb.textViewTools.navigate(0);
        TestUtils.refreshReturnActiveBot(bb);
        bot.comboBox(0).setText(odd);
        FindReplaceBotHelper.clickFind(bb);
        String text = bb.textViewBot.getSelection().replaceAll("\n", " ").replaceAll("\r", " ").replaceAll("\\s+", " ");
        assertEquals((text), (odd));
    }

    //@test
    public void replaceOddSpacing() {

        /*
         * The file will force the phrase to go across a line break by making it
         * two text nodes.
         */
        BBTestRunner bb = new BBTestRunner(oddSpacing);
        FindReplaceBotHelper.openDialog(bb);
        SWTBot bot = bb.activeShell().bot();
        bot = cleanSettings(bot, bb);

        bot.comboBox(0).setText(odd);
        bot.comboBox(1).setText(replaced);
        FindReplaceBotHelper.clickReplace(bb);
        FindReplaceBotHelper.clickReplace(bb);
        String text = bb.textViewTools.getTextStripped();
        log.debug("Log Replaced Text " + text);
        assertEquals((text), (replaced));
    }

    /*
     * RT 4318 using F3 for repeat last search. F3 is Find Next and Shift+F3 Find
     * Previous, as in Word; both work after the dialog is closed.
     */
    @Test
    public void repeatLastSearch() {
        BBTestRunner bb = new BBTestRunner(repeat);
        findWithDialog(bb, "word");
        assertSelection(bb, 0, 4);
        FindReplaceBotHelper.clickClose(bb);

        findNext(bb);
        assertSelection(bb, 5, 9);
        findNext(bb);
        assertSelection(bb, 10, 14);
        findPrevious(bb);
        assertSelection(bb, 5, 9);
        Assert.assertSame(bb.activeShell().widget, bb.wpManager.getShell(), "No dialog should open");
    }

    @Test
    public void repeatSearchWithDialogOpen() {
        BBTestRunner bb = new BBTestRunner(repeat);
        findWithDialog(bb, "word");
        Assert.assertTrue(isFNRDialog(bb));

        // F3 in the editor, then in the dialog itself
        findNext(bb);
        assertSelection(bb, 5, 9);
        pressF3InDialog(bb, 0);
        assertSelection(bb, 10, 14);
        pressF3InDialog(bb, SWT.SHIFT);
        assertSelection(bb, 5, 9);
        Assert.assertTrue(isFNRDialog(bb), "The dialog stays open");
    }

    @Test
    public void findNextUp() {
        BBTestRunner bb = new BBTestRunner(repeat);
        bb.textViewTools.navigate(19);
        FindReplaceBotHelper.openDialog(bb);
        FindReplaceBotHelper.clickDirectionUp(bb);
        findBox(bb).setText("word");
        FindReplaceBotHelper.clickFind(bb);
        assertSelection(bb, 15, 19);
        FindReplaceBotHelper.clickFind(bb);
        assertSelection(bb, 10, 14);

        // F3 still goes down, Shift+F3 up
        FindReplaceBotHelper.clickClose(bb);
        findNext(bb);
        assertSelection(bb, 15, 19);
        findPrevious(bb);
        assertSelection(bb, 10, 14);
    }

    @Test
    public void repeatSearchDoesNothingBeforeAFind() {
        BBTestRunner bb = new BBTestRunner(repeat);
        bb.textViewTools.navigate(7);

        findNext(bb);
        findPrevious(bb);

        assertEquals(bb.textViewTools.widget.getCaretOffset(), 7);
        assertEquals(bb.textViewTools.widget.getSelectionCount(), 0);
        Assert.assertSame(bb.activeShell().widget, bb.wpManager.getShell(), "No dialog should open");
    }

    @Test
    public void repeatSearchUsesSettingsFromTheFind() {
        BBTestRunner bb = new BBTestRunner(TestXMLUtils.generateBookDoc("",
                "<p>word Word other word</p>"));
        FindReplaceBotHelper.openDialog(bb);
        FindReplaceBotHelper.checkMatchCase(bb);
        findBox(bb).setText("word");
        FindReplaceBotHelper.clickFind(bb);
        assertSelection(bb, 0, 4);

        // Changes in the dialog after the find don't change what F3 repeats
        findBox(bb).setText("other");
        FindReplaceBotHelper.checkMatchCase(bb);
        FindReplaceBotHelper.clickDirectionUp(bb);
        FindReplaceBotHelper.clickClose(bb);

        findNext(bb);
        assertSelection(bb, 16, 20);
    }

    @Test
    public void repeatSearchAfterReplaceOnlyFinds() {
        BBTestRunner bb = new BBTestRunner(repeat);
        findWithDialog(bb, "word");
        replaceBox(bb).setText("w2");
        FindReplaceBotHelper.clickReplace(bb);
        // Replace changes the first word and selects the next one
        assertEquals(bb.textViewTools.getTextStripped(), "w2 word word word");
        assertSelection(bb, 3, 7);
        FindReplaceBotHelper.clickClose(bb);

        findNext(bb);
        assertSelection(bb, 8, 12);
        assertEquals(bb.textViewTools.getTextStripped(), "w2 word word word");
    }

    @Test
    public void repeatSearchInAnotherTab() throws Exception {
        BBTestRunner bb = new BBTestRunner(repeat);
        findWithDialog(bb, "word");
        FindReplaceBotHelper.clickClose(bb);

        File file = File.createTempFile("findRepeat", ".bbx");
        file.deleteOnExit();
        new XMLHandler().save(TestXMLUtils.generateBookDoc("", "<p>other word here</p>"), file);
        bb.wpManager.addDocumentManager(file.toPath(), false);
        ViewTestRunner.doPendingSWTWork();
        StyledText second = bb.wpManager.getController().getTextView();
        Assert.assertNotSame(second, bb.textViewTools.widget, "A second tab should be open");

        DirectKeys.press(second, 0, SWT.F3, '\0');
        ViewTestRunner.doPendingSWTWork();
        assertEquals(second.getSelectionText(), "word");
    }

    @Test
    public void editMenuShowsOnlyFind() {
        BBTestRunner bb = new BBTestRunner(repeat);
        List<MenuItem> items = new ArrayList<>();
        collectItems(bb.wpManager.getShell().getMenuBar(), items);

        Assert.assertTrue(items.stream().anyMatch(i -> i.getText().startsWith(SearchConstants.FIND_MENU)
                && i.getAccelerator() == (SWT.MOD1 | 'F')), "Edit > Find... with Ctrl+F");
        Assert.assertTrue(items.stream().noneMatch(i -> (i.getAccelerator() & SWT.KEY_MASK) == SWT.F3),
                "F3 and Shift+F3 are not menu items");
    }

    private static void collectItems(Menu menu, List<MenuItem> into) {
        for (MenuItem item : menu.getItems()) {
            into.add(item);
            if (item.getMenu() != null) {
                collectItems(item.getMenu(), into);
            }
        }
    }

    private static void findWithDialog(BBTestRunner bb, String text) {
        FindReplaceBotHelper.openDialog(bb);
        findBox(bb).setText(text);
        FindReplaceBotHelper.clickFind(bb);
    }

    private static void findNext(BBTestRunner bb) {
        bb.textViewTools.pressKey(SWT.F3, 1);
    }

    private static void findPrevious(BBTestRunner bb) {
        bb.textViewTools.pressShortcut(SWT.SHIFT, SWT.F3, '\0');
    }

    /** F3 typed while focus is in the Find dialog */
    private static void pressF3InDialog(BBTestRunner bb, int stateMask) {
        Event e = new Event();
        e.keyCode = SWT.F3;
        e.stateMask = stateMask;
        e.doit = true;
        findBox(bb).widget.notifyListeners(SWT.KeyDown, e);
        ViewTestRunner.doPendingSWTWork();
    }

    private static void assertSelection(BBTestRunner bb, int start, int end) {
        ViewTestRunner.doPendingSWTWork();
        Point selection = bb.textViewTools.widget.getSelection();
        assertEquals(selection.x, start, "selection start");
        assertEquals(selection.y, end, "selection end");
    }

    /*
     * RT4447 replace with empty text confusion, part 1 -- empty text with no
     * formatting
     */
    //@test
    public void replaceWithEmptyText() {
        BBTestRunner bb = new BBTestRunner(emptyText);
        FindReplaceBotHelper.openDialog(bb);
        SWTBot bot = bb.activeShell().bot();

        bot.comboBox(0).setText("bad");
        bot.comboBox(1).setText("");
        FindReplaceBotHelper.clickReplace(bb);
        bot = TestUtils.refreshReturnActiveBot(bb);

        bot.comboBox(0).setText("bad");
        bot.comboBox(1).setText("");
        FindReplaceBotHelper.clickReplace(bb);
        FindReplaceBotHelper.clickReplace(bb);
        String text = bb.textViewTools.getTextStripped();
        log.debug("Log Replaced Text " + text);

        TestUtils.getInnerSection(bb).textChildCount(1).child(0).nextChildIsText("good  good ");
    }

    /*
     * RT4578 Find Replace confused about periods, matching a search for test.
     * with test, test$, etc.
     */
    //@test
    public void periodMatchingAllWords() {
        BBTestRunner bb = new BBTestRunner(periodTest);
        FindReplaceBotHelper.openDialog(bb);
        SWTBot bot = bb.activeShell().bot();

        bot.comboBox(0).setText("word.");
        FindReplaceBotHelper.clickFind(bb);
        String text = bb.textViewTools.getSelectionStripped();
        assertEquals((text), (""));
    }

    // Utils

    public static SWTBotCombo findBox(BBTestRunner bb) {
        return bb.activeShell().bot().comboBox(0);
    }

    public static SWTBotCombo replaceBox(BBTestRunner bb) {
        return bb.activeShell().bot().comboBox(1);
    }

    public static SWTBot cleanSettings(SWTBot bot, BBTestRunner bb) {
        FindReplaceBotHelper.clickReset(bb);
        return TestUtils.refreshReturnActiveBot(bb);
    }

    public static long startTimer() {
        return System.currentTimeMillis();
    }

    public static long getTotalTime(long startTime) {
        return (System.currentTimeMillis() - startTime) / 1000 / 60;// gives
        // minutes
    }

    public static boolean isFNRDialog(BBTestRunner bb) {
        ViewTestRunner.doPendingSWTWork();
        return bb.activeShell().getText().equals(SearchConstants.FIND_REPLACE_SHELL);
    }

    public static boolean isNotifyDialog(BBTestRunner bb) {
        return TestUtils.refreshReturnActiveBot(bb).getDisplay().getActiveShell().getText()
                .equals(Notify.ALERT_SHELL_NAME)
                || TestUtils.refreshReturnActiveBot(bb).getDisplay().getActiveShell().getText()
                .equals(Notify.EXCEPTION_SHELL_NAME);
    }

    private static boolean isEndDoc(BBTestRunner bb) {
        return TestUtils.refreshReturnActiveBot(bb).getDisplay().getActiveShell().getText()
                .equals(SearchConstants.END_DOC_SHELL);
    }

    /**
     * @param bb
     * @return replace outcome
     */
    public static REPLACE_OUTCOME clickReplace(BBTestRunner bb) {
        if (!isFNRDialog(bb)) {
            log.error("Find replace with wrong shell, shell is " + bb.activeShell().getText());
            if (isEndDoc(bb)) {
                return REPLACE_OUTCOME.END_DOC;
            }
            return REPLACE_OUTCOME.WRONG_SHELL;
        }
        try {
            TestUtils.refreshReturnActiveBot(bb).button(SearchConstants.REPLACE_FIND).click();
        } catch (DebugException e) {
            bb.textViewTools.pressKey(SWT.ESC, 1);
            FindReplaceBotHelper.openDialog(bb);
            return REPLACE_OUTCOME.EXCEPTION;
        }
        if (isFNRDialog(bb)) {
            return REPLACE_OUTCOME.SUCCESS;
        } else if (isEndDoc(bb)) {
            return REPLACE_OUTCOME.END_DOC;
        } else {
            throw new RuntimeException("Find and Replace is triggering an unexpected dialog");
        }
    }

    /**
     * @param bb
     * @return find outcome
     */
    public static FIND_OUTCOME clickFind(BBTestRunner bb) {
        if (!isFNRDialog(bb)) {
            log.error("Find replace with wrong shell, shell is " + bb.activeShell().getText());
            if (isEndDoc(bb)) {
                return FIND_OUTCOME.END_DOC;
            }
            return FIND_OUTCOME.WRONG_SHELL;
        }
        try {
            FindReplaceBotHelper.clickFind(bb);
        } catch (DebugException e) {
            throw new RuntimeException("Find and Replace is triggering an unexpected dialog");
        }
        if (isFNRDialog(bb)) {
            return FIND_OUTCOME.SUCCESS;
        } else if (isEndDoc(bb)) {
            return FIND_OUTCOME.END_DOC;
        } else {
            throw new RuntimeException("Find and Replace is triggering an unexpected dialog");
        }
    }

}
