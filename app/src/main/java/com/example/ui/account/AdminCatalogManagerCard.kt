package com.example.ui.account

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.firestore.AdminBatchDoc
import com.example.data.firestore.PublicCatalogDoc
import com.example.domain.model.BatchContribution
import com.example.domain.model.BatchExpenses
import com.example.domain.model.ProduceCategory
import com.example.domain.model.ProduceGrade
import com.example.domain.pricing.PricingEngine
import com.example.domain.util.ImageCompressor
import com.example.domain.util.KenyaFormatters
import com.example.ui.theme.BelowCostBg
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.DemoAmberBg
import com.example.ui.theme.DemoAmberText
import com.example.ui.theme.FreshGreen
import com.example.ui.theme.FreshGreenContainer
import com.example.ui.theme.OnFreshGreenContainer
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode

@Composable
fun AdminCatalogManagerCard(
    products: List<PublicCatalogDoc>,
    savedBatches: List<AdminBatchDoc>,
    defaultTargetMarginPercent: Double,
    isSuperAdmin: Boolean,
    isBusy: Boolean,
    onSaveProduct: (
        existingListingId: String?,
        name: String,
        category: ProduceCategory,
        grade: ProduceGrade,
        unit: String,
        stockQuantity: Double,
        buyingUnitCostKsh: Double,
        expenses: BatchExpenses,
        spoilagePercent: Double,
        targetMarginPercent: Double,
        finalSellingPriceKsh: Int,
        shortDescription: String,
        active: Boolean,
        imageDataUrl: String?,
        onSuccess: () -> Unit,
    ) -> Unit,
    onDeleteProduct: (listingId: String, name: String) -> Unit,
    onSetProductVerificationStatus: (listingId: String, name: String, newStatus: String, active: Boolean) -> Unit = { _, _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    val batchById = remember(savedBatches) { savedBatches.associateBy { it.id } }

    var editingProduct by remember { mutableStateOf<PublicCatalogDoc?>(null) }
    var showEditorDialog by remember { mutableStateOf(false) }
    var productToDelete by remember { mutableStateOf<PublicCatalogDoc?>(null) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Inventory2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column {
                        Text(
                            text = "Product List Manager (${products.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Add, edit, price with expenses, or remove listed products.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Button(
                onClick = {
                    editingProduct = null
                    showEditorDialog = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("admin_add_product_button"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Product")
            }

            if (products.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No products are currently listed. Tap \"Add Product\" to create a verified listing with expenses and pricing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    products.forEach { product ->
                        val costSheet = batchById[product.id]
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_catalog_row_${product.id}"),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val thumbBytes = remember(product.imageDataUrl) {
                                        ImageCompressor.decodeJpegDataUrl(product.imageDataUrl)
                                    }
                                    if (thumbBytes != null) {
                                        AsyncImage(
                                            model = thumbBytes,
                                            contentDescription = product.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(RoundedCornerShape(8.dp)),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = product.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        )
                                        Text(
                                            text = "${categoryLabel(product.category)} • Grade ${product.grade} • ${KenyaFormatters.formatQuantity(product.availableQuantity)} ${product.unit}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Surface(
                                        color = if (product.active) FreshGreenContainer else DemoAmberBg,
                                        shape = RoundedCornerShape(6.dp),
                                    ) {
                                        Text(
                                            text = if (product.active) "LIVE" else "PAUSED",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (product.active) OnFreshGreenContainer else DemoAmberText,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "KSh ${KenyaFormatters.formatWholeKsh(product.approvedPriceKsh)} / ${product.unit}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        if (costSheet != null) {
                                            val profitColor = if (costSheet.estimatedProfitKsh < 0.0) BelowCostRed else FreshGreen
                                            Text(
                                                text = "Cost KSh ${KenyaFormatters.formatQuantity(costSheet.landedCostPerUnitKsh)} • Est. profit KSh ${KenyaFormatters.formatWholeKsh(costSheet.estimatedProfitKsh.toLong())}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = profitColor,
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        IconButton(
                                            onClick = {
                                                editingProduct = product
                                                showEditorDialog = true
                                            },
                                            enabled = !isBusy,
                                            modifier = Modifier.testTag("admin_edit_product_${product.id}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = "Edit ${product.name}",
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        IconButton(
                                            onClick = { productToDelete = product },
                                            enabled = !isBusy,
                                            modifier = Modifier.testTag("admin_delete_product_${product.id}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Delete,
                                                contentDescription = "Delete ${product.name}",
                                                tint = BelowCostRed,
                                            )
                                        }
                                    }
                                }
                                AdminProductModerationRow(
                                    product = product,
                                    isBusy = isBusy,
                                    onSetStatus = onSetProductVerificationStatus,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditorDialog) {
        val current = editingProduct
        val existingSheet = current?.let { batchById[it.id] }
        ProductExpensesEditorDialog(
            existingProduct = current,
            existingCostSheet = existingSheet,
            defaultTargetMarginPercent = defaultTargetMarginPercent,
            isBusy = isBusy,
            onDismiss = { showEditorDialog = false },
            onSave = { name, category, grade, unit, stockQty, buyingCost, expenses, spoilage, margin, finalPrice, desc, active, imageDataUrl ->
                onSaveProduct(
                    current?.id,
                    name,
                    category,
                    grade,
                    unit,
                    stockQty,
                    buyingCost,
                    expenses,
                    spoilage,
                    margin,
                    finalPrice,
                    desc,
                    active,
                    imageDataUrl,
                ) {
                    showEditorDialog = false
                }
            },
        )
    }

    val deleteTarget = productToDelete
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { productToDelete = null },
            title = { Text("Delete Product?") },
            text = {
                Text("Remove \"${deleteTarget.name}\" from the marketplace list and delete its pricing sheet? Existing orders remain unchanged.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteProduct(deleteTarget.id, deleteTarget.name)
                        productToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BelowCostRed),
                    modifier = Modifier.testTag("admin_confirm_delete_product_button"),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { productToDelete = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ProductExpensesEditorDialog(
    existingProduct: PublicCatalogDoc?,
    existingCostSheet: AdminBatchDoc?,
    defaultTargetMarginPercent: Double,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        category: ProduceCategory,
        grade: ProduceGrade,
        unit: String,
        stockQuantity: Double,
        buyingUnitCostKsh: Double,
        expenses: BatchExpenses,
        spoilagePercent: Double,
        targetMarginPercent: Double,
        finalSellingPriceKsh: Int,
        shortDescription: String,
        active: Boolean,
        imageDataUrl: String?,
    ) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val editorKey = existingProduct?.id ?: "__new_product__"

    val initialCat = remember(editorKey) {
        ProduceCategory.entries.firstOrNull { it.name == existingProduct?.category } ?: ProduceCategory.VEGETABLES
    }
    val initialGrade = remember(editorKey) {
        ProduceGrade.entries.firstOrNull { it.name == existingProduct?.grade } ?: ProduceGrade.A
    }
    val initialUnitBuyCost = remember(editorKey, existingCostSheet?.id) {
        existingCostSheet?.contributions?.firstOrNull()?.unitPriceKsh?.takeIf { it > 0.0 }
            ?.let { formatPlain(it) } ?: ""
    }

    var name by rememberSaveable(editorKey) { mutableStateOf(existingProduct?.name.orEmpty()) }
    var categoryName by rememberSaveable(editorKey) { mutableStateOf(initialCat.name) }
    var gradeName by rememberSaveable(editorKey) { mutableStateOf(initialGrade.name) }
    val category = ProduceCategory.entries.firstOrNull { it.name == categoryName } ?: ProduceCategory.VEGETABLES
    val grade = ProduceGrade.entries.firstOrNull { it.name == gradeName } ?: ProduceGrade.A
    var unit by rememberSaveable(editorKey) { mutableStateOf(existingProduct?.unit ?: "kg") }
    var stockQty by rememberSaveable(editorKey) {
        mutableStateOf(
            existingProduct?.availableQuantity?.takeIf { it > 0.0 }?.let { formatPlain(it) } ?: "100"
        )
    }
    var description by rememberSaveable(editorKey) { mutableStateOf(existingProduct?.shortDescription.orEmpty()) }
    var active by rememberSaveable(editorKey) { mutableStateOf(existingProduct?.active ?: true) }
    var imageDataUrl by rememberSaveable(editorKey) {
        mutableStateOf(ImageCompressor.sanitizeJpegDataUrl(existingProduct?.imageDataUrl))
    }
    var isCompressingPhoto by remember { mutableStateOf(false) }

    var buyingUnitCost by rememberSaveable(editorKey) { mutableStateOf(initialUnitBuyCost) }
    var transport by rememberSaveable(editorKey) { mutableStateOf(formatPlain(existingCostSheet?.transportKsh ?: 0.0)) }
    var labour by rememberSaveable(editorKey) { mutableStateOf(formatPlain(existingCostSheet?.labourKsh ?: 0.0)) }
    var packaging by rememberSaveable(editorKey) { mutableStateOf(formatPlain(existingCostSheet?.packagingKsh ?: 0.0)) }
    var storage by rememberSaveable(editorKey) { mutableStateOf(formatPlain(existingCostSheet?.storageKsh ?: 0.0)) }
    var paymentCharges by rememberSaveable(editorKey) { mutableStateOf(formatPlain(existingCostSheet?.paymentChargesKsh ?: 0.0)) }
    var otherCost by rememberSaveable(editorKey) { mutableStateOf(formatPlain(existingCostSheet?.otherKsh ?: 0.0)) }
    var otherDesc by rememberSaveable(editorKey) { mutableStateOf(existingCostSheet?.otherDescription.orEmpty()) }
    var spoilage by rememberSaveable(editorKey) { mutableStateOf(formatPlain(existingCostSheet?.spoilagePercent ?: 5.0)) }
    var targetMargin by rememberSaveable(editorKey) {
        mutableStateOf(formatPlain(existingCostSheet?.targetMarginPercent ?: defaultTargetMarginPercent))
    }
    var sellingPriceInput by rememberSaveable(editorKey) {
        mutableStateOf(
            existingProduct?.approvedPriceKsh?.takeIf { it > 0L }?.toString().orEmpty()
        )
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isCompressingPhoto = true
                validationError = null
                val compressed = ImageCompressor.compressUriToJpegDataUrl(context, uri)
                isCompressingPhoto = false
                if (compressed != null) {
                    imageDataUrl = compressed
                } else {
                    validationError = "Could not compress this image. Please pick another photo."
                }
            }
        }
    }

    val qtyBd = parseBd(stockQty)
    val unitCostBd = parseBd(buyingUnitCost)
    val expenses = BatchExpenses(
        transportKsh = parseBd(transport),
        labourKsh = parseBd(labour),
        packagingKsh = parseBd(packaging),
        storageKsh = parseBd(storage),
        paymentChargesKsh = parseBd(paymentCharges),
        otherKsh = parseBd(otherCost),
        otherDescription = otherDesc,
    )
    val spoilageBd = parseBd(spoilage).coerceAtMost(BigDecimal("99"))
    val marginBd = parseBd(targetMargin).coerceAtMost(BigDecimal("99"))
    val enteredPriceBd = sellingPriceInput.trim().toBigDecimalOrNull()?.takeIf { it > BigDecimal.ZERO }

    val breakdown = remember(qtyBd, unitCostBd, transport, labour, packaging, storage, paymentCharges, otherCost, spoilageBd, marginBd, enteredPriceBd) {
        if (qtyBd > BigDecimal.ZERO) {
            runCatching {
                PricingEngine.calculate(
                    contributions = listOf(
                        BatchContribution("preview", "preview", qtyBd, unitCostBd)
                    ),
                    expenses = expenses,
                    spoilagePercent = spoilageBd,
                    targetMarginPercent = marginBd,
                    overridePriceKsh = enteredPriceBd,
                )
            }.getOrNull()
        } else {
            null
        }
    }

    val bestSellingPriceInt = breakdown?.suggestedPriceKsh?.toInt()?.coerceAtLeast(1) ?: 0
    val resolvedMarginPct = remember(breakdown) {
        if (breakdown != null && breakdown.estimatedRevenueKsh > BigDecimal.ZERO) {
            breakdown.estimatedProfitKsh
                .multiply(BigDecimal("100"))
                .divide(breakdown.estimatedRevenueKsh, 1, RoundingMode.HALF_UP)
                .toPlainString()
        } else {
            "0.0"
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 580.dp)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (existingProduct == null) "Add New Product" else "Edit Product & Expenses",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; validationError = null },
                    label = { Text("Product Name *") },
                    placeholder = { Text("e.g. Fresh Plum Tomatoes") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_editor_name_input"),
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Category", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ProduceCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { categoryName = cat.name },
                                label = { Text(categoryLabel(cat.name)) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Grade", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ProduceGrade.entries.forEach { g ->
                            FilterChip(
                                selected = grade == g,
                                onClick = { gradeName = g.name },
                                label = { Text("Grade ${g.label}") },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it; validationError = null },
                        label = { Text("Unit *") },
                        placeholder = { Text("kg, 90 kg bag") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = stockQty,
                        onValueChange = { stockQty = it; validationError = null },
                        label = { Text("Quantity *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Buyer Description") },
                    placeholder = { Text("Fresh quality-graded produce...") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Zero-permission Product Photo Picker & Live Preview
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Product Photo (optional)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val previewBytes = remember(imageDataUrl) {
                            ImageCompressor.decodeJpegDataUrl(imageDataUrl)
                        }
                        if (previewBytes != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                AsyncImage(
                                    model = previewBytes,
                                    contentDescription = "Selected product photo preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                                Text(
                                    text = "Photo ready — compressed for fast upload",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FreshGreen,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { imageDataUrl = null },
                                    modifier = Modifier.testTag("product_editor_remove_photo_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove product photo",
                                        tint = BelowCostRed,
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isBusy && !isCompressingPhoto,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("product_editor_add_photo_button"),
                        ) {
                            if (isCompressingPhoto) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Optimizing photo...")
                            } else {
                                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (previewBytes != null) "Change Photo" else "Add Product Photo")
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Visible to Buyers (LIVE)", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = if (active) "Buyers can order this product now." else "Paused — hidden from buyer orders.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = active,
                        onCheckedChange = { active = it },
                        modifier = Modifier.testTag("product_editor_active_switch"),
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Text(
                    text = "Expenses Occurred (Internal Cost Sheet)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )

                OutlinedTextField(
                    value = buyingUnitCost,
                    onValueChange = { buyingUnitCost = it },
                    label = { Text("Buying Cost per ${unit.ifBlank { "unit" }} (KSh)") },
                    placeholder = { Text("0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_editor_buy_cost_input"),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExpenseField("Transport (KSh)", transport, { transport = it }, Modifier.weight(1f))
                    ExpenseField("Labour (KSh)", labour, { labour = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExpenseField("Packaging (KSh)", packaging, { packaging = it }, Modifier.weight(1f))
                    ExpenseField("Storage (KSh)", storage, { storage = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExpenseField("Payment Fees (KSh)", paymentCharges, { paymentCharges = it }, Modifier.weight(1f))
                    ExpenseField("Other Cost (KSh)", otherCost, { otherCost = it }, Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = otherDesc,
                    onValueChange = { otherDesc = it },
                    label = { Text("Other Expense Details (optional)") },
                    placeholder = { Text("e.g. Market levy, weighing fee, fuel") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExpenseField("Spoilage (%)", spoilage, { spoilage = it }, Modifier.weight(1f))
                    ExpenseField("Target Margin (%)", targetMargin, { targetMargin = it }, Modifier.weight(1f))
                }

                // Live Best Selling Price & Profit Summary
                if (breakdown != null) {
                    Surface(
                        color = if (breakdown.isBelowCost) BelowCostBg else FreshGreenContainer.copy(alpha = 0.55f),
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.2.dp, if (breakdown.isBelowCost) BelowCostRed else FreshGreen),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SummaryLine("Total Produce + Expenses", "KSh ${KenyaFormatters.formatQuantity(breakdown.totalCostKsh.toDouble())}")
                            SummaryLine("Sellable Qty (after spoilage)", "${KenyaFormatters.formatQuantity(breakdown.sellableQuantity.toDouble())} ${unit.ifBlank { "unit" }}")
                            SummaryLine("Break-even / Landed Cost", "KSh ${breakdown.landedCostPerUnitDisplay.toPlainString()} / ${unit.ifBlank { "unit" }}", bold = true)
                            SummaryLine(
                                "Best / Recommended Price",
                                "KSh ${KenyaFormatters.formatWholeKsh(bestSellingPriceInt)} / ${unit.ifBlank { "unit" }}",
                                bold = true,
                                valueColor = OnFreshGreenContainer,
                            )
                            if (bestSellingPriceInt > 0) {
                                OutlinedButton(
                                    onClick = { sellingPriceInput = bestSellingPriceInt.toString() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_use_best_price_button"),
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Use Best Price (KSh ${KenyaFormatters.formatWholeKsh(bestSellingPriceInt)})")
                                }
                            }
                            SummaryLine(
                                "Est. Profit ($resolvedMarginPct% margin)",
                                "KSh ${KenyaFormatters.formatWholeKsh(breakdown.estimatedProfitKsh.toLong())}",
                                bold = true,
                                valueColor = if (breakdown.estimatedProfitKsh < BigDecimal.ZERO) BelowCostRed else FreshGreen,
                            )
                            if (breakdown.isBelowCost) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = BelowCostRed, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Selling price is below landed cost.",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = BelowCostRed,
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = sellingPriceInput,
                    onValueChange = { sellingPriceInput = it; validationError = null },
                    label = { Text("Final Selling Price (KSh / ${unit.ifBlank { "unit" }}) *") },
                    placeholder = {
                        Text(
                            if (bestSellingPriceInt > 0) "Recommended: KSh $bestSellingPriceInt" else "Enter whole KSh price"
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_editor_selling_price_input"),
                )

                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = BelowCostRed,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val cleanName = name.trim()
                            val cleanUnit = unit.trim()
                            val qtyVal = stockQty.trim().toDoubleOrNull() ?: 0.0
                            val buyVal = buyingUnitCost.trim().toDoubleOrNull() ?: 0.0
                            val priceVal = sellingPriceInput.trim().toIntOrNull()
                                ?: bestSellingPriceInt.takeIf { it > 0 }
                                ?: 0
                            when {
                                cleanName.length < 2 -> validationError = "Enter a product name (at least 2 characters)."
                                cleanUnit.isBlank() -> validationError = "Enter a selling unit (e.g. kg, 90 kg bag)."
                                qtyVal <= 0.0 -> validationError = "Enter a valid quantity greater than 0."
                                priceVal <= 0 -> validationError = "Enter a selling price greater than KSh 0."
                                else -> onSave(
                                    cleanName,
                                    category,
                                    grade,
                                    cleanUnit,
                                    qtyVal,
                                    buyVal.coerceAtLeast(0.0),
                                    expenses,
                                    spoilageBd.toDouble(),
                                    marginBd.toDouble(),
                                    priceVal,
                                    description.trim(),
                                    active,
                                    imageDataUrl,
                                )
                            }
                        },
                        enabled = !isBusy && !isCompressingPhoto,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_save_product_button"),
                    ) {
                        Text(if (existingProduct == null) "Save Product" else "Update")
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpenseField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = modifier,
    )
}

@Composable
private fun SummaryLine(
    label: String,
    value: String,
    bold: Boolean = false,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold) else MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = if (bold) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodySmall,
            color = valueColor,
        )
    }
}

private fun parseBd(raw: String): BigDecimal =
    raw.trim().toBigDecimalOrNull()?.coerceAtLeast(BigDecimal.ZERO) ?: BigDecimal.ZERO

private fun formatPlain(value: Double): String =
    KenyaFormatters.formatQuantity(value).replace(",", "")

private fun categoryLabel(raw: String): String =
    raw.lowercase()
        .replace("_", " ")
        .split(" ")
        .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
