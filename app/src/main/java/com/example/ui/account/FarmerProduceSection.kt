package com.example.ui.account

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.firestore.FarmerPaymentStatus
import com.example.data.firestore.FarmerSubmissionDoc
import com.example.data.firestore.ProduceSubmissionStatus
import com.example.domain.model.ProduceCategory
import com.example.domain.model.ProduceGrade
import com.example.domain.util.ImageCompressor
import com.example.domain.util.KenyaFormatters
import com.example.ui.theme.BelowCostBg
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.DemoAmberBg
import com.example.ui.theme.DemoAmberBorder
import com.example.ui.theme.DemoAmberText
import com.example.ui.theme.FreshGreen
import com.example.ui.theme.FreshGreenContainer
import com.example.ui.theme.OnFreshGreenContainer
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun resolvePickedImageName(context: Context, uri: Uri): String {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else null
        } ?: "produce_photo.jpg"
    } catch (_: Exception) {
        "produce_photo.jpg"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FarmerProduceSection(
    isApproved: Boolean,
    defaultCounty: String,
    submissions: List<FarmerSubmissionDoc>,
    isBusy: Boolean,
    onSubmitProduce: (
        productType: String,
        category: ProduceCategory,
        grade: ProduceGrade,
        unit: String,
        quantityInput: String,
        askingPriceInput: String,
        county: String,
        harvestDateIso: String,
        photoRefs: List<String>,
        imageDataUrl: String?,
        onSuccessClear: () -> Unit,
    ) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val todayIso = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    var productType by rememberSaveable { mutableStateOf("") }
    var categoryName by rememberSaveable { mutableStateOf(ProduceCategory.VEGETABLES.name) }
    val category = ProduceCategory.entries.firstOrNull { it.name == categoryName } ?: ProduceCategory.VEGETABLES
    var categoryExpanded by remember { mutableStateOf(false) }
    var gradeName by rememberSaveable { mutableStateOf(ProduceGrade.A.name) }
    val grade = ProduceGrade.entries.firstOrNull { it.name == gradeName } ?: ProduceGrade.A
    var unit by rememberSaveable { mutableStateOf("kg") }
    var quantity by rememberSaveable { mutableStateOf("") }
    var askingPrice by rememberSaveable { mutableStateOf("") }
    var county by rememberSaveable(defaultCounty) {
        mutableStateOf(defaultCounty.takeIf { it in KenyaFormatters.kenyanCounties } ?: "Kiambu")
    }
    var harvestDate by rememberSaveable { mutableStateOf(todayIso) }
    val selectedPhotos = remember { mutableStateListOf<String>() }
    var compressedImageDataUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var isCompressingPhoto by remember { mutableStateOf(false) }

    // Zero-permission Android Photo Picker (multiple images)
    val producePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5),
    ) { uris ->
        uris.forEach { uri ->
            if (selectedPhotos.size < 8) {
                val name = resolvePickedImageName(context, uri)
                if (name !in selectedPhotos) selectedPhotos.add(name)
            }
        }
        val firstUri = uris.firstOrNull()
        if (firstUri != null) {
            scope.launch {
                isCompressingPhoto = true
                val compressed = ImageCompressor.compressUriToJpegDataUrl(context, firstUri)
                isCompressingPhoto = false
                if (compressed != null) {
                    compressedImageDataUrl = compressed
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (!isApproved) {
            Surface(
                color = DemoAmberBg,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, DemoAmberBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("farmer_produce_locked_banner"),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = DemoAmberText,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = stringResource(R.string.farmer_submit_locked),
                        style = MaterialTheme.typography.bodyMedium,
                        color = DemoAmberText,
                    )
                }
            }
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.farmer_submit_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )

                    OutlinedTextField(
                        value = productType,
                        onValueChange = { productType = it },
                        label = { Text(stringResource(R.string.field_product_type)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("produce_type_input"),
                    )

                    ExposedDropdownMenuBox(
                        expanded = categoryExpanded,
                        onExpandedChange = { categoryExpanded = !categoryExpanded },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedTextField(
                            value = stringResource(category.labelResId),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.field_category)) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .testTag("produce_category_dropdown"),
                        )
                        ExposedDropdownMenu(
                            expanded = categoryExpanded,
                            onDismissRequest = { categoryExpanded = false },
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surface)
                                .heightIn(max = 280.dp),
                        ) {
                            ProduceCategory.entries.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(cat.labelResId)) },
                                    onClick = {
                                        categoryName = cat.name
                                        categoryExpanded = false
                                    },
                                )
                            }
                        }
                    }

                    Text(
                        text = stringResource(R.string.field_grade),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ProduceGrade.entries.forEach { entry ->
                            FilterChip(
                                selected = grade == entry,
                                onClick = { gradeName = entry.name },
                                label = { Text(stringResource(R.string.product_grade_format, entry.label)) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("produce_grade_${entry.name.lowercase()}"),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = unit,
                            onValueChange = { unit = it },
                            label = { Text(stringResource(R.string.field_unit)) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("produce_unit_input"),
                        )
                        OutlinedTextField(
                            value = quantity,
                            onValueChange = { quantity = it },
                            label = { Text(stringResource(R.string.field_quantity)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("produce_quantity_input"),
                        )
                    }

                    OutlinedTextField(
                        value = askingPrice,
                        onValueChange = { askingPrice = it },
                        label = { Text(stringResource(R.string.field_asking_price)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("produce_asking_price_input"),
                    )

                    CountyDropdownField(
                        selectedCounty = county,
                        onCountySelected = { county = it },
                    )

                    OutlinedTextField(
                        value = harvestDate,
                        onValueChange = { harvestDate = it },
                        label = { Text(stringResource(R.string.field_harvest_date)) },
                        placeholder = { Text("2026-12-27") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("produce_harvest_date_input"),
                    )

                    OutlinedButton(
                        onClick = {
                            producePhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isBusy && !isCompressingPhoto,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("produce_add_photo_button"),
                    ) {
                        if (isCompressingPhoto) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Optimizing photo...")
                        } else {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_add_produce_photo))
                        }
                    }

                    val previewBytes = remember(compressedImageDataUrl) {
                        ImageCompressor.decodeJpegDataUrl(compressedImageDataUrl)
                    }
                    if (previewBytes != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AsyncImage(
                                model = previewBytes,
                                contentDescription = "Produce photo preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                            )
                            Text(
                                text = "Photo ready to send to AgriConnect",
                                style = MaterialTheme.typography.bodySmall,
                                color = FreshGreen,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    compressedImageDataUrl = null
                                    selectedPhotos.clear()
                                },
                                modifier = Modifier.testTag("produce_remove_photo_button"),
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Remove photo",
                                    tint = BelowCostRed,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    } else if (selectedPhotos.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            selectedPhotos.forEach { fileName ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = fileName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = { selectedPhotos.remove(fileName) }) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Remove photo",
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            onSubmitProduce(
                                productType,
                                category,
                                grade,
                                unit,
                                quantity,
                                askingPrice,
                                county,
                                harvestDate,
                                selectedPhotos.toList(),
                                compressedImageDataUrl,
                            ) {
                                productType = ""
                                quantity = ""
                                askingPrice = ""
                                selectedPhotos.clear()
                                compressedImageDataUrl = null
                            }
                        },
                        enabled = !isBusy && !isCompressingPhoto,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("submit_produce_button"),
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.action_submit_produce),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }

        // Farmer's own payout summary
        val totalOwed = submissions.filter { it.parsedStatus == ProduceSubmissionStatus.ACCEPTED }.sumOf { it.owedAmountKsh }
        val totalPaid = submissions.filter { it.parsedStatus == ProduceSubmissionStatus.ACCEPTED }.sumOf { it.paidAmountKsh }
        val balanceOwed = (totalOwed - totalPaid).coerceAtLeast(0.0)

        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.farmer_my_submissions_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PayoutMetricPill("Owed", "KSh ${KenyaFormatters.formatQuantity(totalOwed)}", Modifier.weight(1f))
                    PayoutMetricPill("Paid", "KSh ${KenyaFormatters.formatQuantity(totalPaid)}", Modifier.weight(1f))
                    PayoutMetricPill("Balance", "KSh ${KenyaFormatters.formatQuantity(balanceOwed)}", Modifier.weight(1f))
                }
            }
        }

        if (submissions.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.farmer_no_submissions),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
        } else {
            submissions.forEach { item ->
                FarmerSubmissionCard(submission = item)
            }
        }
    }
}

@Composable
private fun PayoutMetricPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun FarmerSubmissionCard(submission: FarmerSubmissionDoc) {
    val (bg, border, fg, labelRes, icon) = when (submission.parsedStatus) {
        ProduceSubmissionStatus.SUBMITTED -> StatusBadgeStyle(
            DemoAmberBg, DemoAmberBorder, DemoAmberText, R.string.submission_status_submitted, Icons.Rounded.HourglassTop
        )
        ProduceSubmissionStatus.ACCEPTED -> StatusBadgeStyle(
            FreshGreenContainer, FreshGreen, OnFreshGreenContainer, R.string.submission_status_accepted, Icons.Rounded.CheckCircle
        )
        ProduceSubmissionStatus.REJECTED -> StatusBadgeStyle(
            BelowCostBg, BelowCostRed, BelowCostRed, R.string.submission_status_rejected, Icons.Rounded.ErrorOutline
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("farmer_submission_card_${submission.id}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val subPhotoBytes = remember(submission.imageDataUrl) {
                    ImageCompressor.decodeJpegDataUrl(submission.imageDataUrl)
                }
                if (subPhotoBytes != null) {
                    AsyncImage(
                        model = subPhotoBytes,
                        contentDescription = submission.productType,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${submission.productType} • Grade ${submission.parsedGrade.label}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "${stringResource(submission.parsedCategory.labelResId)} • ${submission.county} • ${submission.harvestDateIso}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(color = bg, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, border)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
                        Text(stringResource(labelRes), style = MaterialTheme.typography.labelSmall, color = fg)
                    }
                }
            }

            Text(
                text = "Submitted: ${KenyaFormatters.formatQuantity(submission.submittedQuantity)} ${submission.unit} @ KSh ${KenyaFormatters.formatQuantity(submission.askingPriceKsh)}/${submission.unit}",
                style = MaterialTheme.typography.bodySmall,
            )

            if (submission.parsedStatus == ProduceSubmissionStatus.ACCEPTED) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Accepted: ${KenyaFormatters.formatQuantity(submission.acceptedQuantity ?: 0.0)} ${submission.unit} @ KSh ${KenyaFormatters.formatQuantity(submission.acceptedUnitPriceKsh ?: 0.0)}/${submission.unit}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Owed: KSh ${KenyaFormatters.formatQuantity(submission.owedAmountKsh)}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "Paid: KSh ${KenyaFormatters.formatQuantity(submission.paidAmountKsh)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = FreshGreen,
                    )
                    Text(
                        text = "Balance: KSh ${KenyaFormatters.formatQuantity(submission.balanceOwedKsh)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PaymentStatusBadge(submission.parsedPaymentStatus)
                    if (!submission.lastPaymentRef.isNullOrBlank()) {
                        Text(
                            text = "Ref: ${submission.lastPaymentRef}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (submission.parsedStatus == ProduceSubmissionStatus.REJECTED && !submission.rejectionReason.isNullOrBlank()) {
                Text(
                    text = "Reason: ${submission.rejectionReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = BelowCostRed,
                )
            }
        }
    }
}

@Composable
fun PaymentStatusBadge(status: FarmerPaymentStatus) {
    val (bg, fg, labelRes) = when (status) {
        FarmerPaymentStatus.UNPAID -> Triple(DemoAmberBg, DemoAmberText, R.string.payment_status_unpaid)
        FarmerPaymentStatus.PARTIAL -> Triple(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, R.string.payment_status_partial)
        FarmerPaymentStatus.PAID -> Triple(FreshGreenContainer, OnFreshGreenContainer, R.string.payment_status_paid)
    }
    Surface(color = bg, shape = RoundedCornerShape(6.dp)) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

private data class StatusBadgeStyle(
    val bg: androidx.compose.ui.graphics.Color,
    val border: androidx.compose.ui.graphics.Color,
    val fg: androidx.compose.ui.graphics.Color,
    val labelRes: Int,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
)
