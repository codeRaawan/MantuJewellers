package com.mantujewellers.billing.calculations

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

/**
 * Indian numbering and weight formatting utilities.
 */
object IndianFormatters {

    private val indianLocale = Locale("en", "IN")

    fun formatPaiseAsRupees(paise: Long, includeDecimalsIfNonZero: Boolean = true): String {
        val isNegative = paise < 0L
        val absPaise = abs(paise)
        val wholeRupees = absPaise / 100L
        val remPaise = (absPaise % 100L).toInt()

        val nf = NumberFormat.getNumberInstance(indianLocale)
        nf.isGroupingUsed = true
        val formattedWhole = nf.format(wholeRupees)

        val prefix = if (isNegative) "-Rs " else "Rs "
        return if (remPaise != 0 && includeDecimalsIfNonZero) {
            "$prefix$formattedWhole.${remPaise.toString().padStart(2, '0')}"
        } else {
            "$prefix$formattedWhole"
        }
    }

    fun formatPaiseDecimal(paise: Long): String {
        val isNegative = paise < 0L
        val absPaise = abs(paise)
        val wholeRupees = absPaise / 100L
        val remPaise = (absPaise % 100L).toInt()
        val nf = NumberFormat.getNumberInstance(indianLocale)
        nf.isGroupingUsed = true
        val formattedWhole = nf.format(wholeRupees)
        val prefix = if (isNegative) "-Rs " else "Rs "
        return if (remPaise == 0) {
            "$prefix$formattedWhole"
        } else {
            "$prefix$formattedWhole.${remPaise.toString().padStart(2, '0')}"
        }
    }

    fun formatWeight(grams: BigDecimal): String {
        return grams.setScale(3, RoundingMode.HALF_UP).toPlainString()
    }

    fun formatWeightFromMg(mg: Long): String {
        return BigDecimal.valueOf(mg, 3).toPlainString()
    }
}
