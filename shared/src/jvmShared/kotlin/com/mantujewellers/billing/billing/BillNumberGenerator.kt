package com.mantujewellers.billing.billing

import java.time.LocalDate

object BillNumberGenerator {

    /**
     * Financial year runs from 1 April to 31 March.
     * Example: 2026-12-06 -> "2026-27", 2027-02-15 -> "2026-27", 2027-04-01 -> "2027-28".
     */
    fun financialYearFor(date: LocalDate): String {
        val startYear = if (date.monthValue >= 4) date.year else date.year - 1
        val endYearShort = (startYear + 1) % 100
        return "$startYear-${endYearShort.toString().padStart(2, '0')}"
    }

    fun formatBillNumber(deviceSeries: String, sequenceNumber: Int): String {
        require(deviceSeries in setOf("MJ-M", "MJ-O", "MJ-L")) {
            "Invalid device series: $deviceSeries"
        }
        require(sequenceNumber > 0) { "Sequence number must be positive" }
        return "$deviceSeries-${sequenceNumber.toString().padStart(4, '0')}"
    }
}
