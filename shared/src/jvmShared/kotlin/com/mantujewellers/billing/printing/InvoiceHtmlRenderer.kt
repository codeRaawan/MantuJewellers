package com.mantujewellers.billing.printing

import com.mantujewellers.billing.calculations.BillCalculationResult
import com.mantujewellers.billing.calculations.IndianFormatters
import com.mantujewellers.billing.calculations.PaymentMode
import com.mantujewellers.billing.core.ShopIdentity
import java.math.BigDecimal

enum class PaperSize(val displayName: String) {
    A4("A4 (210 x 297 mm)"),
    A5("A5 (148 x 210 mm)"),
    THERMAL_80MM("Thermal 80mm")
}

data class InvoiceRenderData(
    val billNumber: String,
    val billDateFormatted: String, // DD-MM-YYYY
    val customerName: String,
    val customerMobile: String?,
    val customerAddress: String?,
    val calculation: BillCalculationResult,
    val paymentsByMode: List<Pair<PaymentMode, Long>>,
    val shopMobile: String?,
    val showMobileOnInvoice: Boolean,
    val paperSize: PaperSize = PaperSize.A4,
    val billStatus: String = "ACTIVE",
    val cancelReason: String? = null
)

object InvoiceHtmlRenderer {

    fun render(templateHtml: String, data: InvoiceRenderData): String {
        val calc = data.calculation

        val (pageSizeCss, pageMarginCss, paperBodyClass) = when (data.paperSize) {
            PaperSize.A4 -> Triple("A4 portrait", "12mm", "paper-a4")
            PaperSize.A5 -> Triple("A5 portrait", "8mm", "paper-a5")
            PaperSize.THERMAL_80MM -> Triple("80mm auto", "3mm", "paper-thermal")
        }

        val shopMobileSegment = if (data.showMobileOnInvoice && !data.shopMobile.isNullOrBlank()) {
            " &nbsp;|&nbsp; Mob: ${escapeHtml(data.shopMobile.trim())}"
        } else {
            ""
        }

        val billTitle = if (calc.gstEnabled) "TAX INVOICE" else "BILL / ESTIMATE"

        val customerMobileRow = data.customerMobile?.takeIf { it.isNotBlank() }?.let {
            """<div class="meta-line"><span class="meta-label">Mobile:</span> ${escapeHtml(it.trim())}</div>"""
        } ?: ""

        val customerAddressRow = data.customerAddress?.takeIf { it.isNotBlank() }?.let {
            """<div class="meta-line"><span class="meta-label">Address:</span> ${escapeHtml(it.trim())}</div>"""
        } ?: ""

        val itemsHtml = buildString {
            calc.items.forEachIndexed { index, item ->
                val huidLine = item.huid?.let {
                    """<span class="item-sub">HUID: ${escapeHtml(it)}</span>"""
                } ?: ""
                val stoneLine = if (item.stoneChargePaise > 0L) {
                    """<span class="item-sub">Stone Charges: ${IndianFormatters.formatPaiseDecimal(item.stoneChargePaise)}</span>"""
                } else {
                    ""
                }
                append(
                    """
                    <tr>
                      <td class="col-idx">${index + 1}</td>
                      <td class="col-item"><strong>${escapeHtml(item.itemName)}</strong>$huidLine$stoneLine</td>
                      <td class="col-purity">${escapeHtml(item.purity)}</td>
                      <td>${IndianFormatters.formatWeight(item.grossWeightGrams)}</td>
                      <td>${IndianFormatters.formatWeight(item.lessWeightGrams)}</td>
                      <td>${IndianFormatters.formatWeight(item.netWeightGrams)}</td>
                      <td>${IndianFormatters.formatPaiseDecimal(item.ratePerGramPaise)}</td>
                      <td>${IndianFormatters.formatPaiseDecimal(item.makingAmountPaise)}</td>
                      <td><strong>${IndianFormatters.formatPaiseDecimal(item.itemAmountPaise)}</strong></td>
                    </tr>
                    """.trimIndent()
                )
            }
        }

        val discountRow = if (calc.discountAmountPaise > 0L) {
            """
            <div class="totals-row">
              <span>Discount</span>
              <span>-${IndianFormatters.formatPaiseDecimal(calc.discountAmountPaise)}</span>
            </div>
            """.trimIndent()
        } else {
            ""
        }

        val gstBreakupRows = if (calc.gstEnabled) {
            buildString {
                if (calc.metalTaxablePaise > 0L) {
                    append(
                        """
                        <div class="totals-row gst-group">
                          <div class="gst-subline"><span><strong>Metal 3%</strong> (Taxable ${IndianFormatters.formatPaiseDecimal(calc.metalTaxablePaise)})</span><span>${IndianFormatters.formatPaiseDecimal(calc.metalGstPaise)}</span></div>
                          <div class="gst-subline"><span>CGST 1.5%</span><span>${IndianFormatters.formatPaiseDecimal(calc.metalCgstPaise)}</span></div>
                          <div class="gst-subline"><span>SGST 1.5%</span><span>${IndianFormatters.formatPaiseDecimal(calc.metalSgstPaise)}</span></div>
                        </div>
                        """.trimIndent()
                    )
                }
                if (calc.makingTaxablePaise > 0L) {
                    append(
                        """
                        <div class="totals-row gst-group">
                          <div class="gst-subline"><span><strong>Making 5%</strong> (Taxable ${IndianFormatters.formatPaiseDecimal(calc.makingTaxablePaise)})</span><span>${IndianFormatters.formatPaiseDecimal(calc.makingGstPaise)}</span></div>
                          <div class="gst-subline"><span>CGST 2.5%</span><span>${IndianFormatters.formatPaiseDecimal(calc.makingCgstPaise)}</span></div>
                          <div class="gst-subline"><span>SGST 2.5%</span><span>${IndianFormatters.formatPaiseDecimal(calc.makingSgstPaise)}</span></div>
                        </div>
                        """.trimIndent()
                    )
                }
                if (calc.stoneTaxablePaise > 0L) {
                    val halfRate = calc.stoneGstRatePercent.divide(BigDecimal("2")).stripTrailingZeros().toPlainString()
                    val fullRate = calc.stoneGstRatePercent.stripTrailingZeros().toPlainString()
                    append(
                        """
                        <div class="totals-row gst-group">
                          <div class="gst-subline"><span><strong>Stone $fullRate%</strong> (Taxable ${IndianFormatters.formatPaiseDecimal(calc.stoneTaxablePaise)})</span><span>${IndianFormatters.formatPaiseDecimal(calc.stoneGstPaise)}</span></div>
                          <div class="gst-subline"><span>CGST $halfRate%</span><span>${IndianFormatters.formatPaiseDecimal(calc.stoneCgstPaise)}</span></div>
                          <div class="gst-subline"><span>SGST $halfRate%</span><span>${IndianFormatters.formatPaiseDecimal(calc.stoneSgstPaise)}</span></div>
                        </div>
                        """.trimIndent()
                    )
                }
            }
        } else {
            ""
        }

        val totalGstRow = if (calc.gstEnabled) {
            """
            <div class="totals-row strong">
              <span>Total GST</span>
              <span>${IndianFormatters.formatPaiseDecimal(calc.totalGstPaise)}</span>
            </div>
            """.trimIndent()
        } else {
            ""
        }

        val exchangeRow = if (calc.exchangeValuePaise > 0L) {
            """
            <div class="totals-row">
              <span>Old Gold Exchange</span>
              <span>-${IndianFormatters.formatPaiseDecimal(calc.exchangeValuePaise)}</span>
            </div>
            """.trimIndent()
        } else {
            ""
        }

        val roundOffRow = if (calc.roundOffPaise != 0L) {
            val sign = if (calc.roundOffPaise > 0L) "+" else ""
            """
            <div class="totals-row">
              <span>Round Off</span>
              <span>$sign${IndianFormatters.formatPaiseDecimal(calc.roundOffPaise)}</span>
            </div>
            """.trimIndent()
        } else {
            ""
        }

        val nonZeroPayments = data.paymentsByMode.filter { it.second > 0L }
        val modeBreakdown = if (nonZeroPayments.isNotEmpty()) {
            val parts = nonZeroPayments.joinToString(" + ") { (mode, amt) ->
                "${mode.displayName} ${IndianFormatters.formatPaiseDecimal(amt)}"
            }
            " ($parts)"
        } else {
            ""
        }

        val paymentsHtml = if (calc.balanceDuePaise == 0L) {
            """<div><strong>Paid:</strong> ${IndianFormatters.formatPaiseDecimal(calc.totalPaidPaise)}$modeBreakdown &middot; <strong>Fully Paid</strong></div>"""
        } else {
            """<div><strong>Paid:</strong> ${IndianFormatters.formatPaiseDecimal(calc.totalPaidPaise)}$modeBreakdown</div>"""
        }

        val balanceDueHtml = if (calc.balanceDuePaise > 0L) {
            """<div class="balance-due">Balance Due: ${IndianFormatters.formatPaiseDecimal(calc.balanceDuePaise)}</div>"""
        } else {
            ""
        }

        val isCancelled = data.billStatus == "CANCELLED"
        val cancelledWatermark = if (isCancelled) {
            """<div class="cancelled-watermark">CANCELLED</div>"""
        } else {
            ""
        }
        val cancelledBanner = if (isCancelled) {
            val reasonPart = data.cancelReason?.takeIf { it.isNotBlank() }?.let { " — Reason: ${escapeHtml(it)}" } ?: ""
            """<div class="cancelled-banner">CANCELLED BILL$reasonPart</div>"""
        } else {
            ""
        }

        val replacements = mapOf(
            "{{cancelledWatermark}}" to cancelledWatermark,
            "{{cancelledBanner}}" to cancelledBanner,
            "{{pageSizeCss}}" to pageSizeCss,
            "{{pageMarginCss}}" to pageMarginCss,
            "{{paperBodyClass}}" to paperBodyClass,
            "{{shopName}}" to escapeHtml(ShopIdentity.SHOP_NAME),
            "{{shopAddress}}" to escapeHtml(ShopIdentity.SHOP_ADDRESS),
            "{{gstin}}" to escapeHtml(ShopIdentity.GSTIN),
            "{{shopMobileSegment}}" to shopMobileSegment,
            "{{billTitle}}" to billTitle,
            "{{billNumber}}" to escapeHtml(data.billNumber),
            "{{billDate}}" to escapeHtml(data.billDateFormatted),
            "{{customerName}}" to escapeHtml(data.customerName),
            "{{customerMobileRow}}" to customerMobileRow,
            "{{customerAddressRow}}" to customerAddressRow,
            "{{items}}" to itemsHtml,
            "{{totalGrossWeight}}" to IndianFormatters.formatWeight(calc.totalGrossWeightGrams),
            "{{totalLessWeight}}" to IndianFormatters.formatWeight(calc.totalLessWeightGrams),
            "{{totalNetWeight}}" to IndianFormatters.formatWeight(calc.totalNetWeightGrams),
            "{{subtotal}}" to IndianFormatters.formatPaiseDecimal(calc.subtotalPaise),
            "{{discountRow}}" to discountRow,
            "{{gstBreakupRows}}" to gstBreakupRows,
            "{{totalGstRow}}" to totalGstRow,
            "{{exchangeRow}}" to exchangeRow,
            "{{roundOffRow}}" to roundOffRow,
            "{{grandTotal}}" to IndianFormatters.formatPaiseDecimal(calc.grandTotalPaise),
            "{{amountInWords}}" to escapeHtml(calc.amountInWords),
            "{{payments}}" to paymentsHtml,
            "{{balanceDue}}" to balanceDueHtml
        )

        var rendered = templateHtml
        for ((key, value) in replacements) {
            rendered = rendered.replace(key, value)
        }
        return rendered
    }

    fun escapeHtml(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&#39;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }
}
