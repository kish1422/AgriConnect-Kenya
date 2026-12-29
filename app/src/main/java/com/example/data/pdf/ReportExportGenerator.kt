package com.example.data.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.domain.analytics.EveningReportSummary
import com.example.domain.analytics.MonthlyReportSummary
import com.example.domain.analytics.TAX_DRAFT_DISCLAIMER
import com.example.domain.analytics.TaxSchedulePackage
import com.example.domain.util.KenyaFormatters
import java.io.File
import java.io.FileOutputStream

/**
 * Generates zero-permission PDF and CSV exports inside internal filesDir/fiscal_docs/
 * and shares/opens them cleanly via FileProvider.
 */
object ReportExportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f

    private fun docsDir(context: Context): File =
        File(context.filesDir, "fiscal_docs").apply { mkdirs() }

    private fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    private fun writeLinesPdf(
        context: Context,
        fileName: String,
        title: String,
        bannerText: String,
        lines: List<String>,
    ): File {
        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        var pageNum = 1
        var page = pdf.startPage(pageInfo)
        var canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.rgb(20, 68, 43)
            textSize = 18f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val bannerBg = Paint().apply { color = Color.rgb(255, 244, 224) }
        val bannerTextPaint = Paint().apply {
            color = Color.rgb(140, 74, 0)
            textSize = 10f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.rgb(34, 42, 38)
            textSize = 10.5f
            isAntiAlias = true
        }

        var y = 48f
        canvas.drawText("AgriConnect Kenya — $title", MARGIN, y, titlePaint)
        y += 18f
        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f, bannerBg)
        canvas.drawText(bannerText, MARGIN + 8f, y + 15f, bannerTextPaint)
        y += 38f

        for (rawLine in lines) {
            val wrapped = rawLine.chunked(92)
            for (chunk in wrapped) {
                if (y > PAGE_HEIGHT - 44f) {
                    pdf.finishPage(page)
                    pageNum++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                    canvas = page.canvas
                    y = 48f
                }
                canvas.drawText(chunk, MARGIN, y, bodyPaint)
                y += 15f
            }
        }
        pdf.finishPage(page)

        val outFile = File(docsDir(context), fileName)
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()
        return outFile
    }

    fun exportAndShareEveningPdf(
        context: Context,
        report: EveningReportSummary,
        aiExplanation: String?,
    ) {
        val lines = buildList {
            add("Kenya Time Date: ${report.dateKeyEat} (EAT UTC+3)")
            add("Orders Placed: ${report.ordersPlacedCount} | Cancelled: ${report.cancelledOrdersCount} (KSh ${fmt(report.cancelledOrdersValueKsh)})")
            add("Gross Sales: KSh ${fmt(report.grossSalesKsh)} | Credit Notes: KSh ${fmt(report.creditNotesTotalKsh)} | Net Sales: KSh ${fmt(report.netSalesKsh)}")
            add("Cash Collected: KSh ${fmt(report.cashCollectedTotalKsh)} (M-Pesa: KSh ${fmt(report.cashCollectedMpesaKsh)}, Bank: KSh ${fmt(report.cashCollectedBankKsh)})")
            add("Unpaid / Part-Paid Orders: ${report.unpaidOrdersCount} (Balance: KSh ${fmt(report.unpaidBalanceTotalKsh)})")
            add("Expenses Recorded Today: KSh ${fmt(report.expensesRecordedKsh)} | Produce Purchases: KSh ${fmt(report.producePurchasesCostKsh)}")
            add("Estimated Profit: KSh ${fmt(report.estimatedProfitKsh)}")
            add("Stock Value (at landed cost): KSh ${fmt(report.totalStockCostValueKsh)} | Low-Stock Items: ${report.lowStockCount}")
            add("")
            add("--- UNUSUAL ACTIVITY (${report.unusualActivities.size}) ---")
            if (report.unusualActivities.isEmpty()) add("None flagged today.")
            report.unusualActivities.forEach { a -> add("[${a.severity}] ${a.title}: ${a.detail}") }
            if (!aiExplanation.isNullOrBlank()) {
                add("")
                add("--- AI EXPLANATION (Figures calculated in code) ---")
                addAll(aiExplanation.lines())
            }
        }
        val file = writeLinesPdf(
            context,
            "evening_report_${report.dateKeyEat}.pdf",
            "Daily Evening Report (${report.dateKeyEat})",
            "FIGURES CALCULATED IN CODE (EAT UTC+3) • INTERNAL CEO REPORT",
            lines,
        )
        shareFile(context, file, "application/pdf", "Share Evening Report PDF")
    }

    fun exportAndShareMonthlyPdf(
        context: Context,
        report: MonthlyReportSummary,
        aiExplanation: String?,
    ) {
        val lines = buildList {
            add("Month (Kenya Time): ${report.monthKeyEat}")
            add("Gross Sales: KSh ${fmt(report.grossSalesKsh)} | Credit Notes: KSh ${fmt(report.creditNotesKsh)} | Net Sales: KSh ${fmt(report.netSalesKsh)}")
            add("Produce Purchases: KSh ${fmt(report.producePurchasesKsh)}")
            add("Expenses Total: KSh ${fmt(report.expenseBreakdown.totalKsh)} (Transport ${fmt(report.expenseBreakdown.transportKsh)}, Labour ${fmt(report.expenseBreakdown.labourKsh)}, Packaging ${fmt(report.expenseBreakdown.packagingKsh)}, Storage ${fmt(report.expenseBreakdown.storageKsh)}, Payment Charges ${fmt(report.expenseBreakdown.paymentChargesKsh)}, Other ${fmt(report.expenseBreakdown.otherKsh)})")
            add("Gross Profit: KSh ${fmt(report.grossProfitKsh)} | Net Profit: KSh ${fmt(report.netProfitKsh)} (${report.netMarginPercent}%)")
            add("")
            add("--- PAYMENT RECONCILIATION ---")
            val r = report.reconciliation
            add("Status: ${if (r.isMatched) "MATCHED" else "MISMATCH FOUND"} | Variance: KSh ${fmt(r.varianceKsh)}")
            add("M-Pesa Receipts: KSh ${fmt(r.mpesaReceiptsTotalKsh)} | Bank Receipts: KSh ${fmt(r.bankReceiptsTotalKsh)} | Total Receipts: KSh ${fmt(r.totalReceiptsKsh)}")
            add("Order Paid Sum: KSh ${fmt(r.totalOrderPaidFieldKsh)} | Failed: ${r.failedCallbacksCount} | Duplicates Ignored: ${r.duplicateCallbacksIgnoredCount} | Queued Sandbox: ${r.queuedSandboxCount}")
            add("")
            add("--- PROFIT BY PRODUCT ---")
            report.byProduct.forEach { add("${it.label}: Rev KSh ${fmt(it.revenueKsh)}, Profit KSh ${fmt(it.profitKsh)} (${it.marginPercent}%)") }
            add("")
            add("--- PROFIT BY COUNTY ---")
            report.byCounty.forEach { add("${it.label}: ${it.ordersOrCount} orders, Rev KSh ${fmt(it.revenueKsh)}, Profit KSh ${fmt(it.profitKsh)} (${it.marginPercent}%)") }
            add("")
            add("--- PROFIT BY BUYER TYPE ---")
            report.byBuyerType.forEach { add("${it.label}: ${it.ordersOrCount} orders, Rev KSh ${fmt(it.revenueKsh)}, Profit KSh ${fmt(it.profitKsh)} (${it.marginPercent}%)") }
            add("")
            add("--- WHERE TO INVEST MORE ---")
            report.investMoreSuggestions.forEach { add("[${it.kind}] ${it.target}: ${it.rationale}") }
            if (!aiExplanation.isNullOrBlank()) {
                add("")
                add("--- AI EXPLANATION (Figures calculated in code) ---")
                addAll(aiExplanation.lines())
            }
        }
        val file = writeLinesPdf(
            context,
            "monthly_report_${report.monthKeyEat}.pdf",
            "Monthly Statement (${report.monthKeyEat})",
            "CONFIDENTIAL CEO REPORT • FIGURES CALCULATED IN CODE",
            lines,
        )
        shareFile(context, file, "application/pdf", "Share Monthly Report PDF")
    }

    fun exportAndShareTaxSchedulesCsv(context: Context, pkg: TaxSchedulePackage) {
        val csv = buildString {
            appendLine("\"$TAX_DRAFT_DISCLAIMER\"")
            appendLine("Filing,\"${esc(pkg.filingLabel)}\",Due Date,${pkg.dueDateIso},Days Until,${pkg.daysUntilFiling},Period,${pkg.periodLabel}")
            appendLine()
            appendLine("=== SALES SCHEDULE ===")
            appendLine("OrderId,DateEAT,Buyer,GrossSalesKsh,CreditNotesKsh,NetSalesKsh,PaidKsh,Status,TaxNotice")
            pkg.salesRows.forEach { r ->
                appendLine("${r.orderId},${r.dateEat},\"${esc(r.buyerName)}\",${r.grossTotalKsh},${r.creditNotesKsh},${r.netTotalKsh},${r.paidKsh},${r.status},\"${r.etimsNotice}\"")
            }
            appendLine()
            appendLine("=== PURCHASE SCHEDULE (PRIVATE ACCOUNTANT COPY) ===")
            appendLine("SubmissionId,DateEAT,SupplierRef,Product,Grade,Unit,Qty,UnitPriceKsh,TotalCostKsh,PaidKsh,OwedKsh")
            pkg.purchaseRows.forEach { p ->
                appendLine("${p.submissionId},${p.dateEat},\"${esc(p.supplierRef)}\",\"${esc(p.product)}\",${p.grade},${p.unit},${p.quantity},${p.unitPriceKsh},${p.totalCostKsh},${p.paidKsh},${p.owedKsh}")
            }
            appendLine()
            appendLine("=== EXPENSE SCHEDULE ===")
            appendLine("BatchId,DateEAT,Product,TransportKsh,LabourKsh,PackagingKsh,StorageKsh,PaymentChargesKsh,OtherKsh,OtherDesc,TotalKsh")
            pkg.expenseRows.forEach { e ->
                appendLine("${e.batchId},${e.dateEat},\"${esc(e.product)}\",${e.transportKsh},${e.labourKsh},${e.packagingKsh},${e.storageKsh},${e.paymentChargesKsh},${e.otherKsh},\"${esc(e.otherDescription)}\",${e.totalKsh}")
            }
        }
        val safeName = pkg.filingLabel.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
        val outFile = File(docsDir(context), "tax_schedules_${safeName}_${pkg.dueDateIso}.csv")
        outFile.writeText(csv)
        shareFile(context, outFile, "text/csv", "Share Accountant Tax Schedules CSV")
    }

    private fun fmt(amount: Long): String = KenyaFormatters.formatWholeKsh(amount.toInt())
    private fun esc(s: String): String = s.replace("\"", "\"\"")
}
