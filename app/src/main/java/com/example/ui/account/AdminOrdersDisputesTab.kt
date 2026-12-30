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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firestore.AdminBatchDoc
import com.example.data.firestore.BuyerComplaintDoc
import com.example.data.firestore.BuyerOrderDoc
import com.example.data.firestore.ComplaintStatus
import com.example.data.firestore.OrderFulfillmentStatus
import com.example.data.firestore.OrderPaymentState
import com.example.domain.inventory.StockDemandCalculator
import com.example.domain.util.KenyaFormatters
import com.example.ui.theme.BelowCostBg
import com.example.ui.theme.BelowCostRed

@Composable
fun AdminOrdersContent(
    orders: List<BuyerOrderDoc>,
    batches: List<AdminBatchDoc> = emptyList(),
    allocations: List<com.example.data.firestore.FarmerOrderAllocationDoc> = emptyList(),
    isBusy: Boolean,
    onUpdateOrder: (
        order: BuyerOrderDoc,
        newStatus: OrderFulfillmentStatus,
        note: String,
        markPaid: Boolean,
        paymentRef: String?,
        restoreStock: Boolean,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    var filter by remember { mutableStateOf<OrderFulfillmentStatus?>(null) }
    var editingOrder by remember { mutableStateOf<BuyerOrderDoc?>(null) }
    var detailOrder by remember { mutableStateOf<BuyerOrderDoc?>(null) }
    var selectedStatus by remember { mutableStateOf(OrderFulfillmentStatus.ORDER_RECEIVED) }
    var statusNote by remember { mutableStateOf("") }
    var markPaid by remember { mutableStateOf(false) }
    var paymentRef by remember { mutableStateOf("") }
    var restoreStock by remember { mutableStateOf(true) }

    val filtered = remember(orders, filter) {
        if (filter == null) orders else orders.filter { it.parsedStatus == filter }
    }
    val demandSummary = remember(batches, orders) {
        StockDemandCalculator.calculate(batches, orders)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = filter == null,
                onClick = { filter = null },
                label = { Text("All (${orders.size})") },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            OrderFulfillmentStatus.entries.forEach { st ->
                FilterChip(
                    selected = filter == st,
                    onClick = { filter = st },
                    label = { Text(st.displayLabel) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }

        if (filtered.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.admin_empty_orders),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
        } else {
            filtered.forEach { order ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_order_card_${order.orderId}"),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(order.orderId, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                if (order.paymentAccountCode.isNotBlank()) {
                                    Text(
                                        "Paybill A/C: ${order.paymentAccountCode}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = com.example.ui.theme.FreshGreen,
                                    )
                                }
                                Text(
                                    "${order.buyerName} • ${order.deliveryPhoneE164} • ${order.deliveryCounty}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OrderStatusBadge(order.parsedStatus)
                        }

                        order.items.forEach { item ->
                            Text(
                                text = "• ${KenyaFormatters.formatQuantity(item.quantity)} ${item.unit} ${item.name} (Grade ${item.grade}) — KSh ${KenyaFormatters.formatWholeKsh(item.lineTotalKsh.toInt())}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }

                        val orderDeficits = remember(order, demandSummary) {
                            if (order.parsedStatus == OrderFulfillmentStatus.CANCELLED || order.parsedStatus == OrderFulfillmentStatus.DELIVERED) {
                                emptyList()
                            } else {
                                StockDemandCalculator.deficitsForOrder(order, demandSummary)
                            }
                        }
                        if (orderDeficits.isNotEmpty()) {
                            Surface(
                                color = BelowCostBg,
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, BelowCostRed.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "STOCK DEFICIT: " + orderDeficits.joinToString(" | ") {
                                        "${it.productType} needs +${KenyaFormatters.formatQuantity(it.absNetQuantity)} ${it.unit} more (Real Stock ${KenyaFormatters.formatQuantity(it.remainingStockQuantity)} vs Demand ${KenyaFormatters.formatQuantity(it.openOrderDemandQuantity)})"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BelowCostRed,
                                    modifier = Modifier.padding(8.dp),
                                )
                            }
                        }

                        Text(
                            text = "${order.parsedDeliveryMethod.displayLabel}: ${order.deliveryAddress}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!order.deliveryNotes.isNullOrBlank()) {
                            Text("Notes: ${order.deliveryNotes}", style = MaterialTheme.typography.bodySmall)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Total: KSh ${KenyaFormatters.formatWholeKsh(order.totalKsh.toInt())}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            OrderPaymentBadge(order.parsedPaymentStatus)
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        androidx.compose.material3.OutlinedButton(
                            onClick = { detailOrder = order },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("admin_view_order_detail_${order.orderId}"),
                        ) {
                            Text("View Full Details")
                        }

                        Button(
                            onClick = {
                                selectedStatus = order.parsedStatus
                                statusNote = ""
                                markPaid = false
                                paymentRef = order.paymentReference.orEmpty()
                                restoreStock = !order.stockRestored
                                editingOrder = order
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("admin_update_order_${order.orderId}"),
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Update Status / Confirm Payment")
                        }
                    }
                }
            }
        }
    }

    detailOrder?.let { targetDetail ->
        AdminOrderDetailDialog(
            order = targetDetail,
            allocations = allocations,
            onDismiss = { detailOrder = null },
        )
    }

    val target = editingOrder
    if (target != null) {
        AlertDialog(
            onDismissRequest = { editingOrder = null },
            title = { Text("Manage ${target.orderId}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Order Status", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OrderFulfillmentStatus.entries.forEach { st ->
                            FilterChip(
                                selected = selectedStatus == st,
                                onClick = { selectedStatus = st },
                                label = { Text(st.displayLabel) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = statusNote,
                        onValueChange = { statusNote = it },
                        label = { Text("Status Update Note (sent to buyer)") },
                        singleLine = false,
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_order_note_input"),
                    )
                    if (selectedStatus == OrderFulfillmentStatus.CANCELLED && !target.stockRestored) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = restoreStock, onCheckedChange = { restoreStock = it })
                            Text("Restore ordered quantities back to live stock", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (target.parsedPaymentStatus != OrderPaymentState.PAID) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = markPaid, onCheckedChange = { markPaid = it })
                            Text("Confirm payment received (manual verification)", style = MaterialTheme.typography.bodySmall)
                        }
                        if (markPaid) {
                            OutlinedTextField(
                                value = paymentRef,
                                onValueChange = { paymentRef = it },
                                label = { Text("M-Pesa / Bank Payment Reference") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateOrder(target, selectedStatus, statusNote, markPaid, paymentRef, restoreStock)
                        editingOrder = null
                    },
                    enabled = !isBusy && (!markPaid || paymentRef.trim().length >= 2),
                    modifier = Modifier.testTag("admin_confirm_order_update_button"),
                ) {
                    Text("Save & Notify Buyer")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingOrder = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
fun AdminDisputesContent(
    complaints: List<BuyerComplaintDoc>,
    isBusy: Boolean,
    onResolveComplaint: (BuyerComplaintDoc, ComplaintStatus, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editingComplaint by remember { mutableStateOf<BuyerComplaintDoc?>(null) }
    var selectedStatus by remember { mutableStateOf(ComplaintStatus.IN_REVIEW) }
    var resolutionNote by remember { mutableStateOf("") }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (complaints.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.admin_empty_disputes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
        } else {
            complaints.forEach { c ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_dispute_card_${c.id}"),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${c.orderId} • ${c.parsedCategory.displayLabel}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                Text("Buyer: ${c.buyerName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            ComplaintStatusBadge(c.parsedStatus)
                        }
                        Text(c.description, style = MaterialTheme.typography.bodySmall)
                        if (!c.adminResolutionNote.isNullOrBlank()) {
                            Text(
                                text = "Resolution: ${c.adminResolutionNote}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Button(
                            onClick = {
                                selectedStatus = c.parsedStatus
                                resolutionNote = c.adminResolutionNote.orEmpty()
                                editingComplaint = c
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("admin_handle_dispute_${c.id}"),
                        ) {
                            Icon(Icons.Rounded.Gavel, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Handle Dispute")
                        }
                    }
                }
            }
        }
    }

    val target = editingComplaint
    if (target != null) {
        AlertDialog(
            onDismissRequest = { editingComplaint = null },
            title = { Text("Resolve Dispute • ${target.orderId}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ComplaintStatus.entries.forEach { st ->
                            FilterChip(
                                selected = selectedStatus == st,
                                onClick = { selectedStatus = st },
                                label = { Text(st.displayLabel) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = resolutionNote,
                        onValueChange = { resolutionNote = it },
                        label = { Text("Resolution note (sent to buyer)") },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_dispute_note_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onResolveComplaint(target, selectedStatus, resolutionNote)
                        editingComplaint = null
                    },
                    enabled = resolutionNote.trim().length >= 5 && !isBusy,
                    modifier = Modifier.testTag("admin_confirm_dispute_button"),
                ) {
                    Text("Save & Notify Buyer")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingComplaint = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}
