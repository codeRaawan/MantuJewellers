package com.mantujewellers.billing.calculations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.math.BigDecimal

class BillingCalculatorTest {

    @Test
    fun goldenTest_Rs85125_exactIntermediateValues() {
        val input = BillCalculationInput(
            items = listOf(
                BillItemInput(
                    itemName = "Gold Chain",
                    metal = MetalType.GOLD,
                    purity = "22K",
                    grossWeightGrams = BigDecimal("10.000"),
                    lessWeightGrams = BigDecimal("0.000"),
                    ratePerGramPaise = 750_000L, // Rs 7,500/g
                    makingType = MakingType.PERCENTAGE,
                    makingInput = BigDecimal("10"),
                    stoneChargePaise = 0L
                )
            ),
            gstEnabled = true
        )

        val result = BillingCalculator.calculateBill(input)
        val item = result.items.single()

        assertEquals(BigDecimal("10.000"), item.netWeightGrams)
        assertEquals(7_500_000L, item.metalValuePaise)       // Rs 75,000
        assertEquals(750_000L, item.makingAmountPaise)       // Rs 7,500
        assertEquals(8_250_000L, result.subtotalPaise)       // Rs 82,500

        assertEquals(225_000L, result.metalGstPaise)         // Rs 2,250 (3%)
        assertEquals(112_500L, result.metalCgstPaise)        // Rs 1,125 (1.5%)
        assertEquals(112_500L, result.metalSgstPaise)        // Rs 1,125 (1.5%)

        assertEquals(37_500L, result.makingGstPaise)         // Rs 375 (5%)
        assertEquals(18_750L, result.makingCgstPaise)        // Rs 187.50 (2.5%)
        assertEquals(18_750L, result.makingSgstPaise)        // Rs 187.50 (2.5%)

        assertEquals(262_500L, result.totalGstPaise)         // Rs 2,625
        assertEquals(0L, result.roundOffPaise)
        assertEquals(8_512_500L, result.grandTotalPaise)     // Rs 85,125
        assertEquals(
            "Rupees Eighty-Five Thousand One Hundred Twenty-Five Only",
            result.amountInWords
        )
    }

    @Test
    fun multipleItemsAndMakingMethods() {
        val input = BillCalculationInput(
            items = listOf(
                BillItemInput(
                    itemName = "Gold Ring",
                    metal = MetalType.GOLD,
                    purity = "22K",
                    grossWeightGrams = BigDecimal("5.500"),
                    lessWeightGrams = BigDecimal("0.500"),
                    ratePerGramPaise = 700_000L, // Rs 7,000/g -> 5g = Rs 35,000
                    makingType = MakingType.PER_GRAM,
                    makingInput = BigDecimal("400"), // Rs 400/g * 5g = Rs 2,000
                    stoneChargePaise = 50_000L // Rs 500
                ),
                BillItemInput(
                    itemName = "Silver Payal",
                    metal = MetalType.SILVER,
                    purity = "92.5",
                    grossWeightGrams = BigDecimal("50.000"),
                    lessWeightGrams = BigDecimal("0.000"),
                    ratePerGramPaise = 9_000L, // Rs 90/g -> Rs 4,500
                    makingType = MakingType.FLAT,
                    makingInput = BigDecimal("300"), // Rs 300
                    stoneChargePaise = 0L
                )
            ),
            gstEnabled = true
        )

        val result = BillingCalculator.calculateBill(input)
        assertEquals(BigDecimal("55.500"), result.totalGrossWeightGrams)
        assertEquals(BigDecimal("0.500"), result.totalLessWeightGrams)
        assertEquals(BigDecimal("55.000"), result.totalNetWeightGrams)
        assertEquals(3_950_000L, result.totalMetalValuePaise)  // 35000 + 4500 = 39500
        assertEquals(230_000L, result.totalMakingValuePaise)   // 2000 + 300 = 2300
        assertEquals(50_000L, result.totalStoneValuePaise)     // 500
        assertEquals(4_230_000L, result.subtotalPaise)         // 42300
    }

    @Test
    fun discountAllocationBeforeGst() {
        val input = BillCalculationInput(
            items = listOf(
                BillItemInput(
                    itemName = "Bangle",
                    metal = MetalType.GOLD,
                    purity = "22K",
                    grossWeightGrams = BigDecimal("10.000"),
                    lessWeightGrams = BigDecimal("0.000"),
                    ratePerGramPaise = 750_000L, // 75,000
                    makingType = MakingType.PERCENTAGE,
                    makingInput = BigDecimal("10"), // 7,500
                    stoneChargePaise = 0L
                )
            ),
            discountType = DiscountType.FIXED,
            discountValue = BigDecimal("1100"), // Rs 1,100 on Rs 82,500
            gstEnabled = true
        )

        val result = BillingCalculator.calculateBill(input)
        assertEquals(110_000L, result.discountAmountPaise)
        assertEquals(
            result.discountAmountPaise,
            result.metalDiscountPaise + result.makingDiscountPaise + result.stoneDiscountPaise
        )
        assertEquals(result.totalMetalValuePaise - result.metalDiscountPaise, result.metalTaxablePaise)
        assertEquals(result.totalMakingValuePaise - result.makingDiscountPaise, result.makingTaxablePaise)
    }

    @Test
    fun stoneGstCalculation() {
        val input = BillCalculationInput(
            items = listOf(
                BillItemInput(
                    itemName = "Diamond Ring",
                    metal = MetalType.GOLD,
                    purity = "18K",
                    grossWeightGrams = BigDecimal("4.000"),
                    lessWeightGrams = BigDecimal("0.200"),
                    ratePerGramPaise = 600_000L,
                    makingType = MakingType.FLAT,
                    makingInput = BigDecimal("2000"),
                    stoneChargePaise = 1_000_000L // Rs 10,000
                )
            ),
            gstEnabled = true,
            stoneGstRatePercent = BigDecimal("3")
        )

        val result = BillingCalculator.calculateBill(input)
        assertEquals(15_000L, result.stoneCgstPaise) // Rs 150
        assertEquals(15_000L, result.stoneSgstPaise) // Rs 150
        assertEquals(30_000L, result.stoneGstPaise)  // Rs 300
    }

    @Test
    fun exchangeAndGstOffAndPartPayments() {
        val input = BillCalculationInput(
            items = listOf(
                BillItemInput(
                    itemName = "Necklace",
                    metal = MetalType.GOLD,
                    purity = "22K",
                    grossWeightGrams = BigDecimal("10.000"),
                    lessWeightGrams = BigDecimal("0.000"),
                    ratePerGramPaise = 750_000L,
                    makingType = MakingType.PERCENTAGE,
                    makingInput = BigDecimal("10")
                )
            ),
            exchanges = listOf(
                ExchangeItemInput(
                    metal = MetalType.GOLD,
                    purity = "22K",
                    weightGrams = BigDecimal("2.000"),
                    ratePerGramPaise = 700_000L, // Rs 14,000
                    deductionPercent = BigDecimal("5") // 95% -> Rs 13,300
                )
            ),
            gstEnabled = false,
            payments = listOf(
                PaymentEntryInput(PaymentMode.CASH, 2_000_000L), // Rs 20,000
                PaymentEntryInput(PaymentMode.UPI, 2_256_200L)   // Rs 22,562
            )
        )

        val result = BillingCalculator.calculateBill(input)
        assertEquals(0L, result.totalGstPaise)
        assertEquals(1_330_000L, result.exchangeValuePaise) // Rs 13,300
        assertEquals(8_250_000L - 1_330_000L, result.grandTotalPaise) // Rs 69,200
        assertEquals(4_256_200L, result.totalPaidPaise)
        assertEquals(6_920_000L - 4_256_200L, result.balanceDuePaise)
    }

    @Test
    fun roundingAndPaisePrecision() {
        val input = BillCalculationInput(
            items = listOf(
                BillItemInput(
                    itemName = "Nose Pin",
                    metal = MetalType.GOLD,
                    purity = "22K",
                    grossWeightGrams = BigDecimal("1.005"),
                    lessWeightGrams = BigDecimal("0.000"),
                    ratePerGramPaise = 750_000L,
                    makingType = MakingType.PERCENTAGE,
                    makingInput = BigDecimal("10")
                )
            ),
            gstEnabled = true
        )
        val result = BillingCalculator.calculateBill(input)
        assertEquals(0L, result.grandTotalPaise % 100L)
        assertEquals(result.grandTotalPaise - result.grandTotalBeforeRoundOffPaise, result.roundOffPaise)
    }

    @Test
    fun invalidInputsThrow() {
        assertThrows(IllegalArgumentException::class.java) {
            BillingCalculator.calculateItem(
                BillItemInput(
                    itemName = "Bad",
                    metal = MetalType.GOLD,
                    purity = "22K",
                    grossWeightGrams = BigDecimal("1.000"),
                    lessWeightGrams = BigDecimal("1.500"),
                    ratePerGramPaise = 750_000L,
                    makingType = MakingType.FLAT,
                    makingInput = BigDecimal.ZERO
                )
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            BillingCalculator.calculateItem(
                BillItemInput(
                    itemName = "Zero Rate",
                    metal = MetalType.GOLD,
                    purity = "22K",
                    grossWeightGrams = BigDecimal("1.000"),
                    lessWeightGrams = BigDecimal.ZERO,
                    ratePerGramPaise = 0L,
                    makingType = MakingType.FLAT,
                    makingInput = BigDecimal.ZERO
                )
            )
        }
    }

    @Test
    fun dailyRateDerivations() {
        val gold24k = 800_000L // Rs 8,000/g
        assertEquals(733_333L, BillingCalculator.calculateGoldPurityRate(gold24k, 22))
        assertEquals(600_000L, BillingCalculator.calculateGoldPurityRate(gold24k, 18))
        assertEquals(466_667L, BillingCalculator.calculateGoldPurityRate(gold24k, 14))

        val silver999 = 10_000L // Rs 100/g
        assertEquals(9_250L, BillingCalculator.calculateSilverPurityRate(silver999, BigDecimal("0.925")))
        assertEquals(8_000L, BillingCalculator.calculateSilverPurityRate(silver999, BigDecimal("0.80")))
    }
}
