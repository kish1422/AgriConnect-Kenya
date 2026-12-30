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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firestore.AllocationStatus
import com.example.data.firestore.BuyerOrderDoc
import com.example.data.firestore.FarmerOrderAllocationDoc
import com.example.data.firestore.OrderPaymentState
import com.example.data.firestore.PaymentClaimDoc
import com.example.data.firestore.PaymentClaimStatus
import com.example.data.firestore.PublicCatalogDoc
import com.example.data.firestore.UserAccountDoc
import com.example.domain.util.KenyaFormatters
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.DemoAmberBg
import com.example.ui.theme.DemoAmberText
import com.example.ui.theme.FreshGreen

@Composable
fun AdminSignedInAccountsCard(
    signedInUsers: List<UserAccountDoc>,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "All Registered Accounts (${signedInUsers.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                "Every user signed into Firebase appears here in real time — even before they submit their farm/buyer verification form.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (signedInUsers.isEmpty()) {
                Text("No signed-in user accounts loaded.", style = MaterialTheme.typography.bodySmall)
            } else {
                signedInUsers.take(30).forEach { u ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(u.displayName.ifBlank { u.email }, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                                Text(u.email, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                "${u.role.ifBlank { "UNASSIGNED" }}${if (u.emailVerified) " • ✓" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminProductModerationRow(
    product: PublicCatalogDoc,
    isBusy: Boolean,
    onSetStatus: (listingId: String, name: String, newStatus: String, active: Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!product.farmName.isNullOrBlank()) {
            Text(
                "Farm: ${product.farmName} (${product.farmerCounty.orEmpty()}) • ${product.verificationStatus.replace("_", " ")}",
                style = MaterialTheme.typography.labelSmall,
                color = if (product.verificationStatus == "SUSPENDED") BelowCostRed else MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
        } else {
            Text(
                "Status: ${product.verificationStatus.replace("_", " ")}",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.weight(1f),
            )
        }
        if (product.verificationStatus != "VERIFIED") {
            TextButton(
                enabled = !isBusy,
                onClick = { onSetStatus(product.id, product.name, "VERIFIED", true) },
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp), tint = FreshGreen)
                Spacer(Modifier.size(4.dp))
                Text("Verify", color = FreshGreen)
            }
        }
        if (product.verificationStatus != "SUSPENDED") {
            TextButton(
                enabled = !isBusy,
                onClick = { onSetStatus(product.id, product.name, "SUSPENDED", false) },
            ) {
                Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp), tint = BelowCostRed)
                Spacer(Modifier.size(4.dp))
                Text("Suspend", color = BelowCostRed)
            }
        } else {
            TextButton(
                enabled = !isBusy,
                onClick = { onSetStatus(product.id, product.name, "VERIFIED", true) },
            ) {
                Text("Unsuspend", color = FreshGreen)
            }
        }
    }
}

@Composable
fun AdminAllocationsAndPayoutsCard(
    orders: List<BuyerOrderDoc>,
    allocations: List<FarmerOrderAllocationDoc>,
    isBusy: Boolean,
    onMarkPayoutPaid: (FarmerOrderAllocationDoc, String, String, String) -> Unit,
    onRelabelOrder: (BuyerOrderDoc, Boolean, String, String) -> Unit,
) {
    var payTarget by remember { mutableStateOf<FarmerOrderAllocationDoc?>(null) }
    var relabelTarget by remember { mutableStateOf<BuyerOrderDoc?>(null) }
    var relabelRef by remember { mutableStateOf("") }
    var relabelNote by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(color = DemoAmberBg, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
            Text(
                "Tax Compliance: Each farmer files their own tax returns. AgriConnect Kenya files its company returns separately.",
                style = MaterialTheme.typography.bodySmall,
                color = DemoAmberText,
                modifier = Modifier.padding(12.dp),
            )
        }

        if (allocations.isEmpty()) {
            Text("No farmer order allocations yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val totalOwed = allocations
                .filter { it.parsedStatus != AllocationStatus.REFUSED && it.parsedStatus != AllocationStatus.BUYER_CANCELLED && !it.isPaidOut }
                .sumOf { it.netFarmerPayoutKsh }
            Text(
                "Total Owed to Farmers (after 5% fee): KSh ${KenyaFormatters.formatWholeKsh(totalOwed.toInt())}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
            )
            allocations.forEach { a ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${a.orderId} • ${a.farmName}", style = MaterialTheme.typography.labelLarge)
                            Text(a.parsedStatus.displayLabel, style = MaterialTheme.typography.labelSmall, color = when (a.parsedStatus) {
                                AllocationStatus.ACCEPTED, AllocationStatus.COMPLETED -> FreshGreen
                                AllocationStatus.REFUSED, AllocationStatus.BUYER_CANCELLED -> BelowCostRed
                                else -> DemoAmberText
                            })
                        }
                        Text("Gross: KSh ${KenyaFormatters.formatWholeKsh(a.grossAmountKsh.toInt())} | 5% Fee: KSh ${KenyaFormatters.formatWholeKsh(a.commissionAmountKsh.toInt())} | Net Owed: KSh ${KenyaFormatters.formatWholeKsh(a.netFarmerPayoutKsh.toInt())}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Payout: ${
                                when (a.payoutStatus) {
                                    "AUTO_PAYOUT_QUEUED" -> "AUTO-QUEUED (Awaiting Daraja B2C / Bank API)"
                                    else -> a.payoutStatus
                                }
                            }${a.payoutMethod?.let { " via $it" }.orEmpty()}${a.payoutRef?.let { " • Ref: $it" }.orEmpty()}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (a.isAutoPayoutQueued) FontWeight.Bold else FontWeight.Normal,
                            ),
                            color = when {
                                a.isPaidOut -> FreshGreen
                                a.isAutoPayoutQueued -> DemoAmberText
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        if ((a.parsedStatus == AllocationStatus.ACCEPTED || a.parsedStatus == AllocationStatus.COMPLETED || a.isAutoPayoutQueued) && !a.isPaidOut) {
                            OutlinedButton(
                                enabled = !isBusy,
                                onClick = { payTarget = a },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("record_payout_${a.id}"),
                            ) {
                                Text("Record Farmer Payout")
                            }
                        }
                    }
                }
            }
        }

        if (orders.isNotEmpty()) {
            HorizontalDivider()
            Text("Quick Paid / Unpaid Order Relabel", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            orders.take(15).forEach { order ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${order.orderId} — ${order.buyerName}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                        Text("KSh ${KenyaFormatters.formatWholeKsh(order.totalKsh.toInt())} • ${order.parsedPaymentStatus.displayLabel}", style = MaterialTheme.typography.labelSmall)
                    }
                    TextButton(
                        enabled = !isBusy,
                        onClick = { relabelTarget = order; relabelRef = order.paymentReference.orEmpty(); relabelNote = "" },
                    ) {
                        Text(if (order.parsedPaymentStatus == OrderPaymentState.PAID) "Mark Unpaid" else "Mark Paid")
                    }
                }
            }
        }
    }

    payTarget?.let { target ->
        StyledFarmerPayoutDialog(
            target = target,
            isBusy = isBusy,
            onConfirm = { ref, method, note ->
                onMarkPayoutPaid(target, ref, method, note)
                payTarget = null
            },
            onDismiss = { payTarget = null },
        )
    }

    relabelTarget?.let { target ->
        val nextPaid = target.parsedPaymentStatus != OrderPaymentState.PAID
        AlertDialog(
            onDismissRequest = { relabelTarget = null },
            title = { Text("Relabel ${target.orderId} as ${if (nextPaid) "PAID" else "UNPAID"}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = relabelRef, onValueChange = { relabelRef = it }, label = { Text("Payment Ref (optional)") }, singleLine = true)
                    OutlinedTextField(value = relabelNote, onValueChange = { relabelNote = it }, label = { Text("Audit Reason") }, minLines = 2)
                }
            },
            confirmButton = {
                TextButton(onClick = { onRelabelOrder(target, nextPaid, relabelRef, relabelNote); relabelTarget = null }) {
                    Text(if (nextPaid) "Mark Paid" else "Mark Unpaid")
                }
            },
            dismissButton = { TextButton(onClick = { relabelTarget = null }) { Text("Cancel") } },
        )
    }
}

@Composable
fun AdminPaymentClaimsCard(
    claims: List<PaymentClaimDoc>,
    isBusy: Boolean,
    onReviewClaim: (PaymentClaimDoc, Boolean, String) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Forwarded M-Pesa & Cheque Claims (${claims.size})", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
            if (claims.isEmpty()) {
                Text("No payment claims submitted yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                claims.forEach { cl ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${cl.orderId} • ${cl.parsedChannel.displayLabel}", style = MaterialTheme.typography.labelLarge)
                                Text(cl.parsedStatus.displayLabel, style = MaterialTheme.typography.labelSmall, color = when (cl.parsedStatus) {
                                    PaymentClaimStatus.CONFIRMED -> FreshGreen
                                    PaymentClaimStatus.REJECTED -> BelowCostRed
                                    else -> DemoAmberText
                                })
                            }
                            Text("Buyer: ${cl.buyerName} • KSh ${KenyaFormatters.formatWholeKsh(cl.amountKsh.toInt())}", style = MaterialTheme.typography.bodySmall)
                            cl.extractedCode?.let { Text("Detected M-Pesa Code: $it", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = FreshGreen) }
                            cl.mpesaMessage?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            cl.chequeNumber?.let { Text("Cheque #$it • ${cl.bankName.orEmpty()} (${cl.bankAccountNumber.orEmpty()}, ${cl.bankBranch.orEmpty()})", style = MaterialTheme.typography.labelSmall) }
                            if (cl.parsedStatus == PaymentClaimStatus.PENDING_REVIEW) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(enabled = !isBusy, onClick = { onReviewClaim(cl, true, "Verified by finance team.") }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                        Text("Confirm")
                                    }
                                    OutlinedButton(enabled = !isBusy, onClick = { onReviewClaim(cl, false, "Could not match reference.") }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                        Text("Reject", color = BelowCostRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SuperAdminSmsToggleCard(
    smsEnabled: Boolean,
    isBusy: Boolean,
    onToggleSms: (Boolean) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.Sms, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text("SMS Order Notifications (Super Admin)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Text(
                        if (smsEnabled) "ON — Queuing both Email & SMS alerts when orders arrive."
                        else "OFF — Email-first mode active (switch ON after integrating SMS gateway).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Switch(
                checked = smsEnabled,
                enabled = !isBusy,
                onCheckedChange = onToggleSms,
                modifier = Modifier.testTag("super_admin_sms_toggle"),
            )
        }
    }
}
