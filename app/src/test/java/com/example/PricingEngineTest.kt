package com.example

import com.example.domain.model.BatchContribution
import com.example.domain.model.BatchExpenses
import com.example.domain.model.FarmerSubmission
import com.example.domain.model.ProduceCategory
import com.example.domain.model.ProduceGrade
import com.example.domain.pricing.PricingEngine
import com.example.domain.util.KenyaFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class PricingEngineTest {

    @Test
    fun requiredBusinessTestCase_producesExactTotalsAndSuggestedPrice() {
        // 300 kg at KSh 50 + 200 kg at KSh 60, expenses KSh 6,000, spoilage 5%, margin 20%
        val contributions = listOf(
            BatchContribution(
                submissionId = "sub-1",
                farmerUid = "farmer-a",
                quantity = BigDecimal("300"),
                unitPriceKsh = BigDecimal("50"),
            ),
            BatchContribution(
                submissionId = "sub-2",
                farmerUid = "farmer-b",
                quantity = BigDecimal("200"),
                unitPriceKsh = BigDecimal("60"),
            ),
        )
        val expenses = BatchExpenses(
            transportKsh = BigDecimal("3500"),
            labourKsh = BigDecimal("1200"),
            packagingKsh = BigDecimal("800"),
            storageKsh = BigDecimal("300"),
            paymentChargesKsh = BigDecimal("200"),
        )

        val result = PricingEngine.calculate(
            contributions = contributions,
            expenses = expenses,
            spoilagePercent = BigDecimal("5"),
            targetMarginPercent = BigDecimal("20"),
        )

        assertEquals(BigDecimal("33000.00"), result.totalCostKsh)
        assertEquals(0, BigDecimal("475").compareTo(result.sellableQuantity))
        assertEquals(BigDecimal("69.47"), result.landedCostPerUnitDisplay)
        assertEquals(BigDecimal("87"), result.suggestedPriceKsh)
        assertEquals(BigDecimal("41325"), result.estimatedRevenueKsh)
        assertEquals(BigDecimal("8325"), result.estimatedProfitKsh)
        assertFalse(result.isBelowCost)
    }

    @Test
    fun adminOverrideBelowLandedCost_flagsWarningImmediately() {
        val result = PricingEngine.calculate(
            contributions = listOf(
                BatchContribution("s1", "f1", BigDecimal("100"), BigDecimal("60"))
            ),
            expenses = BatchExpenses(transportKsh = BigDecimal("1000")),
            spoilagePercent = BigDecimal.ZERO,
            targetMarginPercent = BigDecimal("20"),
            overridePriceKsh = BigDecimal("65"),
        )

        assertTrue(result.isBelowCost)
        assertEquals(BigDecimal("65"), result.activePriceKsh)
        assertEquals(BigDecimal("-500"), result.estimatedProfitKsh)
    }

    @Test
    fun combineRule_onlyMatchesWhenProductGradeAndUnitMatch() {
        val base = FarmerSubmission(
            id = "1",
            farmerUid = "f1",
            productType = "Tomatoes",
            category = ProduceCategory.VEGETABLES,
            grade = ProduceGrade.A,
            unit = "kg",
            submittedQuantity = 100.0,
            askingPriceKsh = BigDecimal("50"),
            county = "Kirinyaga",
            harvestDateIso = "2026-12-27",
        )
        val sameMatch = base.copy(id = "2", farmerUid = "f2", productType = " tomatoes ", unit = "KG")
        val differentGrade = base.copy(id = "3", farmerUid = "f2", grade = ProduceGrade.B)
        val differentUnit = base.copy(id = "4", farmerUid = "f2", unit = "crate")

        assertTrue(PricingEngine.canCombine(base, sameMatch))
        assertFalse(PricingEngine.canCombine(base, differentGrade))
        assertFalse(PricingEngine.canCombine(base, differentUnit))
    }

    @Test
    fun kenyanPhoneValidation_acceptsStandardKenyanFormats() {
        assertTrue(KenyaFormatters.isValidKenyanPhone("0712345678"))
        assertTrue(KenyaFormatters.isValidKenyanPhone("0112345678"))
        assertTrue(KenyaFormatters.isValidKenyanPhone("+254712345678"))
        assertEquals("+254712345678", KenyaFormatters.normalizeKenyanPhoneToE164("0712 345 678"))
        assertFalse(KenyaFormatters.isValidKenyanPhone("0201234567"))
        assertEquals(47, KenyaFormatters.kenyanCounties.size)
    }
}
