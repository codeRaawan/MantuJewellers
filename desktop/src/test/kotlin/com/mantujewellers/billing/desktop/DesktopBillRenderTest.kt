package com.mantujewellers.billing.desktop

import com.mantujewellers.billing.calculations.*
import com.mantujewellers.billing.core.DesktopHtmlPdfRenderer
import com.mantujewellers.billing.printing.InvoiceHtmlRenderer
import com.mantujewellers.billing.printing.InvoiceRenderData
import com.mantujewellers.billing.printing.PaperSize
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.rendering.PDFRenderer
import java.io.File
import java.math.BigDecimal
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue

class DesktopBillRenderTest {
    @Test
    fun renderSampleInvoiceToPng() {
        val template = javaClass.classLoader.getResourceAsStream("bill_template.html")!!
            .bufferedReader(Charsets.UTF_8).use { it.readText() }

        val calcInput = BillCalculationInput(
            items = listOf(
                BillItemInput(
                    itemName = "Gold Necklace 22K",
                    metal = MetalType.GOLD,
                    purity = "22K",
                    grossWeightGrams = BigDecimal("15.500"),
                    lessWeightGrams = BigDecimal("0.500"),
                    ratePerGramPaise = 720000L,
                    makingType = MakingType.PERCENTAGE,
                    makingInput = BigDecimal("12.0"),
                    stoneChargePaise = 50000L,
                    huid = "AB12CD"
                )
            ),
            gstEnabled = true
        )
        val calcResult = BillingCalculator.calculateBill(calcInput)

        val html = InvoiceHtmlRenderer.render(
            template,
            InvoiceRenderData(
                billNumber = "MJ-M/26-27/0001",
                billDateFormatted = "06-12-2026",
                customerName = "Ramesh Kumar",
                customerMobile = "9876543210",
                customerAddress = "Bhagalpur, Bihar",
                calculation = calcResult,
                paymentsByMode = listOf(PaymentMode.CASH to 5000000L),
                shopMobile = "9999999999",
                showMobileOnInvoice = true,
                paperSize = PaperSize.A4
            )
        )

        val pdfBytes = DesktopHtmlPdfRenderer.renderHtmlToPdfBytes(html, PaperSize.A4)
        assertTrue(pdfBytes.isNotEmpty())

        val outPng = File("C:/Users/itsra/.gemini/antigravity/brain/4e649e4d-33c3-471e-8ec4-bb8b7bfce98f/scratch/sample_bill.png")
        outPng.parentFile?.mkdirs()
        PDDocument.load(pdfBytes).use { doc ->
            val img = PDFRenderer(doc).renderImageWithDPI(0, 150f)
            ImageIO.write(img, "PNG", outPng)
        }
        assertTrue(outPng.exists())
    }
}
