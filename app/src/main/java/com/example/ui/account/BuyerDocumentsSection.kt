package com.example.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.firestore.BuyerOrderDoc
import com.example.data.firestore.CompanyPaymentConfigDoc
import com.example.data.firestore.CreditNoteDoc
import com.example.data.firestore.FiscalInvoiceDoc
import com.example.data.firestore.PaymentReceiptDoc
import com.example.data.firestore.PaymentTransactionDoc
import com.example.data.firestore.PaymentTxStatus
import com.example.data.pdf.FiscalPdfGenerator
import com.example.domain.payment.NOT_ETIMS_CREDIT_NOTE_LABEL
import com.example.domain.payment.NOT_ETIMS_INVOICE_LABEL
import com.example.domain.util.KenyaFormatters
import com.example.ui.theme.BelowCostBg
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.DemoAmberBg
import com.example.ui.theme.DemoAmberText
import com.example.ui.theme.FreshGreen
import com.example.ui.theme.FreshGreenContainer
import com.example.ui.theme.OnFreshGreenContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatArchiveDate(millis: Long): String =
    SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(if (millis > 0L) millis else System.currentTimeMillis()))

@Composable
fun BuyerDocumentsContent(
    invoices: List<FiscalInvoiceDoc>,
    receipts: List<PaymentReceiptDoc>,
    creditNotes: List<CreditNoteDoc>,
    transactions: List<PaymentTransactionDoc>,
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HonestNoticeBox(
            text = "Invoices and receipts are locked for at least 7 years — nobody can delete or silently edit them. Corrections use Credit Notes. Invoices display \"$NOT_ETIMS_INVOICE_LABEL\" until KRA eTIMS is active.",
            isWarning = true,
        )

        Text(
            text = "Invoices (${invoices.size})",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        if (invoices.isEmpty()) {
            EmptyDocCard("Invoices are generated automatically when an order is marked Delivered.")
        } else {
            invoices.forEach { inv ->
                val linkedNotes = creditNotes.filter { it.invoiceNumber == inv.invoiceNumber }
                val creditedSum = linkedNotes.sumOf { it.amountKsh }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().testTag("invoice_card_${inv.invoiceNumber}"),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(inv.invoiceNumber, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                Text("Order ${inv.orderId}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            LockRetentionChip(inv.retentionUntilMillis)
                        }
                        EtimsNoticeChip(inv.etimsNotice)
                        Text(
                            text = "Total: KSh ${KenyaFormatters.formatWholeKsh(inv.totalKsh.toInt())}" +
                                if (creditedSum > 0L) " • Credits: -KSh ${KenyaFormatters.formatWholeKsh(creditedSum.toInt())}" else "",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                        OutlinedButton(
                            onClick = {
                                val file = FiscalPdfGenerator.generateInvoicePdf(context, inv, linkedNotes)
                                FiscalPdfGenerator.shareOrOpenPdf(context, file, inv.invoiceNumber)
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("open_invoice_pdf_${inv.invoiceNumber}"),
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Open / Share Invoice PDF")
                        }
                    }
                }
            }
        }

        Text(
            text = "Payment Receipts (${receipts.size})",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        if (receipts.isEmpty()) {
            EmptyDocCard("A PDF receipt is created automatically after each confirmed payment (full or part payment).")
        } else {
            receipts.forEach { rct ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().testTag("receipt_card_${rct.receiptNumber}"),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rct.receiptNumber, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                Text(
                                    "${rct.orderId} • ${rct.parsedChannel.displayLabel} (${rct.paymentReference})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            LockRetentionChip(rct.retentionUntilMillis)
                        }
                        Text(
                            text = "Paid: KSh ${KenyaFormatters.formatWholeKsh(rct.amountKsh.toInt())} • Remaining: KSh ${KenyaFormatters.formatWholeKsh(rct.balanceRemainingKsh.toInt())}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = FreshGreen,
                        )
                        OutlinedButton(
                            onClick = {
                                val file = FiscalPdfGenerator.generateReceiptPdf(context, rct)
                                FiscalPdfGenerator.shareOrOpenPdf(context, file, rct.receiptNumber)
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("open_receipt_pdf_${rct.receiptNumber}"),
                        ) {
                            Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Open / Share Receipt PDF")
                        }
                    }
                }
            }
        }

        if (creditNotes.isNotEmpty()) {
            Text(
                text = "Credit Notes (${creditNotes.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            creditNotes.forEach { cn ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(cn.creditNoteNumber, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            LockRetentionChip(cn.retentionUntilMillis)
                        }
                        EtimsNoticeChip(NOT_ETIMS_CREDIT_NOTE_LABEL)
                        Text(
                            "Against ${cn.invoiceNumber} • -KSh ${KenyaFormatters.formatWholeKsh(cn.amountKsh.toInt())}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                        Text(cn.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(
                            onClick = {
                                val file = FiscalPdfGenerator.generateCreditNotePdf(context, cn)
                                FiscalPdfGenerator.shareOrOpenPdf(context, file, cn.creditNoteNumber)
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Open / Share Credit Note PDF")
                        }
                    }
                }
            }
        }

        if (transactions.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = "Payment Attempts (${transactions.size})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            transactions.take(10).forEach { tx ->
                val (bg, fg) = when (tx.parsedStatus) {
                    PaymentTxStatus.CONFIRMED -> FreshGreenContainer to OnFreshGreenContainer
                    PaymentTxStatus.FAILED -> BelowCostBg to BelowCostRed
                    else -> DemoAmberBg to DemoAmberText
                }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${tx.orderId} • KSh ${KenyaFormatters.formatWholeKsh(tx.amountKsh.toInt())}",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(
                                tx.failureReason ?: "${tx.parsedChannel.displayLabel} (Ref: ${tx.accountReference})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(color = bg, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = tx.parsedStatus.displayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = fg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LockRetentionChip(retentionUntilMillis: Long) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(6.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
            Text(
                text = "Locked till ${formatArchiveDate(retentionUntilMillis)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyDocCard(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
fun PayOrderStkDialog(
    order: BuyerOrderDoc,
    paymentConfig: CompanyPaymentConfigDoc,
    isBusy: Boolean,
    onSubmitStkSandbox: (order: BuyerOrderDoc, phone: String, amountKsh: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val suggestedAmount = when {
        order.parsedPaymentPlan.name == "DEPOSIT" && order.paidAmountKsh == 0L && order.depositRequiredKsh > 0L -> order.depositRequiredKsh
        order.effectiveBalanceDueKsh > 0L -> order.effectiveBalanceDueKsh
        else -> order.totalKsh
    }
    var phone by remember(order.deliveryPhoneE164) { mutableStateOf(order.deliveryPhoneE164) }
    var amountInput by remember(suggestedAmount) { mutableStateOf(suggestedAmount.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pay Order ${order.orderId}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val pbLabel = paymentConfig.paybillNumber.ifBlank { "Pending Admin Setup" }
                val acctLabel = paymentConfig.paybillAccountName.ifBlank { "AgriConnect Kenya" }
                val bankLabel = if (paymentConfig.bankAccountNumber.isBlank()) "Pending Admin Setup"
                else "${paymentConfig.bankName}, Acc: ${paymentConfig.bankAccountNumber} (${paymentConfig.bankBranch})"
                HonestNoticeBox(
                    text = "Paybill: $pbLabel ($acctLabel) • Account No: ${order.paymentAccountCode.ifBlank { order.orderId }}.\n" +
                        "Bank: $bankLabel.\n" +
                        "Daraja STK Push is in SANDBOX mode — submitting queues a server request and will NOT mark paid until confirmed.",
                    isWarning = true,
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("M-Pesa Phone Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("stk_phone_input"),
                )
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Amount (KSh — full or part payment)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("stk_amount_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountInput.toLongOrNull() ?: 0L
                    onSubmitStkSandbox(order, phone, amt)
                    onDismiss()
                },
                enabled = !isBusy && (amountInput.toLongOrNull() ?: 0L) > 0L,
                modifier = Modifier.testTag("confirm_stk_sandbox_button"),
            ) {
                Text("Queue STK (Sandbox)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
