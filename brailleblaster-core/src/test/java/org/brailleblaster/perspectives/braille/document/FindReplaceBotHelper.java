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
}
