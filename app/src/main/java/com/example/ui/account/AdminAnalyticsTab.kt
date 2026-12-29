package com.example.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firestore.AdminAuditLogDoc
import com.example.data.firestore.AdminBatchDoc
import com.example.data.firestore.AdminEmailQueueDoc
import com.example.data.firestore.AdminReportSettingsDoc
import com.example.data.firestore.AdminReportSnapshotDoc
import com.example.data.firestore.BuyerOrderDoc
import com.example.data.firestore.BuyerProfileDoc
import com.example.data.firestore.CreditNoteDoc
import com.example.data.firestore.FarmerSubmissionDoc
import com.example.data.firestore.PaymentReceiptDoc
import com.example.data.firestore.PaymentTransactionDoc
import com.example.data.firestore.ProduceSubmissionStatus
import com.example.data.firestore.TaxFilingDateDoc
import com.example.data.pdf.ReportExportGenerator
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
import com.example.domain.analytics.EveningReportSummary
import com.example.domain.analytics.MonthlyReportSummary
import com.example.domain.analytics.TaxFilingDateConfig
import com.example.domain.util.KenyaFormatters
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.DemoAmberText
import com.example.ui.theme.FreshGreen

@Composable
fun AdminAnalyticsContent(
    adminEmail: String,
    buyers: List<BuyerProfileDoc>,
    submissions: List<FarmerSubmissionDoc>,
    batches: List<AdminBatchDoc>,
    orders: List<BuyerOrderDoc>,
    transactions: List<PaymentTransactionDoc>,
    receipts: List<PaymentReceiptDoc>,
    creditNotes: List<CreditNoteDoc>,
    reportSettings: AdminReportSettingsDoc,
    auditLogs: List<AdminAuditLogDoc>,
    savedReports: List<AdminReportSnapshotDoc>,
    emailQueue: List<AdminEmailQueueDoc>,
    eveningAiState: AiExplanationState,
    monthlyAiState: AiExplanationState,
    isBusy: Boolean,
    onExplainEvening: (EveningReportSummary) -> Unit,
    onExplainMonthly: (MonthlyReportSummary) -> Unit,
    onQueueCeoEmail: (reportType: String, periodKey: String, subject: String, body: String) -> Unit,
    onSaveReportSnapshot: (reportType: String, periodKey: String, title: String, summary: String, aiText: String?) -> Unit,
    onSaveReportSettings: (ceoEmail: String, eveningHourEat: Int, monthlyDay: Int, enabled: Boolean, taxDates: List<TaxFilingDateDoc>) -> Unit,
) {
    val context = LocalContext.current
    var subTab by remember { mutableIntStateOf(0) }
    val nowMs = remember(orders.size, receipts.size, batches.size) { System.currentTimeMillis() }
    val todayEat = remember(nowMs) { AnalyticsEngine.formatKenyaDateKey(nowMs) }
    val monthEat = remember(nowMs) { AnalyticsEngine.formatKenyaMonthKey(nowMs) }

    val buyerTypeMap = remember(buyers) {
        buyers.associate { it.userId.ifBlank { it.id } to it.parsedBuyerType.labelRes() }
    }
    val orderInputs = remember(orders, buyerTypeMap, buyers) {
        val buyerTypeByUid = buyers.associate { it.userId.ifBlank { it.id } to it.parsedBuyerType.name }
        orders.map { o ->
            val rawType = buyerTypeByUid[o.buyerUid] ?: "INDIVIDUAL"
            val friendlyType = rawType.lowercase().replaceFirstChar { it.uppercase() }
            AnalyticsOrderInput(
                orderId = o.orderId,
                buyerUid = o.buyerUid,
                buyerName = o.buyerName,
                buyerTypeLabel = friendlyType,
                county = o.deliveryCounty,
                status = o.status,
                paymentStatus = o.paymentStatus,
                totalKsh = o.totalKsh,
                paidAmountKsh = o.paidAmountKsh,
                creditedAmountKsh = o.creditedAmountKsh,
                balanceDueKsh = o.effectiveBalanceDueKsh,
                createdAtMillis = o.createdAt?.toDate()?.time ?: nowMs,
                items = o.items.map {
                    AnalyticsOrderItemInput(it.name, it.unit, it.quantity, it.unitPriceKsh, it.lineTotalKsh)
                },
            )
        }
    }
    val receiptInputs = remember(receipts) {
        receipts.map { r ->
            AnalyticsReceiptInput(r.receiptNumber, r.orderId, r.channel, r.paymentReference, r.amountKsh, r.issuedAtMillis)
        }
    }
    val txInputs = remember(transactions) {
        transactions.map { t ->
            AnalyticsTxInput(t.orderId, t.channel, t.status, t.amountKsh, t.providerReference.orEmpty(), t.failureReason.orEmpty(), t.createdAt?.toDate()?.time ?: nowMs)
        }
    }
    val creditNoteInputs = remember(creditNotes) {
        creditNotes.map { c ->
            AnalyticsCreditNoteInput(c.creditNoteNumber, c.invoiceNumber, c.orderId, c.amountKsh, c.reason, c.issuedAtMillis)
        }
    }
    val batchInputs = remember(batches) {
        batches.map { b ->
            val totalExp = b.transportKsh + b.labourKsh + b.packagingKsh + b.storageKsh + b.paymentChargesKsh + b.otherKsh
            AnalyticsBatchInput(
                id = b.id,
                productName = b.productType,
                grade = b.grade,
                unit = b.unit,
                sellableQuantity = b.sellableQuantity,
                landedCostPerUnitKsh = b.landedCostPerUnitKsh,
                suggestedPriceKsh = b.suggestedPriceKsh,
                approvedPriceKsh = b.approvedPriceKsh,
                totalExpensesKsh = totalExp,
                transportKsh = b.transportKsh,
                labourKsh = b.labourKsh,
                packagingKsh = b.packagingKsh,
                storageKsh = b.storageKsh,
                paymentChargesKsh = b.paymentChargesKsh,
                otherKsh = b.otherKsh,
                otherDescription = b.otherDescription.orEmpty(),
                spoilagePercent = b.spoilagePercent,
                published = b.published,
                updatedAtMillis = b.updatedAt?.toDate()?.time ?: nowMs,
            )
        }
    }
    val purchaseInputs = remember(submissions) {
        submissions.filter { it.parsedStatus == ProduceSubmissionStatus.ACCEPTED }.map { s ->
            AnalyticsPurchaseInput(
                submissionId = s.id,
                farmerRef = "${s.farmerName} (${s.county})",
                productName = s.productType,
                grade = s.grade,
                unit = s.unit,
                acceptedQuantity = s.acceptedQuantity ?: s.submittedQuantity,
                unitPriceKsh = s.acceptedUnitPriceKsh ?: s.askingPriceKsh,
                owedAmountKsh = s.owedAmountKsh,
                paidAmountKsh = s.paidAmountKsh,
                acceptedAtMillis = s.reviewedAt?.toDate()?.time ?: s.createdAt?.toDate()?.time ?: nowMs,
            )
        }
    }
    val auditInputs = remember(auditLogs) {
        auditLogs.map { AnalyticsAuditInput(it.id, it.actionType, it.targetId, it.summary, it.createdAtMillis) }
    }

    val eveningReport = remember(todayEat, orderInputs, receiptInputs, txInputs, creditNoteInputs, batchInputs, purchaseInputs, auditInputs) {
        AnalyticsEngine.buildEveningReport(todayEat, nowMs, orderInputs, receiptInputs, txInputs, creditNoteInputs, batchInputs, purchaseInputs, auditInputs)
    }
    val monthlyReport = remember(monthEat, orderInputs, receiptInputs, txInputs, creditNoteInputs, batchInputs, purchaseInputs) {
        AnalyticsEngine.buildMonthlyReport(monthEat, nowMs, orderInputs, receiptInputs, txInputs, creditNoteInputs, batchInputs, purchaseInputs)
    }
    val taxPackages = remember(reportSettings.taxFilingDates, monthEat, orderInputs, creditNoteInputs, purchaseInputs, batchInputs) {
        val dates = if (reportSettings.taxFilingDates.isNotEmpty()) {
            reportSettings.taxFilingDates.map { it.toConfig() }
        } else {
            emptyList<TaxFilingDateConfig>()
        }
        dates.map { d ->
            AnalyticsEngine.buildTaxSchedulePackage(d, nowMs, monthEat, orderInputs, creditNoteInputs, purchaseInputs, batchInputs)
        }.sortedBy { it.daysUntilFiling }
    }

    val ceoEmail = reportSettings.ceoEmail.ifBlank { adminEmail }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HonestNoticeBox(
            text = "All figures are calculated in code using Kenya time (EAT UTC+3). Scheduled email delivery requires server mail credentials in /server/daraja-functions/.env.example — until then, emails are queued honestly as NOT CONFIGURED.",
            isWarning = !reportSettings.emailProviderConfigured,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("Evening", "Monthly", "Tax Prep", "Settings").forEachIndexed { idx, label ->
                FilterChip(
                    selected = subTab == idx,
                    onClick = { subTab = idx },
                    label = { Text(label) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("analytics_subtab_${label.lowercase().replace(" ", "_")}"),
                )
            }
        }

        when (subTab) {
            0 -> EveningReportSection(
                report = eveningReport,
                aiState = eveningAiState,
                isBusy = isBusy,
                ceoEmail = ceoEmail,
                onExplain = { onExplainEvening(eveningReport) },
                onExportPdf = {
                    val aiText = (eveningAiState as? AiExplanationState.Success)?.text
                    ReportExportGenerator.exportAndShareEveningPdf(context, eveningReport, aiText)
                },
                onEmailAndSave = {
                    val aiText = (eveningAiState as? AiExplanationState.Success)?.text
                    val summary = "Evening Report ($todayEat EAT): Net Sales KSh ${eveningReport.netSalesKsh}, Cash Collected KSh ${eveningReport.cashCollectedTotalKsh}, Unpaid Balance KSh ${eveningReport.unpaidBalanceTotalKsh}, Est Profit KSh ${eveningReport.estimatedProfitKsh}, Unusual Activity ${eveningReport.unusualActivities.size}."
                    onSaveReportSnapshot("EVENING", todayEat, "Evening Report ($todayEat EAT)", summary, aiText)
                    onQueueCeoEmail("EVENING", todayEat, "AgriConnect Evening Report — $todayEat EAT", if (aiText != null) "$summary\n\nAI Summary:\n$aiText" else summary)
                },
            )
            1 -> MonthlyReportSection(
                report = monthlyReport,
                aiState = monthlyAiState,
                isBusy = isBusy,
                ceoEmail = ceoEmail,
                onExplain = { onExplainMonthly(monthlyReport) },
                onExportPdf = {
                    val aiText = (monthlyAiState as? AiExplanationState.Success)?.text
                    ReportExportGenerator.exportAndShareMonthlyPdf(context, monthlyReport, aiText)
                },
                onEmailAndSave = {
                    val aiText = (monthlyAiState as? AiExplanationState.Success)?.text
                    val summary = "Monthly Statement ($monthEat EAT): Net Sales KSh ${monthlyReport.netSalesKsh}, Purchases KSh ${monthlyReport.producePurchasesKsh}, Expenses KSh ${monthlyReport.expenseBreakdown.totalKsh}, Net Profit KSh ${monthlyReport.netProfitKsh} (${monthlyReport.netMarginPercent}%). Reconciliation: ${if (monthlyReport.reconciliation.isMatched) "MATCHED" else "VARIANCE KSh ${monthlyReport.reconciliation.varianceKsh}"}."
                    onSaveReportSnapshot("MONTHLY", monthEat, "Monthly Statement ($monthEat)", summary, aiText)
                    onQueueCeoEmail("MONTHLY", monthEat, "AgriConnect Monthly Report — $monthEat", if (aiText != null) "$summary\n\nAI Summary:\n$aiText" else summary)
                },
            )
            2 -> TaxPrepSection(
                taxPackages = taxPackages,
                onExportCsv = { pkg -> ReportExportGenerator.exportAndShareTaxSchedulesCsv(context, pkg) },
                onEmailReminder = { pkg ->
                    val body = "${pkg.disclaimer}\nFiling: ${pkg.filingLabel} (${pkg.dueDateIso}, T-${pkg.daysUntilFiling} days)\nSales: KSh ${pkg.netSalesKsh} | Purchases: KSh ${pkg.totalPurchasesKsh} | Expenses: KSh ${pkg.totalExpensesKsh}\nExport CSV from Admin → Reports & AI → Tax Prep."
                    onQueueCeoEmail("TAX_PREP", pkg.dueDateIso, "Tax Prep (${pkg.filingLabel}) — Due ${pkg.dueDateIso}", body)
                },
            )
            3 -> ReportSettingsSection(
                adminEmail = adminEmail,
                settings = reportSettings,
                savedReports = savedReports,
                emailQueue = emailQueue,
                isBusy = isBusy,
                onSaveSettings = onSaveReportSettings,
            )
        }
    }
}

@Composable
private fun EveningReportSection(
    report: EveningReportSummary,
    aiState: AiExplanationState,
    isBusy: Boolean,
    ceoEmail: String,
    onExplain: () -> Unit,
    onExportPdf: () -> Unit,
    onEmailAndSave: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Evening Report • ${report.dateKeyEat} (Kenya Time)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportMetricCard("Net Sales", "KSh ${KenyaFormatters.formatWholeKsh(report.netSalesKsh.toInt())}", Modifier.weight(1f), subtitle = "${report.ordersPlacedCount} orders")
            ReportMetricCard("Cash Collected", "KSh ${KenyaFormatters.formatWholeKsh(report.cashCollectedTotalKsh.toInt())}", Modifier.weight(1f), valueColor = FreshGreen, subtitle = "M-Pesa ${report.cashCollectedMpesaKsh}")
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportMetricCard("Unpaid Balance", "KSh ${KenyaFormatters.formatWholeKsh(report.unpaidBalanceTotalKsh.toInt())}", Modifier.weight(1f), valueColor = if (report.unpaidBalanceTotalKsh > 0) DemoAmberText else FreshGreen, subtitle = "${report.unpaidOrdersCount} order(s)")
            ReportMetricCard("Est. Profit", "KSh ${KenyaFormatters.formatWholeKsh(report.estimatedProfitKsh.toInt())}", Modifier.weight(1f), valueColor = if (report.estimatedProfitKsh >= 0) FreshGreen else BelowCostRed, subtitle = "Exp ${report.expensesRecordedKsh}")
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportMetricCard("Stock Cost Value", "KSh ${KenyaFormatters.formatWholeKsh(report.totalStockCostValueKsh.toInt())}", Modifier.weight(1f), subtitle = "${report.lowStockCount} low-stock")
            ReportMetricCard("Cancelled Today", "${report.cancelledOrdersCount}", Modifier.weight(1f), valueColor = if (report.cancelledOrdersCount > 0) BelowCostRed else MaterialTheme.colorScheme.onSurface, subtitle = "KSh ${report.cancelledOrdersValueKsh}")
        }

        // Unusual Activity Flags
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Unusual Activity (${report.unusualActivities.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                if (report.unusualActivities.isEmpty()) {
                    Text(
                        text = "No price overrides, cancellations, or edited records flagged today.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    report.unusualActivities.forEach { item ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = when (item.severity) {
                                    AnomalySeverity.HIGH -> BelowCostRed
                                    AnomalySeverity.MEDIUM -> DemoAmberText
                                    AnomalySeverity.LOW -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }
        }

        AiExplanationPanel(
            state = aiState,
            buttonLabel = "Explain Evening Report with AI",
            testTag = "ai_explain_evening_button",
            onExplainClick = onExplain,
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onExportPdf,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export_evening_pdf_button"),
            ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("PDF")
            }
            Button(
                onClick = onEmailAndSave,
                enabled = !isBusy,
                modifier = Modifier.weight(1.4f).heightIn(min = 48.dp).testTag("email_evening_ceo_button"),
            ) {
                Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Queue Email to CEO")
            }
        }
        Text("Recipient: $ceoEmail", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MonthlyReportSection(
    report: MonthlyReportSummary,
    aiState: AiExplanationState,
    isBusy: Boolean,
    ceoEmail: String,
    onExplain: () -> Unit,
    onExportPdf: () -> Unit,
    onEmailAndSave: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Monthly Statement • ${report.monthKeyEat} (Kenya Time)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportMetricCard("Net Sales", "KSh ${KenyaFormatters.formatWholeKsh(report.netSalesKsh.toInt())}", Modifier.weight(1f), subtitle = "${report.totalOrders} orders")
            ReportMetricCard("Net Profit", "KSh ${KenyaFormatters.formatWholeKsh(report.netProfitKsh.toInt())}", Modifier.weight(1f), valueColor = if (report.netProfitKsh >= 0) FreshGreen else BelowCostRed, subtitle = "${report.netMarginPercent}% margin")
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportMetricCard("Purchases", "KSh ${KenyaFormatters.formatWholeKsh(report.producePurchasesKsh.toInt())}", Modifier.weight(1f))
            ReportMetricCard("Expenses", "KSh ${KenyaFormatters.formatWholeKsh(report.expenseBreakdown.totalKsh.toInt())}", Modifier.weight(1f))
        }

        // Reconciliation Card
        val rec = report.reconciliation
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (rec.isMatched) FreshGreen.copy(alpha = 0.08f) else BelowCostRed.copy(alpha = 0.08f),
            border = BorderStroke(1.dp, if (rec.isMatched) FreshGreen else BelowCostRed),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = if (rec.isMatched) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = if (rec.isMatched) FreshGreen else BelowCostRed,
                    )
                    Text(
                        text = if (rec.isMatched) "M-Pesa & Bank Records Matched" else "Reconciliation Variance: KSh ${rec.varianceKsh}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = "M-Pesa Receipts: KSh ${KenyaFormatters.formatWholeKsh(rec.mpesaReceiptsTotalKsh.toInt())} • Bank Receipts: KSh ${KenyaFormatters.formatWholeKsh(rec.bankReceiptsTotalKsh.toInt())}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "Queued sandbox: ${rec.queuedSandboxCount} • Failed: ${rec.failedCallbacksCount} • Duplicates blocked: ${rec.duplicateCallbacksIgnoredCount} • Overpaid: ${rec.overpaidOrdersCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        ProfitBarChartCard("Profit by Product", report.byProduct, "No active orders recorded this month yet.")
        ProfitBarChartCard("Profit by County", report.byCounty, "No county order data yet.")
        ProfitBarChartCard("Profit by Buyer Type", report.byBuyerType, "No buyer-type data yet.")

        // Where to invest more
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.TrendingUp, contentDescription = null, tint = FreshGreen)
                    Text("Where to Invest More (Calculated Score)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                if (report.investMoreSuggestions.isEmpty()) {
                    Text("More completed orders are needed to rank investment areas.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    report.investMoreSuggestions.forEach { s ->
                        Column {
                            Text("${s.kind}: ${s.target} (Profit KSh ${KenyaFormatters.formatWholeKsh(s.profitKsh.toInt())})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(s.rationale, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                report.watchCloselyWarnings.forEach { w ->
                    Text("• Watch: $w", style = MaterialTheme.typography.labelSmall, color = BelowCostRed)
                }
            }
        }

        AiExplanationPanel(
            state = aiState,
            buttonLabel = "Explain Monthly Report with AI",
            testTag = "ai_explain_monthly_button",
            onExplainClick = onExplain,
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onExportPdf,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export_monthly_pdf_button"),
            ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("PDF")
            }
            Button(
                onClick = onEmailAndSave,
                enabled = !isBusy,
                modifier = Modifier.weight(1.4f).heightIn(min = 48.dp).testTag("email_monthly_ceo_button"),
            ) {
                Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Queue Email to CEO")
            }
        }
        Text("Recipient: $ceoEmail", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
