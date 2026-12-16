/*
 * Copyright (C) 2025-2026 American Printing House for the Blind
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
package org.brailleblaster.ebraille.bbx2html

import nu.xom.Document
import nu.xom.Element
import org.brailleblaster.bbx.BBX
import org.brailleblaster.utd.properties.UTDElements
import org.brailleblaster.utils.xml.BB_NS
import org.jsoup.Jsoup
import org.jsoup.nodes.Node

object BBX2HTML {
    private val FALLBACK_TEMPLATE = """
            <!DOCTYPE html>
            <html xmlns="http://www.w3.org/1999/xhtml" xml:lang="en" lang="en">
            <head></head>
            <body></body>
            </html>
        """.trimIndent()
    /**
     * Converts one BBX volume to an eBraille content document. [title] (in braille) goes in the
     * head and [language] (a BCP 47 tag) on the root element. Images come out as `img` elements
     * that name their BBX source in [IMAGE_SOURCE_ATTRIBUTE]; the packager turns those into files.
     */
    fun convertBbxToHtml(document: Document, title: String? = null, language: String? = null): org.jsoup.nodes.Document {
        val bbxRoot = requireNotNull(document.rootElement) { "BBX document must have a root element" }
        require(bbxRoot.namespaceURI == BB_NS && bbxRoot.localName == "bbdoc") { "Document must be a BBX document." }
        val template = javaClass.getResourceAsStream("/org/brailleblaster/ebraille/document_template.html")?.bufferedReader(Charsets.UTF_8)?.readText() ?: FALLBACK_TEMPLATE
        val htmlDoc = Jsoup.parse(template)
        title?.let { htmlDoc.title(it) }
        language?.let { htmlDoc.selectFirst("html")?.attr("lang", it)?.attr("xml:lang", it) }
        htmlDoc.body().appendChildren(bbxRoot.childElements.filter { BBX.SECTION.ROOT.isA(it) }.flatMap { it.processChildren() })
        htmlDoc.body().resolveSourceIds()
        return htmlDoc
    }
}

/**
 * Marks where a print book's `id` was: the conversion can't yet tell which ids a link points at, so
 * every one is marked and [resolveSourceIds] keeps only those.
 */
internal const val SOURCE_ID = "data-bb-source-id"

/** Gives [element] the source `id` of [source], unless it already has one. */
internal fun <T : org.jsoup.nodes.Node> T.withSourceId(source: Element): T = apply {
    val id = source.getAttributeValue("id")
    if (this is org.jsoup.nodes.Element && !id.isNullOrBlank() && !hasAttr(SOURCE_ID)) attr(SOURCE_ID, id)
}

/**
 * Turns the source ids that a link in [this] points at into ids, and drops the rest along with the spans
 * made only to hold them. Then a link to an id the document doesn't have keeps its text but stops being a
 * link, so no link is broken.
 */
internal fun org.jsoup.nodes.Element.resolveSourceIds() {
    val targets = select("a[href^=\"#\"]").map { it.attr("href").substring(1) }.toSet()
    val used = select("[id]").map { it.id() }.toMutableSet()
    select("[$SOURCE_ID]").forEach { e ->
        val id = e.attr(SOURCE_ID)
        e.removeAttr(SOURCE_ID)
        when {
            id in targets && e.id().isEmpty() && used.add(id) -> e.id(id)
            e.normalName() == "span" && e.attributesSize() == 0 -> e.unwrap()
        }
    }
    select("a[href^=\"#\"]").filter { it.attr("href").substring(1) !in used }.forEach { it.unwrap() }
}

/** The style translation resolved, or the one saved: numbered prose leaves its blocks without a resolved one. */
internal val Element.style: String?
    get() = getAttributeValue(UTDElements.UTD_STYLE_ATTRIB) ?: BBX._ATTRIB_OVERRIDE_STYLE.getOptional(this).orElse(null)

internal fun Element.processChildren(): Collection<Node> = childElements.flatMap { it.processElement() }

/** This element, written as one of a section's or container's children. */
internal fun Element.processElement(): Collection<Node> = when (BBX.getTypeOrNull(this)) {
    BBX.SECTION -> processSection()
    BBX.CONTAINER -> processContainer()
    BBX.BLOCK -> processBlock()
    // An image outside any block: the image, then its description as a paragraph
    else -> if (BBX.SPAN.IMAGE.isA(this)) listOfNotNull(imageElement()) + processParagraph() else processChildren()
}.also { it.firstOrNull()?.withSourceId(this) }

private fun Element.processSection(): Collection<Node> = processChildren()

