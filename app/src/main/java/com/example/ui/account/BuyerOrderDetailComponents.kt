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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Sms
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firestore.AllocationStatus
import com.example.data.firestore.BuyerOrderDoc
import com.example.data.firestore.BuyerProfileDoc
import com.example.data.firestore.CompanyPaymentConfigDoc
import com.example.data.firestore.FarmerOrderAllocationDoc
import com.example.data.firestore.OrderPaymentState
import com.example.data.firestore.PaymentClaimChannel
import com.example.data.firestore.PaymentClaimDoc
import com.example.data.firestore.PaymentReceiptDoc
import com.example.data.pdf.FiscalPdfGenerator
import com.example.domain.util.KenyaFormatters
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.DemoAmberBg
import com.example.ui.theme.DemoAmberText
import com.example.ui.theme.FreshGreen

@Composable
fun BuyerOrderDetailDialog(
    order: BuyerOrderDoc,
    allocations: List<FarmerOrderAllocationDoc>,
    receipts: List<PaymentReceiptDoc>,
    claims: List<PaymentClaimDoc>,
    paymentConfig: CompanyPaymentConfigDoc,
    buyerProfile: BuyerProfileDoc?,
    isBusy: Boolean,
    onSubmitClaim: (
        orderId: String,
        channel: PaymentClaimChannel,
        amountKsh: Long,
        mpesaMsg: String?,
        chequeNum: String?,
        bankName: String?,
        acctNum: String?,
        branch: String?,
    ) -> Unit,
    onCancelRefusedAllocation: (FarmerOrderAllocationDoc) -> Unit,
    onSubmitProductReview: (listingId: String, listingName: String, orderId: String, rating: Int, comment: String) -> Unit = { _, _, _, _, _ -> },
    onDismiss: () -> Unit,
) {
    var ratingTarget by remember { mutableStateOf<com.example.data.firestore.OrderItemDoc?>(null) }
    var selectedStars by remember { mutableStateOf(5) }
    var ratingComment by remember { mutableStateOf("") }
    val context = LocalContext.current
    var mpesaSms by remember { mutableStateOf("") }
    var chequeNo by remember { mutableStateOf("") }
    var bankName by remember(buyerProfile) { mutableStateOf(buyerProfile?.companyBankName ?: order.chequeBankDetails?.bankName.orEmpty()) }
    var bankAcct by remember(buyerProfile) { mutableStateOf(buyerProfile?.companyBankAccountNumber ?: order.chequeBankDetails?.accountNumber.orEmpty()) }
    var bankBranch by remember(buyerProfile) { mutableStateOf(buyerProfile?.companyBankBranch ?: order.chequeBankDetails?.branch.orEmpty()) }
    var showChequeForm by remember { mutableStateOf(false) }

    val orderAllocs = allocations.filter { it.orderId == order.orderId }
    val activeAllocs = orderAllocs.filter { it.parsedStatus != AllocationStatus.BUYER_CANCELLED }
    val allFarmersAccepted = activeAllocs.isEmpty() || activeAllocs.all {
        it.parsedStatus == AllocationStatus.ACCEPTED || it.parsedStatus == AllocationStatus.COMPLETED
    }
    val orderReceipts = receipts.filter { it.orderId == order.orderId }
    val orderClaims = claims.filter { it.orderId == order.orderId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Order ${order.orderId}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Status: ${order.parsedStatus.displayLabel} • Payment: ${order.parsedPaymentStatus.displayLabel}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                val acctCode = order.paymentAccountCode.ifBlank { order.orderId }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, FreshGreen.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "M-Pesa Paybill A/C Code: $acctCode",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = FreshGreen,
                        modifier = Modifier.padding(10.dp),
                    )
                }
                Text("Subtotal: KSh ${KenyaFormatters.formatWholeKsh(order.effectiveSubtotalKsh.toInt())} • Delivery Fee: KSh 0", style = MaterialTheme.typography.bodySmall)
                Text("Grand Total: KSh ${KenyaFormatters.formatWholeKsh(order.totalKsh.toInt())} • Balance: KSh ${KenyaFormatters.formatWholeKsh(order.effectiveBalanceDueKsh.toInt())}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))

                if (order.items.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Items Ordered", style = MaterialTheme.typography.labelLarge)
                    order.items.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${KenyaFormatters.formatQuantity(item.quantity)} ${item.unit} × ${item.name}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                )
                                Text(
                                    "KSh ${KenyaFormatters.formatWholeKsh(item.lineTotalKsh.toInt())}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                onClick = {
                                    ratingTarget = item
                                    selectedStars = 5
                                    ratingComment = ""
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("★ Rate Item")
                            }
                        }
                    }
                }

                // Farmer Acceptance Status
                if (orderAllocs.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Farmer Responses (${activeAllocs.count { it.parsedStatus == AllocationStatus.ACCEPTED || it.parsedStatus == AllocationStatus.COMPLETED }}/${activeAllocs.size} accepted)", style = MaterialTheme.typography.labelLarge)
                    orderAllocs.forEach { a ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${a.farmName} (${a.originCounty}) — ${a.parsedStatus.displayLabel}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                                if (a.parsedStatus == AllocationStatus.REFUSED) {
                                    Text("Reason: ${a.refusalReason.orEmpty()}", style = MaterialTheme.typography.labelSmall, color = BelowCostRed)
                                    OutlinedButton(
                                        enabled = !isBusy,
                                        onClick = { onCancelRefusedAllocation(a) },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                    ) {
                                        Text("Remove Refused Item & Choose Alternative")
                                    }
                                }
                            }
                        }
                    }
                }

                // Invoice & Receipt Downloads (Invoice unlocked ONLY after ALL farmers accept!)
                HorizontalDivider()
                if (allFarmersAccepted) {
                    Button(
                        onClick = {
                            val pdf = FiscalPdfGenerator.generateOrderInvoicePdf(context, order, paymentConfig)
                            FiscalPdfGenerator.shareOrOpenPdf(context, pdf, "Invoice ${order.orderId}")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Download Invoice PDF")
                    }
                } else {
                    Surface(color = DemoAmberBg, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Invoice will be generated automatically once ALL farmers accept this order.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DemoAmberText,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                orderReceipts.forEach { rcpt ->
                    OutlinedButton(
                        onClick = {
                            val pdf = FiscalPdfGenerator.generateReceiptPdf(context, rcpt, paymentConfig)
                            FiscalPdfGenerator.shareOrOpenPdf(context, pdf, "Receipt ${rcpt.receiptNumber}")
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Download Receipt ${rcpt.receiptNumber}")
                    }
                }

                // Payment Options for Unpaid / Partial orders
                if (order.parsedPaymentStatus != OrderPaymentState.PAID && order.effectiveBalanceDueKsh > 0L) {
                    HorizontalDivider()
                    Text("Pay via M-Pesa Paybill", style = MaterialTheme.typography.labelLarge, color = FreshGreen)
                    val pbText = paymentConfig.paybillNumber.ifBlank { "Pending Admin Setup" }
                    Text(
                        "Paybill: $pbText (${paymentConfig.paybillAccountName.ifBlank { "AgriConnect Kenya" }})\nAccount No: ${order.paymentAccountCode.ifBlank { order.orderId }}\nAmount: KSh ${KenyaFormatters.formatWholeKsh(order.effectiveBalanceDueKsh.toInt())}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = mpesaSms,
                        onValueChange = { mpesaSms = it },
                        label = { Text("Paste / Forward M-Pesa SMS if not confirmed") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        enabled = !isBusy && mpesaSms.trim().length >= 8,
                        onClick = {
                            onSubmitClaim(
                                order.orderId,
                                PaymentClaimChannel.MPESA_FORWARDED_SMS,
                                order.effectiveBalanceDueKsh,
                                mpesaSms,
                                null,
                                null,
                                null,
                                null,
                            )
                            mpesaSms = ""
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Submit M-Pesa Message for Tracking")
                    }

                    TextButton(onClick = { showChequeForm = !showChequeForm }) {
                        Icon(Icons.Rounded.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(if (showChequeForm) "Hide Company Cheque Form" else "Pay by Company Cheque")
                    }
                    if (showChequeForm) {
                        OutlinedTextField(value = chequeNo, onValueChange = { chequeNo = it }, label = { Text("Cheque Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = bankName, onValueChange = { bankName = it }, label = { Text("Bank Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = bankAcct, onValueChange = { bankAcct = it }, label = { Text("Account Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = bankBranch, onValueChange = { bankBranch = it }, label = { Text("Branch") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedButton(
                            enabled = !isBusy && chequeNo.isNotBlank() && bankAcct.isNotBlank(),
                            onClick = {
                                onSubmitClaim(
                                    order.orderId,
                                    PaymentClaimChannel.COMPANY_CHEQUE,
                                    order.effectiveBalanceDueKsh,
                                    null,
                                    chequeNo,
                                    bankName,
                                    bankAcct,
                                    bankBranch,
                                )
                                chequeNo = ""
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Text("Submit Cheque Details")
                        }
                    }
                }

                if (orderClaims.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Submitted Payment Claims", style = MaterialTheme.typography.labelMedium)
                    orderClaims.forEach { cl ->
                        Text(
                            "• ${cl.parsedChannel.displayLabel}: ${cl.extractedCode ?: cl.chequeNumber ?: "Tracked"} (${cl.parsedStatus.displayLabel})",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )

    ratingTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { ratingTarget = null },
            title = { Text("Rate ${item.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Order ${order.orderId} • Verified Buyer Rating", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..5).forEach { star ->
                            TextButton(
                                onClick = { selectedStars = star },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(
                                    if (star <= selectedStars) "★" else "☆",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = if (star <= selectedStars) DemoAmberText else MaterialTheme.colorScheme.outline,
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = ratingComment,
                        onValueChange = { ratingComment = it },
                        label = { Text("Share quality & freshness feedback") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isBusy && ratingComment.trim().length >= 3,
                    onClick = {
                        onSubmitProductReview(item.listingId, item.name, order.orderId, selectedStars, ratingComment.trim())
                        ratingTarget = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Submit Rating")
                }
            },
            dismissButton = {
                TextButton(onClick = { ratingTarget = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
fun BuyerCompanyBankDetailsCard(
    profile: BuyerProfileDoc?,
    isBusy: Boolean,
    onSave: (bankName: String, accountName: String, accountNumber: String, branch: String) -> Unit,
) {
    var bankName by remember(profile?.companyBankName) { mutableStateOf(profile?.companyBankName.orEmpty()) }
    var acctName by remember(profile?.companyBankAccountName) { mutableStateOf(profile?.companyBankAccountName.orEmpty()) }
    var acctNum by remember(profile?.companyBankAccountNumber) { mutableStateOf(profile?.companyBankAccountNumber.orEmpty()) }
    var branch by remember(profile?.companyBankBranch) { mutableStateOf(profile?.companyBankBranch.orEmpty()) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Company Cheque / Bank Account Details", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
            Text("Save your company bank details for cheque payments.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(value = bankName, onValueChange = { bankName = it }, label = { Text("Bank Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = acctName, onValueChange = { acctName = it }, label = { Text("Account Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = acctNum, onValueChange = { acctNum = it }, label = { Text("Account Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = branch, onValueChange = { branch = it }, label = { Text("Branch") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedButton(
                enabled = !isBusy,
                onClick = { onSave(bankName, acctName, acctNum, branch) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text("Save Company Bank Details")
            }
        }
    }
}
