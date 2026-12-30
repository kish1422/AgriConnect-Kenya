package com.example.ui.account

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import android.graphics.BitmapFactory
import com.example.data.firestore.AllocationStatus
import com.example.data.firestore.FarmerOrderAllocationDoc
import com.example.data.firestore.FarmerProfileDoc
import com.example.data.firestore.PublicCatalogDoc
import com.example.data.pdf.FiscalPdfGenerator
import com.example.domain.model.ProduceCategory
import com.example.domain.model.ProduceGrade
import com.example.domain.util.ImageCompressor
import com.example.domain.util.KenyaFormatters
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.DemoAmberBg
import com.example.ui.theme.DemoAmberText
import com.example.ui.theme.FreshGreen
import com.example.ui.theme.FreshGreenContainer

@Composable
fun FarmerDirectListingCard(
    farmerProfile: FarmerProfileDoc,
    myListings: List<PublicCatalogDoc>,
    isBusy: Boolean,
    onPublish: (
        farmName: String,
        county: String,
        name: String,
        category: ProduceCategory,
        grade: ProduceGrade,
        unit: String,
        priceKsh: Int,
        quantity: Double,
        shortDescription: String,
        farmerCoversDelivery: Boolean,
        imageDataUrl: String?,
    ) -> Unit,
    onOpenGuides: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf(ProduceCategory.VEGETABLES) }
    var grade by rememberSaveable { mutableStateOf(ProduceGrade.A) }
    var unit by rememberSaveable { mutableStateOf("90 kg bag") }
    var priceText by rememberSaveable { mutableStateOf("") }
    var qtyText by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var farmerCoversDelivery by rememberSaveable { mutableStateOf(false) }
    var imageDataUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var photoError by remember { mutableStateOf<String?>(null) }
    var isProcessingPhoto by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessingPhoto = true
                val encoded = ImageCompressor.compressUriToJpegDataUrl(context, uri)
                isProcessingPhoto = false
                if (encoded != null) {
                    imageDataUrl = encoded
                    photoError = null
                } else {
                    photoError = "Could not process photo. Choose a smaller JPEG/PNG image."
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Quick link to Farming Guides & Active Agronomy Bot
        Surface(
            color = FreshGreenContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Lessons, Guides & Farming Bot", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Text("Post-harvest handling, pricing tips & live Q&A bot.", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(
                    onClick = onOpenGuides,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("farmer_open_guides_button"),
                ) {
                    Icon(Icons.Rounded.School, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Open")
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("List Produce Directly on Marketplace", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                Text("Farm shown publicly: ${farmerProfile.farmName} (${farmerProfile.county}). Your phone, email & ID stay strictly private.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                // MANDATORY Picture Upload
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("farmer_direct_photo_pick_btn"),
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(
                        when {
                            isProcessingPhoto -> "Optimizing Photo..."
                            imageDataUrl == null -> "Upload Product Photo (REQUIRED)"
                            else -> "Change Product Photo ✓"
                        }
                    )
                }
                val previewBytes = remember(imageDataUrl) { ImageCompressor.decodeJpegDataUrl(imageDataUrl) }
                if (previewBytes != null) {
                    val bmp = remember(previewBytes) { BitmapFactory.decodeByteArray(previewBytes, 0, previewBytes.size) }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Selected produce photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(10.dp)),
                        )
                    }
                }
                photoError?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = BelowCostRed)
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Product Name (e.g. Dry White Maize)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("farmer_direct_name_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ProduceCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.name.replace("_", " ").lowercase().replaceFirstChar(Char::uppercase)) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ProduceGrade.entries.forEach { g ->
                        FilterChip(
                            selected = grade == g,
                            onClick = { grade = g },
                            label = { Text("Grade ${g.label}") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Unit (kg, 90 kg bag)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("Available Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text("Selling Price per Unit (KSh)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("farmer_direct_price_input"),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Short Description / Quality Notes") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.LocalShipping, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("I cater for delivery", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    if (farmerCoversDelivery) "Buyers see FREE delivery from your farm."
                                    else "System charges buyers automated distance & weight delivery.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(
                            checked = farmerCoversDelivery,
                            onCheckedChange = { farmerCoversDelivery = it },
                            modifier = Modifier.testTag("farmer_covers_delivery_switch"),
                        )
                    }
                }

                Button(
                    enabled = !isBusy && imageDataUrl != null,
                    onClick = {
                        val price = priceText.toIntOrNull() ?: 0
                        val qty = qtyText.toDoubleOrNull() ?: 0.0
                        if (imageDataUrl == null) {
                            photoError = "Photo upload is mandatory before listing."
                            return@Button
                        }
                        onPublish(
                            farmerProfile.farmName,
                            farmerProfile.county,
                            name,
                            category,
                            grade,
                            unit,
                            price,
                            qty,
                            description,
                            farmerCoversDelivery,
                            imageDataUrl,
                        )
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("farmer_direct_publish_button"),
                ) {
                    Text(if (imageDataUrl == null) "Upload Photo First to Publish" else "Publish Product Live")
                }
            }
        }

        if (myListings.isNotEmpty()) {
            Text("My Live Marketplace Listings (${myListings.size})", style = MaterialTheme.typography.titleMedium)
            myListings.forEach { item ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${item.name} (Grade ${item.grade})", style = MaterialTheme.typography.titleSmall)
                            Text(item.verificationStatus.replace("_", " "), style = MaterialTheme.typography.labelSmall, color = if (item.verificationStatus == "VERIFIED") FreshGreen else DemoAmberText)
                        }
                        Text("KSh ${KenyaFormatters.formatWholeKsh(item.approvedPriceKsh.toInt())} / ${item.unit} • Qty: ${KenyaFormatters.formatQuantity(item.availableQuantity)}", style = MaterialTheme.typography.bodySmall)
                        Text(if (item.farmerCoversDelivery) "Delivery: Covered by you" else "Delivery: Paid by buyer", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun FarmerOrdersSection(
    allocations: List<FarmerOrderAllocationDoc>,
    isBusy: Boolean,
    onAccept: (FarmerOrderAllocationDoc) -> Unit,
    onRefuse: (FarmerOrderAllocationDoc, String) -> Unit,
) {
    val context = LocalContext.current
    var refusingTarget by remember { mutableStateOf<FarmerOrderAllocationDoc?>(null) }
    var refuseReason by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            color = DemoAmberBg,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Tax & Commission Notice: AgriConnect charges a 5% platform commission on every completed order. Each farmer is responsible for filing their own tax returns.",
                style = MaterialTheme.typography.bodySmall,
                color = DemoAmberText,
                modifier = Modifier.padding(12.dp),
            )
        }

        if (allocations.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "No buyer orders assigned to your farm yet. When a buyer orders your listed products, you'll see only your ordered items here instantly.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(18.dp),
                )
            }
        }

        allocations.forEach { alloc ->
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Order ${alloc.orderId}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        Text(alloc.parsedStatus.displayLabel, style = MaterialTheme.typography.labelSmall, color = when (alloc.parsedStatus) {
                            AllocationStatus.ACCEPTED, AllocationStatus.COMPLETED -> FreshGreen
                            AllocationStatus.REFUSED, AllocationStatus.BUYER_CANCELLED -> BelowCostRed
                            else -> DemoAmberText
                        })
                    }
                    alloc.items.forEach { item ->
                        Text(
                            "• ${KenyaFormatters.formatQuantity(item.quantity)} ${item.unit} × ${item.name} — KSh ${KenyaFormatters.formatWholeKsh(item.lineTotalKsh.toInt())}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    HorizontalDivider()
                    Text(
                        if (alloc.farmerCoversDelivery) "Delivery: YOU handle delivery to ${alloc.deliveryCounty} (~${alloc.distanceKm} km)"
                        else "Delivery: Buyer pays KSh ${KenyaFormatters.formatWholeKsh(alloc.deliveryFeeKsh.toInt())} (${alloc.deliveryCounty}, ~${alloc.distanceKm} km)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text("Gross: KSh ${KenyaFormatters.formatWholeKsh(alloc.grossAmountKsh.toInt())} • 5% Fee: -KSh ${KenyaFormatters.formatWholeKsh(alloc.commissionAmountKsh.toInt())} • Net Owed: KSh ${KenyaFormatters.formatWholeKsh(alloc.netFarmerPayoutKsh.toInt())}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
                    Text("Payout: ${alloc.payoutStatus}${alloc.payoutRef?.let { " (Ref: $it)" }.orEmpty()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    if (alloc.parsedStatus == AllocationStatus.PENDING_ACCEPTANCE) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                enabled = !isBusy,
                                onClick = { onAccept(alloc) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("farmer_accept_${alloc.id}"),
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Accept Order")
                            }
                            OutlinedButton(
                                enabled = !isBusy,
                                onClick = { refusingTarget = alloc; refuseReason = "" },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("farmer_refuse_${alloc.id}"),
                            ) {
                                Text("Refuse", color = BelowCostRed)
                            }
                        }
                    } else if (alloc.parsedStatus == AllocationStatus.ACCEPTED || alloc.parsedStatus == AllocationStatus.COMPLETED) {
                        OutlinedButton(
                            onClick = {
                                val file = FiscalPdfGenerator.generateFarmerSettlementInvoicePdf(context, alloc)
                                FiscalPdfGenerator.shareOrOpenPdf(context, file, "Settlement Invoice ${alloc.orderId}")
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Download Settlement Invoice PDF")
                        }
                    } else if (!alloc.refusalReason.isNullOrBlank()) {
                        Text("Refusal reason: ${alloc.refusalReason}", style = MaterialTheme.typography.bodySmall, color = BelowCostRed)
                    }
                }
            }
        }
    }

    refusingTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { refusingTarget = null },
            title = { Text("Refuse Order ${target.orderId}") },
            text = {
                OutlinedTextField(
                    value = refuseReason,
                    onValueChange = { refuseReason = it },
                    label = { Text("Reason (e.g. out of stock)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRefuse(target, refuseReason)
                        refusingTarget = null
                    },
                ) { Text("Confirm Refuse", color = BelowCostRed) }
            },
            dismissButton = {
                TextButton(onClick = { refusingTarget = null }) { Text("Cancel") }
            },
        )
    }
}
