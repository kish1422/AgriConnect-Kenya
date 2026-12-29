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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.firestore.BankWebhookEventDoc
import com.example.data.firestore.BuyerOrderDoc
import com.example.data.firestore.CompanyPaymentConfigDoc
import com.example.data.firestore.CreditNoteDoc
import com.example.data.firestore.FiscalInvoiceDoc
import com.example.data.firestore.PaymentChannel
import com.example.data.firestore.PaymentReceiptDoc
import com.example.data.firestore.PaymentTransactionDoc
import com.example.data.pdf.FiscalPdfGenerator
import com.example.domain.payment.EtimsPayloadItem
import com.example.domain.payment.NOT_ETIMS_CREDIT_NOTE_LABEL
import com.example.domain.payment.NOT_ETIMS_INVOICE_LABEL
import com.example.domain.payment.PaymentMath
import com.example.domain.util.KenyaFormatters
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.FreshGreen

@Composable
fun AdminPaymentsContent(
    config: CompanyPaymentConfigDoc,
    orders: List<BuyerOrderDoc>,
    transactions: List<PaymentTransactionDoc>,
    invoices: List<FiscalInvoiceDoc>,
    receipts: List<PaymentReceiptDoc>,
    creditNotes: List<CreditNoteDoc>,
    isBusy: Boolean,
    onSaveConfig: (
        paybillNumber: String,
        paybillAccountName: String,
        bankName: String,
        bankAccountName: String,
        bankAccountNumber: String,
        bankBranch: String,
        depositPercentInput: String,
        sandboxMode: Boolean,
    ) -> Unit,
    onRecordConfirmedPayment: (BuyerOrderDoc, PaymentChannel, String, String, Boolean) -> Unit,
    onRecordFailedCallback: (BuyerOrderDoc, String, String) -> Unit,
    onIssueCreditNote: (FiscalInvoiceDoc, String, String, Int) -> Unit,
    onCheckEtimsStatus: (String) -> Unit,
    bankEvents: List<BankWebhookEventDoc> = emptyList(),
    onMatchDepositToOrder: (BankWebhookEventDoc, BuyerOrderDoc) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    var paybill by remember(config.paybillNumber) { mutableStateOf(config.paybillNumber) }
    var paybillName by remember(config.paybillAccountName) { mutableStateOf(config.paybillAccountName) }
    var bankName by remember(config.bankName) { mutableStateOf(config.bankName) }
    var bankAccName by remember(config.bankAccountName) { mutableStateOf(config.bankAccountName) }
    var bankAccNum by remember(config.bankAccountNumber) { mutableStateOf(config.bankAccountNumber) }
    var bankBranch by remember(config.bankBranch) { mutableStateOf(config.bankBranch) }
    var depositPct by remember(config.defaultDepositPercent) {
        mutableStateOf(KenyaFormatters.formatQuantity(config.defaultDepositPercent))
    }
    var sandboxMode by remember(config.darajaSandboxMode) { mutableStateOf(config.darajaSandboxMode) }

    var payOrder by remember { mutableStateOf<BuyerOrderDoc?>(null) }
    var payChannel by remember { mutableStateOf(PaymentChannel.MPESA_PAYBILL) }
    var payAmount by remember { mutableStateOf("") }
    var payRef by remember { mutableStateOf("") }

    var creditInvoice by remember { mutableStateOf<FiscalInvoiceDoc?>(null) }
    var creditAmount by remember { mutableStateOf("") }
    var creditReason by remember { mutableStateOf("") }

    var etimsInvoice by remember { mutableStateOf<FiscalInvoiceDoc?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 0. Automated Bank Account Webhook & Unmatched Deposits
        AdminBankAutoSyncSection(
            config = config,
            bankEvents = bankEvents,
            orders = orders,
            isBusy = isBusy,
            onMatchDepositToOrder = onMatchDepositToOrder,
        )

        // 1. Company Payment Config
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Company Payment Settings", style = MaterialTheme.typography.titleMedium)
                }
                HonestNoticeBox(
                    text = "All buyer payments go strictly to AgriConnect's Paybill or Bank account. Daraja consumer keys/passkeys and KRA eTIMS secrets stay server-side only (see /server/daraja-functions/).",
                    isWarning = false,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = paybill,
                        onValueChange = { paybill = it },
                        label = { Text("M-Pesa Paybill") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("admin_paybill_input"),
                    )
                    OutlinedTextField(
                        value = depositPct,
                        onValueChange = { depositPct = it },
                        label = { Text("Deposit %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("admin_deposit_pct_input"),
                    )
                }
                OutlinedTextField(
                    value = paybillName,
                    onValueChange = { paybillName = it },
                    label = { Text("Paybill Account Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bankName,
                        onValueChange = { bankName = it },
                        label = { Text("Bank Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = bankBranch,
                        onValueChange = { bankBranch = it },
                        label = { Text("Branch") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = bankAccNum,
                    onValueChange = { bankAccNum = it },
                    label = { Text("Bank Account Number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = bankAccName,
                    onValueChange = { bankAccName = it },
                    label = { Text("Bank Account Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Daraja Sandbox Mode", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = sandboxMode, onCheckedChange = { sandboxMode = it })
                }
                Button(
                    onClick = {
                        onSaveConfig(paybill, paybillName, bankName, bankAccName, bankAccNum, bankBranch, depositPct, sandboxMode)
                    },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_payment_config_button"),
                ) {
                    Text("Save Payment Settings")
                }
            }
        }

        // 2. Record Confirmed / Part Payments & Sandbox Callback Tests
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.AccountBalance, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Verify Payments & Sandbox Callbacks", style = MaterialTheme.typography.titleMedium)
                }
                if (orders.isEmpty()) {
                    Text("No orders yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    orders.take(15).forEach { order ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${order.orderId} • ${order.parsedPaymentPlan.displayLabel}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Total KSh ${KenyaFormatters.formatWholeKsh(order.totalKsh.toInt())} • Paid ${KenyaFormatters.formatWholeKsh(order.paidAmountKsh.toInt())} • Due ${KenyaFormatters.formatWholeKsh(order.effectiveBalanceDueKsh.toInt())}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OrderPaymentBadge(order.parsedPaymentStatus)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    payChannel = order.parsedPaymentChannel
                                    payAmount = order.effectiveBalanceDueKsh.coerceAtLeast(order.depositRequiredKsh).coerceAtLeast(1L).toString()
                                    payRef = ""
                                    payOrder = order
                                },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("admin_record_payment_${order.orderId}"),
                            ) {
                                Text("Confirm / Part Pay")
                            }
                            OutlinedButton(
                                onClick = {
                                    val amt = order.effectiveBalanceDueKsh.coerceAtLeast(100L).toString()
                                    onRecordFailedCallback(order, amt, "SANDBOX TEST: ResultCode 1032 — Request cancelled by user.")
                                },
                                enabled = !isBusy,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = BelowCostRed),
                                border = BorderStroke(1.dp, BelowCostRed),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Fail Test")
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }

        // 3. Immutable Invoices + Credit Notes + eTIMS
        Text("Immutable Invoices (${invoices.size})", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        if (invoices.isEmpty()) {
            Text("Mark an order as Delivered in the Orders tab to auto-issue its immutable 7-year PDF invoice.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            invoices.forEach { inv ->
                val linked = creditNotes.filter { it.invoiceNumber == inv.invoiceNumber }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(inv.invoiceNumber, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                Text("${inv.buyerName} • Order ${inv.orderId}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            LockRetentionChip(inv.retentionUntilMillis)
                        }
                        EtimsNoticeChip(NOT_ETIMS_INVOICE_LABEL)
                        Text(
                            "Total KSh ${KenyaFormatters.formatWholeKsh(inv.totalKsh.toInt())} • Credits: -KSh ${KenyaFormatters.formatWholeKsh(linked.sumOf { it.amountKsh }.toInt())}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val file = FiscalPdfGenerator.generateInvoicePdf(context, inv, linked)
                                    FiscalPdfGenerator.shareOrOpenPdf(context, file, inv.invoiceNumber)
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PDF")
                            }
                            OutlinedButton(
                                onClick = {
                                    creditAmount = ""
                                    creditReason = ""
                                    creditInvoice = inv
                                },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("issue_credit_note_${inv.invoiceNumber}"),
                            ) {
                                Text("Credit Note")
                            }
                            OutlinedButton(
                                onClick = {
                                    onCheckEtimsStatus(inv.invoiceNumber)
                                    etimsInvoice = inv
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("eTIMS")
                            }
                        }
                    }
                }
            }
        }

        // 4. Immutable Receipts Summary
        Text("Immutable Receipts (${receipts.size})", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        receipts.take(10).forEach { rct ->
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
                        Text("${rct.receiptNumber} • ${rct.orderId}", style = MaterialTheme.typography.labelLarge)
                        Text(
                            "KSh ${KenyaFormatters.formatWholeKsh(rct.amountKsh.toInt())} (${rct.paymentReference}) • ${rct.paymentStatusAfter}",
                            style = MaterialTheme.typography.bodySmall,
                            color = FreshGreen,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val file = FiscalPdfGenerator.generateReceiptPdf(context, rct)
                            FiscalPdfGenerator.shareOrOpenPdf(context, file, rct.receiptNumber)
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF")
                    }
                }
            }
        }

        if (creditNotes.isNotEmpty()) {
            Text("Credit Notes (${creditNotes.size})", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            creditNotes.take(10).forEach { cn ->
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
                            Text("${cn.creditNoteNumber} • -KSh ${KenyaFormatters.formatWholeKsh(cn.amountKsh.toInt())}", style = MaterialTheme.typography.labelLarge)
                            Text("${cn.invoiceNumber} — ${cn.reason}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(
                            onClick = {
                                val file = FiscalPdfGenerator.generateCreditNotePdf(context, cn)
                                FiscalPdfGenerator.shareOrOpenPdf(context, file, cn.creditNoteNumber)
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("PDF")
                        }
                    }
                }
            }
        }

        if (transactions.isNotEmpty()) {
            Text("Callback & STK Audit (${transactions.size})", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            transactions.take(10).forEach { tx ->
                Text(
                    text = "• ${tx.orderId} | ${tx.parsedStatus.displayLabel} | KSh ${tx.amountKsh} | Ref: ${tx.providerReference ?: tx.accountReference} ${tx.failureReason?.let { "($it)" }.orEmpty()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    // Confirm / Part Payment Dialog (re-entering same ref tests duplicate callback guard!)
    val targetOrder = payOrder
    if (targetOrder != null) {
        AlertDialog(
            onDismissRequest = { payOrder = null },
            title = { Text("Confirm Payment • ${targetOrder.orderId}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter a full or partial payment. Re-entering an existing M-Pesa receipt tests duplicate callback protection (balance won't double-credit).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PaymentChannel.entries.forEach { ch ->
                            FilterChip(
                                selected = payChannel == ch,
                                onClick = { payChannel = ch },
                                label = { Text(ch.displayLabel) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = payAmount,
                        onValueChange = { payAmount = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Amount Received (KSh)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_pay_amount_input"),
                    )
                    OutlinedTextField(
                        value = payRef,
                        onValueChange = { payRef = it },
                        label = { Text("M-Pesa Receipt / Bank Ref (e.g. SGF12345AB)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_pay_ref_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRecordConfirmedPayment(targetOrder, payChannel, payAmount, payRef, sandboxMode)
                        payOrder = null
                    },
                    enabled = !isBusy && payRef.trim().length >= 3 && (payAmount.toLongOrNull() ?: 0L) > 0L,
                    modifier = Modifier.testTag("admin_confirm_payment_submit"),
                ) {
                    Text("Confirm & Issue Receipt")
                }
            },
            dismissButton = {
                TextButton(onClick = { payOrder = null }) { Text("Cancel") }
            },
        )
    }

    // Issue Credit Note Dialog
    val targetInvoice = creditInvoice
    if (targetInvoice != null) {
        val countForOrder = creditNotes.count { it.orderId == targetInvoice.orderId }
        AlertDialog(
            onDismissRequest = { creditInvoice = null },
            title = { Text("Credit Note • ${targetInvoice.invoiceNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Original invoice is immutable for 7 years. Issue a Credit Note ($NOT_ETIMS_CREDIT_NOTE_LABEL) to record any correction.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = creditAmount,
                        onValueChange = { creditAmount = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Credit Amount (KSh, max ${targetInvoice.totalKsh})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("credit_note_amount_input"),
                    )
                    OutlinedTextField(
                        value = creditReason,
                        onValueChange = { creditReason = it },
                        label = { Text("Reason (min 5 characters)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("credit_note_reason_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onIssueCreditNote(targetInvoice, creditAmount, creditReason, countForOrder)
                        creditInvoice = null
                    },
                    enabled = !isBusy && creditReason.trim().length >= 5 && (creditAmount.toLongOrNull() ?: 0L) > 0L,
                    modifier = Modifier.testTag("confirm_credit_note_button"),
                ) {
                    Text("Issue Credit Note")
                }
            },
            dismissButton = {
                TextButton(onClick = { creditInvoice = null }) { Text("Cancel") }
            },
        )
    }

    // eTIMS Integration Payload Preview Dialog
    val targetEtims = etimsInvoice
    if (targetEtims != null) {
        val json = remember(targetEtims.invoiceNumber) {
            PaymentMath.buildEtimsInvoicePayloadJson(
                invoiceNumber = targetEtims.invoiceNumber,
                orderId = targetEtims.orderId,
                buyerName = targetEtims.buyerName,
                totalKsh = targetEtims.totalKsh,
                items = targetEtims.items.map {
                    EtimsPayloadItem(it.name, it.quantity, it.unitPriceKsh, it.lineTotalKsh)
                },
            )
        }
        AlertDialog(
            onDismissRequest = { etimsInvoice = null },
            title = { Text("KRA eTIMS Integration Point") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EtimsNoticeChip(NOT_ETIMS_INVOICE_LABEL)
                    Text(
                        "Status: NOT_CONFIGURED. Once KRA OSCU/VSCU sandbox credentials are added on the server (/server/daraja-functions/src/etims.ts), this payload submits automatically:",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text = json,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { etimsInvoice = null }) { Text("Close") }
            },
        )
    }
}
