package com.example.ui.homepage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.ShoppingCartCheckout
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ai.BotMatchedItem
import com.example.data.ai.OrderAiAssistant
import com.example.data.firestore.CartItem
import com.example.domain.delivery.DeliveryCalculator
import com.example.domain.model.PublicProductListing
import com.example.domain.util.KenyaFormatters
import kotlinx.coroutines.launch

private data class BotChatLine(
    val fromBot: Boolean,
    val text: String,
    val items: List<BotMatchedItem> = emptyList(),
    val county: String? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderBotSheet(
    listings: List<PublicProductListing>,
    defaultCounty: String,
    onAddItemsToCart: (List<Pair<PublicProductListing, Int>>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val assistant = remember { OrderAiAssistant() }

    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var messages by remember {
        mutableStateOf(
            listOf(
                BotChatLine(
                    fromBot = true,
                    text = "Hi! Tell me what you want to buy, quantity, and county (e.g. \"Order 3 bags of maize and 20 kg tomatoes to Nairobi\") and I'll build your order with live delivery fees.",
                )
            )
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text("AgriConnect Order Bot", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text("Smart instant ordering with live delivery quotes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp, max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                messages.forEach { line ->
                    Surface(
                        color = if (line.fromBot) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = line.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (line.fromBot) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            if (line.items.isNotEmpty()) {
                                val targetCounty = line.county ?: defaultCounty
                                val delivery = DeliveryCalculator.calculateCartDelivery(
                                    line.items.map { CartItem(it.listing, it.quantity) },
                                    targetCounty,
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        line.items.forEach { m ->
                                            Text(
                                                "• ${m.quantity} × ${m.listing.name} (${m.listing.unit}) — KSh ${KenyaFormatters.formatWholeKsh(m.listing.approvedPriceKsh * m.quantity)}",
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            )
                                        }
                                        Text(
                                            "Est. Delivery to $targetCounty: KSh ${KenyaFormatters.formatWholeKsh(delivery.totalBuyerDeliveryFeeKsh.toInt())} • Total: KSh ${KenyaFormatters.formatWholeKsh(delivery.grandTotalKsh.toInt())}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Button(
                                            onClick = { onAddItemsToCart(line.items.map { it.listing to it.quantity }) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("order_bot_checkout_button"),
                                        ) {
                                            Icon(Icons.Rounded.ShoppingCartCheckout, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.size(6.dp))
                                            Text("Proceed to Checkout")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (busy) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Checking live farm stock & delivery rates...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("e.g. 2 bags maize to Kiambu") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("order_bot_input"),
                )
                IconButton(
                    enabled = input.trim().isNotEmpty() && !busy,
                    onClick = {
                        val prompt = input.trim()
                        input = ""
                        messages = messages + BotChatLine(fromBot = false, text = prompt)
                        busy = true
                        scope.launch {
                            assistant.parseOrderRequest(prompt, listings).fold(
                                onSuccess = { reply ->
                                    messages = messages + BotChatLine(
                                        fromBot = true,
                                        text = reply.message,
                                        items = reply.matchedItems,
                                        county = reply.detectedCounty,
                                    )
                                },
                                onFailure = { err ->
                                    messages = messages + BotChatLine(
                                        fromBot = true,
                                        text = err.message ?: "I couldn't process that right now. Try mentioning the product name and quantity, or tap Order Now on any card.",
                                    )
                                },
                            )
                            busy = false
                        }
                    },
                    modifier = Modifier.testTag("order_bot_send_button"),
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = "Send order message", tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
