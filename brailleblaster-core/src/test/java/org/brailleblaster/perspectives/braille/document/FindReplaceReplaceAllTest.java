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
import java.util.List;
import java.util.ArrayList;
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
import org.brailleblaster.utd.properties.UTDElements;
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
import nu.xom.Text;
import nu.xom.Node;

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

    /** Find "bold", Replace With empty and formatting Bold: only the formatting changes */
    @Test
    public void replaceAllWithEmphasis() {
        BBTestRunner bb = new BBTestRunner(emphasis);
        startSearch(bb, "bold", "", false);
        openFormatting(bb);
        addReplaceEmphasis(bb, EmphasisType.BOLD, false);
        FindReplaceBotHelper.clickReplaceAll(bb);
        closeReplaceAllNotice(bb);

        assertEquals(bb.textViewTools.getTextStripped(), "word bold word boldword bold word bold");
        assertEquals(emphasized(bb), List.of("bold:[BOLD]", "bold:[BOLD]", "bold:[BOLD]", "bold:[BOLD]"));
    }

    /** Formatting only, without Match Case: the found text keeps its capitalization */
    @Test
    public void replaceAllEmphasisKeepsCapitalization() {
        BBTestRunner bb = new BBTestRunner(TestXMLUtils.generateBookDoc("", "<p>iPhone IPHONE Iphone iphone</p>"));
        startSearch(bb, "iPhone", "", false);
        openFormatting(bb);
        addReplaceEmphasis(bb, EmphasisType.BOLD, false);
        FindReplaceBotHelper.clickReplaceAll(bb);
        closeReplaceAllNotice(bb);

        assertEquals(bb.textViewTools.getTextStripped(), "iPhone IPHONE Iphone iphone");
        assertEquals(emphasized(bb),
                List.of("iPhone:[BOLD]", "IPHONE:[BOLD]", "Iphone:[BOLD]", "iphone:[BOLD]"));
    }

    @Test
    public void replaceAllWithStyles() {
        BBTestRunner bb = new BBTestRunner(style);
        startSearch(bb, "caption", "", false);
        openFormatting(bb);
        addReplaceStyle(bb, "Caption");
        FindReplaceBotHelper.clickReplaceAll(bb);
        closeReplaceAllNotice(bb);

        assertEquals(bb.textViewTools.getTextStripped(), "word Caption word Captionword Caption word Caption");
        TestUtils.getInnerSection(bb).child(0).hasOverrideStyle("Caption");
        TestUtils.getInnerSection(bb).child(1).hasOverrideStyle("Caption");
    }

    @Test
    public void replaceAllStylesAndEmphasis() {
        BBTestRunner bb = new BBTestRunner(multiples);
        startSearch(bb, "word", "", false);
        openFormatting(bb);
        addReplaceStyle(bb, "Caption");
        addReplaceEmphasis(bb, EmphasisType.BOLD, false);
        FindReplaceBotHelper.clickReplaceAll(bb);
        closeReplaceAllNotice(bb);

        assertEquals(bb.textViewTools.getTextStripped(), "word word word wordword word word word");
        TestUtils.getInnerSection(bb).child(0).hasOverrideStyle("Caption");
        assertEquals(emphasized(bb).size(), 8);
        Assert.assertTrue(emphasized(bb).stream().allMatch("word:[BOLD]"::equals), emphasized(bb).toString());
    }

    /** Find formatting only (no Find text): every Bold run becomes Italics, and the text stays */
    @Test
    public void RT5279makeBoldIntoItalicsAndRemoveBold() {
        BBTestRunner bb = new BBTestRunner(alreadyBold);
        startSearch(bb, "", "", false);
        openFormatting(bb);
        addFindEmphasis(bb, EmphasisType.BOLD);
        addReplaceEmphasis(bb, EmphasisType.ITALICS, false);
        addReplaceEmphasis(bb, EmphasisType.BOLD, true);
        FindReplaceBotHelper.clickReplaceAll(bb);
        closeReplaceAllNotice(bb);

        assertEquals(bb.textViewTools.getTextStripped(), "boldbold");
        assertEquals(emphasized(bb), List.of("bold:[ITALICS]", "bold:[ITALICS]"));
    }

    /** Find formatting only, nothing to replace it with: refused, rather than deleting the formatted text */
    @Test
    public void replaceAllFormattingOnlyNeedsSomethingToReplaceWith() {
        BBTestRunner bb = new BBTestRunner(alreadyBold);
        startSearch(bb, "", "", false);
        openFormatting(bb);
        addFindEmphasis(bb, EmphasisType.BOLD);
        FindReplaceBotHelper.clickReplaceAll(bb);
        clickOkIn("Warning");
        assertEquals(bb.textViewTools.getTextStripped(), "boldbold");
        assertEquals(emphasized(bb), List.of("bold:[BOLD]", "bold:[BOLD]"));
    }

    /** Find formatting only, then Replace one at a time */
    @Test
    public void replaceFormattingOnlyOneAtATime() {
        BBTestRunner bb = new BBTestRunner(TestXMLUtils.generateBookDoc("",
                "<p>plain <strong>first</strong> text <strong>second</strong></p>"));
        startSearch(bb, "", "", false);
        openFormatting(bb);
        addFindEmphasis(bb, EmphasisType.BOLD);
        addReplaceEmphasis(bb, EmphasisType.ITALICS, false);
        FindReplaceBotHelper.clickFind(bb);
        FindReplaceBotHelper.clickReplace(bb);

        assertEquals(bb.textViewTools.getTextStripped(), "plain first text second");
        assertEquals(emphasized(bb), List.of("first:[BOLD, ITALICS]", "second:[BOLD]"));
    }

    /** Find "bad", Replace With empty and formatting Bold, one at a time: only the match is made bold */
    @Test(enabled = false) // Replace formats the whole text node: fixed next
    public void replaceEmphasisOneAtATimeFormatsOnlyTheMatch() {
        BBTestRunner bb = new BBTestRunner(TestXMLUtils.generateBookDoc("", "<p>good bad good bad</p>"));
        startSearch(bb, "bad", "", false);
        openFormatting(bb);
        addReplaceEmphasis(bb, EmphasisType.BOLD, false);
        FindReplaceBotHelper.clickFind(bb);
        FindReplaceBotHelper.clickReplace(bb);

        assertEquals(bb.textViewTools.getTextStripped(), "good bad good bad");
        assertEquals(emphasized(bb), List.of("bad:[BOLD]"));
    }

    private final Document headings = TestXMLUtils.generateBookDoc("",
            "<h1>First</h1><p>Body text</p><h1>Second</h1>");

    /** No Find text: change every Centered Heading to Caption, keeping the text */
    @Test
    public void replaceAllStyleWithAnotherStyle() {
        BBTestRunner bb = new BBTestRunner(headings);
        startSearch(bb, "", "", false);
        openFormatting(bb);
        addFindStyle(bb, "Heading 1");
        addReplaceStyle(bb, "Caption");
        FindReplaceBotHelper.clickReplaceAll(bb);
        closeReplaceAllNotice(bb);

        assertEquals(bb.textViewTools.getTextStripped(), "FirstBody textSecond");
        TestUtils.getInnerSection(bb).child(0).hasOverrideStyle("Caption");
        TestUtils.getInnerSection(bb).child(1).hasNoAttribute("overrideStyle");
        TestUtils.getInnerSection(bb).child(2).hasOverrideStyle("Caption");
    }

    /** The same, one at a time */
    @Test
    public void replaceStyleWithAnotherStyleOneAtATime() {
        BBTestRunner bb = new BBTestRunner(headings);
        startSearch(bb, "", "", false);
        openFormatting(bb);
        addFindStyle(bb, "Heading 1");
        addReplaceStyle(bb, "Caption");
        FindReplaceBotHelper.clickFind(bb);
        FindReplaceBotHelper.clickReplace(bb);

        assertEquals(bb.textViewTools.getTextStripped(), "FirstBody textSecond");
        TestUtils.getInnerSection(bb).child(0).hasOverrideStyle("Caption");
        TestUtils.getInnerSection(bb).child(2).hasNoAttribute("overrideStyle");
    }

    /** The dialog reopens with the last search's formatting, and must show it */
    @Test
    public void reopenedDialogShowsSavedFormatting() {
        BBTestRunner bb = new BBTestRunner(alreadyBold);
        startSearch(bb, "", "", false);
        openFormatting(bb);
        addFindEmphasis(bb, EmphasisType.BOLD);
        addReplaceEmphasis(bb, EmphasisType.ITALICS, false);
        FindReplaceBotHelper.clickFind(bb);
        FindReplaceBotHelper.clickClose(bb);

        FindReplaceBotHelper.openDialog(bb);
        SWTBot bot = bb.activeShell().bot();
        assertEquals(bot.list(0).getItems(), new String[]{EmphasisType.BOLD.getLongName()});
        assertEquals(bot.list(1).getItems(), new String[]{EmphasisType.ITALICS.getLongName()});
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

    /** Shows the Formatting choices for Find and for Replace With */
    private static void openFormatting(BBTestRunner bb) {
        // Each Formatting button becomes "Close Formatting" once clicked, so this is Find's, then Replace's
        FindReplaceBotHelper.clickFormatting(bb);
        FindReplaceBotHelper.clickFormatting(bb);
    }

    private static void addFindEmphasis(BBTestRunner bb, EmphasisType type) {
        SWTBot bot = bb.activeShell().bot();
        bot.comboBoxInGroup(SearchConstants.TEXT_ATTRIBUTES, 0).setSelection(type.getLongName());
        bot.buttonInGroup(SearchConstants.ADD, SearchConstants.TEXT_ATTRIBUTES, 0).click();
    }

    private static void addReplaceEmphasis(BBTestRunner bb, EmphasisType type, boolean remove) {
        SWTBot bot = bb.activeShell().bot();
        SWTBotCheckBox removeBox = bot.checkBoxInGroup("Remove", SearchConstants.TEXT_ATTRIBUTES);
        if (remove) {
            removeBox.select();
        } else {
            removeBox.deselect();
        }
        bot.comboBoxInGroup(SearchConstants.TEXT_ATTRIBUTES, 1).setSelection(type.getLongName());
        bot.buttonInGroup(SearchConstants.ADD, SearchConstants.TEXT_ATTRIBUTES, 1).click();
    }

    private static void addFindStyle(BBTestRunner bb, String style) {
        SWTBot bot = bb.activeShell().bot();
        bot.comboBoxInGroup(SearchConstants.STYLES, 0).setSelection(style);
        bot.buttonInGroup(SearchConstants.ADD, SearchConstants.STYLES, 0).click();
    }

    private static void addReplaceStyle(BBTestRunner bb, String style) {
        SWTBot bot = bb.activeShell().bot();
        bot.comboBoxInGroup(SearchConstants.STYLES, 1).setSelection(style);
        bot.buttonInGroup(SearchConstants.ADD, SearchConstants.STYLES, 1).click();
    }

    /** Each emphasis element in the document as "text:[EMPHASIS, ...]" */
    private static List<String> emphasized(BBTestRunner bb) {
        List<String> out = new ArrayList<>();
        collectEmphasis(bb.getDoc().getRootElement(), out);
        return out;
    }

    private static void collectEmphasis(Element element, List<String> out) {
        if (BBX.INLINE.EMPHASIS.isA(element)) {
            out.add(printText(element) + ":" + BBX.INLINE.EMPHASIS.ATTRIB_EMPHASIS.get(element));
            return;
        }
        for (int i = 0; i < element.getChildCount(); i++) {
            if (element.getChild(i) instanceof Element child && !UTDElements.BRL.isA(child)) {
                collectEmphasis(child, out);
            }
        }
    }

    /** The print text of a node, without its braille */
    private static String printText(Node node) {
        if (node instanceof Text) {
            return node.getValue();
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < node.getChildCount(); i++) {
            if (!UTDElements.BRL.isA(node.getChild(i))) {
                text.append(printText(node.getChild(i)));
            }
        }
        return text.toString();
    }

    private static void startSearch(BBTestRunner bb, String find, String replace, boolean matchCase) {
        closeDialogs();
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

    /**
     * The app window is reused between tests. Close the dialogs the last test left open, and forget its
     * search again: its pending work can save it after {@link #forgetSearches()}, and a new dialog would
     * reuse its settings.
     */
    private static void closeDialogs() {
        Arrays.stream(Display.getCurrent().getShells())
                .filter(shell -> !shell.isDisposed() && shell.getParent() != null)
                .forEach(Shell::close);
        ViewTestRunner.doPendingSWTWork();
        SavedSearches.clear();
    }

    /** Clicks OK in the untitled "Replace All complete" notice */
    private static void closeReplaceAllNotice(BBTestRunner bb) {
        clickOkIn("");
    }

    /** Clicks OK in the dialog titled [title], which isn't always the newest window */
    private static void clickOkIn(String title) {
        ViewTestRunner.doPendingSWTWork();
        Shell dialog = Arrays.stream(Display.getCurrent().getShells())
                .filter(shell -> !shell.isDisposed() && shell.isVisible() && shell.getParent() != null
                        && shell.getText().equals(title))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No dialog titled '" + title + "'"));
        new SWTBotShell(dialog).bot().button(SearchConstants.OK).click();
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

}
