package com.example.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.inventory.StockBalanceStatus
import com.example.domain.inventory.StockDemandSummary
import com.example.domain.util.KenyaFormatters
import com.example.ui.theme.BelowCostBg
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.FreshGreenContainer
import com.example.ui.theme.OnFreshGreenContainer

/**
 * Strictly internal admin/staff card showing real stock vs open buyer order demand,
 * highlighting SURPLUS or DEFICIT (hidden completely from customers).
 */
@Composable
fun AdminStockDemandCard(
    summary: StockDemandSummary,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = 1.dp,
            color = if (summary.deficitCount > 0) BelowCostRed.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("admin_stock_demand_card"),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (summary.deficitCount > 0) Icons.Rounded.Warning else Icons.Rounded.Inventory2,
                    contentDescription = null,
                    tint = if (summary.deficitCount > 0) BelowCostRed else MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Internal Stock vs Order Demand", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Internal operations view. All orders are accepted — source extra stock for any deficit below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DemandMiniPill(
                    label = "Deficits",
                    value = summary.deficitCount.toString(),
                    isAlert = summary.deficitCount > 0,
                    modifier = Modifier.weight(1f),
                )
                DemandMiniPill(
                    label = "Balanced",
                    value = summary.balancedCount.toString(),
                    isAlert = false,
                    modifier = Modifier.weight(1f),
                )
                DemandMiniPill(
                    label = "Surplus",
                    value = summary.surplusCount.toString(),
                    isAlert = false,
                    modifier = Modifier.weight(1f),
                )
            }

            if (summary.positions.isEmpty()) {
                Text(
                    text = "No stock batches or buyer orders yet. Once farmers deliver or buyers order, surplus and deficit appear here automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                summary.positions.forEachIndexed { idx, pos ->
                    val isDeficit = pos.status == StockBalanceStatus.DEFICIT
                    val isSurplus = pos.status == StockBalanceStatus.SURPLUS
                    val badgeBg = when (pos.status) {
                        StockBalanceStatus.DEFICIT -> BelowCostBg
                        StockBalanceStatus.SURPLUS -> FreshGreenContainer
                        StockBalanceStatus.BALANCED -> MaterialTheme.colorScheme.surfaceContainer
                    }
                    val badgeFg = when (pos.status) {
                        StockBalanceStatus.DEFICIT -> BelowCostRed
                        StockBalanceStatus.SURPLUS -> OnFreshGreenContainer
                        StockBalanceStatus.BALANCED -> MaterialTheme.colorScheme.onSurface
                    }
                    val statusText = when (pos.status) {
                        StockBalanceStatus.DEFICIT -> "DEFICIT: -${KenyaFormatters.formatQuantity(pos.absNetQuantity)} ${pos.unit}"
                        StockBalanceStatus.SURPLUS -> "SURPLUS: +${KenyaFormatters.formatQuantity(pos.absNetQuantity)} ${pos.unit}"
                        StockBalanceStatus.BALANCED -> "BALANCED: 0 ${pos.unit}"
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${pos.productType} (Grade ${pos.grade.label})",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = "Real Stock: ${KenyaFormatters.formatQuantity(pos.remainingStockQuantity)} ${pos.unit}  •  Open Demand: ${KenyaFormatters.formatQuantity(pos.openOrderDemandQuantity)} ${pos.unit} (${pos.openOrderCount} orders)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (pos.deliveredQuantity > 0.0) {
                                Text(
                                    text = "Delivered so far: ${KenyaFormatters.formatQuantity(pos.deliveredQuantity)} ${pos.unit} (from ${KenyaFormatters.formatQuantity(pos.batchSellableQuantity)} ${pos.unit} batch)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Surface(color = badgeBg, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = badgeFg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }
                    if (isDeficit) {
                        Text(
                            text = "Action needed: source ${KenyaFormatters.formatQuantity(pos.absNetQuantity)} ${pos.unit} from farmers to fulfill open orders.",
                            style = MaterialTheme.typography.labelSmall,
                            color = BelowCostRed,
                        )
                    } else if (isSurplus && pos.openOrderDemandQuantity > 0.0) {
                        Text(
                            text = "Current stock covers all open orders with spare inventory remaining.",
                            style = MaterialTheme.typography.labelSmall,
                            color = OnFreshGreenContainer,
                        )
                    }
                    if (idx < summary.positions.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun DemandMiniPill(
    label: String,
    value: String,
    isAlert: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = if (isAlert) BelowCostBg else MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (isAlert) BelowCostRed.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = if (isAlert) BelowCostRed else MaterialTheme.colorScheme.primary,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
