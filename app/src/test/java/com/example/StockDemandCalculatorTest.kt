package com.example.domain.inventory

import com.example.data.firestore.AdminBatchDoc
import com.example.data.firestore.BuyerOrderDoc
import com.example.data.firestore.OrderFulfillmentStatus
import com.example.data.firestore.OrderItemDoc
import com.example.domain.model.ProduceGrade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StockDemandCalculatorTest {

    @Test
    fun maizeScenario_7TonnesStockVs10TonnesOrder_reports3TonnesDeficit() {
        val batches = listOf(
            AdminBatchDoc(
                batchKey = "maize__a__kg",
                productType = "Maize",
                grade = ProduceGrade.A.name,
                unit = "kg",
                sellableQuantity = 7000.0, // 7 tonnes real internal stock
                published = true,
            )
        )
        val orders = listOf(
            BuyerOrderDoc(
                orderId = "AC-20261228-MAIZ",
                status = OrderFulfillmentStatus.ORDER_PLACED.name,
                items = listOf(
                    OrderItemDoc(
                        listingId = "maize__a__kg",
                        name = "Maize",
                        grade = ProduceGrade.A.name,
                        unit = "kg",
                        quantity = 10000.0, // 10 tonnes ordered — accepted without blocking!
                        unitPriceKsh = 55L,
                        lineTotalKsh = 550000L,
                    )
                ),
            )
        )

        val summary = StockDemandCalculator.calculate(batches, orders)
        assertEquals(1, summary.deficitCount)
        assertEquals(0, summary.surplusCount)

        val maizePos = summary.positions.single()
        assertEquals(StockBalanceStatus.DEFICIT, maizePos.status)
        assertEquals(7000.0, maizePos.remainingStockQuantity, 0.001)
        assertEquals(10000.0, maizePos.openOrderDemandQuantity, 0.001)
        assertEquals(-3000.0, maizePos.netQuantity, 0.001)
        assertEquals(3000.0, maizePos.absNetQuantity, 0.001)

        val orderDeficits = StockDemandCalculator.deficitsForOrder(orders.first(), summary)
        assertEquals(1, orderDeficits.size)
        assertEquals("Maize", orderDeficits.first().productType)
    }

    @Test
    fun surplusAndCancelledAndDeliveredOrders_calculatedAccurately() {
        val batches = listOf(
            AdminBatchDoc(
                batchKey = "beans__a__kg",
                productType = "Beans",
                grade = ProduceGrade.A.name,
                unit = "kg",
                sellableQuantity = 1000.0,
                published = true,
            )
        )
        val orders = listOf(
            BuyerOrderDoc(
                orderId = "ORD-DELIV",
                status = OrderFulfillmentStatus.DELIVERED.name,
                items = listOf(OrderItemDoc(name = "Beans", grade = "A", unit = "kg", quantity = 200.0)),
            ),
            BuyerOrderDoc(
                orderId = "ORD-OPEN",
                status = OrderFulfillmentStatus.CONFIRMED.name,
                items = listOf(OrderItemDoc(name = "Beans", grade = "A", unit = "kg", quantity = 300.0)),
            ),
            BuyerOrderDoc(
                orderId = "ORD-CANCEL",
                status = OrderFulfillmentStatus.CANCELLED.name,
                items = listOf(OrderItemDoc(name = "Beans", grade = "A", unit = "kg", quantity = 900.0)),
            ),
        )

        val summary = StockDemandCalculator.calculate(batches, orders)
        val pos = summary.positions.single()
        assertEquals(200.0, pos.deliveredQuantity, 0.001)
        assertEquals(800.0, pos.remainingStockQuantity, 0.001)
        assertEquals(300.0, pos.openOrderDemandQuantity, 0.001)
        assertEquals(500.0, pos.netQuantity, 0.001)
        assertEquals(StockBalanceStatus.SURPLUS, pos.status)
        assertTrue(StockDemandCalculator.deficitsForOrder(orders[1], summary).isEmpty())
    }
}
