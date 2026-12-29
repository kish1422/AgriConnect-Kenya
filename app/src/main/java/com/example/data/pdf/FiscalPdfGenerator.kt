package com.example.data.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.firestore.CreditNoteDoc
import com.example.data.firestore.FiscalInvoiceDoc
import com.example.data.firestore.PaymentReceiptDoc
import com.example.domain.payment.NOT_ETIMS_CREDIT_NOTE_LABEL
import com.example.domain.payment.NOT_ETIMS_INVOICE_LABEL
import com.example.domain.util.KenyaFormatters
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FiscalPdfGenerator {
    private const val PAGE_WIDTH = 595 // A4 pt
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f
    private const val FOREST_GREEN = 0xFF1B4332.toInt()
    private const val FRESH_GREEN = 0xFF2D6A4F.toInt()
    private const val AMBER_BG = 0xFFFFF4E0.toInt()
    private const val AMBER_TEXT = 0xFF8A4B08.toInt()
    private const val LIGHT_BG = 0xFFF4F6F4.toInt()

    private fun formatDate(millis: Long): String =
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date(if (millis > 0L) millis else System.currentTimeMillis()))

    private fun formatDateOnly(millis: Long): String =
        SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(if (millis > 0L) millis else System.currentTimeMillis()))

    private fun ensureOutputFile(context: Context, fileName: String): File {
        val dir = File(context.filesDir, "fiscal_docs").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9_\\-.]"), "_")
        return File(dir, safeName)
    }

    fun generateInvoicePdf(
        context: Context,
        invoice: FiscalInvoiceDoc,
        creditNotes: List<CreditNoteDoc> = emptyList(),
    ): File {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val c = page.canvas
        var y = 46f

        val titlePaint = Paint().apply { color = FOREST_GREEN; textSize = 20f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val subPaint = Paint().apply { color = FRESH_GREEN; textSize = 10f }
        val boldPaint = Paint().apply { color = Color.BLACK; textSize = 11f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val bodyPaint = Paint().apply { color = Color.DKGRAY; textSize = 10f }
        val mutedPaint = Paint().apply { color = Color.GRAY; textSize = 9f }
        val bgPaint = Paint()

        c.drawText("AgriConnect Kenya", MARGIN, y, titlePaint)
        y += 15f
        c.drawText("Connecting Farmers. Empowering Markets.", MARGIN, y, subPaint)
        c.drawText("INVOICE", PAGE_WIDTH - MARGIN - 80f, 46f, titlePaint)
        y += 22f

        // Honest eTIMS disclaimer banner
        bgPaint.color = AMBER_BG
        c.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 28f, bgPaint)
        val warnPaint = Paint().apply { color = AMBER_TEXT; textSize = 10f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        c.drawText("$NOT_ETIMS_INVOICE_LABEL — KRA eTIMS integration not yet active", MARGIN + 10f, y + 18f, warnPaint)
        y += 42f

        c.drawText("Invoice No: ${invoice.invoiceNumber}", MARGIN, y, boldPaint)
        c.drawText("Order ID: ${invoice.orderId}", 320f, y, boldPaint); y += 15f
        c.drawText("Buyer: ${invoice.buyerName}", MARGIN, y, bodyPaint)
        c.drawText("Issued: ${formatDate(invoice.issuedAtMillis)}", 320f, y, bodyPaint); y += 22f

        // Line items header
        bgPaint.color = FOREST_GREEN
        c.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 22f, bgPaint)
        val hdrPaint = Paint().apply { color = Color.WHITE; textSize = 10f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        c.drawText("Item", MARGIN + 8f, y + 15f, hdrPaint)
        c.drawText("Qty", 300f, y + 15f, hdrPaint)
        c.drawText("Unit Price", 370f, y + 15f, hdrPaint)
        c.drawText("Total (KSh)", 470f, y + 15f, hdrPaint)
        y += 34f

        invoice.items.take(18).forEach { item ->
            c.drawText("${item.name} (Grade ${item.grade})", MARGIN + 8f, y, bodyPaint)
            c.drawText("${KenyaFormatters.formatQuantity(item.quantity)} ${item.unit}", 300f, y, bodyPaint)
            c.drawText("KSh ${KenyaFormatters.formatWholeKsh(item.unitPriceKsh.toInt())}", 370f, y, bodyPaint)
            c.drawText(KenyaFormatters.formatWholeKsh(item.lineTotalKsh.toInt()), 470f, y, bodyPaint)
            y += 18f
        }

        y += 8f
        bgPaint.color = LIGHT_BG
        val creditedSum = creditNotes.sumOf { it.amountKsh }
        val netTotal = (invoice.totalKsh - creditedSum).coerceAtLeast(0L)
        c.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 74f, bgPaint)
        c.drawText("Invoice Total: KSh ${KenyaFormatters.formatWholeKsh(invoice.totalKsh.toInt())}", 330f, y + 18f, boldPaint)
        c.drawText("Paid at Issue: KSh ${KenyaFormatters.formatWholeKsh(invoice.paidAtIssueKsh.toInt())}", 330f, y + 34f, bodyPaint)
        if (creditedSum > 0L) {
            c.drawText("Less Credit Notes: -KSh ${KenyaFormatters.formatWholeKsh(creditedSum.toInt())}", 330f, y + 50f, bodyPaint)
            c.drawText("Net Payable: KSh ${KenyaFormatters.formatWholeKsh(netTotal.toInt())}", 330f, y + 66f, boldPaint)
        } else {
            c.drawText("Balance at Issue: KSh ${KenyaFormatters.formatWholeKsh(invoice.balanceAtIssueKsh.toInt())}", 330f, y + 52f, boldPaint)
        }
        y += 96f

        if (creditNotes.isNotEmpty()) {
            c.drawText("Linked Credit Notes (corrections):", MARGIN, y, boldPaint); y += 16f
            creditNotes.forEach { cn ->
                c.drawText("• ${cn.creditNoteNumber}: -KSh ${KenyaFormatters.formatWholeKsh(cn.amountKsh.toInt())} — ${cn.reason}", MARGIN + 6f, y, bodyPaint)
                y += 14f
            }
            y += 10f
        }

        c.drawText("Privacy Notice: Supplied solely by AgriConnect Kenya. Individual supplier records are confidential.", MARGIN, PAGE_HEIGHT - 64f, mutedPaint)
        c.drawText("Immutable 7-Year Record • Retain until ${formatDateOnly(invoice.retentionUntilMillis)} • Corrections require a Credit Note.", MARGIN, PAGE_HEIGHT - 48f, mutedPaint)

        doc.finishPage(page)
        val outFile = ensureOutputFile(context, "${invoice.invoiceNumber}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun generateReceiptPdf(context: Context, receipt: PaymentReceiptDoc): File {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val c = page.canvas
        var y = 48f

        val titlePaint = Paint().apply { color = FOREST_GREEN; textSize = 20f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val boldPaint = Paint().apply { color = Color.BLACK; textSize = 12f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val bodyPaint = Paint().apply { color = Color.DKGRAY; textSize = 11f }
        val mutedPaint = Paint().apply { color = Color.GRAY; textSize = 9f }
        val bgPaint = Paint()

        c.drawText("AgriConnect Kenya", MARGIN, y, titlePaint)
        c.drawText("PAYMENT RECEIPT", PAGE_WIDTH - MARGIN - 175f, y, titlePaint)
        y += 30f

        if (receipt.isSandbox) {
            bgPaint.color = AMBER_BG
            c.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 26f, bgPaint)
            val warnPaint = Paint().apply { color = AMBER_TEXT; textSize = 10f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
            c.drawText("SANDBOX / MANUAL VERIFICATION RECORD", MARGIN + 10f, y + 17f, warnPaint)
            y += 42f
        }

        bgPaint.color = LIGHT_BG
        c.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 190f, bgPaint)
        var ry = y + 24f
        c.drawText("Receipt No: ${receipt.receiptNumber}", MARGIN + 16f, ry, boldPaint); ry += 20f
        c.drawText("Order ID (Account Ref): ${receipt.orderId}", MARGIN + 16f, ry, bodyPaint); ry += 18f
        c.drawText("Received From: ${receipt.buyerName}", MARGIN + 16f, ry, bodyPaint); ry += 18f
        c.drawText("Payment Channel: ${receipt.parsedChannel.displayLabel}", MARGIN + 16f, ry, bodyPaint); ry += 18f
        c.drawText("Provider Reference: ${receipt.paymentReference}", MARGIN + 16f, ry, bodyPaint); ry += 18f
        c.drawText("Date Confirmed: ${formatDate(receipt.issuedAtMillis)}", MARGIN + 16f, ry, bodyPaint); ry += 26f
        c.drawText("Amount Received: KSh ${KenyaFormatters.formatWholeKsh(receipt.amountKsh.toInt())}", MARGIN + 16f, ry, titlePaint); ry += 22f
        c.drawText(
            "Order Total: KSh ${KenyaFormatters.formatWholeKsh(receipt.totalOrderKsh.toInt())}  |  " +
                "Total Paid: KSh ${KenyaFormatters.formatWholeKsh(receipt.cumulativePaidKsh.toInt())}  |  " +
                "Balance: KSh ${KenyaFormatters.formatWholeKsh(receipt.balanceRemainingKsh.toInt())}",
            MARGIN + 16f,
            ry,
            bodyPaint,
        )

        c.drawText("Immutable 7-Year Payment Receipt • Retain until ${formatDateOnly(receipt.retentionUntilMillis)} • Cannot be edited or deleted.", MARGIN, PAGE_HEIGHT - 48f, mutedPaint)

        doc.finishPage(page)
        val outFile = ensureOutputFile(context, "${receipt.receiptNumber}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun generateCreditNotePdf(context: Context, note: CreditNoteDoc): File {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val c = page.canvas
        var y = 48f

        val titlePaint = Paint().apply { color = FOREST_GREEN; textSize = 20f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val boldPaint = Paint().apply { color = Color.BLACK; textSize = 12f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val bodyPaint = Paint().apply { color = Color.DKGRAY; textSize = 11f }
        val mutedPaint = Paint().apply { color = Color.GRAY; textSize = 9f }
        val bgPaint = Paint()

        c.drawText("AgriConnect Kenya", MARGIN, y, titlePaint)
        c.drawText("CREDIT NOTE", PAGE_WIDTH - MARGIN - 130f, y, titlePaint)
        y += 28f

        bgPaint.color = AMBER_BG
        c.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 26f, bgPaint)
        val warnPaint = Paint().apply { color = AMBER_TEXT; textSize = 10f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        c.drawText(NOT_ETIMS_CREDIT_NOTE_LABEL, MARGIN + 10f, y + 17f, warnPaint)
        y += 42f

        bgPaint.color = LIGHT_BG
        c.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 150f, bgPaint)
        var ry = y + 24f
        c.drawText("Credit Note No: ${note.creditNoteNumber}", MARGIN + 16f, ry, boldPaint); ry += 20f
        c.drawText("Adjusts Invoice: ${note.invoiceNumber} (Order ${note.orderId})", MARGIN + 16f, ry, bodyPaint); ry += 18f
        c.drawText("Buyer: ${note.buyerName}", MARGIN + 16f, ry, bodyPaint); ry += 18f
        c.drawText("Issued: ${formatDate(note.issuedAtMillis)}", MARGIN + 16f, ry, bodyPaint); ry += 22f
        c.drawText("Credit Amount: -KSh ${KenyaFormatters.formatWholeKsh(note.amountKsh.toInt())}", MARGIN + 16f, ry, titlePaint); ry += 22f
        c.drawText("Reason: ${note.reason.take(80)}", MARGIN + 16f, ry, bodyPaint)

        c.drawText("Immutable 7-Year Credit Note • Retain until ${formatDateOnly(note.retentionUntilMillis)} • Original invoice remains unchanged.", MARGIN, PAGE_HEIGHT - 48f, mutedPaint)

        doc.finishPage(page)
        val outFile = ensureOutputFile(context, "${note.creditNoteNumber}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun shareOrOpenPdf(context: Context, pdfFile: File, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = if (viewIntent.resolveActivity(context.packageManager) != null) {
            Intent.createChooser(viewIntent, title)
        } else {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            Intent.createChooser(sendIntent, "Share $title")
        }
        context.startActivity(chooser)
    }
}
