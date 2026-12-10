package com.mantujewellers.billing.printing

import com.mantujewellers.billing.calculations.BillCalculationInput
import com.mantujewellers.billing.calculations.BillItemInput
import com.mantujewellers.billing.calculations.BillingCalculator
import com.mantujewellers.billing.calculations.DiscountType
import com.mantujewellers.billing.calculations.ExchangeItemInput
import com.mantujewellers.billing.calculations.MakingType
import com.mantujewellers.billing.calculations.MetalType
import com.mantujewellers.billing.calculations.PaymentEntryInput
import com.mantujewellers.billing.calculations.PaymentMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigDecimal

class InvoiceHtmlRendererTest {

    private fun loadTemplate(): String {
        val candidates = listOf(
            File("app/src/main/assets/bill_template.html"),
            File("src/main/assets/bill_template.html")
        )
        val file = candidates.first { it.exists() }
        return file.readText(Charsets.UTF_8)
    }

    @Test
    fun goldenInvoiceHtml_containsAllRequiredSectionsAndValues() {
        val calc = BillingCalculator.calculateBill(
            BillCalculationInput(
                items = listOf(
                    BillItemInput(
                        itemName = "Gold Chain",
                        metal = MetalType.GOLD,
                        purity = "22K",
                        grossWeightGrams = BigDecimal("10.000"),
                        lessWeightGrams = BigDecimal("0.000"),
                        ratePerGramPaise = 750_000L,
                        makingType = MakingType.PERCENTAGE,
                        makingInput = BigDecimal("10"),
                        huid = "HUID1234"
                    )
                ),
                gstEnabled = true
            )
        )
        val html = InvoiceHtmlRenderer.render(
            loadTemplate(),
            InvoiceRenderData(
                billNumber = "MJ-M-0001",
                billDateFormatted = "06-12-2026",
                customerName = "प्रिया शर्मा",
                customerMobile = "9876543210",
                customerAddress = "Bhagalpur",
                calculation = calc,
                paymentsByMode = emptyList(),
                shopMobile = null,
                showMobileOnInvoice = false,
                paperSize = PaperSize.A4
            )
        )

        assertTrue(html.contains("MANTU JEWELLERS"))
        assertTrue(html.contains("10DFVPK0305H1ZS"))
        assertTrue(html.contains("TAX INVOICE"))
        assertTrue(html.contains("प्रिया शर्मा"))
        assertTrue(html.contains("HUID: HUID1234"))
        assertTrue(html.contains("Rs 85,125"))
        assertTrue(html.contains("Rupees Eighty-Five Thousand One Hundred Twenty-Five Only"))
        assertTrue(html.contains("Balance Due: Rs 85,125"))
        // No Hinglish on printed invoice
        assertFalse(html.contains("Hisaab"))
        assertFalse(html.contains("Kul Rakam"))
        assertFalse(html.contains("Udhaar"))
        assertFalse(html.contains("Dhanyavaad"))
    }

    @Test
    fun gstOffInvoice_showsBillEstimateAndHidesGstBreakup() {
        val calc = BillingCalculator.calculateBill(
            BillCalculationInput(
                items = listOf(
                    BillItemInput(
                        itemName = "Silver Ring",
                        metal = MetalType.SILVER,
                        purity = "92.5",
                        grossWeightGrams = BigDecimal("10.000"),
                        lessWeightGrams = BigDecimal("0.000"),
                        ratePerGramPaise = 10_000L,
                        makingType = MakingType.FLAT,
                        makingInput = BigDecimal("200")
                    )
                ),
                gstEnabled = false,
                payments = listOf(PaymentEntryInput(PaymentMode.CASH, 120_000L))
            )
        )
        val html = InvoiceHtmlRenderer.render(
            loadTemplate(),
            InvoiceRenderData(
                billNumber = "MJ-M-0002",
                billDateFormatted = "06-12-2026",
                customerName = "Test Customer <script>alert(1)</script>",
                customerMobile = null,
                customerAddress = null,
                calculation = calc,
                paymentsByMode = listOf(PaymentMode.CASH to 120_000L),
                shopMobile = null,
                showMobileOnInvoice = false,
                paperSize = PaperSize.THERMAL_80MM
            )
        )

        assertTrue(html.contains("BILL / ESTIMATE"))
        assertFalse(html.contains("Total GST"))
        assertTrue(html.contains("paper-thermal"))
        assertTrue(html.contains("Fully Paid"))
        // XSS escaped
        assertFalse(html.contains("<script>alert(1)</script>"))
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
    }

    @Test
    fun discountExchangeAndStoneChargesRenderProperly() {
        val calc = BillingCalculator.calculateBill(
            BillCalculationInput(
                items = listOf(
                    BillItemInput(
                        itemName = "Ring",
                        metal = MetalType.GOLD,
                        purity = "22K",
                        grossWeightGrams = BigDecimal("5.000"),
                        lessWeightGrams = BigDecimal("0.000"),
                        ratePerGramPaise = 700_000L,
                        makingType = MakingType.FLAT,
                        makingInput = BigDecimal("1000"),
                        stoneChargePaise = 50_000L
                    )
                ),
                exchanges = listOf(
                    ExchangeItemInput(MetalType.GOLD, "22K", BigDecimal("1.000"), 650_000L, BigDecimal("5"))
                ),
                discountType = DiscountType.FIXED,
                discountValue = BigDecimal("500"),
                gstEnabled = true
            )
        )
        val html = InvoiceHtmlRenderer.render(
            loadTemplate(),
            InvoiceRenderData(
                billNumber = "MJ-O-0001",
                billDateFormatted = "06-12-2026",
                customerName = "Amit Kumar",
                customerMobile = null,
                customerAddress = null,
                calculation = calc,
                paymentsByMode = emptyList(),
                shopMobile = null,
                showMobileOnInvoice = false,
                paperSize = PaperSize.A5
            )
        )
        assertTrue(html.contains("paper-a5"))
        assertTrue(html.contains("Stone Charges: Rs 500"))
        assertTrue(html.contains("Discount"))
        assertTrue(html.contains("Old Gold Exchange"))
    }
}
