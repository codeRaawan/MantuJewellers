package com.mantujewellers.billing.reports

import com.mantujewellers.billing.database.BillEntity
import com.mantujewellers.billing.database.PaymentEntity
import java.time.LocalDate

enum class ReportDateFilter(val label: String) {
    TODAY("Aaj"),
    YESTERDAY("Kal"),
    THIS_MONTH("Is Mahine"),
    PREVIOUS_MONTH("Pichhle Mahine"),
    CUSTOM("Custom")
}

data class ReportSummary(
    val fromDate: String,
    val toDate: String,
    val totalSalePaise: Long,
    val activeBillCount: Int,
    val gstSalesPaise: Long,
    val nonGstSalesPaise: Long,
    val cancelledCount: Int,
    val cashCollectionPaise: Long,
    val upiCollectionPaise: Long,
    val cardCollectionPaise: Long,
    val bankCollectionPaise: Long,
    val totalCollectionPaise: Long,
    val newUdhaarPaise: Long,
    val oldUdhaarCollectedPaise: Long,
    val totalOutstandingAllTimePaise: Long,
    val slab3TaxablePaise: Long,
    val slab3CgstPaise: Long,
    val slab3SgstPaise: Long,
    val slab5TaxablePaise: Long,
    val slab5CgstPaise: Long,
    val slab5SgstPaise: Long,
    val totalGstPaise: Long
)

object ReportEngine {

    fun dateRangeFor(filter: ReportDateFilter, today: LocalDate = LocalDate.now()): Pair<String, String> {
        return when (filter) {
            ReportDateFilter.TODAY -> today.toString() to today.toString()
            ReportDateFilter.YESTERDAY -> {
                val y = today.minusDays(1)
                y.toString() to y.toString()
            }
            ReportDateFilter.THIS_MONTH -> {
                val start = today.withDayOfMonth(1)
                start.toString() to today.toString()
            }
            ReportDateFilter.PREVIOUS_MONTH -> {
                val prev = today.minusMonths(1)
                val start = prev.withDayOfMonth(1)
                val end = prev.withDayOfMonth(prev.lengthOfMonth())
                start.toString() to end.toString()
            }
            ReportDateFilter.CUSTOM -> today.withDayOfMonth(1).toString() to today.toString()
        }
    }

    fun compute(
        allBills: List<BillEntity>,
        allPayments: List<PaymentEntity>,
        fromDate: String,
        toDate: String
    ): ReportSummary {
        val billById = allBills.associateBy { it.id }

        val billsInRange = allBills.filter { it.billDate in fromDate..toDate }
        val activeBillsInRange = billsInRange.filter { it.status == "ACTIVE" }
        val cancelledCount = billsInRange.count { it.status == "CANCELLED" }

        val totalSale = activeBillsInRange.sumOf { it.grandTotalPaise }
        val gstSales = activeBillsInRange.filter { it.gstEnabled }.sumOf { it.grandTotalPaise }
        val nonGstSales = activeBillsInRange.filter { !it.gstEnabled }.sumOf { it.grandTotalPaise }

        // Collection counted strictly by actual paymentDate, excluding cancelled bills
        val validPaymentsInRange = allPayments.filter { p ->
            val parentBill = billById[p.billId]
            p.paymentDate in fromDate..toDate && parentBill?.status == "ACTIVE"
        }

        val cash = validPaymentsInRange.filter { it.paymentMode == "CASH" }.sumOf { it.amountPaise }
        val upi = validPaymentsInRange.filter { it.paymentMode == "UPI" }.sumOf { it.amountPaise }
        val card = validPaymentsInRange.filter { it.paymentMode == "CARD" }.sumOf { it.amountPaise }
        val bank = validPaymentsInRange.filter { it.paymentMode == "BANK" }.sumOf { it.amountPaise }
        val totalCollection = cash + upi + card + bank

        val newUdhaar = activeBillsInRange.sumOf { it.outstandingAmountPaise }
        val oldUdhaarCollected = validPaymentsInRange.filter { p ->
            val parentBill = billById[p.billId]
            parentBill != null && parentBill.billDate < fromDate
        }.sumOf { it.amountPaise }

        val totalOutstandingAllTime = allBills
            .filter { it.status == "ACTIVE" }
            .sumOf { it.outstandingAmountPaise }

        val gstActiveBills = activeBillsInRange.filter { it.gstEnabled }
        val slab3Taxable = gstActiveBills.sumOf { it.metalTaxablePaise + it.stoneTaxablePaise }
        val slab3Cgst = gstActiveBills.sumOf { it.metalCgstPaise + it.stoneCgstPaise }
        val slab3Sgst = gstActiveBills.sumOf { it.metalSgstPaise + it.stoneSgstPaise }

        val slab5Taxable = gstActiveBills.sumOf { it.makingTaxablePaise }
        val slab5Cgst = gstActiveBills.sumOf { it.makingCgstPaise }
        val slab5Sgst = gstActiveBills.sumOf { it.makingSgstPaise }

        val totalGst = gstActiveBills.sumOf { it.totalGstPaise }

        return ReportSummary(
            fromDate = fromDate,
            toDate = toDate,
            totalSalePaise = totalSale,
            activeBillCount = activeBillsInRange.size,
            gstSalesPaise = gstSales,
            nonGstSalesPaise = nonGstSales,
            cancelledCount = cancelledCount,
            cashCollectionPaise = cash,
            upiCollectionPaise = upi,
            cardCollectionPaise = card,
            bankCollectionPaise = bank,
            totalCollectionPaise = totalCollection,
            newUdhaarPaise = newUdhaar,
            oldUdhaarCollectedPaise = oldUdhaarCollected,
            totalOutstandingAllTimePaise = totalOutstandingAllTime,
            slab3TaxablePaise = slab3Taxable,
            slab3CgstPaise = slab3Cgst,
            slab3SgstPaise = slab3Sgst,
            slab5TaxablePaise = slab5Taxable,
            slab5CgstPaise = slab5Cgst,
            slab5SgstPaise = slab5Sgst,
            totalGstPaise = totalGst
        )
    }
}
