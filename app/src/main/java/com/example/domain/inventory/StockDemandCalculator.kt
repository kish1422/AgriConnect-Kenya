package com.example.domain.inventory

import com.example.data.firestore.AdminBatchDoc
import com.example.data.firestore.BuyerOrderDoc
import com.example.data.firestore.OrderFulfillmentStatus
import com.example.data.firestore.buildBatchKey
import com.example.domain.model.ProduceGrade
import kotlin.math.abs

enum class StockBalanceStatus(val displayLabel: String) {
    SURPLUS("Surplus"),
    BALANCED("Balanced"),
    DEFICIT("Deficit"),
}

data class ProductStockDemandPosition(
    val batchKey: String,
    val productType: String,
    val grade: ProduceGrade,
    val unit: String,
    val batchSellableQuantity: Double,
    val deliveredQuantity: Double,
    val remainingStockQuantity: Double,
    val openOrderDemandQuantity: Double,
    val openOrderCount: Int,
) {
    /** Positive = surplus, 0 = balanced, negative = deficit to source. */
    val netQuantity: Double get() = remainingStockQuantity - openOrderDemandQuantity
    val absNetQuantity: Double get() = abs(netQuantity)

    val status: StockBalanceStatus
        get() = when {
            netQuantity > 0.0001 -> StockBalanceStatus.SURPLUS
            netQuantity < -0.0001 -> StockBalanceStatus.DEFICIT
            else -> StockBalanceStatus.BALANCED
        }
}

data class StockDemandSummary(
    val positions: List<ProductStockDemandPosition>,
    val deficitCount: Int,
    val surplusCount: Int,
    val balancedCount: Int,
)

/**
 * Pure-Kotlin internal inventory vs. customer order demand calculator.
 * Customers NEVER see availableQuantity and are NEVER blocked from ordering any quantity;
 * admins & staff use this strictly internally to see real stock, open demand, surplus, and deficit.
 */
object StockDemandCalculator {

    fun calculate(
        batches: List<AdminBatchDoc>,
        orders: List<BuyerOrderDoc>,
    ): StockDemandSummary {
        val batchByKey = batches.associateBy {
            if (it.batchKey.isNotBlank()) it.batchKey
            else buildBatchKey(it.productType, it.parsedGrade, it.unit)
        }

        val deliveredByKey = mutableMapOf<String, Double>()
        val openDemandByKey = mutableMapOf<String, Double>()
        val openOrderIdsByKey = mutableMapOf<String, MutableSet<String>>()
        val itemMetaByKey = mutableMapOf<String, Triple<String, ProduceGrade, String>>()

        orders.forEach { order ->
            val st = order.parsedStatus
            if (st == OrderFulfillmentStatus.CANCELLED) return@forEach

            order.items.forEach { item ->
                val grade = ProduceGrade.entries.firstOrNull {
                    it.name.equals(item.grade, ignoreCase = true) || it.label.equals(item.grade, ignoreCase = true)
                } ?: ProduceGrade.A
                val key = buildBatchKey(item.name, grade, item.unit)
                itemMetaByKey.putIfAbsent(key, Triple(item.name.trim(), grade, item.unit.trim()))

                if (st == OrderFulfillmentStatus.DELIVERED) {
                    deliveredByKey[key] = (deliveredByKey[key] ?: 0.0) + item.quantity
                } else {
                    openDemandByKey[key] = (openDemandByKey[key] ?: 0.0) + item.quantity
                    openOrderIdsByKey.getOrPut(key) { mutableSetOf() }.add(order.orderId)
                }
            }
        }

        val allKeys = (batchByKey.keys + openDemandByKey.keys + deliveredByKey.keys).toSet()
        val positions = allKeys.map { key ->
            val batch = batchByKey[key]
            val meta = itemMetaByKey[key]
            val productType = batch?.productType?.ifBlank { meta?.first.orEmpty() } ?: meta?.first.orEmpty()
            val grade = batch?.parsedGrade ?: meta?.second ?: ProduceGrade.A
            val unit = batch?.unit?.ifBlank { meta?.third.orEmpty() } ?: meta?.third.orEmpty()

            val sellable = batch?.sellableQuantity ?: 0.0
            val delivered = deliveredByKey[key] ?: 0.0
            val remaining = (sellable - delivered).coerceAtLeast(0.0)
            val openDemand = openDemandByKey[key] ?: 0.0
            val openCount = openOrderIdsByKey[key]?.size ?: 0

            ProductStockDemandPosition(
                batchKey = key,
                productType = productType.ifBlank { key },
                grade = grade,
                unit = unit.ifBlank { "unit" },
                batchSellableQuantity = sellable,
                deliveredQuantity = delivered,
                remainingStockQuantity = remaining,
                openOrderDemandQuantity = openDemand,
                openOrderCount = openCount,
            )
        }.sortedWith(
            // Deficits first so staff act on shortages immediately!
            compareBy<ProductStockDemandPosition> {
                when (it.status) {
                    StockBalanceStatus.DEFICIT -> 0
                    StockBalanceStatus.BALANCED -> 1
                    StockBalanceStatus.SURPLUS -> 2
                }
            }.thenBy { it.netQuantity }.thenBy { it.productType.lowercase() }
        )

        return StockDemandSummary(
            positions = positions,
            deficitCount = positions.count { it.status == StockBalanceStatus.DEFICIT },
            surplusCount = positions.count { it.status == StockBalanceStatus.SURPLUS },
            balancedCount = positions.count { it.status == StockBalanceStatus.BALANCED },
        )
    }

    /**
     * Checks whether any item in a specific order belongs to a product currently in deficit.
     */
    fun deficitsForOrder(
        order: BuyerOrderDoc,
        summary: StockDemandSummary,
    ): List<ProductStockDemandPosition> {
        val posByKey = summary.positions.associateBy { it.batchKey }
        return order.items.mapNotNull { item ->
            val grade = ProduceGrade.entries.firstOrNull {
                it.name.equals(item.grade, ignoreCase = true) || it.label.equals(item.grade, ignoreCase = true)
            } ?: ProduceGrade.A
            val pos = posByKey[buildBatchKey(item.name, grade, item.unit)]
            if (pos != null && pos.status == StockBalanceStatus.DEFICIT) pos else null
        }.distinctBy { it.batchKey }
    }
}
