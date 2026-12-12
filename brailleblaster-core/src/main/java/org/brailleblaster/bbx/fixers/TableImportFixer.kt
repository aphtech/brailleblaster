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
package org.brailleblaster.bbx.fixers

import nu.xom.Attribute
import nu.xom.Document
import nu.xom.Element
import nu.xom.Node
import nu.xom.Text
import org.brailleblaster.bbx.BBX
import org.brailleblaster.bbx.fixers2.ImportFixerCommon
import org.brailleblaster.math.mathml.MathModuleUtils
import org.brailleblaster.utd.exceptions.UTDInterruption
import org.brailleblaster.utd.internal.xml.FastXPath
import org.brailleblaster.utd.internal.xml.XMLHandler
import org.brailleblaster.utd.utils.TableUtils
import org.brailleblaster.utd.utils.TableUtils.TableTypes
import org.brailleblaster.utils.xom.childNodes
import org.slf4j.LoggerFactory

class TableImportFixer : AbstractFixer() {
    override fun fix(matchedNode: Node) {
        BBX.CONTAINER.TABLE.assertIsA(matchedNode)
        val table = matchedNode as Element
        BBX._ATTRIB_FIXER_TODO.assertAndDetach(BBX.FixerTodo.TABLE_SIZE, table)
        // If a TABLETN container immediately precedes this table (added by the
        // tabletn parserMap entry), copy the format attribute and skip
        // auto-detection — the source document already declared the type.
        // AutoTableFormatter will do additional checking on types regardless to ensure table validity.
        val tableIndex = table.parent?.indexOf(table) ?: -1
        if (tableIndex > 0) {
            val prevSibling = table.parent.getChild(tableIndex - 1)
            if (prevSibling is Element && BBX.CONTAINER.TABLETN.isA(prevSibling)) {
                //Check if TableTN has a format attribute. If so, copy it to the table.
                val format = prevSibling.getAttribute("format")
                if (format != null){
                    //Should be simple, linear, listed, or stairstep
                    if (listOf("simple", "linear", "listed", "stairstep").contains(format.value)) {
                        try {
                            table.addAttribute(Attribute("format", format.value))
                            stripUnusedCellElements(table)
                            return
                        }
                        catch (e: Exception) {
                            throw RuntimeException("Can't cleanup table cell contents formatted as ${format.value}", e)
                        }
                    }
                }
                //Otherwise, proceed with detection as usual.
            }
        }

        // Cells only containing spaces may cause errors when translating
        // We must do it before trying to detect the table type because type detection uses translation.
        XMLHandler.childrenRecursiveNodeVisitor(table) {
            // Not sure if this stripping of spaces is wise
            // Certainly should not be done for MathML.
            if (it is Text && it.value.isBlank() && !MathModuleUtils.isMath(it)) {
                it.value = ""
            }
            false
        }
        // A table of one row or one column is still a table in print: it stays one, and the braille
        // formatter lays it out as a listed table
        if (!isSingleRowOrColumn(table) && detectTableTypeUntranslated(table) == TableTypes.NONTABLE) {
            log.trace("Table is too big, stripping table elements")
            try {
                stripTable(table)
            } catch (e: Exception) {
                throw RuntimeException("Cannot strip non-table table element", e)
            }
        } else {
            try {
                stripUnusedCellElements(table)
            } catch (e: Exception) {
                throw RuntimeException("Can't cleanup table cell contents", e)
            }
        }
    }

    companion object {
        private val log = LoggerFactory.getLogger(TableImportFixer::class.java)

        /** Whether [table] has cells, all in one row or all in one column. */
        internal fun isSingleRowOrColumn(table: Element): Boolean {
            val cellsPerRow = table.childElements.filter { BBX.CONTAINER.TABLE_ROW.isA(it) }
                .map { row -> row.childElements.count { isCell(it) } }
                .filter { it > 0 }
            return cellsPerRow.isNotEmpty() && (cellsPerRow.size == 1 || cellsPerRow.all { it == 1 })
        }

        private fun isCell(element: Element): Boolean = BBX.BLOCK.TABLE_CELL.isA(element) ||
                (BBX._ATTRIB_FIXER_TODO.has(element) && BBX._ATTRIB_FIXER_TODO[element] == BBX.FixerTodo.TABLE_CELL_REAL)

        /**
         * Detect table type when given table has no braille, without changing the
         * source document with table copies
         */
        fun detectTableTypeUntranslated(table: Element): TableTypes {
            BBX.CONTAINER.TABLE.assertIsA(table)
            val utdMan = ImportFixerCommon.UTD_MANAGER
            var doc: Document
            /*
            Issue #4780: Opening other documents can cause our UTD formatter thread to get interrupted.
            So keep trying and the formatter will stop or the Notify dialog will block user input
            TODO: They shouldn't be connected in the first place
            */
            // Set maximum retry limit to prevent infinite looping
            var retries = 10
            while (true) {
                doc = BBX.newDocument()
                doc.rootElement.appendChild(BBX.SECTION.ROOT.create())
                val root = BBX.getRoot(doc)
                root.appendChild(table.copy() as Element)

                //Translate for table type detection
                doc = try {
                    utdMan.engine.translateAndFormatDocument(doc)
                } catch (e: UTDInterruption) {
                    retries--
                    if (retries <= 0) {
                        throw RuntimeException(
                            "Something is preventing translation and formatting, please try again.",
                            e
                        )
                    }
                    continue
                }
                break
            }
            val tableForDetection = BBX.getRoot(doc).childElements[0]
            BBX.CONTAINER.TABLE.assertIsA(tableForDetection)
            return TableUtils.detectType(
                tableForDetection,
                utdMan.engine.styleMap,
                utdMan.engine.brailleSettings,
                utdMan.engine.pageSettings
            )
        }

        /**
         *
         */
        fun stripUnusedCellElements(bbxTable: Element) {
            movePageNumsBeforeTable(bbxTable)
            for (curRow in bbxTable.childElements) {
                if (BBX.CONTAINER.TABLE_ROW.isA(curRow)) {
                    for (curCell in curRow.childElements.filter {
                        BBX._ATTRIB_FIXER_TODO.has(it)
                                && BBX._ATTRIB_FIXER_TODO[it] == BBX.FixerTodo.TABLE_CELL_REAL
                    }) {
                        BBX.transform(curCell, BBX.BLOCK.TABLE_CELL)
                        BBX._ATTRIB_FIXER_TODO.assertAndDetach(BBX.FixerTodo.TABLE_CELL_REAL, curCell)
                        for (curCellChild in curCell.childElements) {
                            doUnwrap(curCellChild, curCell)
                        }
                    }
                }
            }
        }

        /**
         * A print page that starts inside a table: flattening the cell would turn its page number into
         * cell text ("R43Lithium"), and the braille formatter can't place a page change inside a table.
         * Each one becomes a page number block before the table, in order.
         */
        private fun movePageNumsBeforeTable(bbxTable: Element) {
            val parent = bbxTable.parent ?: return
            FastXPath.descendant(bbxTable).filterIsInstance<Element>()
                .filter { BBX.SPAN.PAGE_NUM.isA(it) || BBX.BLOCK.PAGE_NUM.isA(it) }
                .toList()
                .forEach { pageNum ->
                    pageNum.detach()
                    if (BBX.SPAN.PAGE_NUM.isA(pageNum)) BBX.transform(pageNum, BBX.BLOCK.PAGE_NUM)
                    parent.insertChild(pageNum, parent.indexOf(bbxTable))
                }
        }

        /** A link from the print book (`a href`), which import keeps as a span. */
        private fun isLink(element: Element): Boolean =
            BBX.SPAN.OTHER.isA(element) && BBX._ATTRIB_ORIGINAL_ELEMENT.getOptional(element).orElse(null) == "a" &&
                element.getAttribute("href") != null

        /**
         * Flattens [curElement] into [cell]. An id on an element that goes moves to the cell, when the cell has
         * none, so a link to it (a table footnote) still finds the cell.
         */
        private fun doUnwrap(curElement: Element, cell: Element) {
            // An image has no children, so it would be removed below: keep it in the cell. A link keeps its target,
            // and a superscript or subscript its level.
            if (BBX.INLINE.isA(curElement) || BBX.SPAN.IMAGE.isA(curElement) || isLink(curElement) ||
                BBX.SPAN.SUPERSCRIPT.isA(curElement) || BBX.SPAN.SUBSCRIPT.isA(curElement)) {
                return
            }
            curElement.getAttribute("id")?.let { id ->
                if (cell.getAttribute("id") == null) {
                    id.detach()
                    cell.addAttribute(id)
                }
            }
            if (BBX._ATTRIB_FIXER_TODO.has(curElement)
                && BBX._ATTRIB_FIXER_TODO[curElement] == BBX.FixerTodo.LINE_BREAK
            ) {
                //Do not allow line breaks to duplicate table cells
                curElement.parent.replaceChild(curElement, Text(" "))
                return
            }
            // Could there be elements we need to retain which have no child nodes?
            if (curElement.childCount == 0) {
                curElement.detach()
                return
            }
            val nextNode = XMLHandler.nextSiblingNode(curElement)
            val needsSpace =
                (BBX.BLOCK.isA(curElement) || BBX.CONTAINER.isA(curElement)) && nextNode != null && (BBX.BLOCK.isA(
                    nextNode
                ) || BBX.CONTAINER.isA(nextNode))
            for (childElement in curElement.childElements) {
                doUnwrap(childElement, cell)
            }
            val parent = curElement.parent
            val lastChild = curElement.childNodes.lastOrNull()
            XMLHandler.unwrapElement(curElement)
            if (needsSpace) {
                parent.insertChild(Text(" "), if (lastChild != null) parent.indexOf(lastChild) + 1 else 0)
            }
        }

        /**
         * Removes all table elements leaving the table cell children
         *
         * @param bbxTable
         * @return List of elements (blocks and maybe containers) that were under the table cell
         */
        fun stripTable(bbxTable: Element): List<Element> {
            BBX.CONTAINER.TABLE.assertIsA(bbxTable)
            val cells: MutableList<Element> = ArrayList()
            for (curRow in bbxTable.childElements) {
                if (BBX.CONTAINER.TABLE_ROW.isA(curRow)) {
                    cells.addAll(curRow.childElements)
                    XMLHandler.unwrapElement(curRow)
                }
            }
            XMLHandler.unwrapElement(bbxTable)
            for (cell in cells) {
                if (BBX.BLOCK.isA(cell)) {
                    BBX.transform(cell, BBX.BLOCK.DEFAULT)
                }
            }
            return cells
        }
    }
}