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
package org.brailleblaster.math.numberLine

import org.apache.commons.lang3.math.Fraction
import org.brailleblaster.math.spatial.MathFormattingException
import org.brailleblaster.math.spatial.SpatialMathEnum.IntervalType
import kotlin.math.abs

class NumberLineComponent(whole: String = "", decimal: String = "", numerator: String = "", denominator: String = "") {
    var whole = ""
    var decimal = ""
    var numerator = ""
    var denominator = ""
    var isMinus = false
    var intervalType = IntervalType.WHOLE

    init {
        fun processNumberString(number: String): String {
            if (number.isNotEmpty()) {
                val i = number.toInt()
                if (i < 0) {
                    isMinus = true
                    return abs(i).toString()
                }
            }
            return number
        }

        val w = processNumberString(whole)
        val dec = processNumberString(decimal)
        val n = processNumberString(numerator)
        val d = processNumberString(denominator)
        if (isMinus) {
            if (w.isEmpty() && n.isNotEmpty()) {
                this.whole = w
                this.numerator = "-$n"
            } else {
                this.whole = "-$w"
                this.numerator = n
            }
        } else {
            this.whole = w
            this.numerator = n
        }
        this.decimal = dec
        this.denominator = d
    }

    val isEmpty: Boolean
        get() = whole.isEmpty() && decimal.isEmpty() && numerator.isEmpty() && denominator.isEmpty()

    class NumberLineComponentBuilder {
        var whole = ""
        var decimal = ""
        var numerator = ""
        var denominator = ""
        fun whole(s: String): NumberLineComponentBuilder {
            whole = s
            return this
        }

        fun decimal(s: String): NumberLineComponentBuilder {
            decimal = s
            return this
        }

        fun numerator(s: String): NumberLineComponentBuilder {
            numerator = s
            return this
        }

        fun denominator(s: String): NumberLineComponentBuilder {
            denominator = s
            return this
        }

        fun build(): NumberLineComponent {
            return NumberLineComponent(whole, decimal, numerator, denominator)
        }
    }

    @get:Throws(MathFormattingException::class)
    val fraction: Fraction
        get() = try {
            if (numerator.isNotBlank()) {
                if (whole.isNotBlank()) {
                    Fraction.getFraction(whole.toInt(), numerator.toInt(), denominator.toInt())
                } else {
                    Fraction.getFraction(numerator.toInt(), denominator.toInt())
                }
            } else {
                if (decimal.isNotBlank()) {
                    Fraction.getFraction("$whole.$decimal")
                } else {
                    Fraction.getFraction(whole)
                }
            }
        } catch (e: Exception) {
            throw MathFormattingException(MathFormattingException.FRACTION_PARSING, e)
        }

    @Throws(MathFormattingException::class)
    operator fun compareTo(o: NumberLineComponent): Int {
        val thisFraction = fraction
        val thatFraction = o.fraction
        return thisFraction.compareTo(thatFraction)
    }
}