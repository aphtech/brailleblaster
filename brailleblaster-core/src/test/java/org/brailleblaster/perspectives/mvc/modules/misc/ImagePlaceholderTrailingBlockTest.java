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
package org.brailleblaster.perspectives.mvc.modules.misc;

import nu.xom.Element;
import nu.xom.Node;
import org.brailleblaster.GuiTest;
import org.brailleblaster.perspectives.braille.mapping.elements.TextMapElement;
import org.brailleblaster.perspectives.braille.stylers.ImagePlaceholderHandler;
import org.brailleblaster.testrunners.BBTestRunner;
import org.brailleblaster.testrunners.TestXMLUtils;
import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertFalse;
import static org.testng.Assert.assertNotNull;
import static org.testng.Assert.assertTrue;

@GuiTest
public class ImagePlaceholderTrailingBlockTest {
    private static final String PILCROW = "\u00b6";
    private static final String IMAGE_PATH = "image.png";
    private static final String ALT_TEXT = "Alt text";

    private static void insertPlaceholder(BBTestRunner test, int lines) {
        new ImagePlaceholderHandler(test.manager, test.manager.getViewInitializer(), test.manager.getMapList())
                .insertNewImagePlaceholder(lines, IMAGE_PATH, ALT_TEXT);
    }

    private static int placeholderCount(BBTestRunner test) {
        return test.getDoc().query("//*[@*[local-name() = 'skipLines']]").size();
    }

    @Test
    public void placeholderAtEndOfDocumentGetsBodyTextBlockWithCaret() {
        BBTestRunner test = new BBTestRunner(TestXMLUtils.generateBookDoc("", "<p>First</p><p>Second</p>"));
        test.textViewTools.navigateToText("Second");
        test.textViewTools.navigateToEndOfLine();

        insertPlaceholder(test, 10);

        assertEquals(placeholderCount(test), 1);
        Element trailing = (Element) test.getDoc().query("//*[@newPagePlaceholder]").get(0);
        assertTrue(trailing.getValue().contains(PILCROW), "Trailing block should hold a pilcrow");
        assertEquals(test.getStyle(trailing).getName(), "Body Text");

        TextMapElement current = test.manager.getMapList().getCurrent();
        Node currentParent = current.getNodeParent();
        assertNotNull(currentParent);
        assertEquals(currentParent, trailing, "Caret should be in the new trailing block");
    }

    @Test
    public void placeholderBetweenBlocksAddsNoTrailingBlock() {
        BBTestRunner test = new BBTestRunner(TestXMLUtils.generateBookDoc("",
                "<p>First</p><p>Second</p><p>Third</p>"));
        test.textViewTools.navigateToText("First");
        test.textViewTools.navigateToEndOfLine();

        insertPlaceholder(test, 5);

        assertEquals(placeholderCount(test), 1);
        assertFalse(test.getDoc().toXML().contains(PILCROW), "No trailing block should be added mid-document");
    }

    @Test
    public void trailingPlaceholderDoesNotForcePageBreak() {
        BBTestRunner test = new BBTestRunner(TestXMLUtils.generateBookDoc("", "<p>First</p><p>Second</p>"));
        test.textViewTools.navigateToText("Second");
        test.textViewTools.navigateToEndOfLine();

        insertPlaceholder(test, 20);

        assertEquals(test.getDoc().query("//*[@*[local-name() = 'newPagesAfter']]").size(), 0,
                "Trailing block should flow on the same page instead of forcing a page break");
    }
}
