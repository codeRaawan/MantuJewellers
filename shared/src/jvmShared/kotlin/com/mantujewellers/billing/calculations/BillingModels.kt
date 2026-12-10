package com.mantujewellers.billing.calculations

import java.math.BigDecimal

enum class MetalType(val displayName: String) {
    GOLD("Gold"),
    SILVER("Silver")
}

enum class MakingType(val displayName: String) {
    PERCENTAGE("%"),
    PER_GRAM("Per Gram"),
    FLAT("Flat")
}

enum class DiscountType {
    NONE,
    FIXED,
    PERCENTAGE
}

enum class PaymentMode(val displayName: String) {
    CASH("Cash"),
    UPI("UPI"),
    CARD("Card"),
    BANK("Bank")
}

/**
 * Exchange GST treatment is configurable pending CA confirmation.
 * Provisional rule: calculate GST on bill items after discount, then deduct old gold/silver exchange value.
 */
enum class ExchangeGstMode {
    AFTER_EXCHANGE_PROVISIONAL
}

data class BillItemInput(
    val itemName: String,
    val metal: MetalType,
    val purity: String,
    val grossWeightGrams: BigDecimal,
    val lessWeightGrams: BigDecimal,
    val ratePerGramPaise: Long,
    val makingType: MakingType,
    val makingInput: BigDecimal,
    val stoneChargePaise: Long = 0L,
    val huid: String? = null
)

data class CalculatedBillItem(
    val itemName: String,
    val metal: MetalType,
    val purity: String,
    val grossWeightGrams: BigDecimal,
    val lessWeightGrams: BigDecimal,
    val netWeightGrams: BigDecimal,
    val ratePerGramPaise: Long,
    val metalValuePaise: Long,
    val makingType: MakingType,
    val makingInput: BigDecimal,
    val makingAmountPaise: Long,
    val stoneChargePaise: Long,
    val huid: String?,
    val itemAmountPaise: Long
)

data class ExchangeItemInput(
    val metal: MetalType,
    val purity: String,
    val weightGrams: BigDecimal,
    val ratePerGramPaise: Long,
    val deductionPercent: BigDecimal
)

data class CalculatedExchangeItem(
    val metal: MetalType,
    val purity: String,
    val weightGrams: BigDecimal,
    val ratePerGramPaise: Long,
    val deductionPercent: BigDecimal,
    val exchangeValuePaise: Long
)

data class PaymentEntryInput(
    val mode: PaymentMode,
    val amountPaise: Long
)

data class BillCalculationInput(
    val items: List<BillItemInput>,
    val exchanges: List<ExchangeItemInput> = emptyList(),
    val discountType: DiscountType = DiscountType.NONE,
    val discountValue: BigDecimal = BigDecimal.ZERO,
    val gstEnabled: Boolean = true,
    val stoneGstRatePercent: BigDecimal = BigDecimal("3"),
    val payments: List<PaymentEntryInput> = emptyList(),
    val exchangeGstMode: ExchangeGstMode = ExchangeGstMode.AFTER_EXCHANGE_PROVISIONAL
)

data class BillCalculationResult(
    val items: List<CalculatedBillItem>,
    val exchanges: List<CalculatedExchangeItem>,
    val totalGrossWeightGrams: BigDecimal,
    val totalLessWeightGrams: BigDecimal,
    val totalNetWeightGrams: BigDecimal,
    val totalMetalValuePaise: Long,
    val totalMakingValuePaise: Long,
    val totalStoneValuePaise: Long,
    val subtotalPaise: Long,
    val discountAmountPaise: Long,
    val metalDiscountPaise: Long,
    val makingDiscountPaise: Long,
    val stoneDiscountPaise: Long,
    val metalTaxablePaise: Long,
    val makingTaxablePaise: Long,
    val stoneTaxablePaise: Long,
    val gstEnabled: Boolean,
    val metalCgstPaise: Long,
    val metalSgstPaise: Long,
    val metalGstPaise: Long,
    val makingCgstPaise: Long,
    val makingSgstPaise: Long,
    val makingGstPaise: Long,
    val stoneGstRatePercent: BigDecimal,
    val stoneCgstPaise: Long,
    val stoneSgstPaise: Long,
    val stoneGstPaise: Long,
    val totalGstPaise: Long,
    val exchangeValuePaise: Long,
    val grandTotalBeforeRoundOffPaise: Long,
    val roundOffPaise: Long,
    val grandTotalPaise: Long,
    val totalPaidPaise: Long,
    val balanceDuePaise: Long,
    val amountInWords: String
)
