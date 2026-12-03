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

import org.brailleblaster.search.SearchConstants;
import org.brailleblaster.testrunners.BBTestRunner;
import org.brailleblaster.testrunners.ViewTestRunner;
import org.eclipse.swt.SWT;
import org.eclipse.swtbot.swt.finder.SWTBot;
import org.eclipse.swtbot.swt.finder.widgets.SWTBotCheckBox;
import org.eclipse.swtbot.swt.finder.widgets.SWTBotShell;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.brailleblaster.bbx.BBX;
import org.brailleblaster.search.SavedSearches;
import org.brailleblaster.utd.properties.EmphasisType;
import org.brailleblaster.utd.properties.UTDElements;
import nu.xom.Element;
import nu.xom.Node;
import nu.xom.Text;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class FindReplaceBotHelper {
    /**
     * The newest dialog. Not TestUtils.refreshReturnActiveBot: its focus hack focuses the style pane, which moves
     * the editor caret to the start and loses the found text.
     */
    private static SWTBot bot(BBTestRunner bb) {
        ViewTestRunner.doPendingSWTWork();
        return bb.activeShell().bot();
    }

    public static void modifyReplace(BBTestRunner bb) {
        bot(bb).buttonInGroup(SearchConstants.MODIFY, SearchConstants.REPLACE).click();
    }

    public static void modifyFind(BBTestRunner bb) {
        bot(bb).buttonInGroup(SearchConstants.MODIFY, SearchConstants.FIND).click();
    }

    public static void resetReplace(BBTestRunner bb) {
        bot(bb).buttonInGroup(SearchConstants.RESET, SearchConstants.REPLACE).click();
    }

    public static void done(BBTestRunner bb) {
        bot(bb).button(SearchConstants.DONE).click();
    }

    public static void clickFormatting(BBTestRunner bb) {
        bot(bb).button(SearchConstants.FORMATTING).click();
    }

    public static void openDialog(BBTestRunner bb) {
        bb.textViewTools.pressShortcut(SWT.CTRL, 'f');
    }

    /** The dialog's Find Next button */
    public static void clickFind(BBTestRunner bb) {
        bot(bb).button(SearchConstants.FIND_NEXT).click();
    }

    public static void clickDirectionUp(BBTestRunner bb) {
        bot(bb).radio(SearchConstants.UP).click();
    }

    public static void clickDirectionDown(BBTestRunner bb) {
        bot(bb).radio(SearchConstants.DOWN).click();
    }

    public static void clickReplaceAll(BBTestRunner bb) {
        bot(bb).button(SearchConstants.REPLACE_ALL).click();
    }

    public static void clickReplace(BBTestRunner bb) {
        bot(bb).button(SearchConstants.REPLACE_FIND).click();
    }

    public static void addTextAttributes(BBTestRunner bb) {
        bot(bb).radioInGroup(SearchConstants.ADD, SearchConstants.TEXT_ATTRIBUTES).click();
    }

    public static void removeTextAttributes(BBTestRunner bb) {
        bot(bb).radioInGroup(SearchConstants.REMOVE, SearchConstants.TEXT_ATTRIBUTES).click();
    }

    public static void addStylesAndContainers(BBTestRunner bb) {
        bot(bb).radioInGroup(SearchConstants.ADD, SearchConstants.STYLES_AND_CONTAINERS).click();
    }

    public static void checkMatchCase(BBTestRunner bb) {
        bot(bb).checkBox(SearchConstants.MATCH_CASE).click();
    }

    public static void clickOk(BBTestRunner bb) {
        bot(bb).button(SearchConstants.OK).click();
    }

    public static void clickReset(BBTestRunner bb) {
        bot(bb).button(SearchConstants.RESET).click();
    }

    public static void clickClose(BBTestRunner bb) {
        bot(bb).button(SearchConstants.CLOSE).click();
    }

    /** Shows the Formatting choices for Find and for Replace With */
    public static void openFormatting(BBTestRunner bb) {
        // Each Formatting button becomes "Close Formatting" once clicked, so this is Find's, then Replace's
        clickFormatting(bb);
        clickFormatting(bb);
    }

    public static void addFindEmphasis(BBTestRunner bb, EmphasisType type) {
        SWTBot bot = bb.activeShell().bot();
        bot.comboBoxInGroup(SearchConstants.TEXT_ATTRIBUTES, 0).setSelection(type.getLongName());
        bot.buttonInGroup(SearchConstants.ADD, SearchConstants.TEXT_ATTRIBUTES, 0).click();
    }

    public static void addReplaceEmphasis(BBTestRunner bb, EmphasisType type, boolean remove) {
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

    public static void addFindStyle(BBTestRunner bb, String style) {
        SWTBot bot = bb.activeShell().bot();
        bot.comboBoxInGroup(SearchConstants.STYLES, 0).setSelection(style);
        bot.buttonInGroup(SearchConstants.ADD, SearchConstants.STYLES, 0).click();
    }

    public static void addReplaceStyle(BBTestRunner bb, String style) {
        SWTBot bot = bb.activeShell().bot();
        bot.comboBoxInGroup(SearchConstants.STYLES, 1).setSelection(style);
        bot.buttonInGroup(SearchConstants.ADD, SearchConstants.STYLES, 1).click();
    }

    /** Each emphasis element in the document as "text:[EMPHASIS, ...]" */
    public static List<String> emphasized(BBTestRunner bb) {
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

    public static void startSearch(BBTestRunner bb, String find, String replace, boolean matchCase) {
        closeDialogs();
        openDialog(bb);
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

    /**
     * The app window is reused between tests. Close the dialogs the last test left open, and forget its
     * search again: its pending work can save it after a test's @BeforeMethod, and a new dialog would
     * reuse its settings.
     */
    public static void closeDialogs() {
        Arrays.stream(Display.getCurrent().getShells())
                .filter(shell -> !shell.isDisposed() && shell.getParent() != null)
                .forEach(Shell::close);
        ViewTestRunner.doPendingSWTWork();
        SavedSearches.clear();
    }

    /** Clicks OK in the untitled "Replace All complete" notice */
    public static void closeReplaceAllNotice(BBTestRunner bb) {
        clickOkIn("");
    }

    /** Clicks OK in the dialog titled [title], which isn't always the newest window */
    public static void clickOkIn(String title) {
        ViewTestRunner.doPendingSWTWork();
        Shell dialog = Arrays.stream(Display.getCurrent().getShells())
                .filter(shell -> !shell.isDisposed() && shell.isVisible() && shell.getParent() != null
                        && shell.getText().equals(title))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No dialog titled '" + title + "'"));
        new SWTBotShell(dialog).bot().button(SearchConstants.OK).click();
        ViewTestRunner.doPendingSWTWork();
    }

    /** True when a "Word Not Found" or "End of Document" notice is open: the search has run out */
    public static boolean searchEnded() {
        ViewTestRunner.doPendingSWTWork();
        return Arrays.stream(Display.getCurrent().getShells())
                .anyMatch(shell -> !shell.isDisposed() && shell.isVisible() && shell.getParent() != null
                        && (shell.getText().equals(SearchConstants.WORD_NOT_FOUND)
                        || shell.getText().equals(SearchConstants.END_DOC_SHELL)));
    }

    /** Find Next, then Replace until the search runs out (at most [max] times) */
    public static void replaceUntilDone(BBTestRunner bb, int max) {
        clickFind(bb);
        for (int i = 0; i < max && !searchEnded(); i++) {
            clickReplace(bb);
        }
        if (!searchEnded()) {
            throw new AssertionError("Replace didn't reach the end after " + max + " replacements");
        }
    }

    /** Replace All, then close its notice if it showed one */
    public static void replaceAllAndClose(BBTestRunner bb) {
        clickReplaceAll(bb);
        ViewTestRunner.doPendingSWTWork();
        Arrays.stream(Display.getCurrent().getShells())
                .filter(shell -> !shell.isDisposed() && shell.isVisible() && shell.getParent() != null
                        && shell.getText().isEmpty())
                .findFirst()
                .ifPresent(notice -> new SWTBotShell(notice).bot().button(SearchConstants.OK).click());
        ViewTestRunner.doPendingSWTWork();
    }

    /** The document's print text, emphasis and block override styles, for comparing two results */
    public static String summary(BBTestRunner bb) {
        List<String> styles = new ArrayList<>();
        collectStyles(bb.getDoc().getRootElement(), styles);
        return bb.textViewTools.getTextStripped() + " | emphasis " + emphasized(bb) + " | styles " + styles
                + " | braille " + bb.brailleViewTools.getTextStripped();
    }

    private static void collectStyles(Element element, List<String> out) {
        if (BBX.BLOCK.isA(element)) {
            // White space at the end of a paragraph isn't shown in print or braille. Replace All's
            // reformatting drops it and Replace's keeps it, so it isn't compared.
            out.add(printText(element).stripTrailing() + ":"
                    + BBX._ATTRIB_OVERRIDE_STYLE.getOptional(element).orElse("-"));
        }
        for (int i = 0; i < element.getChildCount(); i++) {
            if (element.getChild(i) instanceof Element child && !UTDElements.BRL.isA(child)) {
                collectStyles(child, out);
            }
        }
    }

    /**
     * Runs the same search on two copies of [doc]: Replace until the end on one, Replace All on the
     * other. Checks that they give the same document, and returns its summary.
     */
    public static String replaceAndReplaceAllAgree(nu.xom.Document doc, java.util.function.Consumer<BBTestRunner> setUp) {
        BBTestRunner one = new BBTestRunner(doc);
        setUp.accept(one);
        replaceUntilDone(one, 50);
        String byReplace = summary(one);

        BBTestRunner all = new BBTestRunner(doc);
        setUp.accept(all);
        replaceAllAndClose(all);
        String byReplaceAll = summary(all);

        org.testng.Assert.assertEquals(byReplaceAll, byReplace, "Replace All and Replace differ");
        return byReplaceAll;
    }
}
