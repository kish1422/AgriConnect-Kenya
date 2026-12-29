package com.example

import com.example.domain.analytics.AnalyticsAuditInput
import com.example.domain.analytics.AnalyticsBatchInput
import com.example.domain.analytics.AnalyticsCreditNoteInput
import com.example.domain.analytics.AnalyticsEngine
import com.example.domain.analytics.AnalyticsOrderInput
import com.example.domain.analytics.AnalyticsOrderItemInput
import com.example.domain.analytics.AnalyticsPurchaseInput
import com.example.domain.analytics.AnalyticsReceiptInput
import com.example.domain.analytics.AnalyticsTxInput
import com.example.domain.analytics.AnomalySeverity
import com.example.domain.analytics.KENYA_TIME_ZONE
import com.example.domain.analytics.TAX_DRAFT_DISCLAIMER
import com.example.domain.analytics.TaxFilingDateConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AnalyticsEngineTest {

    private fun eatMillis(year: Int, month1Based: Int, day: Int, hour: Int, minute: Int = 0): Long =
        Calendar.getInstance(KENYA_TIME_ZONE).apply {
            clear()
            set(year, month1Based - 1, day, hour, minute, 0)
        }.timeInMillis

    @Test
    fun eveningReportBucketsByKenyaTimeAndFlagsUnusualActivity() {
        // 2026-12-28 22:30 EAT is still 2026-12-28 in Nairobi (19:30 UTC)
        val todayMs = eatMillis(2026, 12, 28, 22, 30)
        val yesterdayMs = eatMillis(2026, 12, 27, 23, 0)

        val orders = listOf(
            AnalyticsOrderInput(
                orderId = "AC-1",
                buyerUid = "b1",
                buyerName = "Fresh Mart",
                buyerTypeLabel = "Retailer",
                county = "Nairobi",
                status = "CONFIRMED",
                paymentStatus = "PARTIAL",
                totalKsh = 10_000L,
                paidAmountKsh = 4_000L,
                creditedAmountKsh = 0L,
                balanceDueKsh = 6_000L,
                createdAtMillis = todayMs,
                items = listOf(AnalyticsOrderItemInput("Tomatoes", "kg", 100.0, 100L, 10_000L)),
            ),
            AnalyticsOrderInput(
                orderId = "AC-2",
                buyerUid = "b2",
                buyerName = "Hotel Acacia",
                buyerTypeLabel = "Restaurant",
                county = "Kisumu",
                status = "CANCELLED",
                paymentStatus = "UNPAID",
                totalKsh = 3_000L,
                paidAmountKsh = 0L,
                creditedAmountKsh = 0L,
                balanceDueKsh = 0L,
                createdAtMillis = todayMs,
                items = listOf(AnalyticsOrderItemInput("Tomatoes", "kg", 30.0, 100L, 3_000L)),
            ),
            AnalyticsOrderInput(
                orderId = "AC-OLD",
                buyerUid = "b1",
                buyerName = "Fresh Mart",
                buyerTypeLabel = "Retailer",
                county = "Nairobi",
                status = "DELIVERED",
                paymentStatus = "PAID",
                totalKsh = 5_000L,
                paidAmountKsh = 5_000L,
                creditedAmountKsh = 0L,
                balanceDueKsh = 0L,
                createdAtMillis = yesterdayMs,
                items = listOf(AnalyticsOrderItemInput("Tomatoes", "kg", 50.0, 100L, 5_000L)),
            ),
        )
        val receipts = listOf(
            AnalyticsReceiptInput("RCT-1", "AC-1", "MPESA_PAYBILL", "REF1", 4_000L, todayMs),
        )
        val batches = listOf(
            AnalyticsBatchInput(
                id = "tomatoes__a__kg",
                productName = "Tomatoes",
                grade = "A",
                unit = "kg",
                sellableQuantity = 20.0, // Low stock (< 25)
                landedCostPerUnitKsh = 70.0,
                suggestedPriceKsh = 88.0,
                approvedPriceKsh = 65.0, // BELOW COST override!
                totalExpensesKsh = 2_000.0,
                transportKsh = 1_000.0,
                labourKsh = 1_000.0,
                packagingKsh = 0.0,
                storageKsh = 0.0,
                paymentChargesKsh = 0.0,
                otherKsh = 0.0,
                otherDescription = "",
                spoilagePercent = 5.0,
                published = true,
                updatedAtMillis = todayMs,
            )
        )
        val creditNotes = listOf(
            AnalyticsCreditNoteInput("CN-1", "INV-AC-1", "AC-1", 500L, "Damaged crate", todayMs),
        )
        val report = AnalyticsEngine.buildEveningReport(
            dateKeyEat = "2026-12-28",
            nowMillis = todayMs,
            orders = orders,
            receipts = receipts,
            transactions = emptyList<AnalyticsTxInput>(),
            creditNotes = creditNotes,
            batches = batches,
            purchases = emptyList<AnalyticsPurchaseInput>(),
            auditLogs = emptyList<AnalyticsAuditInput>(),
        )

        assertEquals(2, report.ordersPlacedCount)
        assertEquals(10_000L, report.grossSalesKsh)
        assertEquals(500L, report.creditNotesTotalKsh)
        assertEquals(9_500L, report.netSalesKsh)
        assertEquals(4_000L, report.cashCollectedMpesaKsh)
        assertEquals(1, report.unpaidOrdersCount)
        assertEquals(6_000L, report.unpaidBalanceTotalKsh)
        assertEquals(1, report.cancelledOrdersCount)
        assertEquals(1, report.lowStockCount)
        assertTrue(report.unusualActivities.any { it.category == "PRICE_OVERRIDE" && it.severity == AnomalySeverity.HIGH })
        assertTrue(report.unusualActivities.any { it.category == "CANCELLATION" })
        assertTrue(report.unusualActivities.any { it.category == "EDITED_RECORD" })
    }

    @Test
    fun monthlyReportComputesBreakdownsAndReconciliationMismatch() {
        val ms = eatMillis(2026, 12, 15, 14, 0)
        val orders = listOf(
            AnalyticsOrderInput(
                orderId = "AC-10",
                buyerUid = "b1",
                buyerName = "Savannah Cafe",
                buyerTypeLabel = "Restaurant",
                county = "Nairobi",
                status = "DELIVERED",
                paymentStatus = "PAID",
                totalKsh = 8_700L,
                paidAmountKsh = 8_700L,
                creditedAmountKsh = 0L,
                balanceDueKsh = 0L,
                createdAtMillis = ms,
                items = listOf(AnalyticsOrderItemInput("Tomatoes", "kg", 100.0, 87L, 8_700L)),
            ),
            AnalyticsOrderInput(
                orderId = "AC-11",
                buyerUid = "b2",
                buyerName = "Meru School",
                buyerTypeLabel = "Institution",
                county = "Meru",
                status = "CONFIRMED",
                paymentStatus = "PARTIAL",
                totalKsh = 5_000L,
                paidAmountKsh = 2_000L,
                creditedAmountKsh = 0L,
                balanceDueKsh = 3_000L,
                createdAtMillis = ms,
                items = listOf(AnalyticsOrderItemInput("Avocados", "kg", 50.0, 100L, 5_000L)),
            ),
        )
        val receipts = listOf(
            AnalyticsReceiptInput("RCT-10", "AC-10", "MPESA_PAYBILL", "MP1", 8_700L, ms),
            AnalyticsReceiptInput("RCT-11", "AC-11", "BANK_TRANSFER", "BK1", 2_000L, ms),
        )
        val batches = listOf(
            AnalyticsBatchInput(
                "b-tom", "Tomatoes", "A", "kg", 200.0, 69.47, 87.0, 87.0,
                6000.0, 2000.0, 2000.0, 1000.0, 500.0, 500.0, 0.0, "", 5.0, true, ms
            )
        )
        val purchases = listOf(
            AnalyticsPurchaseInput("sub1", "F-1", "Tomatoes", "A", "kg", 100.0, 50.0, 5_000.0, 5_000.0, ms),
        )
        val report = AnalyticsEngine.buildMonthlyReport(
            monthKeyEat = "2026-12",
            nowMillis = ms,
            orders = orders,
            receipts = receipts,
            transactions = listOf(AnalyticsTxInput("AC-11", "MPESA_PAYBILL", "DUPLICATE_IGNORED", 2000L, "BK1", "dup", ms)),
            creditNotes = emptyList(),
            batches = batches,
            purchases = purchases,
        )

        assertEquals(13_700L, report.grossSalesKsh)
        assertEquals(6_000L, report.expenseBreakdown.totalKsh)
        assertTrue(report.reconciliation.isMatched)
        assertEquals(8_700L, report.reconciliation.mpesaReceiptsTotalKsh)
        assertEquals(2_000L, report.reconciliation.bankReceiptsTotalKsh)
        assertEquals(1, report.reconciliation.duplicateCallbacksIgnoredCount)
        assertEquals(2, report.byCounty.size)
        assertEquals(2, report.byBuyerType.size)
        assertTrue(report.investMoreSuggestions.isNotEmpty())
    }

    @Test
    fun taxScheduleTriggersFiveDaysBeforeAdminFilingDate() {
        val nowMs = eatMillis(2026, 12, 15, 9, 0)
        val dueSoon = TaxFilingDateConfig("t1", "VAT Monthly Return", "2026-12-20")
        val dueLater = TaxFilingDateConfig("t2", "Annual Return", "2027-06-30")

        val soonPkg = AnalyticsEngine.buildTaxSchedulePackage(
            dueSoon, nowMs, "2026-12", emptyList(), emptyList(), emptyList(), emptyList()
        )
        val laterPkg = AnalyticsEngine.buildTaxSchedulePackage(
            dueLater, nowMs, "2026-12", emptyList(), emptyList(), emptyList(), emptyList()
        )

        assertEquals(5, soonPkg.daysUntilFiling)
        assertTrue(soonPkg.isPrepWindowActive)
        assertEquals(TAX_DRAFT_DISCLAIMER, soonPkg.disclaimer)
        assertFalse(laterPkg.isPrepWindowActive)
    }
}
