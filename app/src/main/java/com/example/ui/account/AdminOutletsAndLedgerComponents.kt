package com.example.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firestore.AllocationStatus
import com.example.data.firestore.BuyerOrderDoc
import com.example.data.firestore.FarmerOrderAllocationDoc
import com.example.data.firestore.PickupOutletDoc
import com.example.domain.util.KenyaFormatters
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.DemoAmberBg
import com.example.ui.theme.DemoAmberText
import com.example.ui.theme.FreshGreen
import com.example.ui.theme.FreshGreenContainer
import com.example.ui.theme.OnFreshGreenContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AccountantLedgerMetrics(
    val moneyInKsh: Long,
    val moneyOutKsh: Long,
    val moneyLeftKsh: Long,
    val pendingPayoutsKsh: Long,
    val autoQueuedPayoutsKsh: Long,
    val grossProfitKsh: Long,
)

fun computeAccountantLedger(
    orders: List<BuyerOrderDoc>,
    allocations: List<FarmerOrderAllocationDoc>,
): AccountantLedgerMetrics {
    val moneyIn = orders.sumOf { it.paidAmountKsh.coerceAtLeast(0L) }
    val moneyOut = allocations.filter { it.isPaidOut }.sumOf { it.netFarmerPayoutKsh.coerceAtLeast(0L) }
    val activeUnpaid = allocations.filter {
        it.parsedStatus != AllocationStatus.REFUSED &&
            it.parsedStatus != AllocationStatus.BUYER_CANCELLED &&
            !it.isPaidOut
    }
    val pendingPayouts = activeUnpaid.sumOf { it.netFarmerPayoutKsh.coerceAtLeast(0L) }
    val autoQueuedPayouts = activeUnpaid.filter { it.isAutoPayoutQueued }.sumOf { it.netFarmerPayoutKsh.coerceAtLeast(0L) }
    val grossProfit = allocations
        .filter { it.parsedStatus != AllocationStatus.REFUSED && it.parsedStatus != AllocationStatus.BUYER_CANCELLED }
        .sumOf { it.commissionAmountKsh.coerceAtLeast(0L) }
    return AccountantLedgerMetrics(
        moneyInKsh = moneyIn,
        moneyOutKsh = moneyOut,
        moneyLeftKsh = moneyIn - moneyOut,
        pendingPayoutsKsh = pendingPayouts,
        autoQueuedPayoutsKsh = autoQueuedPayouts,
        grossProfitKsh = grossProfit,
    )
}

@Composable
fun AccountantFinancialLedgerCard(
    orders: List<BuyerOrderDoc>,
    allocations: List<FarmerOrderAllocationDoc>,
    modifier: Modifier = Modifier,
) {
    val metrics = remember(orders, allocations) { computeAccountantLedger(orders, allocations) }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, FreshGreen.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth().testTag("accountant_ledger_card"),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Accountant Financial Ledger (Live)",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                "Real-time cash flow across all buyer payments, farmer payouts, and 5% platform commission.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                LedgerMetricTile("Money In", "KSh ${KenyaFormatters.formatWholeKsh(metrics.moneyInKsh.toInt())}", FreshGreen, Modifier.weight(1f))
                LedgerMetricTile("Money Out", "KSh ${KenyaFormatters.formatWholeKsh(metrics.moneyOutKsh.toInt())}", BelowCostRed, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                LedgerMetricTile("Money Left in Account", "KSh ${KenyaFormatters.formatWholeKsh(metrics.moneyLeftKsh.toInt())}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                LedgerMetricTile("Gross Profit (5% Fee)", "KSh ${KenyaFormatters.formatWholeKsh(metrics.grossProfitKsh.toInt())}", FreshGreen, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                LedgerMetricTile("Pending Payouts", "KSh ${KenyaFormatters.formatWholeKsh(metrics.pendingPayoutsKsh.toInt())}", DemoAmberText, Modifier.weight(1f))
                LedgerMetricTile("Auto-Queued Payouts", "KSh ${KenyaFormatters.formatWholeKsh(metrics.autoQueuedPayoutsKsh.toInt())}", DemoAmberText, Modifier.weight(1f))
            }
            HonestNoticeBox(
                text = "Auto-redirected payouts are queued immediately when an order is marked Paid (minus 5% fee). Live M-Pesa B2C / Bank transfers execute server-side once Daraja B2C or Bank API keys are configured in Go-Live & API Keys.",
                isWarning = true,
            )
        }
    }
}

@Composable
private fun LedgerMetricTile(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = valueColor)
        }
    }
}

@Composable
fun AdminPickupOutletsCard(
    outlets: List<PickupOutletDoc>,
    isBusy: Boolean,
    onSaveOutlet: (existingId: String?, name: String, county: String, address: String, hours: String, phone: String?, active: Boolean) -> Unit,
    onDeleteOutlet: (outletId: String, name: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editingId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var county by remember { mutableStateOf("Nairobi") }
    var address by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf("Mon–Sat, 8:00 AM – 6:00 PM") }
    var phone by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<PickupOutletDoc?>(null) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth().testTag("admin_pickup_outlets_card"),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Designated Pickup Outlets & Shops (${outlets.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                "Add official AgriConnect pickup shops. Farmers choosing \"Pickup Only\" select one of these outlets for buyer collection.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Outlet / Shop Name *") },
                placeholder = { Text("e.g. AgriConnect Wakulima Depot") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_outlet_name_input"),
            )
            CountyDropdownField(selectedCounty = county, onCountySelected = { county = it })
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Street Address / Landmark *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_outlet_address_input"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = hours,
                    onValueChange = { hours = it },
                    label = { Text("Opening Hours") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Shop Phone") },
                    singleLine = true,
                    modifier = Modifier.weight(0.8f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    enabled = !isBusy && name.trim().length >= 2 && address.trim().length >= 3,
                    onClick = {
                        onSaveOutlet(editingId, name, county, address, hours, phone.takeIf { it.isNotBlank() }, true)
                        editingId = null
                        name = ""
                        address = ""
                        phone = ""
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("admin_save_outlet_button"),
                ) {
                    Text(if (editingId != null) "Update Outlet" else "Add Pickup Outlet")
                }
                if (editingId != null) {
                    OutlinedButton(
                        onClick = {
                            editingId = null
                            name = ""
                            address = ""
                            phone = ""
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Cancel")
                    }
                }
            }

            if (outlets.isNotEmpty()) {
                HorizontalDivider()
                outlets.forEach { outlet ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("${outlet.name} (${outlet.county})", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                Text(
                                    if (outlet.active) "ACTIVE" else "PAUSED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (outlet.active) FreshGreen else BelowCostRed,
                                )
                            }
                            Text(outlet.address, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "${outlet.hours}${outlet.phone?.let { " • $it" }.orEmpty()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        editingId = outlet.id
                                        name = outlet.name
                                        county = outlet.county
                                        address = outlet.address
                                        hours = outlet.hours
                                        phone = outlet.phone.orEmpty()
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Edit")
                                }
                                TextButton(
                                    onClick = { deleteTarget = outlet },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Delete", color = BelowCostRed)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete ${target.name}?") },
            text = { Text("Farmers will no longer be able to select this outlet for new Pickup Only listings.") },
            confirmButton = {
                TextButton(onClick = { onDeleteOutlet(target.id, target.name); deleteTarget = null }) {
                    Text("Delete", color = BelowCostRed)
                }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } },
        )
    }
}

@Composable
fun StyledFarmerPayoutDialog(
    target: FarmerOrderAllocationDoc,
    isBusy: Boolean,
    onConfirm: (payoutRef: String, payoutMethod: String, payoutNote: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var payoutRef by remember { mutableStateOf("") }
    var payoutMethod by remember { mutableStateOf("MPESA_B2C") }
    var payoutNote by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Farmer Payout") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("${target.farmName} • Order ${target.orderId}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Surface(
                    color = FreshGreenContainer,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, FreshGreen.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Gross Order Value", style = MaterialTheme.typography.bodySmall, color = OnFreshGreenContainer)
                            Text("KSh ${KenyaFormatters.formatWholeKsh(target.grossAmountKsh.toInt())}", style = MaterialTheme.typography.bodySmall, color = OnFreshGreenContainer)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Platform Commission (5%)", style = MaterialTheme.typography.bodySmall, color = OnFreshGreenContainer)
                            Text("-KSh ${KenyaFormatters.formatWholeKsh(target.commissionAmountKsh.toInt())}", style = MaterialTheme.typography.bodySmall, color = BelowCostRed)
                        }
                        HorizontalDivider(color = FreshGreen.copy(alpha = 0.3f))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Net Owed to Farmer", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = OnFreshGreenContainer)
                            Text("KSh ${KenyaFormatters.formatWholeKsh(target.netFarmerPayoutKsh.toInt())}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = FreshGreen)
                        }
                    }
                }
                Text("Payout Method", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("MPESA_B2C" to "M-Pesa B2C", "BANK_TRANSFER" to "Bank Transfer", "CHEQUE" to "Cheque").forEach { (key, label) ->
                        FilterChip(
                            selected = payoutMethod == key,
                            onClick = { payoutMethod = key },
                            label = { Text(label) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                OutlinedTextField(
                    value = payoutRef,
                    onValueChange = { payoutRef = it },
                    label = { Text("Transaction Reference Code *") },
                    placeholder = { Text("e.g. SJK9L2M4P1 or EFT-2026-01") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("payout_ref_input"),
                )
                OutlinedTextField(
                    value = payoutNote,
                    onValueChange = { payoutNote = it },
                    label = { Text("Optional Note / Audit Remark") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Note: This records the payout and notifies the audit log. Automatic B2C disbursements run server-side once Daraja B2C / Bank API credentials are configured.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy && payoutRef.trim().length >= 3,
                onClick = { onConfirm(payoutRef.trim(), payoutMethod, payoutNote.trim()) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_farmer_payout_button"),
            ) {
                Text("Confirm Paid")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
        },
    )
}

@Composable
fun AdminOrderDetailDialog(
    order: BuyerOrderDoc,
    allocations: List<FarmerOrderAllocationDoc>,
    onDismiss: () -> Unit,
) {
    val orderAllocs = allocations.filter { it.orderId == order.orderId }
    val fmt = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Order Details • ${order.orderId}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    color = FreshGreenContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("M-PESA PAYBILL ACCOUNT CODE", style = MaterialTheme.typography.labelSmall, color = OnFreshGreenContainer)
                        Text(
                            order.paymentAccountCode.ifBlank { order.orderId },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = FreshGreen,
                        )
                    }
                }
                Text("Buyer: ${order.buyerName}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                Text("Phone: ${order.deliveryPhoneE164} • County: ${order.deliveryCounty}", style = MaterialTheme.typography.bodySmall)
                Text("Delivery: ${order.parsedDeliveryMethod.displayLabel} — ${order.deliveryAddress}", style = MaterialTheme.typography.bodySmall)
                if (!order.deliveryNotes.isNullOrBlank()) {
                    Text("Notes: ${order.deliveryNotes}", style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider()
                Text(
                    "Payment: ${order.parsedPaymentStatus.displayLabel} • Plan: ${order.parsedPaymentPlan.displayLabel}\n" +
                        "Total: KSh ${KenyaFormatters.formatWholeKsh(order.totalKsh.toInt())} • Paid: KSh ${KenyaFormatters.formatWholeKsh(order.paidAmountKsh.toInt())} • Balance: KSh ${KenyaFormatters.formatWholeKsh(order.effectiveBalanceDueKsh.toInt())}" +
                        order.paymentReference?.takeIf { it.isNotBlank() }?.let { "\nLast Ref: $it" }.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                )
                order.chequeBankDetails?.takeIf { it.accountNumber.isNotBlank() }?.let { bank ->
                    Surface(color = DemoAmberBg, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Cheque Bank Details: ${bank.bankName} • ${bank.accountName} • A/C ${bank.accountNumber} (${bank.branch})",
                            style = MaterialTheme.typography.bodySmall,
                            color = DemoAmberText,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                }
                HorizontalDivider()
                Text("Items Ordered (${order.items.size})", style = MaterialTheme.typography.labelLarge)
                order.items.forEach { item ->
                    Text(
                        "• ${KenyaFormatters.formatQuantity(item.quantity)} ${item.unit} × ${item.name} (Grade ${item.grade}) — KSh ${KenyaFormatters.formatWholeKsh(item.lineTotalKsh.toInt())}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (orderAllocs.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Per-Farmer Allocations (${orderAllocs.size})", style = MaterialTheme.typography.labelLarge)
                    orderAllocs.forEach { a ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("${a.farmName} (${a.originCounty}) — ${a.parsedStatus.displayLabel}", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    "Gross: KSh ${KenyaFormatters.formatWholeKsh(a.grossAmountKsh.toInt())} • 5% Fee: KSh ${KenyaFormatters.formatWholeKsh(a.commissionAmountKsh.toInt())} • Net: KSh ${KenyaFormatters.formatWholeKsh(a.netFarmerPayoutKsh.toInt())}",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                                Text(
                                    "Payout: ${a.payoutStatus}${a.payoutMethod?.let { " via $it" }.orEmpty()}${a.payoutRef?.let { " • Ref: $it" }.orEmpty()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (a.isPaidOut) FreshGreen else DemoAmberText,
                                )
                            }
                        }
                    }
                }
                if (order.statusHistory.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Status History Timeline", style = MaterialTheme.typography.labelLarge)
                    order.statusHistory.forEach { h ->
                        val ts = if (h.changedAtMillis > 0L) fmt.format(Date(h.changedAtMillis)) else ""
                        Text("• ${h.status.replace("_", " ")} ($ts): ${h.note}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Close") }
        },
    )
}
