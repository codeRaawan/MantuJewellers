package com.mantujewellers.billing.reports

import com.mantujewellers.billing.backup.BackupManager
import com.mantujewellers.billing.database.BillEntity
import com.mantujewellers.billing.database.PaymentEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ReportAndBackupTest {

    @Test
    fun reportExcludesCancelledAndSeparatesOldUdhaarCollection() {
        val bills = listOf(
            BillEntity(
                id = "b1", billNumber = "MJ-M-0001", deviceSeries = "MJ-M", financialYear = "2026-27",
                sequenceNumber = 1, billDate = "2026-12-06", customerId = null, customerName = "A",
                customerMobile = null, customerAddress = null, gstEnabled = true,
                subtotalPaise = 100_000L, discountType = "NONE", discountInputScaled = 0L, discountAmountPaise = 0L,
                metalTaxablePaise = 90_000L, makingTaxablePaise = 10_000L, stoneTaxablePaise = 0L,
                metalCgstPaise = 1_350L, metalSgstPaise = 1_350L, makingCgstPaise = 250L, makingSgstPaise = 250L,
                stoneGstRateBps = 300, stoneCgstPaise = 0L, stoneSgstPaise = 0L, totalGstPaise = 3_200L,
                exchangeValuePaise = 0L, roundOffPaise = 0L, grandTotalPaise = 103_200L,
                paidAmountPaise = 50_000L, outstandingAmountPaise = 53_200L, status = "ACTIVE",
                deviceCode = "MJ-M", createdBy = "u1", syncStatus = "PENDING",
                createdAtEpochMs = 1L, updatedAtEpochMs = 1L
            ),
            BillEntity(
                id = "b2", billNumber = "MJ-M-0002", deviceSeries = "MJ-M", financialYear = "2026-27",
                sequenceNumber = 2, billDate = "2026-12-06", customerId = null, customerName = "B",
                customerMobile = null, customerAddress = null, gstEnabled = true,
                subtotalPaise = 200_000L, discountType = "NONE", discountInputScaled = 0L, discountAmountPaise = 0L,
                metalTaxablePaise = 200_000L, makingTaxablePaise = 0L, stoneTaxablePaise = 0L,
                metalCgstPaise = 3_000L, metalSgstPaise = 3_000L, makingCgstPaise = 0L, makingSgstPaise = 0L,
                stoneGstRateBps = 300, stoneCgstPaise = 0L, stoneSgstPaise = 0L, totalGstPaise = 6_000L,
                exchangeValuePaise = 0L, roundOffPaise = 0L, grandTotalPaise = 206_000L,
                paidAmountPaise = 0L, outstandingAmountPaise = 206_000L, status = "CANCELLED",
                cancelReason = "Wrong entry", deviceCode = "MJ-M", createdBy = "u1", syncStatus = "PENDING",
                createdAtEpochMs = 2L, updatedAtEpochMs = 2L
            ),
            BillEntity(
                id = "b0", billNumber = "MJ-M-0000", deviceSeries = "MJ-M", financialYear = "2026-27",
                sequenceNumber = 0, billDate = "2026-12-01", customerId = null, customerName = "Old",
                customerMobile = null, customerAddress = null, gstEnabled = false,
                subtotalPaise = 100_000L, discountType = "NONE", discountInputScaled = 0L, discountAmountPaise = 0L,
                metalTaxablePaise = 100_000L, makingTaxablePaise = 0L, stoneTaxablePaise = 0L,
                metalCgstPaise = 0L, metalSgstPaise = 0L, makingCgstPaise = 0L, makingSgstPaise = 0L,
                stoneGstRateBps = 300, stoneCgstPaise = 0L, stoneSgstPaise = 0L, totalGstPaise = 0L,
                exchangeValuePaise = 0L, roundOffPaise = 0L, grandTotalPaise = 100_000L,
                paidAmountPaise = 100_000L, outstandingAmountPaise = 0L, status = "ACTIVE",
                deviceCode = "MJ-M", createdBy = "u1", syncStatus = "SYNCED",
                createdAtEpochMs = 0L, updatedAtEpochMs = 0L
            )
        )

        val payments = listOf(
            PaymentEntity("p1", "b1", "2026-12-06", 50_000L, "CASH", null, "u1", "MJ-M", 1L),
            PaymentEntity("p0", "b0", "2026-12-06", 40_000L, "UPI", "Old udhaar", "u1", "MJ-M", 2L)
        )

        val summary = ReportEngine.compute(bills, payments, "2026-12-06", "2026-12-06")
        assertEquals(103_200L, summary.totalSalePaise) // Cancelled b2 excluded
        assertEquals(1, summary.activeBillCount)
        assertEquals(1, summary.cancelledCount)
        assertEquals(50_000L, summary.cashCollectionPaise)
        assertEquals(40_000L, summary.upiCollectionPaise)
        assertEquals(90_000L, summary.totalCollectionPaise)
        assertEquals(53_200L, summary.newUdhaarPaise)
        assertEquals(40_000L, summary.oldUdhaarCollectedPaise)
        assertEquals(3_200L, summary.totalGstPaise)
    }

    @Test
    fun backupChecksumDetectsTampering() {
        val h1 = BackupManager.sha256("""{"billCount":1}""")
        val h2 = BackupManager.sha256("""{"billCount":2}""")
        assertNotEquals(h1, h2)
        assertEquals(64, h1.length)
    }
}
