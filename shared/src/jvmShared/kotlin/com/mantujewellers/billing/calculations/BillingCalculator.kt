package com.mantujewellers.billing.calculations

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Central, independently testable financial calculation engine for Mantu Jewellers.
 * All monetary amounts are computed in integer paise (1 INR = 100 paise) using BigDecimal
 * with deterministic HALF_UP rounding. Never uses Float or Double.
 */
object BillingCalculator {

    private val HUNDRED = BigDecimal("100")
    private val TWO = BigDecimal("2")
    private val METAL_GST_RATE = BigDecimal("3")
    private val MAKING_GST_RATE = BigDecimal("5")

    fun calculateItem(input: BillItemInput): CalculatedBillItem {
        require(input.itemName.isNotBlank()) { "Item name cannot be blank" }
        require(input.grossWeightGrams > BigDecimal.ZERO) { "Gross weight must be positive" }
        require(input.lessWeightGrams >= BigDecimal.ZERO) { "Less weight cannot be negative" }
        val netWeight = input.grossWeightGrams.subtract(input.lessWeightGrams)
            .setScale(3, RoundingMode.HALF_UP)
        require(netWeight > BigDecimal.ZERO) { "Net weight must be greater than zero" }
        require(input.ratePerGramPaise > 0L) { "Rate per gram must be greater than zero" }
        require(input.stoneChargePaise >= 0L) { "Stone charges cannot be negative" }
        require(input.makingInput >= BigDecimal.ZERO) { "Making input cannot be negative" }

        val metalValuePaise = netWeight
            .multiply(BigDecimal.valueOf(input.ratePerGramPaise))
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()

        val makingAmountPaise = when (input.makingType) {
            MakingType.PERCENTAGE -> {
                BigDecimal.valueOf(metalValuePaise)
                    .multiply(input.makingInput)
                    .divide(HUNDRED, 0, RoundingMode.HALF_UP)
                    .longValueExact()
            }
            MakingType.PER_GRAM -> {
                // makingInput is in Rupees per gram -> convert to paise (* 100)
                netWeight
                    .multiply(input.makingInput)
                    .multiply(HUNDRED)
                    .setScale(0, RoundingMode.HALF_UP)
                    .longValueExact()
            }
            MakingType.FLAT -> {
                // makingInput is in Rupees -> convert to paise (* 100)
                input.makingInput
                    .multiply(HUNDRED)
                    .setScale(0, RoundingMode.HALF_UP)
                    .longValueExact()
            }
        }

        val itemAmountPaise = metalValuePaise + makingAmountPaise + input.stoneChargePaise

        return CalculatedBillItem(
            itemName = input.itemName.trim(),
            metal = input.metal,
            purity = input.purity,
            grossWeightGrams = input.grossWeightGrams.setScale(3, RoundingMode.HALF_UP),
            lessWeightGrams = input.lessWeightGrams.setScale(3, RoundingMode.HALF_UP),
            netWeightGrams = netWeight,
            ratePerGramPaise = input.ratePerGramPaise,
            metalValuePaise = metalValuePaise,
            makingType = input.makingType,
            makingInput = input.makingInput,
            makingAmountPaise = makingAmountPaise,
            stoneChargePaise = input.stoneChargePaise,
            huid = input.huid?.trim()?.takeIf { it.isNotEmpty() },
            itemAmountPaise = itemAmountPaise
        )
    }

    fun calculateExchange(input: ExchangeItemInput): CalculatedExchangeItem {
        require(input.weightGrams > BigDecimal.ZERO) { "Exchange weight must be positive" }
        require(input.ratePerGramPaise > 0L) { "Exchange rate must be positive" }
        require(input.deductionPercent >= BigDecimal.ZERO && input.deductionPercent <= HUNDRED) {
            "Deduction percentage must be between 0 and 100"
        }

        val netPercent = HUNDRED.subtract(input.deductionPercent)
        val exchangeValuePaise = input.weightGrams.setScale(3, RoundingMode.HALF_UP)
            .multiply(BigDecimal.valueOf(input.ratePerGramPaise))
            .multiply(netPercent)
            .divide(HUNDRED, 0, RoundingMode.HALF_UP)
            .longValueExact()

        return CalculatedExchangeItem(
            metal = input.metal,
            purity = input.purity,
            weightGrams = input.weightGrams.setScale(3, RoundingMode.HALF_UP),
            ratePerGramPaise = input.ratePerGramPaise,
            deductionPercent = input.deductionPercent,
            exchangeValuePaise = exchangeValuePaise
        )
    }

    fun calculateBill(input: BillCalculationInput): BillCalculationResult {
        require(input.items.isNotEmpty()) { "At least one bill item is required" }

        val calculatedItems = input.items.map { calculateItem(it) }
        val calculatedExchanges = input.exchanges.map { calculateExchange(it) }

        val totalGross = calculatedItems.fold(BigDecimal.ZERO) { acc, i -> acc.add(i.grossWeightGrams) }
            .setScale(3, RoundingMode.HALF_UP)
        val totalLess = calculatedItems.fold(BigDecimal.ZERO) { acc, i -> acc.add(i.lessWeightGrams) }
            .setScale(3, RoundingMode.HALF_UP)
        val totalNet = calculatedItems.fold(BigDecimal.ZERO) { acc, i -> acc.add(i.netWeightGrams) }
            .setScale(3, RoundingMode.HALF_UP)

        val totalMetal = calculatedItems.sumOf { it.metalValuePaise }
        val totalMaking = calculatedItems.sumOf { it.makingAmountPaise }
        val totalStone = calculatedItems.sumOf { it.stoneChargePaise }
        val subtotal = totalMetal + totalMaking + totalStone

        // Discount applied before GST
        val rawDiscountPaise = when (input.discountType) {
            DiscountType.NONE -> 0L
            DiscountType.FIXED -> {
                require(input.discountValue >= BigDecimal.ZERO) { "Discount cannot be negative" }
                input.discountValue.multiply(HUNDRED).setScale(0, RoundingMode.HALF_UP).longValueExact()
            }
            DiscountType.PERCENTAGE -> {
                require(input.discountValue >= BigDecimal.ZERO && input.discountValue <= HUNDRED) {
                    "Discount percentage must be between 0 and 100"
                }
                BigDecimal.valueOf(subtotal)
                    .multiply(input.discountValue)
                    .divide(HUNDRED, 0, RoundingMode.HALF_UP)
                    .longValueExact()
            }
        }
        require(rawDiscountPaise <= subtotal) { "Discount cannot exceed subtotal" }

        // Proportional allocation across metal, making, and stone
        val (metalDiscount, makingDiscount, stoneDiscount) = allocateDiscount(
            totalDiscount = rawDiscountPaise,
            totalMetal = totalMetal,
            totalMaking = totalMaking,
            totalStone = totalStone,
            subtotal = subtotal
        )

        val metalTaxable = totalMetal - metalDiscount
        val makingTaxable = totalMaking - makingDiscount
        val stoneTaxable = totalStone - stoneDiscount

        val metalCgst: Long
        val metalSgst: Long
        val makingCgst: Long
        val makingSgst: Long
        val stoneCgst: Long
        val stoneSgst: Long

        if (input.gstEnabled) {
            val metalHalfRate = METAL_GST_RATE.divide(TWO, 4, RoundingMode.HALF_UP)
            metalCgst = computeTax(metalTaxable, metalHalfRate)
            metalSgst = computeTax(metalTaxable, metalHalfRate)

            val makingHalfRate = MAKING_GST_RATE.divide(TWO, 4, RoundingMode.HALF_UP)
            makingCgst = computeTax(makingTaxable, makingHalfRate)
            makingSgst = computeTax(makingTaxable, makingHalfRate)

            val stoneHalfRate = input.stoneGstRatePercent.divide(TWO, 4, RoundingMode.HALF_UP)
            stoneCgst = computeTax(stoneTaxable, stoneHalfRate)
            stoneSgst = computeTax(stoneTaxable, stoneHalfRate)
        } else {
            metalCgst = 0L
            metalSgst = 0L
            makingCgst = 0L
            makingSgst = 0L
            stoneCgst = 0L
            stoneSgst = 0L
        }

        val metalGst = metalCgst + metalSgst
        val makingGst = makingCgst + makingSgst
        val stoneGst = stoneCgst + stoneSgst
        val totalGst = metalGst + makingGst + stoneGst

        val exchangeValue = calculatedExchanges.sumOf { it.exchangeValuePaise }
        val grandBeforeRound = subtotal - rawDiscountPaise + totalGst - exchangeValue
        require(grandBeforeRound > 0L) { "Grand total must be greater than zero" }

        // Round off to nearest whole rupee (100 paise)
        val roundedRupees = BigDecimal.valueOf(grandBeforeRound)
            .divide(HUNDRED, 0, RoundingMode.HALF_UP)
        val grandTotalPaise = roundedRupees.multiply(HUNDRED).longValueExact()
        val roundOffPaise = grandTotalPaise - grandBeforeRound

        val totalPaidPaise = input.payments.sumOf {
            require(it.amountPaise >= 0L) { "Payment amount cannot be negative" }
            it.amountPaise
        }
        require(totalPaidPaise <= grandTotalPaise) { "Total payment cannot exceed grand total" }
        val balanceDuePaise = grandTotalPaise - totalPaidPaise

        return BillCalculationResult(
            items = calculatedItems,
            exchanges = calculatedExchanges,
            totalGrossWeightGrams = totalGross,
            totalLessWeightGrams = totalLess,
            totalNetWeightGrams = totalNet,
            totalMetalValuePaise = totalMetal,
            totalMakingValuePaise = totalMaking,
            totalStoneValuePaise = totalStone,
            subtotalPaise = subtotal,
            discountAmountPaise = rawDiscountPaise,
            metalDiscountPaise = metalDiscount,
            makingDiscountPaise = makingDiscount,
            stoneDiscountPaise = stoneDiscount,
            metalTaxablePaise = metalTaxable,
            makingTaxablePaise = makingTaxable,
            stoneTaxablePaise = stoneTaxable,
            gstEnabled = input.gstEnabled,
            metalCgstPaise = metalCgst,
            metalSgstPaise = metalSgst,
            metalGstPaise = metalGst,
            makingCgstPaise = makingCgst,
            makingSgstPaise = makingSgst,
            makingGstPaise = makingGst,
            stoneGstRatePercent = input.stoneGstRatePercent,
            stoneCgstPaise = stoneCgst,
            stoneSgstPaise = stoneSgst,
            stoneGstPaise = stoneGst,
            totalGstPaise = totalGst,
            exchangeValuePaise = exchangeValue,
            grandTotalBeforeRoundOffPaise = grandBeforeRound,
            roundOffPaise = roundOffPaise,
            grandTotalPaise = grandTotalPaise,
            totalPaidPaise = totalPaidPaise,
            balanceDuePaise = balanceDuePaise,
            amountInWords = AmountInWords.toIndianCurrencyWords(grandTotalPaise)
        )
    }

    private fun computeTax(taxablePaise: Long, ratePercent: BigDecimal): Long {
        if (taxablePaise <= 0L || ratePercent <= BigDecimal.ZERO) return 0L
        return BigDecimal.valueOf(taxablePaise)
            .multiply(ratePercent)
            .divide(HUNDRED, 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    private fun allocateDiscount(
        totalDiscount: Long,
        totalMetal: Long,
        totalMaking: Long,
        totalStone: Long,
        subtotal: Long
    ): Triple<Long, Long, Long> {
        if (totalDiscount == 0L || subtotal == 0L) return Triple(0L, 0L, 0L)

        val subBd = BigDecimal.valueOf(subtotal)
        val discBd = BigDecimal.valueOf(totalDiscount)

        var metalDisc = discBd.multiply(BigDecimal.valueOf(totalMetal))
            .divide(subBd, 0, RoundingMode.HALF_UP).longValueExact()
        var makingDisc = discBd.multiply(BigDecimal.valueOf(totalMaking))
            .divide(subBd, 0, RoundingMode.HALF_UP).longValueExact()
        var stoneDisc = totalDiscount - metalDisc - makingDisc

        // Keep allocation within actual component amounts if rounding pushed stoneDisc negative or over
        if (totalStone == 0L && stoneDisc != 0L) {
            if (totalMaking >= totalMetal) {
                makingDisc += stoneDisc
            } else {
                metalDisc += stoneDisc
            }
            stoneDisc = 0L
        }
        return Triple(metalDisc, makingDisc, stoneDisc)
    }

    /**
     * Daily rate derivations from Gold 24K and Silver 999 (in paise per gram).
     */
    fun calculateGoldPurityRate(rate24KPaise: Long, karat: Int): Long {
        require(rate24KPaise > 0L) { "24K rate must be positive" }
        return BigDecimal.valueOf(rate24KPaise)
            .multiply(BigDecimal.valueOf(karat.toLong()))
            .divide(BigDecimal("24"), 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun calculateSilverPurityRate(rate999Paise: Long, factor: BigDecimal): Long {
        require(rate999Paise > 0L) { "Silver 999 rate must be positive" }
        return BigDecimal.valueOf(rate999Paise)
            .multiply(factor)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }
}
