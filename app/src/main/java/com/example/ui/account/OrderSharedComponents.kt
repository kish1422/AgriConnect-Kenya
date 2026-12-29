package com.example.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firestore.ComplaintStatus
import com.example.data.firestore.OrderFulfillmentStatus
import com.example.data.firestore.OrderPaymentState
import com.example.ui.theme.BelowCostBg
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.DemoAmberBg
import com.example.ui.theme.DemoAmberBorder
import com.example.ui.theme.DemoAmberText
import com.example.ui.theme.FreshGreen
import com.example.ui.theme.FreshGreenContainer
import com.example.ui.theme.OnFreshGreenContainer

@Composable
fun OrderStatusBadge(status: OrderFulfillmentStatus) {
    val (bg, border, fg) = when (status) {
        OrderFulfillmentStatus.CANCELLED -> Triple(BelowCostBg, BelowCostRed, BelowCostRed)
        OrderFulfillmentStatus.DELIVERED -> Triple(FreshGreenContainer, FreshGreen, OnFreshGreenContainer)
        OrderFulfillmentStatus.ORDER_PLACED,
        OrderFulfillmentStatus.ORDER_RECEIVED -> Triple(DemoAmberBg, DemoAmberBorder, DemoAmberText)
        else -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, border),
    ) {
        Text(
            text = status.displayLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun OrderPaymentBadge(status: OrderPaymentState) {
    val (bg, fg) = when (status) {
        OrderPaymentState.PAID -> FreshGreenContainer to OnFreshGreenContainer
        OrderPaymentState.PARTIAL -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        OrderPaymentState.OVERPAID -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        OrderPaymentState.UNPAID -> DemoAmberBg to DemoAmberText
        OrderPaymentState.REFUNDED -> MaterialTheme.colorScheme.surfaceContainer to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = bg, shape = RoundedCornerShape(6.dp)) {
        Text(
            text = status.displayLabel.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun EtimsNoticeChip(text: String = "NOT AN eTIMS TAX INVOICE") {
    Surface(
        color = DemoAmberBg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, DemoAmberBorder),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = DemoAmberText,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun ComplaintStatusBadge(status: ComplaintStatus) {
    val (bg, fg) = when (status) {
        ComplaintStatus.OPEN -> BelowCostBg to BelowCostRed
        ComplaintStatus.IN_REVIEW -> DemoAmberBg to DemoAmberText
        ComplaintStatus.RESOLVED -> FreshGreenContainer to OnFreshGreenContainer
        ComplaintStatus.CLOSED -> MaterialTheme.colorScheme.surfaceContainer to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = bg, shape = RoundedCornerShape(6.dp)) {
        Text(
            text = status.displayLabel.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun OrderStatusTimeline(currentStatus: OrderFulfillmentStatus) {
    if (currentStatus == OrderFulfillmentStatus.CANCELLED) {
        Surface(
            color = BelowCostBg,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, BelowCostRed),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Cancel, contentDescription = null, tint = BelowCostRed, modifier = Modifier.size(18.dp))
                Text("Order Cancelled", style = MaterialTheme.typography.labelMedium, color = BelowCostRed)
            }
        }
        return
    }

    val pipeline = OrderFulfillmentStatus.activePipeline
    val activeIdx = pipeline.indexOf(currentStatus).coerceAtLeast(0)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        pipeline.forEachIndexed { idx, step ->
            val reached = idx <= activeIdx
            val isCurrent = idx == activeIdx
            Surface(
                color = if (isCurrent) MaterialTheme.colorScheme.primary
                else if (reached) FreshGreenContainer
                else MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = if (reached) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (isCurrent) MaterialTheme.colorScheme.onPrimary
                        else if (reached) FreshGreen
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = step.displayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCurrent) MaterialTheme.colorScheme.onPrimary
                        else if (reached) OnFreshGreenContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
