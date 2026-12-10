package com.mantujewellers.billing.printing

import com.mantujewellers.billing.calculations.AmountInWords
import com.mantujewellers.billing.calculations.IndianFormatters
import com.mantujewellers.billing.calculations.PaymentMode
import com.mantujewellers.billing.core.ShopIdentity

data class PaymentReceiptRenderData(
    val receiptId: String,
    val billNumber: String,
    val customerName: String,
    val paymentDateFormatted: String,
    val paymentMode: PaymentMode,
    val amountPaidPaise: Long,
    val grandTotalPaise: Long,
    val previouslyPaidPaise: Long,
    val remainingBalancePaise: Long,
    val note: String?,
    val shopMobile: String?,
    val showMobileOnInvoice: Boolean
)

/**
 * Generates an English HTML payment receipt using the exact same MANTU JEWELLERS
 * maroon & gold visual identity and NotoSansDevanagari font.
 */
object PaymentReceiptHtmlRenderer {
    fun render(data: PaymentReceiptRenderData): String {
        val mobileSegment = if (data.showMobileOnInvoice && !data.shopMobile.isNullOrBlank()) {
            " &nbsp;|&nbsp; Mob: ${InvoiceHtmlRenderer.escapeHtml(data.shopMobile.trim())}"
        } else ""
        val noteHtml = data.note?.takeIf { it.isNotBlank() }?.let {
            """<div><strong>Note:</strong> ${InvoiceHtmlRenderer.escapeHtml(it)}</div>"""
        } ?: ""

        return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<style>
  @font-face {
    font-family: 'NotoSansDevanagari';
    src: url('file:///android_asset/fonts/NotoSansDevanagari.ttf') format('truetype');
  }
  @page { size: A5 portrait; margin: 10mm; }
  * { box-sizing: border-box; -webkit-print-color-adjust: exact !important; print-color-adjust: exact !important; }
  body { margin: 0; font-family: 'NotoSansDevanagari', Arial, sans-serif; background: #FFFDF7; color: #2B1608; font-size: 12px; }
  .box { border: 1.5px solid #C9A227; background: #FFFDF7; }
  .hdr { background-color: #4A0E18; background: linear-gradient(135deg, #4A0E18, #7A1E2B); color: #E9C767; text-align: center; padding: 14px; border-bottom: 3px solid #C9A227; }
  .shop { font-family: Georgia, serif; font-size: 22px; font-weight: bold; letter-spacing: 2px; }
  .addr { font-size: 10px; color: #FFF8EC; margin-top: 3px; }
  .gst { font-size: 10.5px; margin-top: 2px; }
  .title { text-align: center; font-weight: bold; color: #4A0E18; font-size: 14px; letter-spacing: 1.5px; padding: 8px; border-bottom: 1px solid #E9C767; }
  .body { padding: 12px 16px; line-height: 1.7; }
  .row { display: table; width: 100%; border-bottom: 1px solid #F3E5B8; padding: 4px 0; }
  .row > span:first-child { display: table-cell; text-align: left; }
  .row > span:last-child { display: table-cell; text-align: right; }
  .amt-box { background-color: #4A0E18; color: #E9C767; padding: 10px 14px; margin: 10px 0; display: table; width: 100%; }
  .amt-box > span:first-child { display: table-cell; text-align: left; vertical-align: middle; }
  .amt-val { display: table-cell; text-align: right; font-family: Georgia, serif; font-size: 18px; font-weight: bold; }
  .words { background: #FFF8EC; border: 1px solid #E9C767; padding: 6px 10px; font-style: italic; font-family: Georgia, serif; }
  .ftr { display: table; width: 100%; padding: 16px; border-top: 1px solid #E9C767; border-bottom: 3px solid #C9A227; font-size: 11px; }
  .ftr > div:first-child { display: table-cell; text-align: left; vertical-align: bottom; }
  .ftr > div:last-child { display: table-cell; text-align: right; vertical-align: bottom; }
</style>
</head>
<body>
  <div class="box">
    <div class="hdr">
      <div class="shop">${InvoiceHtmlRenderer.escapeHtml(ShopIdentity.SHOP_NAME)}</div>
      <div class="addr">${InvoiceHtmlRenderer.escapeHtml(ShopIdentity.SHOP_ADDRESS)}</div>
      <div class="gst">GSTIN: ${InvoiceHtmlRenderer.escapeHtml(ShopIdentity.GSTIN)}$mobileSegment</div>
    </div>
    <div class="title">PAYMENT RECEIPT</div>
    <div class="body">
      <div class="row"><span><strong>Bill No.:</strong> ${InvoiceHtmlRenderer.escapeHtml(data.billNumber)}</span><span><strong>Date:</strong> ${InvoiceHtmlRenderer.escapeHtml(data.paymentDateFormatted)}</span></div>
      <div class="row"><span><strong>Customer:</strong> ${InvoiceHtmlRenderer.escapeHtml(data.customerName)}</span><span><strong>Mode:</strong> ${data.paymentMode.displayName}</span></div>
      <div class="row"><span>Bill Grand Total</span><span>${IndianFormatters.formatPaiseDecimal(data.grandTotalPaise)}</span></div>
      <div class="row"><span>Previously Paid</span><span>${IndianFormatters.formatPaiseDecimal(data.previouslyPaidPaise)}</span></div>
      <div class="amt-box"><span>AMOUNT RECEIVED</span><span class="amt-val">${IndianFormatters.formatPaiseDecimal(data.amountPaidPaise)}</span></div>
      <div class="row"><span><strong>Remaining Balance Due</strong></span><span><strong>${IndianFormatters.formatPaiseDecimal(data.remainingBalancePaise)}</strong></span></div>
      $noteHtml
      <div class="words" style="margin-top:8px;"><strong>Amount in Words:</strong> ${InvoiceHtmlRenderer.escapeHtml(AmountInWords.toIndianCurrencyWords(data.amountPaidPaise))}</div>
    </div>
    <div class="ftr">
      <div>Thank You! Please visit again.</div>
      <div style="text-align:right;"><strong>For ${InvoiceHtmlRenderer.escapeHtml(ShopIdentity.SHOP_NAME)}</strong><br><br>Authorised Signatory</div>
    </div>
  </div>
</body>
</html>
        """.trimIndent()
    }
}
