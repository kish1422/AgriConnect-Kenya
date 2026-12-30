package com.example.ui.homepage

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.model.PublicProductListing
import com.example.domain.util.KenyaFormatters
import com.example.ui.components.PopupNotificationCenter
import com.example.ui.theme.BelowCostBg
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.DemoAmberBg
import com.example.ui.theme.DemoAmberBorder
import com.example.ui.theme.DemoAmberText
import kotlin.math.floor

@Composable
fun ProductDetailScreen(
    listing: PublicProductListing,
    allListings: List<PublicProductListing>,
    isFavorite: Boolean,
    cartCount: Int,
    feedback: MarketplaceFeedback? = null,
    onDismissFeedback: () -> Unit = {},
    onToggleFavorite: (String) -> Unit,
    onAddToCart: (PublicProductListing, Int) -> Unit,
    onOrderNow: ((PublicProductListing, Int) -> Unit)? = null,
    onOpenRelated: (PublicProductListing) -> Unit,
    onOpenCart: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    var qtyText by remember(listing.id) { mutableStateOf("1") }
    val qty = qtyText.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val related = remember(listing.id, listing.category, allListings) {
        allListings.filter { it.category == listing.category && it.id != listing.id }.take(4)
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
                            modifier = Modifier.testTag("product_detail_back_button"),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = listing.name,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { onToggleFavorite(listing.id) },
                            modifier = Modifier.testTag("product_detail_favorite_button"),
                        ) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Toggle favourite",
                                tint = if (isFavorite) BelowCostRed else MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(
                            onClick = onOpenCart,
                            modifier = Modifier.testTag("product_detail_cart_button"),
                        ) {
                            BadgedBox(
                                badge = {
                                    if (cartCount > 0) {
                                        Badge { Text(cartCount.toString()) }
                                    }
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.ShoppingCart,
                                    contentDescription = stringResource(R.string.action_view_cart),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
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
                modifier = Modifier.widthIn(max = 720.dp),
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
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 10f)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                        ) {
                            val customPhotoBytes = remember(listing.imageDataUrl) {
                                com.example.domain.util.ImageCompressor.decodeJpegDataUrl(listing.imageDataUrl)
                            }
                            if (customPhotoBytes != null || listing.imageResId != null) {
                                val preview = if (LocalInspectionMode.current && listing.imageResId != null) painterResource(listing.imageResId) else null
                                AsyncImage(
                                    model = customPhotoBytes ?: listing.imageResId,
                                    contentDescription = listing.name,
                                    placeholder = preview,
                                    error = preview,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Box(
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surface),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = listing.category.icon(),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(36.dp),
                                        )
                                    }
                                }
                            }
                            Box(modifier = Modifier.align(Alignment.TopStart).padding(12.dp)) {
                                LiveBadge()
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.product_grade_format, listing.grade.label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(listing.category.labelResId),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            Text(
                                text = listing.name,
                                style = MaterialTheme.typography.headlineMedium,
                            )
                            Text(
                                text = listing.shortDescription,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                Column {
                                    Text(
                                        text = "KSh ${KenyaFormatters.formatWholeKsh(listing.approvedPriceKsh)}",
                                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = "per ${listing.unit}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Surface(
                                    color = if (listing.farmerCoversDelivery) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        text = if (listing.farmerCoversDelivery) "Farmer Covers Delivery" else "Buyer Pays Delivery",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }

                            if (!listing.farmName.isNullOrBlank() || listing.availableQuantity > 0.0) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Farm: ${listing.farmName ?: "AgriConnect Kenya Hub"}${listing.farmerCounty?.let { " • $it County" }.orEmpty()}",
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                        if (listing.availableQuantity > 0.0) {
                                            Text(
                                                text = "Available Stock: ${KenyaFormatters.formatQuantity(listing.availableQuantity)} ${listing.unit}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        Text(
                                            text = if (listing.farmerCoversDelivery) {
                                                "Delivery: Free — seller caters for transport."
                                            } else {
                                                "Delivery: Calculated automatically by distance & weight at checkout (from KSh 100 per ≤2.5 km / ≤90 kg with 5% bulk discounts)."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            run {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.product_bulk_friendly_note),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceContainer,
                                            shape = RoundedCornerShape(10.dp),
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(
                                                    onClick = { qtyText = (qty - 1).coerceAtLeast(1).toString() },
                                                    enabled = qty > 1,
                                                ) {
                                                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease quantity")
                                                }
                                                androidx.compose.material3.OutlinedTextField(
                                                    value = qtyText,
                                                    onValueChange = { raw ->
                                                        if (raw.all { it.isDigit() } && raw.length <= 7) qtyText = raw
                                                    },
                                                    singleLine = true,
                                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                                                    ),
                                                    modifier = Modifier
                                                        .width(76.dp)
                                                        .testTag("product_detail_qty_input"),
                                                )
                                                IconButton(
                                                    onClick = { qtyText = (qty + 1).toString() },
                                                ) {
                                                    Icon(Icons.Rounded.Add, contentDescription = "Increase quantity")
                                                }
                                            }
                                        }
                                        Button(
                                            onClick = { onAddToCart(listing, qty) },
                                            enabled = (qtyText.toIntOrNull() ?: 0) > 0,
                                            shape = MaterialTheme.shapes.small,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 52.dp)
                                                .testTag("product_detail_add_to_cart_button"),
                                        ) {
                                            Icon(Icons.Rounded.ShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("${stringResource(R.string.action_add_to_cart)} • KSh ${KenyaFormatters.formatWholeKsh(listing.approvedPriceKsh * qty)}")
                                        }
                                    }
                                    if (onOrderNow != null) {
                                        androidx.compose.material3.OutlinedButton(
                                            onClick = { onOrderNow(listing, qty) },
                                            enabled = (qtyText.toIntOrNull() ?: 0) > 0,
                                            shape = MaterialTheme.shapes.small,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 50.dp)
                                                .testTag("product_detail_order_now_button"),
                                        ) {
                                            Text("Order Now (Direct Checkout) • KSh ${KenyaFormatters.formatWholeKsh(listing.approvedPriceKsh * qty)}")
                                        }
                                    }
                                }
                            }

                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = stringResource(R.string.detail_privacy_note),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                    }
                }

                if (related.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.related_products_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    related.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            pair.forEach { rel ->
                                ProductListingCard(
                                    listing = rel,
                                    onClick = { onOpenRelated(rel) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
