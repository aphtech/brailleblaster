/*
 * Copyright (C) 2026 American Printing House for the Blind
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
package org.brailleblaster.ebraille

import org.brailleblaster.ebraille.bbx2html.nestingDepths
import org.brailleblaster.utd.ITranslationEngine
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

private data class ElementRef(val path: String, val element: Element)

private val HEADINGS_LEVEL_MAP = mapOf("h1" to 0, "h2" to 1, "h3" to 2, "h4" to 3, "h5" to 4, "h6" to 5)

private val ID_RANGE = 0..Long.MAX_VALUE

private const val PAGE_BREAKS = """span[role="doc-pagebreak"]"""

// The classes of a box's div, as BBX2HTML writes it
private val BOX_CLASSES = setOf("box", "full-box")

/** A heading in a box or an aside heads a sidebar, not a part of the book, so the contents leave it out. */
private fun Element.isInBox(): Boolean = parents().any { it.tagName() == "aside" || it.tagName() == "div" && it.classNames().any(BOX_CLASSES::contains) }

private class IdGenerator {
    private val generatorMap = mutableMapOf<String, Iterator<Long>>()
    fun nextId(path: String): Long = generatorMap.getOrPut(path) { ID_RANGE.iterator() }.next()
}
object NavigationHtml {
    private val FALLBACK_TEMPLATE = """
            <!DOCTYPE html>
            <html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
            <head>
              <meta charset="UTF-8"/>
              <link rel="publication" href="package.opf" type="application/oebps-package+xml"/>
            </head>
            <body></body>
            </html>
        """.trimIndent()
    fun createNavigationHtml(docs: Iterable<XHtmlItem>, title: String, translationEngine: ITranslationEngine, language: String? = null): Document {
        val titleBrl: String = translateToBraille(title, translationEngine)
        val template = javaClass.getResourceAsStream("/org/brailleblaster/ebraille/index_template.html")?.bufferedReader(Charsets.UTF_8)?.readText() ?: FALLBACK_TEMPLATE
        val html = Jsoup.parse(template)
        html.title(title)
        language?.let { html.selectFirst("html")?.attr("lang", it)?.attr("xml:lang", it) }
        html.body().appendChild(Element("h1").appendText(titleBrl))
        html.body().appendChild(createHeadingsList(docs, titleBrl, headingBrl = translateToBraille("Table of contents", translationEngine)))
        // A navigation list may not be empty, so a book without print pages has no page list
        if (docs.any { it.document.selectFirst(PAGE_BREAKS) != null }) {
            html.body().appendChild(createPageList(docs, headingBrl = translateToBraille("List of pages", translationEngine)))
        }
        return html
    }
    private fun createHeadingsList(docs: Iterable<XHtmlItem>, titleBrl: String, headingBrl: String = "⠠⠞⠁⠼ ⠷ ⠒⠞⠢⠞⠎"): Element = Element("nav").attr("role", "doc-toc").attr("aria-label", "Contents").attr("epub:type", "toc").appendChild(Element("h2").appendText(headingBrl)).apply {
        val idGenerator = IdGenerator()
        val headings = docs.flatMap { doc -> doc.document.select(HEADINGS_LEVEL_MAP.keys.joinToString(separator = ", ")).filterNot { it.isInBox() }.map {
            if (it.id().isEmpty()) {
                it.id("h_${idGenerator.nextId(doc.path)}")
            }
            ListItem(ElementRef(doc.path, it), HEADINGS_LEVEL_MAP.getOrDefault(it.tagName(), 0))
        } }
        val depths = nestingDepths(headings.map { it.level })
        val entries = headings.zip(depths) { heading, depth -> heading.copy(level = depth) }
        val contents = entries.toHtml(level = 0, containerFactory = { Element("ol") }, itemFactory = { listOf(Element("li").appendChild(Element("a").attr("href", "${it.element.path}#${it.element.element.id()}").appendText(it.element.element.text()))) })
        // A navigation list may not be empty, so a book without headings has one entry for the whole book
        if (entries.isEmpty()) docs.firstOrNull()?.let {
            contents.appendChild(Element("li").appendChild(Element("a").attr("href", it.path).appendText(titleBrl)))
        }
        appendChild(contents)
    }
    private fun createPageList(docs: Iterable<XHtmlItem>, headingBrl: String = "⠠⠇⠊⠌ ⠷ ⠏⠁⠛⠑⠎"): Element = Element("nav").attr("role", "doc-pagelist").attr("epub:type", "page-list").attr("aria-label", "Page list").attr("hidden", "").appendChild(Element("h2").appendText(headingBrl)).apply {
        val idGenerator = IdGenerator()
        val pages = docs.flatMap { doc -> doc.document.select(PAGE_BREAKS).map {
            if (it.id().isEmpty()) {
                it.id("page_${idGenerator.nextId(doc.path)}")
            }
            ListItem(level = 0, element = ElementRef(doc.path, it))
        } }
        // eBraille 1.0 §8.3.2: the print page number goes in the title attribute, the link text is the braille page number
        appendChild(pages.toHtml(level = 0, containerFactory = { Element("ol") }, itemFactory = { listOf(Element("li").appendChild(Element("a").attr("href", "${it.element.path}#${it.element.element.id()}").attr("title", it.element.element.attr("aria-label")).appendText(it.element.element.text())))}))
    }
}
