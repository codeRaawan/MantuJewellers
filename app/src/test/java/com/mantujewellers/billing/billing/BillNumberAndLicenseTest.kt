package com.mantujewellers.billing.billing

import com.mantujewellers.billing.database.LicenseEntity
import com.mantujewellers.billing.security.LicenseAccessState
import com.mantujewellers.billing.security.LicensePolicy
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class BillNumberAndLicenseTest {

    @Test
    fun financialYearAndSeriesFormatting() {
        assertEquals("2026-27", BillNumberGenerator.financialYearFor(LocalDate.of(2026, 4, 1)))
        assertEquals("2026-27", BillNumberGenerator.financialYearFor(LocalDate.of(2026, 12, 6)))
        assertEquals("2026-27", BillNumberGenerator.financialYearFor(LocalDate.of(2027, 3, 31)))
        assertEquals("2027-28", BillNumberGenerator.financialYearFor(LocalDate.of(2027, 4, 1)))

        assertEquals("MJ-M-0001", BillNumberGenerator.formatBillNumber("MJ-M", 1))
        assertEquals("MJ-O-0042", BillNumberGenerator.formatBillNumber("MJ-O", 42))
    }

    @Test
    fun offlineGracePeriodEvaluation() {
        val now = 1_700_000_000_000L
        val sixDaysAgo = now - (6L * 24 * 60 * 60 * 1000)
        val eightDaysAgo = now - (8L * 24 * 60 * 60 * 1000)

        val activeLic = LicenseEntity(
            deviceCode = "MJ-M",
            hardwareId = "hw-1",
            status = "ACTIVE",
            lastServerVerifiedEpochMs = sixDaysAgo,
            graceDays = 7
        )
        assertEquals(LicenseAccessState.ACTIVE, LicensePolicy.evaluate(activeLic, now))

        val expiredGraceLic = activeLic.copy(lastServerVerifiedEpochMs = eightDaysAgo)
        assertEquals(LicenseAccessState.GRACE_EXPIRED_LOCKED, LicensePolicy.evaluate(expiredGraceLic, now))

        val revokedLic = activeLic.copy(status = "REVOKED")
        assertEquals(LicenseAccessState.REVOKED, LicensePolicy.evaluate(revokedLic, now))
    }
}
