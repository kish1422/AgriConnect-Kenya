package com.example.data.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.firestore.BuyerOrderDoc
import com.example.data.firestore.CompanyPaymentConfigDoc
import com.example.data.firestore.CreditNoteDoc
import com.example.data.firestore.FarmerOrderAllocationDoc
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
    private const val MARGIN = 34f

    // Brand Palette — Forest Green & Harvest Gold
    private const val FOREST_GREEN = 0xFF1B4332.toInt()
    private const val DEEP_FOREST = 0xFF143326.toInt()
    private const val FRESH_GREEN = 0xFF2D6A4F.toInt()
    private const val HARVEST_GOLD = 0xFFD4A017.toInt()
    private const val SOFT_GREEN_BG = 0xFFF2F8F4.toInt()
    private const val ZEBRA_BG = 0xFFF8FBF9.toInt()
    private const val BORDER_GREEN = 0xFFCDE0D2.toInt()
    private const val GOLD_BG = 0xFFFFFBF0.toInt()
    private const val GOLD_BORDER = 0xFFE5C86A.toInt()
    private const val AMBER_TEXT = 0xFF7A5200.toInt()
    private const val BODY_DARK = 0xFF16261B.toInt()
    private const val MUTED_TEXT = 0xFF526356.toInt()
    private const val FOOTER_BG = 0xFFEFF5F0.toInt()
    private const val WHITE_SUB = 0xFFD8EBD9.toInt()

    private fun formatDate(millis: Long): String =
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date(if (millis > 0L) millis else System.currentTimeMillis()))

    private fun formatDateOnly(millis: Long): String =
        SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(if (millis > 0L) millis else System.currentTimeMillis()))

    private fun ensureOutputFile(context: Context, fileName: String): File {
        val dir = File(context.filesDir, "fiscal_docs").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9_\\-.]"), "_")
        return File(dir, safeName)
    }

    private fun drawCoverhead(
        c: Canvas,
        docTypeBadge: String,
        docNumber: String,
        dateText: String,
    ): Float {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Full-bleed forest green header
        p.color = FOREST_GREEN
        c.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 96f, p)
        // Subtle darker diagonal/right accent block
        p.color = DEEP_FOREST
        c.drawRect(PAGE_WIDTH - 210f, 0f, PAGE_WIDTH.toFloat(), 96f, p)
        // Gold bottom divider bar
        p.color = HARVEST_GOLD
        c.drawRect(0f, 96f, PAGE_WIDTH.toFloat(), 102f, p)

        // Brand emblem circle
        p.color = HARVEST_GOLD
        c.drawRoundRect(RectF(MARGIN, 22f, MARGIN + 48f, 70f), 10f, 10f, p)
        p.color = FOREST_GREEN
        val emblemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = FOREST_GREEN
            textSize = 20f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        c.drawText("AC", MARGIN + 24f, 53f, emblemPaint)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = WHITE_SUB
            textSize = 9.5f
        }
        c.drawText("AgriConnect Kenya", MARGIN + 60f, 44f, brandPaint)
        c.drawText("Connecting Farmers. Empowering Markets. • Nairobi", MARGIN + 60f, 60f, tagPaint)

        // Right-side document badge pill
        val badgeW = 148f
        val badgeRect = RectF(PAGE_WIDTH - MARGIN - badgeW, 18f, PAGE_WIDTH - MARGIN, 40f)
        p.color = HARVEST_GOLD
        c.drawRoundRect(badgeRect, 11f, 11f, p)
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BODY_DARK
            textSize = 9f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        c.drawText(docTypeBadge.uppercase(Locale.US), badgeRect.centerX(), 32.5f, badgeTextPaint)

        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11.5f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = WHITE_SUB
            textSize = 8.5f
            textAlign = Paint.Align.RIGHT
        }
        c.drawText(docNumber.take(26), PAGE_WIDTH - MARGIN, 59f, numPaint)
        c.drawText("Issued: $dateText", PAGE_WIDTH - MARGIN, 74f, datePaint)

        return 122f
    }

    private fun drawStatusBanner(c: Canvas, y: Float, text: String, positive: Boolean = false): Float {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 26f)
        p.color = if (positive) SOFT_GREEN_BG else GOLD_BG
        c.drawRoundRect(rect, 6f, 6f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1f
        p.color = if (positive) BORDER_GREEN else GOLD_BORDER
        c.drawRoundRect(rect, 6f, 6f, p)
        p.style = Paint.Style.FILL
        p.color = if (positive) FOREST_GREEN else HARVEST_GOLD
        c.drawRect(MARGIN, y, MARGIN + 4f, y + 26f, p)

        val t = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (positive) FOREST_GREEN else AMBER_TEXT
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        c.drawText(text.take(88), MARGIN + 12f, y + 16.5f, t)
        return y + 38f
    }

    private fun drawMetaCards(
        c: Canvas,
        y: Float,
        leftTitle: String,
        leftRows: List<Pair<String, String>>,
        rightTitle: String,
        rightRows: List<Pair<String, String>>,
    ): Float {
        val gap = 12f
        val colW = (PAGE_WIDTH - MARGIN * 2f - gap) / 2f
        val cardH = (maxOf(leftRows.size, rightRows.size) * 16f + 30f).coerceAtLeast(68f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        fun drawCard(x: Float, title: String, rows: List<Pair<String, String>>) {
            val rect = RectF(x, y, x + colW, y + cardH)
            p.color = SOFT_GREEN_BG
            c.drawRoundRect(rect, 6f, 6f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 0.8f
            p.color = BORDER_GREEN
            c.drawRoundRect(rect, 6f, 6f, p)
            p.style = Paint.Style.FILL
            p.color = FOREST_GREEN
            c.drawRect(x, y + 2f, x + 3.5f, y + cardH - 2f, p)

            val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = FOREST_GREEN
                textSize = 8f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val keyP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MUTED_TEXT; textSize = 9f }
            val valP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = BODY_DARK
                textSize = 9f
                textAlign = Paint.Align.RIGHT
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            c.drawText(title.uppercase(Locale.US), x + 10f, y + 15f, titleP)
            var ry = y + 31f
            rows.forEach { (k, v) ->
                c.drawText(k, x + 10f, ry, keyP)
                c.drawText(v.take(28), x + colW - 10f, ry, valP)
                ry += 16f
            }
        }

        drawCard(MARGIN, leftTitle, leftRows)
        drawCard(MARGIN + colW + gap, rightTitle, rightRows)
        return y + cardH + 16f
    }

    private fun drawTableHeader(c: Canvas, y: Float, col1: String, col2: String, col3: String, col4: String): Float {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = FOREST_GREEN }
        c.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 24f), 4f, 4f, p)
        val hLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val hRight = Paint(hLeft).apply { textAlign = Paint.Align.RIGHT }
        c.drawText(col1, MARGIN + 10f, y + 15.5f, hLeft)
        c.drawText(col2, 315f, y + 15.5f, hLeft)
        c.drawText(col3, 455f, y + 15.5f, hRight)
        c.drawText(col4, PAGE_WIDTH - MARGIN - 10f, y + 15.5f, hRight)
        return y + 24f
    }

    private fun drawTableRow(c: Canvas, y: Float, index: Int, col1: String, col2: String, col3: String, col4: String): Float {
        val rowH = 22f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (index % 2 == 1) {
            p.color = ZEBRA_BG
            c.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowH, p)
        }
        p.color = BORDER_GREEN
        p.strokeWidth = 0.5f
        c.drawLine(MARGIN, y + rowH, PAGE_WIDTH - MARGIN, y + rowH, p)

        val bodyL = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BODY_DARK; textSize = 9.2f }
        val bodyR = Paint(bodyL).apply { textAlign = Paint.Align.RIGHT }
        val boldR = Paint(bodyR).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        c.drawText(col1.take(44), MARGIN + 10f, y + 14.5f, bodyL)
        c.drawText(col2.take(18), 315f, y + 14.5f, bodyL)
        c.drawText(col3, 455f, y + 14.5f, bodyR)
        c.drawText(col4, PAGE_WIDTH - MARGIN - 10f, y + 14.5f, boldR)
        return y + rowH
    }

    private fun drawTotalsBox(
        c: Canvas,
        y: Float,
        rows: List<Pair<String, String>>,
        grandLabel: String,
        grandValue: String,
    ): Float {
        val boxW = 250f
        val x = PAGE_WIDTH - MARGIN - boxW
        val rowsH = rows.size * 18f + 10f
        val totalH = rowsH + 28f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        p.color = SOFT_GREEN_BG
        c.drawRoundRect(RectF(x, y, x + boxW, y + totalH), 6f, 6f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 0.8f
        p.color = BORDER_GREEN
        c.drawRoundRect(RectF(x, y, x + boxW, y + totalH), 6f, 6f, p)
        p.style = Paint.Style.FILL

        val kP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MUTED_TEXT; textSize = 9.5f }
        val vP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BODY_DARK
            textSize = 9.5f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        var ry = y + 16f
        rows.forEach { (k, v) ->
            c.drawText(k, x + 12f, ry, kP)
            c.drawText(v, x + boxW - 12f, ry, vP)
            ry += 18f
        }

        // Dark forest green grand total bar
        p.color = FOREST_GREEN
        c.drawRect(x, y + rowsH, x + boxW, y + totalH, p)
        val gL = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val gR = Paint(gL).apply { textAlign = Paint.Align.RIGHT; color = HARVEST_GOLD }
        c.drawText(grandLabel, x + 12f, y + rowsH + 18f, gL)
        c.drawText(grandValue, x + boxW - 12f, y + rowsH + 18f, gR)
        return y + totalH + 16f
    }

    private fun drawPaymentBox(c: Canvas, y: Float, config: CompanyPaymentConfigDoc?, reference: String): Float {
        if (config == null) return y
        val rect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 70f)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = GOLD_BG
        c.drawRoundRect(rect, 6f, 6f, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1f
        p.color = GOLD_BORDER
        c.drawRoundRect(rect, 6f, 6f, p)
        p.style = Paint.Style.FILL
        p.color = HARVEST_GOLD
        c.drawRect(MARGIN, y + 2f, MARGIN + 4f, y + 68f, p)

        val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = FOREST_GREEN
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BODY_DARK; textSize = 9f }
        c.drawText("OFFICIAL PAYMENT DETAILS", MARGIN + 12f, y + 16f, titleP)
        val pbDisplay = config.paybillNumber.ifBlank { "Pending Admin Setup" }
        c.drawText("M-Pesa Paybill: $pbDisplay", MARGIN + 12f, y + 32f, bodyP)
        c.drawText("Account Name: ${config.paybillAccountName.ifBlank { "AgriConnect Kenya" }}", MARGIN + 12f, y + 46f, bodyP)
        c.drawText("Account No / Ref: $reference", MARGIN + 12f, y + 60f, bodyP)
        if (config.bankAccountNumber.isNotBlank()) {
            c.drawText("Bank: ${config.bankName} (${config.bankBranch})", 310f, y + 32f, bodyP)
            c.drawText("A/C Name: ${config.bankAccountName}", 310f, y + 46f, bodyP)
            c.drawText("A/C No: ${config.bankAccountNumber}", 310f, y + 60f, bodyP)
        }
        return y + 84f
    }

    private fun drawFooterAndSignatures(c: Canvas, leftNote: String, rightNote: String) {
        val sigY = PAGE_HEIGHT - 92f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BORDER_GREEN; strokeWidth = 1f }
        c.drawLine(MARGIN, sigY, MARGIN + 220f, sigY, p)
        c.drawLine(PAGE_WIDTH - MARGIN - 220f, sigY, PAGE_WIDTH - MARGIN, sigY, p)
        val sigText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MUTED_TEXT; textSize = 8.2f }
        c.drawText("Authorized Stamp & Signature — AgriConnect Kenya Ltd", MARGIN, sigY + 12f, sigText)
        c.drawText("Received & Verified By (Name, Date & Sign)", PAGE_WIDTH - MARGIN - 220f, sigY + 12f, sigText)

        // Footer bar
        p.color = FOOTER_BG
        c.drawRect(0f, PAGE_HEIGHT - 54f, PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat(), p)
        p.color = HARVEST_GOLD
        c.drawRect(0f, PAGE_HEIGHT - 54f, PAGE_WIDTH.toFloat(), PAGE_HEIGHT - 51.5f, p)

        val fPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MUTED_TEXT; textSize = 8f }
        c.drawText(leftNote.take(96), MARGIN, PAGE_HEIGHT - 33f, fPaint)
        val fBold = Paint(fPaint).apply { color = FOREST_GREEN; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        c.drawText(rightNote.take(96), MARGIN, PAGE_HEIGHT - 19f, fBold)
    }

    fun generateInvoicePdf(
        context: Context,
        invoice: FiscalInvoiceDoc,
        creditNotes: List<CreditNoteDoc> = emptyList(),
        paymentConfig: CompanyPaymentConfigDoc? = null,
    ): File {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val c = page.canvas

        var y = drawCoverhead(c, "BUYER INVOICE", invoice.invoiceNumber, formatDateOnly(invoice.issuedAtMillis))
        y = drawStatusBanner(c, y, "$NOT_ETIMS_INVOICE_LABEL — KRA eTIMS integration not yet active", positive = false)
        y = drawMetaCards(
            c, y,
            leftTitle = "Bill To",
            leftRows = listOf("Buyer" to invoice.buyerName, "Status" to "Verified Record"),
            rightTitle = "Invoice Reference",
            rightRows = listOf("Order ID" to invoice.orderId, "Issued" to formatDate(invoice.issuedAtMillis)),
        )

        y = drawTableHeader(c, y, "Item / Grade", "Qty", "Unit Price", "Total (KSh)")
        invoice.items.take(14).forEachIndexed { i, item ->
            y = drawTableRow(
                c, y, i,
                "${item.name} (Grade ${item.grade})",
                "${KenyaFormatters.formatQuantity(item.quantity)} ${item.unit}",
                KenyaFormatters.formatWholeKsh(item.unitPriceKsh.toInt()),
                KenyaFormatters.formatWholeKsh(item.lineTotalKsh.toInt()),
            )
        }
        y += 14f

        val creditedSum = creditNotes.sumOf { it.amountKsh }
        val netTotal = (invoice.totalKsh - creditedSum).coerceAtLeast(0L)
        val totalRows = mutableListOf(
            "Invoice Total" to "KSh ${KenyaFormatters.formatWholeKsh(invoice.totalKsh.toInt())}",
            "Platform Delivery Fee" to "KSh 0",
            "Paid at Issue" to "KSh ${KenyaFormatters.formatWholeKsh(invoice.paidAtIssueKsh.toInt())}",
        )
        if (creditedSum > 0L) {
            totalRows.add("Less Credit Notes" to "-KSh ${KenyaFormatters.formatWholeKsh(creditedSum.toInt())}")
        }
        y = drawTotalsBox(
            c, y,
            rows = totalRows,
            grandLabel = if (creditedSum > 0L) "Net Payable" else "Balance at Issue",
            grandValue = "KSh ${KenyaFormatters.formatWholeKsh((if (creditedSum > 0L) netTotal else invoice.balanceAtIssueKsh).toInt())}",
        )
        if (y < PAGE_HEIGHT - 190f) {
            drawPaymentBox(c, y, paymentConfig, invoice.orderId)
        }
        drawFooterAndSignatures(
            c,
            "Privacy Notice: Supplied solely by AgriConnect Kenya. Individual supplier records are confidential.",
            "Immutable 7-Year Record • Retain until ${formatDateOnly(invoice.retentionUntilMillis)} • Corrections require a Credit Note.",
        )

        doc.finishPage(page)
        val outFile = ensureOutputFile(context, "${invoice.invoiceNumber}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun generateReceiptPdf(
        context: Context,
        receipt: PaymentReceiptDoc,
        paymentConfig: CompanyPaymentConfigDoc? = null,
    ): File {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val c = page.canvas

        var y = drawCoverhead(c, "PAYMENT RECEIPT", receipt.receiptNumber, formatDateOnly(receipt.issuedAtMillis))
        y = drawStatusBanner(
            c, y,
            if (receipt.isSandbox) "SANDBOX / MANUAL VERIFICATION RECORD — PAYMENT CONFIRMED"
            else "PAYMENT RECEIVED & VERIFIED — OFFICIAL RECEIPT",
            positive = !receipt.isSandbox,
        )
        y = drawMetaCards(
            c, y,
            leftTitle = "Received From",
            leftRows = listOf("Buyer" to receipt.buyerName, "Channel" to receipt.parsedChannel.displayLabel),
            rightTitle = "Payment Details",
            rightRows = listOf(
                "Order Ref" to receipt.orderId,
                "Provider Ref" to receipt.paymentReference,
                "Confirmed" to formatDate(receipt.issuedAtMillis),
            ),
        )

        y = drawTableHeader(c, y, "Payment Description", "Order Ref", "Channel", "Amount (KSh)")
        y = drawTableRow(
            c, y, 0,
            "Order Payment Received",
            receipt.orderId,
            receipt.parsedChannel.displayLabel.take(14),
            KenyaFormatters.formatWholeKsh(receipt.amountKsh.toInt()),
        )
        y += 16f
        y = drawTotalsBox(
            c, y,
            rows = listOf(
                "Order Total" to "KSh ${KenyaFormatters.formatWholeKsh(receipt.totalOrderKsh.toInt())}",
                "Total Paid to Date" to "KSh ${KenyaFormatters.formatWholeKsh(receipt.cumulativePaidKsh.toInt())}",
                "Remaining Balance" to "KSh ${KenyaFormatters.formatWholeKsh(receipt.balanceRemainingKsh.toInt())}",
            ),
            grandLabel = "Amount Received",
            grandValue = "KSh ${KenyaFormatters.formatWholeKsh(receipt.amountKsh.toInt())}",
        )
        if (y < PAGE_HEIGHT - 190f) {
            drawPaymentBox(c, y, paymentConfig, receipt.orderId)
        }
        drawFooterAndSignatures(
            c,
            "Thank you for supporting verified Kenyan farmers with AgriConnect Kenya.",
            "Immutable 7-Year Payment Receipt • Retain until ${formatDateOnly(receipt.retentionUntilMillis)} • Cannot be edited or deleted.",
        )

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

        var y = drawCoverhead(c, "CREDIT NOTE", note.creditNoteNumber, formatDateOnly(note.issuedAtMillis))
        y = drawStatusBanner(c, y, NOT_ETIMS_CREDIT_NOTE_LABEL, positive = false)
        y = drawMetaCards(
            c, y,
            leftTitle = "Issued To",
            leftRows = listOf("Buyer" to note.buyerName, "Invoice Adjusted" to note.invoiceNumber),
            rightTitle = "Adjustment Details",
            rightRows = listOf("Order ID" to note.orderId, "Issued" to formatDate(note.issuedAtMillis)),
        )
        y = drawTableHeader(c, y, "Reason for Adjustment", "Invoice Ref", "Order Ref", "Credit (KSh)")
        y = drawTableRow(
            c, y, 0,
            note.reason.take(44),
            note.invoiceNumber,
            note.orderId,
            "-${KenyaFormatters.formatWholeKsh(note.amountKsh.toInt())}",
        )
        y += 16f
        drawTotalsBox(
            c, y,
            rows = listOf("Original Invoice" to note.invoiceNumber),
            grandLabel = "Credit Applied",
            grandValue = "-KSh ${KenyaFormatters.formatWholeKsh(note.amountKsh.toInt())}",
        )
        drawFooterAndSignatures(
            c,
            "Original invoice remains unchanged; this credit note records the approved adjustment.",
            "Immutable 7-Year Credit Note • Retain until ${formatDateOnly(note.retentionUntilMillis)}.",
        )

        doc.finishPage(page)
        val outFile = ensureOutputFile(context, "${note.creditNoteNumber}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun generateOrderInvoicePdf(
        context: Context,
        order: BuyerOrderDoc,
        paymentConfig: CompanyPaymentConfigDoc? = null,
    ): File {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val c = page.canvas

        val refNo = order.invoiceNumber ?: order.orderId
        var y = drawCoverhead(c, "ORDER INVOICE", refNo, formatDateOnly(System.currentTimeMillis()))
        y = drawStatusBanner(
            c, y,
            "$NOT_ETIMS_INVOICE_LABEL — Issued automatically after all farmers accepted.",
            positive = order.paymentStatus == "PAID",
        )
        y = drawMetaCards(
            c, y,
            leftTitle = "Bill To",
            leftRows = listOf(
                "Buyer" to order.buyerName,
                "County" to order.deliveryCounty,
                "Address" to order.deliveryAddress.take(26),
            ),
            rightTitle = "Order Summary",
            rightRows = listOf(
                "Order ID" to order.orderId,
                "Paybill A/C Code" to order.paymentAccountCode.ifBlank { order.orderId },
                "Payment Status" to order.parsedPaymentStatus.displayLabel,
                "Plan" to order.paymentPlan,
            ),
        )

        y = drawTableHeader(c, y, "Produce & Farm", "Qty", "Unit Price", "Total (KSh)")
        order.items.take(14).forEachIndexed { i, item ->
            y = drawTableRow(
                c, y, i,
                "${item.name} (${item.grade})",
                "${KenyaFormatters.formatQuantity(item.quantity)} ${item.unit}",
                KenyaFormatters.formatWholeKsh(item.unitPriceKsh.toInt()),
                KenyaFormatters.formatWholeKsh(item.lineTotalKsh.toInt()),
            )
        }
        y += 14f
        y = drawTotalsBox(
            c, y,
            rows = listOf(
                "Produce Subtotal" to "KSh ${KenyaFormatters.formatWholeKsh(order.effectiveSubtotalKsh.toInt())}",
                "Platform Delivery Fee" to "KSh 0",
                "Amount Paid" to "KSh ${KenyaFormatters.formatWholeKsh(order.paidAmountKsh.toInt())}",
            ),
            grandLabel = "Balance Due",
            grandValue = "KSh ${KenyaFormatters.formatWholeKsh(order.effectiveBalanceDueKsh.toInt())}",
        )
        if (y < PAGE_HEIGHT - 190f) {
            drawPaymentBox(c, y, paymentConfig, order.paymentAccountCode.ifBlank { order.orderId })
        }
        drawFooterAndSignatures(
            c,
            "Each farmer files their own tax returns. AgriConnect Kenya files company returns separately.",
            "Official Order Invoice • Retain for accounting & annual tax return records.",
        )

        doc.finishPage(page)
        val outFile = ensureOutputFile(context, "INV-${order.orderId}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun generateFarmerSettlementInvoicePdf(
        context: Context,
        alloc: FarmerOrderAllocationDoc,
    ): File {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val c = page.canvas

        var y = drawCoverhead(c, "SETTLEMENT INVOICE", "FRM-${alloc.orderId}", formatDateOnly(System.currentTimeMillis()))
        y = drawStatusBanner(
            c, y,
            "SUPPLIER ORDER CONFIRMATION — ${alloc.parsedStatus.displayLabel.uppercase(Locale.US)} • PAYOUT: ${alloc.payoutStatus}",
            positive = alloc.payoutStatus == "PAID",
        )
        y = drawMetaCards(
            c, y,
            leftTitle = "Verified Supplier",
            leftRows = listOf(
                "Farm Name" to alloc.farmName,
                "Origin County" to alloc.originCounty,
            ),
            rightTitle = "Order Reference",
            rightRows = listOf(
                "Order ID" to alloc.orderId,
                "Destination" to alloc.deliveryCounty,
                "Delivery" to if (alloc.farmerCoversDelivery) "Farmer delivers" else "Farm pickup",
            ),
        )

        y = drawTableHeader(c, y, "Ordered Produce", "Qty", "Unit Price", "Total (KSh)")
        alloc.items.take(14).forEachIndexed { i, item ->
            y = drawTableRow(
                c, y, i,
                "${item.name} (Grade ${item.grade})",
                "${KenyaFormatters.formatQuantity(item.quantity)} ${item.unit}",
                KenyaFormatters.formatWholeKsh(item.unitPriceKsh.toInt()),
                KenyaFormatters.formatWholeKsh(item.lineTotalKsh.toInt()),
            )
        }
        y += 14f
        y = drawTotalsBox(
            c, y,
            rows = listOf(
                "Gross Produce Value" to "KSh ${KenyaFormatters.formatWholeKsh(alloc.grossAmountKsh.toInt())}",
                "Platform Commission (${alloc.commissionRatePercent}%)" to "-KSh ${KenyaFormatters.formatWholeKsh(alloc.commissionAmountKsh.toInt())}",
                "Payout Status" to alloc.payoutStatus,
            ),
            grandLabel = "Net Payable to Farm",
            grandValue = "KSh ${KenyaFormatters.formatWholeKsh(alloc.netFarmerPayoutKsh.toInt())}",
        )
        drawFooterAndSignatures(
            c,
            "Tax Notice: ${alloc.taxNote}",
            "Privacy Notice: Buyer personal contact details are strictly withheld by AgriConnect Kenya.",
        )

        doc.finishPage(page)
        val outFile = ensureOutputFile(context, "FARM-INV-${alloc.orderId}.pdf")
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
