package com.example.domain.pricing

import com.example.domain.model.BatchContribution
import com.example.domain.model.BatchExpenses
import com.example.domain.model.FarmerSubmission
import java.math.BigDecimal
import java.math.RoundingMode

data class BatchPricingBreakdown(
    val totalQuantity: BigDecimal,
    val produceCostKsh: BigDecimal,
    val expensesKsh: BigDecimal,
    val totalCostKsh: BigDecimal,
    val sellableQuantity: BigDecimal,
    val landedCostPerUnitExact: BigDecimal,
    val landedCostPerUnitDisplay: BigDecimal,
    val suggestedPriceKsh: BigDecimal,
    val activePriceKsh: BigDecimal,
    val estimatedRevenueKsh: BigDecimal,
    val estimatedProfitKsh: BigDecimal,
    val isBelowCost: Boolean,
)

/**
 * Pure server-ready pricing and batching calculator for AgriConnect Kenya.
 *
 * Rules:
 * - Combine accepted submissions only when product, grade, and unit match.
 * - total cost = sum(quantity * farmer price) + all expenses
 * - sellable quantity = total quantity * (1 - spoilage %)
 * - landed cost per unit = total cost / sellable quantity
 * - suggested price = landed cost / (1 - target margin), rounded UP to whole shilling
 * - Admin may override selling price; warns immediately when below landed cost.
 */
object PricingEngine {

    val DEFAULT_TARGET_MARGIN_PERCENT: BigDecimal = BigDecimal("20")
    private val HUNDRED = BigDecimal("100")

    fun canCombine(first: FarmerSubmission, second: FarmerSubmission): Boolean {
        return first.productType.trim().equals(second.productType.trim(), ignoreCase = true) &&
            first.grade == second.grade &&
            first.unit.trim().equals(second.unit.trim(), ignoreCase = true)
    }

    fun calculate(
        contributions: List<BatchContribution>,
        expenses: BatchExpenses,
        spoilagePercent: BigDecimal,
        targetMarginPercent: BigDecimal = DEFAULT_TARGET_MARGIN_PERCENT,
        overridePriceKsh: BigDecimal? = null,
    ): BatchPricingBreakdown {
        require(contributions.isNotEmpty()) { "At least one accepted contribution is required." }
        require(spoilagePercent >= BigDecimal.ZERO && spoilagePercent < HUNDRED) {
            "Spoilage percentage must be >= 0 and < 100."
        }
        require(targetMarginPercent >= BigDecimal.ZERO && targetMarginPercent < HUNDRED) {
            "Target margin percentage must be >= 0 and < 100."
        }

        val totalQty = contributions.fold(BigDecimal.ZERO) { acc, item ->
            require(item.quantity > BigDecimal.ZERO) { "Contribution quantity must be positive." }
            require(item.unitPriceKsh >= BigDecimal.ZERO) { "Farmer unit price cannot be negative." }
            acc + item.quantity
        }
        val produceCost = contributions.fold(BigDecimal.ZERO) { acc, item ->
            acc + (item.quantity * item.unitPriceKsh)
        }
        val totalExpenses = expenses.totalKsh
        val totalCost = produceCost + totalExpenses

        val sellableFraction = BigDecimal.ONE - spoilagePercent.divide(HUNDRED, 10, RoundingMode.HALF_UP)
        val sellableQty = totalQty.multiply(sellableFraction).stripTrailingZeros()
        require(sellableQty > BigDecimal.ZERO) { "Sellable quantity must be positive." }

        val landedCostExact = totalCost.divide(sellableQty, 10, RoundingMode.HALF_UP)
        val landedCostDisplay = landedCostExact.setScale(2, RoundingMode.HALF_UP)

        val marginDenominator = BigDecimal.ONE - targetMarginPercent.divide(HUNDRED, 10, RoundingMode.HALF_UP)
        val suggestedPrice = landedCostExact
            .divide(marginDenominator, 10, RoundingMode.HALF_UP)
            .setScale(0, RoundingMode.CEILING)

        val activePrice = (overridePriceKsh ?: suggestedPrice).setScale(0, RoundingMode.HALF_UP)
        val revenue = sellableQty.multiply(activePrice).setScale(0, RoundingMode.HALF_UP)
        val profit = revenue.subtract(totalCost).setScale(0, RoundingMode.HALF_UP)
        val isBelowCost = activePrice < landedCostExact

        return BatchPricingBreakdown(
            totalQuantity = totalQty,
            produceCostKsh = produceCost.setScale(2, RoundingMode.HALF_UP),
            expensesKsh = totalExpenses.setScale(2, RoundingMode.HALF_UP),
            totalCostKsh = totalCost.setScale(2, RoundingMode.HALF_UP),
            sellableQuantity = sellableQty,
            landedCostPerUnitExact = landedCostExact,
            landedCostPerUnitDisplay = landedCostDisplay,
            suggestedPriceKsh = suggestedPrice,
            activePriceKsh = activePrice,
            estimatedRevenueKsh = revenue,
            estimatedProfitKsh = profit,
            isBelowCost = isBelowCost,
        )
    }
}
