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

import nu.xom.Element
import org.brailleblaster.archiver2.BbzResources
import org.brailleblaster.bbx.BBX
import org.brailleblaster.utd.internal.xml.FastXPath

/** Names the image's source as the BBX gives it, until the packager stores the file. */
const val IMAGE_SOURCE_ATTRIBUTE = "data-bb-src"

/** Print alt text for the packager to translate, from an image placeholder. */
const val IMAGE_ALT_ATTRIBUTE = "data-bb-alt"

/** Marks an image whose description follows it as text, so its alt text can stay empty. */
const val IMAGE_DESCRIBED_ATTRIBUTE = "data-bb-described"

/** An `img` for an image span or group with a source, or null. */
internal fun Element.imageElement(): org.jsoup.nodes.Element? =
    BbzResources.sourceOf(this)?.let { source ->
        img(source, alt = null, described = value.isNotBlank())
    }

/** An `img` for an image placeholder with an image file, or null. */
internal fun Element.placeholderImageElement(): org.jsoup.nodes.Element? =
    BbzResources.placeholderSourceOf(this)?.let { source ->
        img(
            source,
            alt = BBX.BLOCK.IMAGE_PLACEHOLDER.ATTRIB_ALT_TEXT.getAttribute(this)?.value?.takeIf { it.isNotBlank() },
            described = value.isNotBlank(),
        )
    }

/**
 * How many images in [doc] have neither a description nor alt text: in an eBraille file each is only "image".
 * Alt text counts, as import writes it as a transcriber's note after the image.
 */
fun undescribedImages(doc: nu.xom.Document): Int = FastXPath.descendant(doc).filterIsInstance<Element>().count { image ->
    val source = when {
        BBX.CONTAINER.IMAGE.isA(image) || BBX.SPAN.IMAGE.isA(image) -> BbzResources.sourceOf(image)
        BBX.BLOCK.IMAGE_PLACEHOLDER.isA(image) -> BbzResources.placeholderSourceOf(image)
        else -> null
    }
    val alt = image.getAttributeValue("alt") ?: BBX.BLOCK.IMAGE_PLACEHOLDER.ATTRIB_ALT_TEXT.getAttribute(image)?.value
    source != null && image.value.isBlank() && alt.isNullOrBlank()
}

private fun img(source: String, alt: String?, described: Boolean) = org.jsoup.nodes.Element("img").apply {
    attr(IMAGE_SOURCE_ATTRIBUTE, source)
    alt?.let { attr(IMAGE_ALT_ATTRIBUTE, it) }
    if (described) attr(IMAGE_DESCRIBED_ATTRIBUTE, "true")
}
