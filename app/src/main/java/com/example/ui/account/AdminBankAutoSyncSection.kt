package com.example.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firestore.BankWebhookEventDoc
import com.example.data.firestore.BankWebhookStatus
import com.example.data.firestore.BuyerOrderDoc
import com.example.data.firestore.CompanyPaymentConfigDoc
import com.example.domain.util.KenyaFormatters
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.DemoAmberBg
import com.example.ui.theme.DemoAmberText
import com.example.ui.theme.FreshGreenContainer
import com.example.ui.theme.OnFreshGreenContainer

@Composable
fun AdminBankAutoSyncSection(
    config: CompanyPaymentConfigDoc,
    bankEvents: List<BankWebhookEventDoc>,
    orders: List<BuyerOrderDoc>,
    isBusy: Boolean,
    onMatchDepositToOrder: (BankWebhookEventDoc, BuyerOrderDoc) -> Unit,
    modifier: Modifier = Modifier,
) {
    var depositToMatch by remember { mutableStateOf<BankWebhookEventDoc?>(null) }
    var selectedOrder by remember { mutableStateOf<BuyerOrderDoc?>(null) }

    val unmatchedCount = bankEvents.count { it.parsedStatus == BankWebhookStatus.UNMATCHED }
    val matchedCount = bankEvents.count { it.parsedStatus == BankWebhookStatus.MATCHED }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("admin_bank_autosync_section"),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.AccountBalance, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Automatic Bank Account Sync (IPN Webhook)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (config.bankWebhookEnabled) {
                            "LIVE (${config.bankWebhookProvider}) — deposits of any amount update orders and issue receipts automatically."
                        } else {
                            "Awaiting bank webhook setup — deploy bankPaymentWebhook and set BANK_WEBHOOK_SECRET on server (KCB Buni, Equity Jenga, Co-op, Pesapal)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HonestNoticeBox(
                text = "Endpoint: POST /bankPaymentWebhook (HMAC-SHA256 verified). Any deposit, partial, full, or overpaid transfer quoting the order ID (e.g. AC-20261228-XXXX) auto-updates the order ledger and issues a 7-year receipt in real time.",
                isWarning = !config.bankWebhookEnabled,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Auto-Matched: $matchedCount", style = MaterialTheme.typography.labelMedium, color = OnFreshGreenContainer)
                Text("•", style = MaterialTheme.typography.labelMedium)
                Text(
                    "Unmatched: $unmatchedCount",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (unmatchedCount > 0) BelowCostRed else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (bankEvents.isEmpty()) {
                Text(
                    text = "No bank webhook events received yet. Once your bank IPN forwarder is connected (or when testing in sandbox), incoming transfers appear here instantly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                bankEvents.take(20).forEach { ev ->
                    val statusBg = when (ev.parsedStatus) {
                        BankWebhookStatus.MATCHED -> FreshGreenContainer
                        BankWebhookStatus.UNMATCHED -> DemoAmberBg
                        BankWebhookStatus.DUPLICATE_IGNORED -> MaterialTheme.colorScheme.surfaceContainer
                    }
                    val statusFg = when (ev.parsedStatus) {
                        BankWebhookStatus.MATCHED -> OnFreshGreenContainer
                        BankWebhookStatus.UNMATCHED -> DemoAmberText
                        BankWebhookStatus.DUPLICATE_IGNORED -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "KSh ${KenyaFormatters.formatWholeKsh(ev.amountKsh)} • ${ev.transactionRef}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Surface(color = statusBg, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = ev.parsedStatus.displayLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusFg,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        Text(
                            text = "${ev.bankName} • Ref: ${ev.accountReference.ifBlank { "None" }} ${if (ev.narration.isNotBlank()) "— ${ev.narration}" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!ev.matchedOrderId.isNullOrBlank()) {
                            Text(
                                text = "Linked to ${ev.matchedOrderId} • Receipt: ${ev.receiptNumber ?: "Pending"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else if (ev.parsedStatus == BankWebhookStatus.UNMATCHED) {
                            OutlinedButton(
                                onClick = {
                                    selectedOrder = orders.firstOrNull { it.effectiveBalanceDueKsh > 0L } ?: orders.firstOrNull()
                                    depositToMatch = ev
                                },
                                enabled = !isBusy && orders.isNotEmpty(),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("match_bank_deposit_${ev.id}"),
                            ) {
                                Text("Match Deposit to Order")
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }

    val evTarget = depositToMatch
    if (evTarget != null) {
        AlertDialog(
            onDismissRequest = { depositToMatch = null },
            title = { Text("Match Bank Deposit") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Assign KSh ${KenyaFormatters.formatWholeKsh(evTarget.amountKsh)} (Ref: ${evTarget.transactionRef}) to the correct buyer order. Any amount (deposit, partial, or full) updates the order balance immediately and issues an immutable receipt.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    orders.take(12).forEach { ord ->
                        FilterChip(
                            selected = selectedOrder?.orderId == ord.orderId,
                            onClick = { selectedOrder = ord },
                            label = {
                                Text("${ord.orderId} • Bal KSh ${KenyaFormatters.formatWholeKsh(ord.effectiveBalanceDueKsh)}")
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        selectedOrder?.let { onMatchDepositToOrder(evTarget, it) }
                        depositToMatch = null
                    },
                    enabled = !isBusy && selectedOrder != null,
                    modifier = Modifier.testTag("confirm_match_bank_deposit_button"),
                ) {
                    Text("Confirm Match")
                }
            },
            dismissButton = {
                TextButton(onClick = { depositToMatch = null }) { Text("Cancel") }
            },
        )
    }
}
