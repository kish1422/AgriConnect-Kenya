package com.example.domain.analytics

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

val KENYA_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Africa/Nairobi")
const val TAX_PREP_LEAD_DAYS = 5
const val TAX_DRAFT_DISCLAIMER = "DRAFT FOR ACCOUNTANT — NOT FILED WITH KRA"

enum class AnomalySeverity { LOW, MEDIUM, HIGH }

data class UnusualActivityItem(
    val category: String, // PRICE_OVERRIDE, CANCELLATION, EDITED_RECORD, PAYMENT_ANOMALY
    val severity: AnomalySeverity,
    val title: String,
    val detail: String,
    val referenceId: String,
)

data class AnalyticsOrderInput(
    val orderId: String,
    val buyerUid: String,
    val buyerName: String,
    val buyerTypeLabel: String,
    val county: String,
    val status: String, // ORDER_PLACED..DELIVERED, CANCELLED
    val paymentStatus: String, // UNPAID, PARTIAL, PAID, OVERPAID
    val totalKsh: Long,
    val paidAmountKsh: Long,
    val creditedAmountKsh: Long,
    val balanceDueKsh: Long,
    val createdAtMillis: Long,
    val items: List<AnalyticsOrderItemInput>,
)

data class AnalyticsOrderItemInput(
    val productName: String,
    val unit: String,
    val quantity: Double,
    val unitPriceKsh: Long,
    val lineTotalKsh: Long,
)

data class AnalyticsReceiptInput(
    val receiptNumber: String,
    val orderId: String,
    val channel: String, // MPESA_PAYBILL or BANK_TRANSFER
    val paymentReference: String,
    val amountKsh: Long,
    val issuedAtMillis: Long,
)

data class AnalyticsTxInput(
    val orderId: String,
    val channel: String,
    val status: String, // PENDING_SERVER_DISPATCH, CONFIRMED, FAILED, DUPLICATE_IGNORED
    val amountKsh: Long,
    val reference: String,
    val reason: String,
    val createdAtMillis: Long,
)

data class AnalyticsCreditNoteInput(
    val creditNoteNumber: String,
    val invoiceNumber: String,
    val orderId: String,
    val amountKsh: Long,
    val reason: String,
    val issuedAtMillis: Long,
)

data class AnalyticsBatchInput(
    val id: String,
    val productName: String,
    val grade: String,
    val unit: String,
    val sellableQuantity: Double,
    val landedCostPerUnitKsh: Double,
    val suggestedPriceKsh: Double,
    val approvedPriceKsh: Double,
    val totalExpensesKsh: Double,
    val transportKsh: Double,
    val labourKsh: Double,
    val packagingKsh: Double,
    val storageKsh: Double,
    val paymentChargesKsh: Double,
    val otherKsh: Double,
    val otherDescription: String,
    val spoilagePercent: Double,
    val published: Boolean,
    val updatedAtMillis: Long,
)

data class AnalyticsPurchaseInput(
    val submissionId: String,
    val farmerRef: String, // Private admin/accountant only
    val productName: String,
    val grade: String,
    val unit: String,
    val acceptedQuantity: Double,
    val unitPriceKsh: Double,
    val owedAmountKsh: Double,
    val paidAmountKsh: Double,
    val acceptedAtMillis: Long,
)

data class AnalyticsAuditInput(
    val id: String,
    val actionType: String,
    val targetId: String,
    val summary: String,
    val createdAtMillis: Long,
)

data class StockSnapshotItem(
    val productName: String,
    val grade: String,
    val unit: String,
    val availableQuantity: Double,
    val landedCostKsh: Double,
    val approvedPriceKsh: Double,
    val isLowStock: Boolean,
    val published: Boolean,
)

data class EveningReportSummary(
    val dateKeyEat: String,
    val generatedAtMillis: Long,
    val ordersPlacedCount: Int,
    val grossSalesKsh: Long,
    val creditNotesTotalKsh: Long,
    val netSalesKsh: Long,
    val cashCollectedMpesaKsh: Long,
    val cashCollectedBankKsh: Long,
    val cashCollectedTotalKsh: Long,
    val unpaidOrdersCount: Int,
    val unpaidBalanceTotalKsh: Long,
    val cancelledOrdersCount: Int,
    val cancelledOrdersValueKsh: Long,
    val expensesRecordedKsh: Long,
    val producePurchasesCostKsh: Long,
    val estimatedProfitKsh: Long,
    val stockItems: List<StockSnapshotItem>,
    val totalStockCostValueKsh: Long,
    val lowStockCount: Int,
    val unusualActivities: List<UnusualActivityItem>,
)

data class ProfitBreakdownRow(
    val label: String,
    val ordersOrCount: Int,
    val revenueKsh: Long,
    val estimatedCostKsh: Long,
    val profitKsh: Long,
    val marginPercent: Double,
    val unitsSold: Double = 0.0,
)

data class PaymentReconciliationSummary(
    val mpesaReceiptsTotalKsh: Long,
    val bankReceiptsTotalKsh: Long,
    val totalReceiptsKsh: Long,
    val totalOrderPaidFieldKsh: Long,
    val varianceKsh: Long,
    val isMatched: Boolean,
    val queuedSandboxCount: Int,
    val failedCallbacksCount: Int,
    val duplicateCallbacksIgnoredCount: Int,
    val overpaidOrdersCount: Int,
    val unmatchedOrderIds: List<String>,
)

data class InvestmentRecommendation(
    val target: String,
    val kind: String, // PRODUCT or COUNTY
    val score: Double,
    val revenueKsh: Long,
    val profitKsh: Long,
    val marginPercent: Double,
    val rationale: String,
)

data class MonthlyExpenseBreakdown(
    val transportKsh: Long,
    val labourKsh: Long,
    val packagingKsh: Long,
    val storageKsh: Long,
    val paymentChargesKsh: Long,
    val otherKsh: Long,
) {
    val totalKsh: Long
        get() = transportKsh + labourKsh + packagingKsh + storageKsh + paymentChargesKsh + otherKsh
}

data class MonthlyReportSummary(
    val monthKeyEat: String,
    val generatedAtMillis: Long,
    val grossSalesKsh: Long,
    val creditNotesKsh: Long,
    val netSalesKsh: Long,
    val producePurchasesKsh: Long,
    val expenseBreakdown: MonthlyExpenseBreakdown,
    val grossProfitKsh: Long,
    val netProfitKsh: Long,
    val netMarginPercent: Double,
    val totalOrders: Int,
    val cancelledOrders: Int,
    val byProduct: List<ProfitBreakdownRow>,
    val byCounty: List<ProfitBreakdownRow>,
    val byBuyerType: List<ProfitBreakdownRow>,
    val reconciliation: PaymentReconciliationSummary,
    val investMoreSuggestions: List<InvestmentRecommendation>,
    val watchCloselyWarnings: List<String>,
)

data class TaxFilingDateConfig(
    val id: String,
    val label: String,
    val dueDateIso: String, // YYYY-MM-DD in Kenya time
    val notes: String = "",
)

data class TaxSalesRow(
    val orderId: String,
    val dateEat: String,
    val buyerName: String,
    val grossTotalKsh: Long,
    val creditNotesKsh: Long,
    val netTotalKsh: Long,
    val paidKsh: Long,
    val status: String,
    val etimsNotice: String = "NOT AN eTIMS TAX INVOICE",
)

data class TaxPurchaseRow(
    val submissionId: String,
    val dateEat: String,
    val supplierRef: String, // Strictly private admin/accountant schedule
    val product: String,
    val grade: String,
    val unit: String,
    val quantity: Double,
    val unitPriceKsh: Long,
    val totalCostKsh: Long,
    val paidKsh: Long,
    val owedKsh: Long,
)

data class TaxExpenseRow(
    val batchId: String,
    val dateEat: String,
    val product: String,
    val transportKsh: Long,
    val labourKsh: Long,
    val packagingKsh: Long,
    val storageKsh: Long,
    val paymentChargesKsh: Long,
    val otherKsh: Long,
    val otherDescription: String,
    val totalKsh: Long,
)

data class TaxSchedulePackage(
    val filingLabel: String,
    val dueDateIso: String,
    val daysUntilFiling: Int,
    val isPrepWindowActive: Boolean, // True when 0 <= daysUntilFiling <= 5
    val periodLabel: String,
    val disclaimer: String = TAX_DRAFT_DISCLAIMER,
    val salesRows: List<TaxSalesRow>,
    val purchaseRows: List<TaxPurchaseRow>,
    val expenseRows: List<TaxExpenseRow>,
    val totalSalesKsh: Long,
    val totalCreditNotesKsh: Long,
    val netSalesKsh: Long,
    val totalPurchasesKsh: Long,
    val totalExpensesKsh: Long,
)

object AnalyticsEngine {

    fun formatKenyaDateKey(epochMillis: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = KENYA_TIME_ZONE
        return fmt.format(Date(epochMillis))
    }

    fun formatKenyaMonthKey(epochMillis: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM", Locale.US)
        fmt.timeZone = KENYA_TIME_ZONE
        return fmt.format(Date(epochMillis))
    }

    /**
     * Exact whole calendar days from today (Kenya EAT) until dueDateIso (YYYY-MM-DD).
     */
    fun daysUntilInKenya(dueDateIso: String, nowMillis: Long): Int? {
        val parts = dueDateIso.trim().split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null

        val todayCal = Calendar.getInstance(KENYA_TIME_ZONE).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val targetCal = Calendar.getInstance(KENYA_TIME_ZONE).apply {
            clear()
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, m - 1)
            set(Calendar.DAY_OF_MONTH, d)
        }
        val diffMs = targetCal.timeInMillis - todayCal.timeInMillis
        return (diffMs / 86_400_000L).toInt()
    }

    private fun roundHalfUpLong(value: Double): Long =
        BigDecimal.valueOf(value.takeIf { it.isFinite() } ?: 0.0)
            .setScale(0, RoundingMode.HALF_UP)
            .toLong()

    private fun roundOneDecimal(value: Double): Double =
        BigDecimal.valueOf(value.takeIf { it.isFinite() } ?: 0.0)
            .setScale(1, RoundingMode.HALF_UP)
            .toDouble()

    private fun marginPct(profit: Long, revenue: Long): Double =
        if (revenue <= 0L) 0.0 else roundOneDecimal((profit.toDouble() / revenue.toDouble()) * 100.0)

    private fun buildUnitCostLookup(batches: List<AnalyticsBatchInput>): Map<String, Double> {
        val map = mutableMapOf<String, Double>()
        for (b in batches) {
            if (b.landedCostPerUnitKsh > 0.0) {
                map[b.productName.trim().lowercase(Locale.US)] = b.landedCostPerUnitKsh
            }
        }
        return map
    }

    private fun estimateOrderCost(
        order: AnalyticsOrderInput,
        unitCosts: Map<String, Double>,
    ): Long {
        var cost = 0.0
        for (item in order.items) {
            val unitCost = unitCosts[item.productName.trim().lowercase(Locale.US)]
            // If no linked batch landed cost exists (e.g., demo listing), fall back to 0 cost warning
            if (unitCost != null && unitCost > 0.0) {
                cost += unitCost * item.quantity
            } else {
                cost += item.lineTotalKsh * 0.80 // Conservative 20% default margin estimate when batch missing
            }
        }
        return roundHalfUpLong(cost)
    }

    fun buildEveningReport(
        dateKeyEat: String,
        nowMillis: Long,
        orders: List<AnalyticsOrderInput>,
        receipts: List<AnalyticsReceiptInput>,
        transactions: List<AnalyticsTxInput>,
        creditNotes: List<AnalyticsCreditNoteInput>,
        batches: List<AnalyticsBatchInput>,
        purchases: List<AnalyticsPurchaseInput>,
        auditLogs: List<AnalyticsAuditInput>,
    ): EveningReportSummary {
        val unitCosts = buildUnitCostLookup(batches)

        val dayOrders = orders.filter { formatKenyaDateKey(it.createdAtMillis) == dateKeyEat }
        val activeDayOrders = dayOrders.filter { it.status != "CANCELLED" }
        val cancelledDayOrders = dayOrders.filter { it.status == "CANCELLED" }

        val grossSales = activeDayOrders.sumOf { it.totalKsh }
        val dayCreditNotes = creditNotes.filter { formatKenyaDateKey(it.issuedAtMillis) == dateKeyEat }
        val creditNotesTotal = dayCreditNotes.sumOf { it.amountKsh }
        val netSales = (grossSales - creditNotesTotal).coerceAtLeast(0L)

        val dayReceipts = receipts.filter { formatKenyaDateKey(it.issuedAtMillis) == dateKeyEat }
        val mpesaCash = dayReceipts.filter { it.channel == "MPESA_PAYBILL" }.sumOf { it.amountKsh }
        val bankCash = dayReceipts.filter { it.channel == "BANK_TRANSFER" }.sumOf { it.amountKsh }

        // All active unpaid/part-paid orders across the business (real receivable risk)
        val unpaidOrders = orders.filter { it.status != "CANCELLED" && it.balanceDueKsh > 0L }

        val dayBatches = batches.filter { formatKenyaDateKey(it.updatedAtMillis) == dateKeyEat }
        val expensesRecorded = roundHalfUpLong(dayBatches.sumOf { it.totalExpensesKsh })

        val dayPurchases = purchases.filter { formatKenyaDateKey(it.acceptedAtMillis) == dateKeyEat }
        val purchaseCost = roundHalfUpLong(dayPurchases.sumOf { it.owedAmountKsh })

        val estimatedCogs = activeDayOrders.sumOf { estimateOrderCost(it, unitCosts) }
        val estimatedProfit = netSales - estimatedCogs

        val stockItems = batches.map { b ->
            StockSnapshotItem(
                productName = b.productName,
                grade = b.grade,
                unit = b.unit,
                availableQuantity = b.sellableQuantity,
                landedCostKsh = b.landedCostPerUnitKsh,
                approvedPriceKsh = b.approvedPriceKsh,
                isLowStock = b.sellableQuantity < 25.0,
                published = b.published,
            )
        }.sortedBy { it.availableQuantity }
        val stockCostValue = roundHalfUpLong(batches.sumOf { it.sellableQuantity * it.landedCostPerUnitKsh })

        val anomalies = mutableListOf<UnusualActivityItem>()
        // 1. Price overrides (especially below-cost!)
        for (b in batches) {
            if (b.approvedPriceKsh > 0.0 && b.suggestedPriceKsh > 0.0 &&
                kotlin.math.abs(b.approvedPriceKsh - b.suggestedPriceKsh) >= 1.0
            ) {
                val belowCost = b.landedCostPerUnitKsh > 0.0 && b.approvedPriceKsh < b.landedCostPerUnitKsh
                anomalies.add(
                    UnusualActivityItem(
                        category = "PRICE_OVERRIDE",
                        severity = if (belowCost) AnomalySeverity.HIGH else AnomalySeverity.MEDIUM,
                        title = if (belowCost) "Below-Cost Price Override" else "Manual Price Override",
                        detail = "${b.productName} (${b.grade}): approved KSh ${roundHalfUpLong(b.approvedPriceKsh)} vs suggested KSh ${roundHalfUpLong(b.suggestedPriceKsh)} (cost KSh ${roundOneDecimal(b.landedCostPerUnitKsh)}).",
                        referenceId = b.id,
                    )
                )
            }
        }
        // 2. Cancellations
        for (o in cancelledDayOrders) {
            anomalies.add(
                UnusualActivityItem(
                    category = "CANCELLATION",
                    severity = AnomalySeverity.MEDIUM,
                    title = "Order Cancelled",
                    detail = "${o.orderId} (${o.county}) — KSh ${o.totalKsh}.",
                    referenceId = o.orderId,
                )
            )
        }
        // 3. Edited / adjusted records (Credit Notes + Audit Logs)
        for (cn in dayCreditNotes) {
            anomalies.add(
                UnusualActivityItem(
                    category = "EDITED_RECORD",
                    severity = AnomalySeverity.MEDIUM,
                    title = "Credit Note Adjustment",
                    detail = "${cn.creditNoteNumber} against ${cn.invoiceNumber} (-KSh ${cn.amountKsh}): ${cn.reason}",
                    referenceId = cn.creditNoteNumber,
                )
            )
        }
        for (tx in transactions.filter { formatKenyaDateKey(it.createdAtMillis) == dateKeyEat }) {
            if (tx.status == "FAILED" || tx.status == "DUPLICATE_IGNORED") {
                anomalies.add(
                    UnusualActivityItem(
                        category = "PAYMENT_ANOMALY",
                        severity = if (tx.status == "DUPLICATE_IGNORED") AnomalySeverity.LOW else AnomalySeverity.MEDIUM,
                        title = if (tx.status == "DUPLICATE_IGNORED") "Duplicate Callback Blocked" else "Failed Payment Callback",
                        detail = "${tx.orderId} (KSh ${tx.amountKsh}): ${tx.reason.ifBlank { tx.status }}",
                        referenceId = tx.orderId,
                    )
                )
            }
        }
        for (log in auditLogs.filter { formatKenyaDateKey(it.createdAtMillis) == dateKeyEat }) {
            anomalies.add(
                UnusualActivityItem(
                    category = "EDITED_RECORD",
                    severity = AnomalySeverity.LOW,
                    title = log.actionType,
                    detail = log.summary,
                    referenceId = log.targetId,
                )
            )
        }

        return EveningReportSummary(
            dateKeyEat = dateKeyEat,
            generatedAtMillis = nowMillis,
            ordersPlacedCount = dayOrders.size,
            grossSalesKsh = grossSales,
            creditNotesTotalKsh = creditNotesTotal,
            netSalesKsh = netSales,
            cashCollectedMpesaKsh = mpesaCash,
            cashCollectedBankKsh = bankCash,
            cashCollectedTotalKsh = mpesaCash + bankCash,
            unpaidOrdersCount = unpaidOrders.size,
            unpaidBalanceTotalKsh = unpaidOrders.sumOf { it.balanceDueKsh },
            cancelledOrdersCount = cancelledDayOrders.size,
            cancelledOrdersValueKsh = cancelledDayOrders.sumOf { it.totalKsh },
            expensesRecordedKsh = expensesRecorded,
            producePurchasesCostKsh = purchaseCost,
            estimatedProfitKsh = estimatedProfit,
            stockItems = stockItems,
            totalStockCostValueKsh = stockCostValue,
            lowStockCount = stockItems.count { it.isLowStock },
            unusualActivities = anomalies.sortedByDescending { it.severity.ordinal },
        )
    }

    fun buildMonthlyReport(
        monthKeyEat: String,
        nowMillis: Long,
        orders: List<AnalyticsOrderInput>,
        receipts: List<AnalyticsReceiptInput>,
        transactions: List<AnalyticsTxInput>,
        creditNotes: List<AnalyticsCreditNoteInput>,
        batches: List<AnalyticsBatchInput>,
        purchases: List<AnalyticsPurchaseInput>,
    ): MonthlyReportSummary {
        val unitCosts = buildUnitCostLookup(batches)

        val monthOrders = orders.filter { formatKenyaMonthKey(it.createdAtMillis) == monthKeyEat }
        val activeOrders = monthOrders.filter { it.status != "CANCELLED" }
        val cancelledOrders = monthOrders.filter { it.status == "CANCELLED" }

        val grossSales = activeOrders.sumOf { it.totalKsh }
        val monthCreditNotes = creditNotes.filter { formatKenyaMonthKey(it.issuedAtMillis) == monthKeyEat }
        val creditNotesTotal = monthCreditNotes.sumOf { it.amountKsh }
        val netSales = (grossSales - creditNotesTotal).coerceAtLeast(0L)

        val monthPurchases = purchases.filter { formatKenyaMonthKey(it.acceptedAtMillis) == monthKeyEat }
        val purchasesTotal = roundHalfUpLong(monthPurchases.sumOf { it.owedAmountKsh })

        val monthBatches = batches.filter { formatKenyaMonthKey(it.updatedAtMillis) == monthKeyEat }
        val expenseBreakdown = MonthlyExpenseBreakdown(
            transportKsh = roundHalfUpLong(monthBatches.sumOf { it.transportKsh }),
            labourKsh = roundHalfUpLong(monthBatches.sumOf { it.labourKsh }),
            packagingKsh = roundHalfUpLong(monthBatches.sumOf { it.packagingKsh }),
            storageKsh = roundHalfUpLong(monthBatches.sumOf { it.storageKsh }),
            paymentChargesKsh = roundHalfUpLong(monthBatches.sumOf { it.paymentChargesKsh }),
            otherKsh = roundHalfUpLong(monthBatches.sumOf { it.otherKsh }),
        )

        val estimatedOrderCogs = activeOrders.sumOf { estimateOrderCost(it, unitCosts) }
        val grossProfit = netSales - estimatedOrderCogs
        val netProfit = netSales - purchasesTotal - expenseBreakdown.totalKsh
        val netMargin = marginPct(netProfit, netSales)

        // Profit by product
        val productAgg = mutableMapOf<String, Triple<Long, Long, Double>>() // rev, cost, qty
        val productCounts = mutableMapOf<String, Int>()
        for (o in activeOrders) {
            for (item in o.items) {
                val key = item.productName.trim().ifBlank { "Produce" }
                val uCost = unitCosts[key.lowercase(Locale.US)]
                val lineCost = if (uCost != null && uCost > 0.0) {
                    roundHalfUpLong(uCost * item.quantity)
                } else {
                    roundHalfUpLong(item.lineTotalKsh * 0.80)
                }
                val prev = productAgg[key] ?: Triple(0L, 0L, 0.0)
                productAgg[key] = Triple(prev.first + item.lineTotalKsh, prev.second + lineCost, prev.third + item.quantity)
                productCounts[key] = (productCounts[key] ?: 0) + 1
            }
        }
        val byProduct = productAgg.map { (name, agg) ->
            val profit = agg.first - agg.second
            ProfitBreakdownRow(
                label = name,
                ordersOrCount = productCounts[name] ?: 0,
                revenueKsh = agg.first,
                estimatedCostKsh = agg.second,
                profitKsh = profit,
                marginPercent = marginPct(profit, agg.first),
                unitsSold = agg.third,
            )
        }.sortedByDescending { it.profitKsh }

        // Profit by county
        val byCounty = activeOrders.groupBy { it.county.ifBlank { "Unknown" } }.map { (county, list) ->
            val rev = list.sumOf { it.totalKsh }
            val cost = list.sumOf { estimateOrderCost(it, unitCosts) }
            val profit = rev - cost
            ProfitBreakdownRow(
                label = county,
                ordersOrCount = list.size,
                revenueKsh = rev,
                estimatedCostKsh = cost,
                profitKsh = profit,
                marginPercent = marginPct(profit, rev),
            )
        }.sortedByDescending { it.profitKsh }

        // Profit by buyer type
        val byBuyerType = activeOrders.groupBy { it.buyerTypeLabel.ifBlank { "Individual" } }.map { (bType, list) ->
            val rev = list.sumOf { it.totalKsh }
            val cost = list.sumOf { estimateOrderCost(it, unitCosts) }
            val profit = rev - cost
            ProfitBreakdownRow(
                label = bType,
                ordersOrCount = list.size,
                revenueKsh = rev,
                estimatedCostKsh = cost,
                profitKsh = profit,
                marginPercent = marginPct(profit, rev),
            )
        }.sortedByDescending { it.profitKsh }

        // Reconciliation: receipts vs order paidAmountKsh
        val monthReceipts = receipts.filter { formatKenyaMonthKey(it.issuedAtMillis) == monthKeyEat }
        val monthTxs = transactions.filter { formatKenyaMonthKey(it.createdAtMillis) == monthKeyEat }
        val mpesaTotal = monthReceipts.filter { it.channel == "MPESA_PAYBILL" }.sumOf { it.amountKsh }
        val bankTotal = monthReceipts.filter { it.channel == "BANK_TRANSFER" }.sumOf { it.amountKsh }
        val totalReceipts = mpesaTotal + bankTotal

        val receiptsByOrder = receipts.groupBy { it.orderId }.mapValues { (_, list) -> list.sumOf { it.amountKsh } }
        val unmatchedOrderIds = orders.filter { order ->
            val orderReceipts = receiptsByOrder[order.orderId] ?: 0L
            order.paidAmountKsh != orderReceipts
        }.map { it.orderId }

        val orderPaidSum = monthOrders.sumOf { it.paidAmountKsh }
        val variance = totalReceipts - orderPaidSum

        val reconciliation = PaymentReconciliationSummary(
            mpesaReceiptsTotalKsh = mpesaTotal,
            bankReceiptsTotalKsh = bankTotal,
            totalReceiptsKsh = totalReceipts,
            totalOrderPaidFieldKsh = orderPaidSum,
            varianceKsh = variance,
            isMatched = variance == 0L && unmatchedOrderIds.isEmpty(),
            queuedSandboxCount = monthTxs.count { it.status == "PENDING_SERVER_DISPATCH" || it.status == "AWAITING_CALLBACK" },
            failedCallbacksCount = monthTxs.count { it.status == "FAILED" },
            duplicateCallbacksIgnoredCount = monthTxs.count { it.status == "DUPLICATE_IGNORED" },
            overpaidOrdersCount = orders.count { it.paymentStatus == "OVERPAID" },
            unmatchedOrderIds = unmatchedOrderIds.take(10),
        )

        // Deterministic "where to invest more" scoring
        val suggestions = mutableListOf<InvestmentRecommendation>()
        for (p in byProduct.take(3)) {
            if (p.profitKsh > 0L) {
                val score = roundOneDecimal(p.profitKsh / 100.0 + p.marginPercent * 2.0)
                suggestions.add(
                    InvestmentRecommendation(
                        target = p.label,
                        kind = "PRODUCT",
                        score = score,
                        revenueKsh = p.revenueKsh,
                        profitKsh = p.profitKsh,
                        marginPercent = p.marginPercent,
                        rationale = "${p.marginPercent}% margin on KSh ${p.revenueKsh} sales (${p.ordersOrCount} line orders).",
                    )
                )
            }
        }
        for (c in byCounty.take(2)) {
            if (c.profitKsh > 0L) {
                val score = roundOneDecimal(c.profitKsh / 100.0 + c.marginPercent * 1.5)
                suggestions.add(
                    InvestmentRecommendation(
                        target = c.label,
                        kind = "COUNTY",
                        score = score,
                        revenueKsh = c.revenueKsh,
                        profitKsh = c.profitKsh,
                        marginPercent = c.marginPercent,
                        rationale = "${c.ordersOrCount} orders with ${c.marginPercent}% estimated margin.",
                    )
                )
            }
        }

        val warnings = mutableListOf<String>()
        monthBatches.filter { it.spoilagePercent >= 10.0 }.forEach { b ->
            warnings.add("High spoilage (${b.spoilagePercent}%) on ${b.productName} (${b.grade}).")
        }
        byProduct.filter { it.profitKsh < 0L }.forEach { p ->
            warnings.add("Negative estimated profit on ${p.label} (KSh ${p.profitKsh}).")
        }
        if (!reconciliation.isMatched) {
            warnings.add("M-Pesa/Bank reconciliation variance of KSh ${reconciliation.varianceKsh}; ${reconciliation.unmatchedOrderIds.size} order(s) need review.")
        }

        return MonthlyReportSummary(
            monthKeyEat = monthKeyEat,
            generatedAtMillis = nowMillis,
            grossSalesKsh = grossSales,
            creditNotesKsh = creditNotesTotal,
            netSalesKsh = netSales,
            producePurchasesKsh = purchasesTotal,
            expenseBreakdown = expenseBreakdown,
            grossProfitKsh = grossProfit,
            netProfitKsh = netProfit,
            netMarginPercent = netMargin,
            totalOrders = monthOrders.size,
            cancelledOrders = cancelledOrders.size,
            byProduct = byProduct,
            byCounty = byCounty,
            byBuyerType = byBuyerType,
            reconciliation = reconciliation,
            investMoreSuggestions = suggestions.sortedByDescending { it.score },
            watchCloselyWarnings = warnings,
        )
    }

    /**
     * Prepares accountant-ready Sales, Purchase, and Expense schedules 5 days before each admin-set tax filing date.
     * NEVER files anything with KRA.
     */
    fun buildTaxSchedulePackage(
        filingDate: TaxFilingDateConfig,
        nowMillis: Long,
        periodMonthKeyEat: String,
        orders: List<AnalyticsOrderInput>,
        creditNotes: List<AnalyticsCreditNoteInput>,
        purchases: List<AnalyticsPurchaseInput>,
        batches: List<AnalyticsBatchInput>,
    ): TaxSchedulePackage {
        val daysUntil = daysUntilInKenya(filingDate.dueDateIso, nowMillis) ?: 999
        val isPrepWindow = daysUntil in 0..TAX_PREP_LEAD_DAYS

        val creditByOrder = creditNotes
            .filter { formatKenyaMonthKey(it.issuedAtMillis) == periodMonthKeyEat }
            .groupBy { it.orderId }
            .mapValues { (_, list) -> list.sumOf { it.amountKsh } }

        val salesRows = orders
            .filter { it.status != "CANCELLED" && formatKenyaMonthKey(it.createdAtMillis) == periodMonthKeyEat }
            .sortedBy { it.createdAtMillis }
            .map { o ->
                val cn = creditByOrder[o.orderId] ?: 0L
                TaxSalesRow(
                    orderId = o.orderId,
                    dateEat = formatKenyaDateKey(o.createdAtMillis),
                    buyerName = o.buyerName,
                    grossTotalKsh = o.totalKsh,
                    creditNotesKsh = cn,
                    netTotalKsh = (o.totalKsh - cn).coerceAtLeast(0L),
                    paidKsh = o.paidAmountKsh,
                    status = o.status,
                )
            }

        val purchaseRows = purchases
            .filter { formatKenyaMonthKey(it.acceptedAtMillis) == periodMonthKeyEat }
            .sortedBy { it.acceptedAtMillis }
            .map { p ->
                TaxPurchaseRow(
                    submissionId = p.submissionId,
                    dateEat = formatKenyaDateKey(p.acceptedAtMillis),
                    supplierRef = p.farmerRef,
                    product = p.productName,
                    grade = p.grade,
                    unit = p.unit,
                    quantity = p.acceptedQuantity,
                    unitPriceKsh = roundHalfUpLong(p.unitPriceKsh),
                    totalCostKsh = roundHalfUpLong(p.owedAmountKsh),
                    paidKsh = roundHalfUpLong(p.paidAmountKsh),
                    owedKsh = roundHalfUpLong((p.owedAmountKsh - p.paidAmountKsh).coerceAtLeast(0.0)),
                )
            }

        val expenseRows = batches
            .filter { formatKenyaMonthKey(it.updatedAtMillis) == periodMonthKeyEat }
            .sortedBy { it.updatedAtMillis }
            .map { b ->
                val t = roundHalfUpLong(b.transportKsh)
                val l = roundHalfUpLong(b.labourKsh)
                val pk = roundHalfUpLong(b.packagingKsh)
                val st = roundHalfUpLong(b.storageKsh)
                val pc = roundHalfUpLong(b.paymentChargesKsh)
                val ot = roundHalfUpLong(b.otherKsh)
                TaxExpenseRow(
                    batchId = b.id,
                    dateEat = formatKenyaDateKey(b.updatedAtMillis),
                    product = b.productName,
                    transportKsh = t,
                    labourKsh = l,
                    packagingKsh = pk,
                    storageKsh = st,
                    paymentChargesKsh = pc,
                    otherKsh = ot,
                    otherDescription = b.otherDescription,
                    totalKsh = t + l + pk + st + pc + ot,
                )
            }

        val totalSales = salesRows.sumOf { it.grossTotalKsh }
        val totalCn = salesRows.sumOf { it.creditNotesKsh }

        return TaxSchedulePackage(
            filingLabel = filingDate.label,
            dueDateIso = filingDate.dueDateIso,
            daysUntilFiling = daysUntil,
            isPrepWindowActive = isPrepWindow,
            periodLabel = periodMonthKeyEat,
            salesRows = salesRows,
            purchaseRows = purchaseRows,
            expenseRows = expenseRows,
            totalSalesKsh = totalSales,
            totalCreditNotesKsh = totalCn,
            netSalesKsh = (totalSales - totalCn).coerceAtLeast(0L),
            totalPurchasesKsh = purchaseRows.sumOf { it.totalCostKsh },
            totalExpensesKsh = expenseRows.sumOf { it.totalKsh },
        )
    }

    /**
     * Pure-Kotlin JSON summary of calculated figures passed to Gemini so AI ONLY explains real code-computed numbers.
     */
    fun eveningReportFactsJson(report: EveningReportSummary): String = """{
  "reportType": "DAILY_EVENING_REPORT_EAT",
  "dateEat": "${report.dateKeyEat}",
  "ordersPlaced": ${report.ordersPlacedCount},
  "grossSalesKsh": ${report.grossSalesKsh},
  "creditNotesKsh": ${report.creditNotesTotalKsh},
  "netSalesKsh": ${report.netSalesKsh},
  "cashCollectedMpesaKsh": ${report.cashCollectedMpesaKsh},
  "cashCollectedBankKsh": ${report.cashCollectedBankKsh},
  "cashCollectedTotalKsh": ${report.cashCollectedTotalKsh},
  "unpaidOrdersCount": ${report.unpaidOrdersCount},
  "unpaidBalanceTotalKsh": ${report.unpaidBalanceTotalKsh},
  "cancelledOrdersCount": ${report.cancelledOrdersCount},
  "cancelledOrdersValueKsh": ${report.cancelledOrdersValueKsh},
  "expensesRecordedKsh": ${report.expensesRecordedKsh},
  "producePurchasesCostKsh": ${report.producePurchasesCostKsh},
  "estimatedProfitKsh": ${report.estimatedProfitKsh},
  "totalStockCostValueKsh": ${report.totalStockCostValueKsh},
  "lowStockItemCount": ${report.lowStockCount},
  "unusualActivityCount": ${report.unusualActivities.size},
  "unusualActivities": [${report.unusualActivities.take(6).joinToString(",") { "{\"type\":\"${it.category}\",\"severity\":\"${it.severity}\",\"title\":\"${esc(it.title)}\",\"detail\":\"${esc(it.detail)}\"}" }}]
}"""

    fun monthlyReportFactsJson(report: MonthlyReportSummary): String = """{
  "reportType": "MONTHLY_EXEC_REPORT_EAT",
  "monthEat": "${report.monthKeyEat}",
  "grossSalesKsh": ${report.grossSalesKsh},
  "creditNotesKsh": ${report.creditNotesKsh},
  "netSalesKsh": ${report.netSalesKsh},
  "producePurchasesKsh": ${report.producePurchasesKsh},
  "totalExpensesKsh": ${report.expenseBreakdown.totalKsh},
  "grossProfitKsh": ${report.grossProfitKsh},
  "netProfitKsh": ${report.netProfitKsh},
  "netMarginPercent": ${report.netMarginPercent},
  "reconciliationMatched": ${report.reconciliation.isMatched},
  "mpesaReceiptsKsh": ${report.reconciliation.mpesaReceiptsTotalKsh},
  "bankReceiptsKsh": ${report.reconciliation.bankReceiptsTotalKsh},
  "reconciliationVarianceKsh": ${report.reconciliation.varianceKsh},
  "topProducts": [${report.byProduct.take(4).joinToString(",") { "{\"name\":\"${esc(it.label)}\",\"revenueKsh\":${it.revenueKsh},\"profitKsh\":${it.profitKsh},\"marginPct\":${it.marginPercent}}" }}],
  "topCounties": [${report.byCounty.take(4).joinToString(",") { "{\"county\":\"${esc(it.label)}\",\"revenueKsh\":${it.revenueKsh},\"profitKsh\":${it.profitKsh},\"marginPct\":${it.marginPercent}}" }}],
  "byBuyerType": [${report.byBuyerType.take(5).joinToString(",") { "{\"buyerType\":\"${esc(it.label)}\",\"revenueKsh\":${it.revenueKsh},\"profitKsh\":${it.profitKsh},\"marginPct\":${it.marginPercent}}" }}],
  "warnings": [${report.watchCloselyWarnings.take(5).joinToString(",") { "\"${esc(it)}\"" }}]
}"""

    private fun esc(s: String): String = s
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", " ")
        .replace("\r", " ")
}
