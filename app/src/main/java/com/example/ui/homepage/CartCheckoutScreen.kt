package com.example.ui.homepage

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firestore.CartItem
import com.example.data.firestore.ChequeBankDetailsDoc
import com.example.data.firestore.CompanyPaymentConfigDoc
import com.example.data.firestore.DeliveryMethod
import com.example.data.firestore.PaymentChannel
import com.example.data.firestore.PaymentPlan
import com.example.domain.delivery.DeliveryCalculator
import com.example.domain.payment.PaymentMath
import com.example.domain.util.KenyaFormatters
import com.example.ui.account.CountyDropdownField
import com.example.ui.account.HonestNoticeBox
import com.example.ui.components.PopupNotificationCenter
import com.example.ui.theme.BelowCostBg
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.FreshGreen
import com.example.ui.theme.FreshGreenContainer
import com.example.ui.theme.OnFreshGreenContainer
import kotlin.math.floor

@Composable
fun CartCheckoutScreen(
    cartItems: List<CartItem>,
    cartTotalKsh: Int,
    paymentConfig: CompanyPaymentConfigDoc = CompanyPaymentConfigDoc(),
    allowPayAfterDelivery: Boolean = false,
    defaultBuyerCounty: String = "Nairobi",
    defaultBankName: String = "",
    defaultBankAccountName: String = "",
    defaultBankAccountNumber: String = "",
    defaultBankBranch: String = "",
    isSignedIn: Boolean,
    defaultBuyerName: String,
    isPlacingOrder: Boolean,
    lastPlacedOrderId: String?,
    lastPlacedPaymentAccountCode: String? = null,
    feedback: MarketplaceFeedback?,
    onDismissFeedback: () -> Unit,
    onUpdateQuantity: (String, Int) -> Unit,
    onRemoveItem: (String) -> Unit,
    onPlaceOrder: (
        buyerName: String,
        address: String,
        county: String,
        phone: String,
        method: DeliveryMethod,
        notes: String,
        paymentPlan: PaymentPlan,
        paymentChannel: PaymentChannel,
        chequeBankDetails: ChequeBankDetailsDoc?,
    ) -> Unit,
    onOpenAccount: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    var buyerName by remember(defaultBuyerName) { mutableStateOf(defaultBuyerName) }
    var address by remember { mutableStateOf("") }
    var county by remember(defaultBuyerCounty) { mutableStateOf(defaultBuyerCounty.ifBlank { "Nairobi" }) }
    var phone by remember { mutableStateOf("") }
    var deliveryMethod by remember { mutableStateOf(DeliveryMethod.DELIVERY) }
    var notes by remember { mutableStateOf("") }
    var paymentPlan by remember { mutableStateOf(PaymentPlan.FULL) }
    var paymentChannel by remember { mutableStateOf(PaymentChannel.MPESA_PAYBILL) }
    var bankName by remember(defaultBankName) { mutableStateOf(defaultBankName) }
    var bankAcctName by remember(defaultBankAccountName) { mutableStateOf(defaultBankAccountName) }
    var bankAcctNum by remember(defaultBankAccountNumber) { mutableStateOf(defaultBankAccountNumber) }
    var bankBranch by remember(defaultBankBranch) { mutableStateOf(defaultBankBranch) }

    val lockedPickupItems = remember(cartItems) {
        cartItems.filter { it.listing.deliveryScope == "PICKUP_ONLY" }
    }
    val isPickupLocked = lockedPickupItems.isNotEmpty()
    val allowedCounties = remember(cartItems) {
        val restricted = cartItems.filter {
            it.listing.deliveryScope == "SPECIFIC_DESTINATIONS" && !it.listing.deliveryDestinations.isNullOrBlank()
        }
        if (restricted.isEmpty()) {
            KenyaFormatters.kenyanCounties
        } else {
            val matched = restricted.map { item ->
                val tokens = item.listing.deliveryDestinations.orEmpty()
                    .split(",", ";", "/")
                    .map { it.trim().lowercase() }
                    .filter { it.isNotBlank() }
                KenyaFormatters.kenyanCounties.filter { c ->
                    val cl = c.lowercase()
                    tokens.any { cl.contains(it) || it.contains(cl) }
                }.toSet()
            }.reduceOrNull { acc, s -> if (acc.intersect(s).isNotEmpty()) acc.intersect(s) else acc }
            if (!matched.isNullOrEmpty()) KenyaFormatters.kenyanCounties.filter { it in matched }
            else KenyaFormatters.kenyanCounties
        }
    }
    val isCountyRestricted = allowedCounties.size < KenyaFormatters.kenyanCounties.size

    androidx.compose.runtime.LaunchedEffect(isPickupLocked) {
        if (isPickupLocked) deliveryMethod = DeliveryMethod.PICKUP
    }
    androidx.compose.runtime.LaunchedEffect(allowedCounties) {
        if (county !in allowedCounties && allowedCounties.isNotEmpty()) {
            county = allowedCounties.first()
        }
    }

    val deliverySummary = remember(cartItems, county) {
        DeliveryCalculator.calculateCartDelivery(cartItems, county)
    }
    val grandTotalKsh = deliverySummary.itemsSubtotalKsh
    val depositDueKsh = remember(grandTotalKsh, paymentConfig.defaultDepositPercent) {
        if (grandTotalKsh > 0L) {
            PaymentMath.calculateDepositRequiredKsh(grandTotalKsh, paymentConfig.defaultDepositPercent.coerceIn(1.0, 99.0))
        } else 0L
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("cart_back_button"),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = stringResource(R.string.cart_title),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (feedback != null) {
                    androidx.compose.runtime.LaunchedEffect(feedback.message, feedback.isError) {
                        PopupNotificationCenter.show(
                            message = feedback.message,
                            isError = feedback.isError,
                            durationMillis = if (feedback.isError) 4500L else 3500L,
                        )
                        onDismissFeedback()
                    }
                }

                if (lastPlacedOrderId != null) {
                    Surface(
                        color = FreshGreenContainer,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, FreshGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("order_placed_confirmation_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = FreshGreen, modifier = Modifier.size(40.dp))
                            Text(
                                text = "Order Placed!",
                                style = MaterialTheme.typography.headlineSmall,
                                color = OnFreshGreenContainer,
                            )
                            Text(
                                text = "Order ID: $lastPlacedOrderId",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = OnFreshGreenContainer,
                            )
                            if (!lastPlacedPaymentAccountCode.isNullOrBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = MaterialTheme.shapes.small,
                                    border = BorderStroke(1.dp, FreshGreen),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            text = "M-PESA PAYBILL ACCOUNT NUMBER",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = lastPlacedPaymentAccountCode,
                                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                            color = FreshGreen,
                                            modifier = Modifier.testTag("placed_order_account_code"),
                                        )
                                        val pbText = paymentConfig.paybillNumber.ifBlank { "Pending Admin Setup" }
                                        Text(
                                            text = "Paybill: $pbText",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "Stock was reduced immediately. Status updates and notifications appear in real time inside your Buyer Account.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnFreshGreenContainer,
                            )
                            Button(
                                onClick = onOpenAccount,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("view_placed_order_button"),
                            ) {
                                Text("Track My Order")
                            }
                        }
                    }
                }

                if (cartItems.isEmpty() && lastPlacedOrderId == null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.ShoppingCart, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(36.dp))
                            Text(stringResource(R.string.cart_empty_title), style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(R.string.cart_empty_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                onClick = onBack,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(stringResource(R.string.action_explore_marketplace))
                            }
                        }
                    }
                } else if (cartItems.isNotEmpty()) {
                    // Cart Items
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            cartItems.forEachIndexed { idx, item ->
                                var itemQtyInput by remember(item.listing.id, item.quantity) {
                                    mutableStateOf(item.quantity.toString())
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${item.listing.name} (Grade ${item.listing.grade.label})",
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                        Text(
                                            text = "KSh ${KenyaFormatters.formatWholeKsh(item.listing.approvedPriceKsh)} / ${item.listing.unit}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = "Subtotal: KSh ${KenyaFormatters.formatWholeKsh(item.lineTotalKsh)}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { onUpdateQuantity(item.listing.id, item.quantity - 1) }) {
                                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease")
                                        }
                                        androidx.compose.material3.OutlinedTextField(
                                            value = itemQtyInput,
                                            onValueChange = { raw ->
                                                if (raw.all { it.isDigit() } && raw.length <= 7) {
                                                    itemQtyInput = raw
                                                    raw.toIntOrNull()?.takeIf { it > 0 }?.let { parsed ->
                                                        onUpdateQuantity(item.listing.id, parsed)
                                                    }
                                                }
                                            },
                                            singleLine = true,
                                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                                            ),
                                            modifier = Modifier.width(68.dp),
                                        )
                                        IconButton(
                                            onClick = { onUpdateQuantity(item.listing.id, item.quantity + 1) },
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = "Increase")
                                        }
                                        IconButton(onClick = { onRemoveItem(item.listing.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = BelowCostRed)
                                        }
                                    }
                                }
                                if (idx < cartItems.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            // Per-farmer delivery coverage (zero platform delivery fee)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Delivery Coverage (Zero Platform Delivery Fee)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                deliverySummary.groups.forEach { grp ->
                                    Text(
                                        text = "• ${grp.farmName} (${grp.originCounty}) — arranged per farm listing coverage.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Produce Subtotal", style = MaterialTheme.typography.bodyMedium)
                                Text("KSh ${KenyaFormatters.formatWholeKsh(deliverySummary.itemsSubtotalKsh.toInt())}", style = MaterialTheme.typography.bodyMedium)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Platform Delivery Fee", style = MaterialTheme.typography.bodyMedium)
                                Text("KSh 0", style = MaterialTheme.typography.bodyMedium, color = FreshGreen)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Grand Total", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                Text(
                                    "KSh ${KenyaFormatters.formatWholeKsh(grandTotalKsh.toInt())}",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    if (!isSignedIn) {
                        HonestNoticeBox(
                            text = "Sign in with a Buyer account to complete checkout. Farmers cannot place orders.",
                            isWarning = true,
                        )
                        Button(
                            onClick = onOpenAccount,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("checkout_sign_in_button"),
                        ) {
                            Text(stringResource(R.string.action_sign_in))
                        }
                    } else {
                        // Delivery details form
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = stringResource(R.string.checkout_delivery_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                OutlinedTextField(
                                    value = buyerName,
                                    onValueChange = { buyerName = it },
                                    label = { Text(stringResource(R.string.field_full_name)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = address,
                                    onValueChange = { address = it },
                                    label = { Text(stringResource(R.string.field_delivery_address)) },
                                    minLines = 2,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("checkout_address_input"),
                                )
                                if (isCountyRestricted) {
                                    HonestNoticeBox(
                                        text = "Delivery county is locked to the farmer's approved destinations: ${allowedCounties.joinToString(", ")}.",
                                        isWarning = true,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        allowedCounties.forEach { allowed ->
                                            FilterChip(
                                                selected = county == allowed,
                                                onClick = { county = allowed },
                                                label = { Text(allowed) },
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            )
                                        }
                                    }
                                } else {
                                    CountyDropdownField(
                                        selectedCounty = county,
                                        onCountySelected = { county = it },
                                    )
                                }
                                OutlinedTextField(
                                    value = phone,
                                    onValueChange = { phone = it },
                                    label = { Text(stringResource(R.string.farmer_phone_label)) },
                                    placeholder = { Text("0722 111 222") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("checkout_phone_input"),
                                )
                                Text(
                                    text = stringResource(R.string.field_delivery_method),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (isPickupLocked) {
                                    val outletsSummary = lockedPickupItems.mapNotNull { item ->
                                        item.listing.pickupOutletName?.let { outletName ->
                                            val addr = listOfNotNull(item.listing.pickupOutletCounty, item.listing.pickupOutletAddress)
                                                .filter { it.isNotBlank() }.joinToString(" • ")
                                            "${item.listing.name}: $outletName${if (addr.isNotBlank()) " ($addr)" else ""}"
                                        }
                                    }.distinct().joinToString("\n")
                                    HonestNoticeBox(
                                        text = "Locked to Outlet Pickup because a cart item is Pickup Only." +
                                            if (outletsSummary.isNotBlank()) "\n$outletsSummary" else "",
                                        isWarning = true,
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    DeliveryMethod.entries.forEach { method ->
                                        val enabled = !isPickupLocked || method == DeliveryMethod.PICKUP
                                        FilterChip(
                                            selected = deliveryMethod == method,
                                            enabled = enabled,
                                            onClick = { if (enabled) deliveryMethod = method },
                                            label = { Text(method.displayLabel) },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("delivery_method_${method.name.lowercase()}"),
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = notes,
                                    onValueChange = { notes = it },
                                    label = { Text(stringResource(R.string.field_delivery_notes)) },
                                    minLines = 2,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("checkout_notes_input"),
                                )
                            }
                        }

                        // Payment Option & Channel card
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Payment Option",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    PaymentPlan.entries.forEach { plan ->
                                        val enabled = plan != PaymentPlan.PAY_AFTER_DELIVERY || allowPayAfterDelivery
                                        val label = when (plan) {
                                            PaymentPlan.FULL -> "Full (KSh ${KenyaFormatters.formatWholeKsh(cartTotalKsh)})"
                                            PaymentPlan.DEPOSIT -> "Deposit ${KenyaFormatters.formatQuantity(paymentConfig.defaultDepositPercent)}% (KSh ${KenyaFormatters.formatWholeKsh(depositDueKsh.toInt())})"
                                            PaymentPlan.PAY_AFTER_DELIVERY -> "Pay After Delivery"
                                        }
                                        FilterChip(
                                            selected = paymentPlan == plan,
                                            enabled = enabled,
                                            onClick = { if (enabled) paymentPlan = plan },
                                            label = { Text(label) },
                                            modifier = Modifier.heightIn(min = 48.dp).testTag("payment_plan_${plan.name.lowercase()}"),
                                        )
                                    }
                                }
                                if (!allowPayAfterDelivery) {
                                    Text(
                                        text = "Pay After Delivery requires admin qualification on your Buyer profile.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                Text(
                                    text = "Payment Channel (to AgriConnect company account only)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    PaymentChannel.entries.forEach { ch ->
                                        FilterChip(
                                            selected = paymentChannel == ch,
                                            onClick = { paymentChannel = ch },
                                            label = { Text(ch.displayLabel) },
                                            modifier = Modifier.heightIn(min = 48.dp).testTag("payment_channel_${ch.name.lowercase()}"),
                                        )
                                    }
                                }

                                val channelInstructions = if (paymentChannel == PaymentChannel.MPESA_PAYBILL) {
                                    if (paymentConfig.paybillNumber.isBlank()) {
                                        "M-Pesa Paybill number is pending admin setup. After placing your order, you will receive a unique 7-character Account Number tied to your order."
                                    } else {
                                        val accLabel = paymentConfig.paybillAccountName.ifBlank { "AgriConnect Kenya" }
                                        "M-Pesa Paybill: ${paymentConfig.paybillNumber} ($accLabel) • Account No: a unique 7-character code generated when you place this order. You can also forward your M-Pesa confirmation SMS inside Buyer Portal."
                                    }
                                } else {
                                    if (paymentConfig.bankAccountNumber.isBlank()) {
                                        "Company bank details are pending admin setup. Check Buyer Portal after placing your order."
                                    } else {
                                        "Bank / Company Cheque: ${paymentConfig.bankName} • Acc: ${paymentConfig.bankAccountNumber} (${paymentConfig.bankAccountName}, ${paymentConfig.bankBranch}) • Ref: your Order ID."
                                    }
                                }
                                Text(
                                    text = channelInstructions,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                if (paymentChannel == PaymentChannel.BANK_TRANSFER) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Text(
                                        text = "Company Cheque / Issuing Bank Account Details (Optional)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    OutlinedTextField(
                                        value = bankName,
                                        onValueChange = { bankName = it },
                                        label = { Text("Your Bank Name (e.g. KCB, Equity)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    OutlinedTextField(
                                        value = bankAcctName,
                                        onValueChange = { bankAcctName = it },
                                        label = { Text("Account Name") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    OutlinedTextField(
                                        value = bankAcctNum,
                                        onValueChange = { bankAcctNum = it },
                                        label = { Text("Account Number") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    OutlinedTextField(
                                        value = bankBranch,
                                        onValueChange = { bankBranch = it },
                                        label = { Text("Branch") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }

                        HonestNoticeBox(
                            text = if (paymentConfig.darajaSandboxMode) {
                                "Daraja STK Push is in SANDBOX mode. Orders stay Unpaid until confirmed by server callback or admin. Invoices carry \"NOT AN eTIMS TAX INVOICE\" until KRA eTIMS is active."
                            } else {
                                stringResource(R.string.checkout_payment_honesty_note)
                            },
                            isWarning = true,
                        )

                        Button(
                            onClick = {
                                val cheque = if (paymentChannel == PaymentChannel.BANK_TRANSFER && bankAcctNum.isNotBlank()) {
                                    ChequeBankDetailsDoc(
                                        bankName = bankName,
                                        accountName = bankAcctName,
                                        accountNumber = bankAcctNum,
                                        branch = bankBranch,
                                    )
                                } else null
                                onPlaceOrder(buyerName, address, county, phone, deliveryMethod, notes, paymentPlan, paymentChannel, cheque)
                            },
                            enabled = !isPlacingOrder,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                                .testTag("place_order_button"),
                        ) {
                            if (isPlacingOrder) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else {
                                Text(
                                    "${stringResource(R.string.action_place_order)} • KSh ${KenyaFormatters.formatWholeKsh(grandTotalKsh.toInt())}",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
