package com.mantujewellers.billing.calculations

/**
 * Converts monetary amounts in paise to Indian English currency words.
 * Example: 8512500 paise (Rs 85,125) -> "Rupees Eighty-Five Thousand One Hundred Twenty-Five Only"
 */
object AmountInWords {

    private val ONES = arrayOf(
        "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
        "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
        "Seventeen", "Eighteen", "Nineteen"
    )

    private val TENS = arrayOf(
        "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    )

    fun toIndianCurrencyWords(amountPaise: Long): String {
        val rupees = amountPaise / 100L
        val paise = (amountPaise % 100L).toInt()
        if (rupees == 0L && paise == 0) return "Rupees Zero Only"

        val sb = StringBuilder("Rupees ")
        if (rupees > 0L) {
            sb.append(convertNumber(rupees))
        } else {
            sb.append("Zero")
        }
        if (paise > 0) {
            sb.append(" and ").append(convertTwoDigits(paise)).append(" Paise")
        }
        sb.append(" Only")
        return sb.toString()
    }

    private fun convertNumber(n: Long): String {
        if (n == 0L) return ""
        val parts = mutableListOf<String>()

        val crore = n / 10_000_000L
        var rem = n % 10_000_000L
        if (crore > 0) parts.add("${convertNumber(crore)} Crore")

        val lakh = (rem / 100_000L).toInt()
        rem %= 100_000L
        if (lakh > 0) parts.add("${convertTwoDigits(lakh)} Lakh")

        val thousand = (rem / 1_000L).toInt()
        rem %= 1_000L
        if (thousand > 0) parts.add("${convertTwoDigits(thousand)} Thousand")

        val hundred = (rem / 100L).toInt()
        val lastTwo = (rem % 100L).toInt()
        if (hundred > 0) parts.add("${ONES[hundred]} Hundred")
        if (lastTwo > 0) parts.add(convertTwoDigits(lastTwo))

        return parts.joinToString(" ")
    }

    private fun convertTwoDigits(n: Int): String {
        return when {
            n < 20 -> ONES[n]
            n % 10 == 0 -> TENS[n / 10]
            else -> "${TENS[n / 10]}-${ONES[n % 10]}"
        }
    }
}
