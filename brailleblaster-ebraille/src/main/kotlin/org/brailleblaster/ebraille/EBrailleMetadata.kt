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

import org.brailleblaster.metadata.BookMetadata
import org.brailleblaster.metadata.ExtraMeta

/**
 * The eBraille values a user chooses, which core's [BookMetadata] does not model. They are kept in
 * [BookMetadata.extra] as the `a11y:` metas eBraille 1.0 defines, so they are saved in the BBZ
 * package file and written to the eBraille package as they are.
 *
 * Values eBraille computes from the content (cell type, tactile graphics, modified time) are not
 * stored; see [EBrailleOpfMetadata].
 */
data class EBrailleMetadata(
    /** `a11y:brailleSystem` codes, most used first. Empty means "from the translation table". */
    val brailleSystems: List<String> = emptyList(),
    /** `a11y:completeTranscription`; null until the user says. */
    val completeTranscription: Boolean? = null,
    /** `a11y:producer`: who made the braille edition. */
    val producers: List<String> = emptyList(),
) {
    /** [metadata] with these values in place of any it had. */
    fun applyTo(metadata: BookMetadata): BookMetadata {
        val kept = metadata.extra.filterNot { it.refines == null && it.property in PROPERTIES }
        val added = brailleSystems.clean().map { ExtraMeta(BRAILLE_SYSTEM, it) } +
            listOfNotNull(completeTranscription?.let { ExtraMeta(COMPLETE_TRANSCRIPTION, it.toString()) }) +
            producers.clean().map { ExtraMeta(PRODUCER, it) }
        return metadata.copy(extra = kept + added)
    }

    companion object {
        const val BRAILLE_SYSTEM = "a11y:brailleSystem"
        const val COMPLETE_TRANSCRIPTION = "a11y:completeTranscription"
        const val PRODUCER = "a11y:producer"
        private val PROPERTIES = setOf(BRAILLE_SYSTEM, COMPLETE_TRANSCRIPTION, PRODUCER)

        fun from(metadata: BookMetadata): EBrailleMetadata {
            val top = metadata.extra.filter { it.refines == null }
            fun values(property: String) = top.filter { it.property == property }.map { it.value }.clean()
            return EBrailleMetadata(
                brailleSystems = values(BRAILLE_SYSTEM),
                completeTranscription = values(COMPLETE_TRANSCRIPTION).firstOrNull()?.lowercase()?.toBooleanStrictOrNull(),
                producers = values(PRODUCER),
            )
        }

        /**
         * Codes from the eBraille Braille Codes Registry, as the eBraille 1.0 examples write them,
         * for the braille codes BrailleBlaster's tables cover.
         */
        val COMMON_BRAILLE_SYSTEMS = listOf(
            "UEB grade2", "UEB grade1", "EBAE grade2", "EBAE grade1",
            "Nemeth no-grade math", "Braille-music no-grade music",
            "CBC 6dot no-grade comp6", "CBC 8dot no-grade comp8", "NABCC no-grade comp8",
        )

        /** Translation table file name prefix (`en-ueb-g2`) to registry code. */
        private val TABLE_SYSTEMS = listOf(
            Regex("""^en-ueb-g2""") to "UEB grade2",
            Regex("""^en-ueb-g1""") to "UEB grade1",
            Regex("""^en-us-g2""") to "EBAE grade2",
            Regex("""^en-us-g1""") to "EBAE grade1",
            Regex("""^en-us-comp8""") to "CBC 8dot no-grade comp8",
            Regex("""^en-us-comp6""") to "CBC 6dot no-grade comp6",
            Regex("""^es-g2""") to "Spanish grade2",
            Regex("""^es-g1""") to "Spanish grade1",
            Regex("""^chr-us-g1""") to "Cherokee grade1",
        )

        /**
         * The braille system of a UTD main table list (`"UEB-quotes-double.cti,en-ueb-g2.ctb"`):
         * the first table that names a known code. Null when none does.
         */
        fun brailleSystemOf(translationTables: String?): String? = translationTables.orEmpty().split(',')
            .map { it.trim().substringAfterLast('/').substringAfterLast('\\').lowercase() }
            .firstNotNullOfOrNull { table -> TABLE_SYSTEMS.firstOrNull { (regex, _) -> regex.containsMatchIn(table) }?.second }

        private fun List<String>.clean() = map { it.trim() }.filter { it.isNotEmpty() }
    }
}
