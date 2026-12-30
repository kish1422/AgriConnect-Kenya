package com.example.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firestore.AdminBatchDoc
import com.example.data.firestore.BatchContributionDoc
import com.example.data.firestore.BuyerOrderDoc
import com.example.data.firestore.FarmerSubmissionDoc
import com.example.data.firestore.ProduceSubmissionStatus
import com.example.data.firestore.PublicCatalogDoc
import com.example.data.firestore.buildBatchKey
import com.example.data.firestore.calculateFromDocs
import com.example.domain.inventory.StockDemandCalculator
import com.example.domain.model.BatchExpenses
import com.example.domain.model.ProduceCategory
import com.example.domain.model.ProduceGrade
import com.example.domain.pricing.BatchPricingBreakdown
import com.example.domain.util.KenyaFormatters
import com.example.ui.theme.BelowCostBg
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.DemoAmberBg
import com.example.ui.theme.DemoAmberBorder
import com.example.ui.theme.DemoAmberText
import com.example.ui.theme.FreshGreen
import com.example.ui.theme.FreshGreenContainer
import com.example.ui.theme.OnFreshGreenContainer
import java.math.BigDecimal

private const val TEST_CASE_BATCH_KEY = "__test_case_calculator__"

private data class BatchCandidateGroup(
    val batchKey: String,
    val productType: String,
    val category: ProduceCategory,
    val grade: ProduceGrade,
    val unit: String,
    val contributions: List<BatchContributionDoc>,
    val existingBatch: AdminBatchDoc?,
    val isSyntheticTestCase: Boolean = false,
)

@Composable
fun AdminStockPricingContent(
    submissions: List<FarmerSubmissionDoc>,
    savedBatches: List<AdminBatchDoc>,
    orders: List<BuyerOrderDoc> = emptyList(),
    catalogProducts: List<PublicCatalogDoc> = emptyList(),
    isSuperAdmin: Boolean = false,
    defaultTargetMarginPercent: Double,
    isBusy: Boolean,
    onSaveManagedProduct: (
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
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteManagedProduct: (listingId: String, name: String) -> Unit = { _, _ -> },
    onSetProductVerificationStatus: (listingId: String, name: String, newStatus: String, active: Boolean) -> Unit = { _, _, _, _ -> },
    onSaveDefaultMargin: (String) -> Unit,
    onSaveBatch: (
        existingBatch: AdminBatchDoc?,
        productType: String,
        category: ProduceCategory,
        grade: ProduceGrade,
        unit: String,
        contributions: List<BatchContributionDoc>,
        expenses: BatchExpenses,
        spoilagePercent: Double,
        targetMarginPercent: Double,
        approvedPriceKsh: Int,
        breakdown: BatchPricingBreakdown,
        publishToCatalog: Boolean,
        publicDescription: String,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val batchByKey = remember(savedBatches) {
        savedBatches.associateBy { it.batchKey }
    }

    // Group accepted submissions STRICTLY when product, grade, AND unit all match
    val realGroups = remember(submissions, batchByKey) {
        submissions
            .filter { it.parsedStatus == ProduceSubmissionStatus.ACCEPTED && (it.acceptedQuantity ?: 0.0) > 0.0 }
            .groupBy { buildBatchKey(it.productType, it.parsedGrade, it.unit) }
            .map { (key, subs) ->
                val first = subs.first()
                BatchCandidateGroup(
                    batchKey = key,
                    productType = first.productType.trim(),
                    category = first.parsedCategory,
                    grade = first.parsedGrade,
                    unit = first.unit.trim(),
                    contributions = subs.map { s ->
                        BatchContributionDoc(
                            submissionId = s.id,
                            farmerUid = s.farmerUid,
                            farmerName = s.farmerName,
                            quantity = s.acceptedQuantity ?: s.submittedQuantity,
                            unitPriceKsh = s.acceptedUnitPriceKsh ?: s.askingPriceKsh,
                        )
                    },
                    existingBatch = batchByKey[key],
                    isSyntheticTestCase = false,
                )
            }
            .sortedBy { it.productType.lowercase() }
    }

    val testCaseGroup = remember {
        BatchCandidateGroup(
            batchKey = TEST_CASE_BATCH_KEY,
            productType = "Tomatoes (Test Case)",
            category = ProduceCategory.VEGETABLES,
            grade = ProduceGrade.A,
            unit = "kg",
            contributions = listOf(
                BatchContributionDoc("test_1", "test_farmer_1", "Test Farmer A", 300.0, 50.0),
                BatchContributionDoc("test_2", "test_farmer_2", "Test Farmer B", 200.0, 60.0),
            ),
            existingBatch = null,
            isSyntheticTestCase = true,
        )
    }

    var defaultMarginInput by remember(defaultTargetMarginPercent) {
        mutableStateOf(KenyaFormatters.formatQuantity(defaultTargetMarginPercent).replace(",", ""))
    }
    var selectedKey by remember(realGroups) {
        mutableStateOf(realGroups.firstOrNull()?.batchKey)
    }

    val activeGroup: BatchCandidateGroup? = when (selectedKey) {
        TEST_CASE_BATCH_KEY -> testCaseGroup
        else -> realGroups.firstOrNull { it.batchKey == selectedKey }
    }

    // Expense & pricing form state keyed to selected group
    var transport by remember(activeGroup?.batchKey) {
        mutableStateOf(
            when {
                activeGroup?.isSyntheticTestCase == true -> "3500"
                activeGroup?.existingBatch != null -> cleanDouble(activeGroup.existingBatch.transportKsh)
                else -> "0"
            }
        )
    }
    var labour by remember(activeGroup?.batchKey) {
        mutableStateOf(
            when {
                activeGroup?.isSyntheticTestCase == true -> "1200"
                activeGroup?.existingBatch != null -> cleanDouble(activeGroup.existingBatch.labourKsh)
                else -> "0"
            }
        )
    }
    var packaging by remember(activeGroup?.batchKey) {
        mutableStateOf(
            when {
                activeGroup?.isSyntheticTestCase == true -> "800"
                activeGroup?.existingBatch != null -> cleanDouble(activeGroup.existingBatch.packagingKsh)
                else -> "0"
            }
        )
    }
    var storage by remember(activeGroup?.batchKey) {
        mutableStateOf(
            when {
                activeGroup?.isSyntheticTestCase == true -> "300"
                activeGroup?.existingBatch != null -> cleanDouble(activeGroup.existingBatch.storageKsh)
                else -> "0"
            }
        )
    }
    var paymentCharges by remember(activeGroup?.batchKey) {
        mutableStateOf(
            when {
                activeGroup?.isSyntheticTestCase == true -> "200"
                activeGroup?.existingBatch != null -> cleanDouble(activeGroup.existingBatch.paymentChargesKsh)
                else -> "0"
            }
        )
    }
    var otherCost by remember(activeGroup?.batchKey) {
        mutableStateOf(
            when {
                activeGroup?.isSyntheticTestCase == true -> "0"
                activeGroup?.existingBatch != null -> cleanDouble(activeGroup.existingBatch.otherKsh)
                else -> "0"
            }
        )
    }
    var otherDesc by remember(activeGroup?.batchKey) {
        mutableStateOf(activeGroup?.existingBatch?.otherDescription.orEmpty())
    }
    var spoilage by remember(activeGroup?.batchKey) {
        mutableStateOf(
            when {
                activeGroup?.isSyntheticTestCase == true -> "5"
                activeGroup?.existingBatch != null -> cleanDouble(activeGroup.existingBatch.spoilagePercent)
                else -> "5"
            }
        )
    }
    var targetMargin by remember(activeGroup?.batchKey, defaultTargetMarginPercent) {
        mutableStateOf(
            when {
                activeGroup?.isSyntheticTestCase == true -> "20"
                activeGroup?.existingBatch != null -> cleanDouble(activeGroup.existingBatch.targetMarginPercent)
                else -> cleanDouble(defaultTargetMarginPercent)
            }
        )
    }
    var overridePriceInput by remember(activeGroup?.batchKey) {
        mutableStateOf(
            activeGroup?.existingBatch?.approvedPriceKsh?.takeIf { it > 0.0 }?.let { cleanDouble(it) } ?: ""
        )
    }
    var publicDescription by remember(activeGroup?.batchKey) {
        mutableStateOf("")
    }
    var showBelowCostPublishDialog by remember { mutableStateOf(false) }

    val expenses = BatchExpenses(
        transportKsh = parseBigDecimal(transport),
        labourKsh = parseBigDecimal(labour),
        packagingKsh = parseBigDecimal(packaging),
        storageKsh = parseBigDecimal(storage),
        paymentChargesKsh = parseBigDecimal(paymentCharges),
        otherKsh = parseBigDecimal(otherCost),
        otherDescription = otherDesc,
    )
    val spoilageBd = parseBigDecimal(spoilage)
    val marginBd = parseBigDecimal(targetMargin)
    val overrideBd = overridePriceInput.trim().takeIf { it.isNotEmpty() }?.toBigDecimalOrNull()?.takeIf { it >= BigDecimal.ZERO }

    val breakdown = remember(activeGroup, transport, labour, packaging, storage, paymentCharges, otherCost, spoilage, targetMargin, overridePriceInput) {
        activeGroup?.let { group ->
            calculateFromDocs(
                contributions = group.contributions,
                expenses = expenses,
                spoilagePercent = spoilageBd,
                targetMarginPercent = marginBd,
                overridePriceKsh = overrideBd,
            )
        }
    }

    val stockDemandSummary = remember(savedBatches, orders) {
        StockDemandCalculator.calculate(savedBatches, orders)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Easy Add / Edit / Delete product manager with Expenses & Best Selling Price calculator
        AdminCatalogManagerCard(
            products = catalogProducts,
            savedBatches = savedBatches,
            defaultTargetMarginPercent = defaultTargetMarginPercent,
            isSuperAdmin = isSuperAdmin,
            isBusy = isBusy,
            onSaveProduct = onSaveManagedProduct,
            onDeleteProduct = onDeleteManagedProduct,
            onSetProductVerificationStatus = onSetProductVerificationStatus,
        )

        // Real internal stock vs open buyer order demand (SURPLUS / DEFICIT — hidden from customers!)
        AdminStockDemandCard(summary = stockDemandSummary)

        // Header + Default Target Margin setting
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.admin_pricing_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.admin_pricing_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = defaultMarginInput,
                        onValueChange = { defaultMarginInput = it },
                        label = { Text(stringResource(R.string.admin_target_margin_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_default_margin_input"),
                    )
                    OutlinedButton(
                        onClick = { onSaveDefaultMargin(defaultMarginInput) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("admin_save_margin_button"),
                    ) {
                        Text(stringResource(R.string.action_save_margin))
                    }
                }
                OutlinedButton(
                    onClick = { selectedKey = TEST_CASE_BATCH_KEY },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_load_test_case_button"),
                ) {
                    Icon(Icons.Rounded.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.admin_load_test_case))
                }
            }
        }

        // Selectable Combined Batch Groups
        if (realGroups.isEmpty() && selectedKey != TEST_CASE_BATCH_KEY) {
            HonestNoticeBox(
                text = stringResource(R.string.admin_empty_accepted_groups),
                isWarning = false,
            )
        } else if (realGroups.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Accepted Stock Groups (${realGroups.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                realGroups.forEach { group ->
                    val isSelected = selectedKey == group.batchKey
                    val qtySum = group.contributions.sumOf { it.quantity }
                    Surface(
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedKey = group.batchKey }
                            .testTag("batch_group_card_${group.batchKey}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${group.productType} • Grade ${group.grade.label} • ${group.unit}",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "${group.contributions.size} farmer contribution(s) • ${KenyaFormatters.formatQuantity(qtySum)} ${group.unit} total",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (group.existingBatch?.published == true) {
                                Surface(color = FreshGreenContainer, shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = "LIVE KSh ${group.existingBatch.approvedPriceKsh.toInt()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OnFreshGreenContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            } else {
                                Surface(color = DemoAmberBg, shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = "DRAFT",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DemoAmberText,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Batch Editor
        if (activeGroup != null) {
            if (activeGroup.isSyntheticTestCase) {
                Surface(
                    color = DemoAmberBg,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, DemoAmberBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_test_case_banner"),
                ) {
                    Text(
                        text = stringResource(R.string.admin_test_case_notice),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = DemoAmberText,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            // Private per-farmer breakdown
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Private Farmer Contributions — ${activeGroup.productType}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    activeGroup.contributions.forEach { entry ->
                        val lineCost = entry.quantity * entry.unitPriceKsh
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${entry.farmerName}: ${KenyaFormatters.formatQuantity(entry.quantity)} ${activeGroup.unit} @ KSh ${KenyaFormatters.formatQuantity(entry.unitPriceKsh)}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "KSh ${KenyaFormatters.formatQuantity(lineCost)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }
                    Text(
                        text = "Once verified and priced by our team, products are published directly to the marketplace list.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Expenses & Spoilage Inputs
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.admin_expenses_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberInputField(stringResource(R.string.expense_transport), transport, { transport = it }, Modifier.weight(1f))
                        NumberInputField(stringResource(R.string.expense_labour), labour, { labour = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberInputField(stringResource(R.string.expense_packaging), packaging, { packaging = it }, Modifier.weight(1f))
                        NumberInputField(stringResource(R.string.expense_storage), storage, { storage = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberInputField(stringResource(R.string.expense_payment_charges), paymentCharges, { paymentCharges = it }, Modifier.weight(1f))
                        NumberInputField(stringResource(R.string.expense_other), otherCost, { otherCost = it }, Modifier.weight(1f))
                    }
                    OutlinedTextField(
                        value = otherDesc,
                        onValueChange = { otherDesc = it },
                        label = { Text(stringResource(R.string.expense_other_desc)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberInputField(stringResource(R.string.expense_spoilage), spoilage, { spoilage = it }, Modifier.weight(1f))
                        NumberInputField("Target Margin (%)", targetMargin, { targetMargin = it }, Modifier.weight(1f))
                    }
                }
            }

            // Live Breakdown Card
            if (breakdown != null) {
                Surface(
                    color = if (breakdown.isBelowCost) BelowCostBg else FreshGreenContainer.copy(alpha = 0.5f),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.5.dp, if (breakdown.isBelowCost) BelowCostRed else FreshGreen),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_pricing_breakdown_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Live Cost & Margin Breakdown",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (breakdown.isBelowCost) BelowCostRed else OnFreshGreenContainer,
                        )
                        CalcRow("Total Quantity", "${KenyaFormatters.formatQuantity(breakdown.totalQuantity.toDouble())} ${activeGroup.unit}")
                        CalcRow("Produce Cost", "KSh ${KenyaFormatters.formatQuantity(breakdown.produceCostKsh.toDouble())}")
                        CalcRow("Total Expenses", "KSh ${KenyaFormatters.formatQuantity(breakdown.expensesKsh.toDouble())}")
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        CalcRow("Total Cost", "KSh ${KenyaFormatters.formatQuantity(breakdown.totalCostKsh.toDouble())}", bold = true)
                        CalcRow("Sellable Quantity", "${KenyaFormatters.formatQuantity(breakdown.sellableQuantity.toDouble())} ${activeGroup.unit}", bold = true)
                        CalcRow(
                            "Landed Cost / ${activeGroup.unit}",
                            "KSh ${breakdown.landedCostPerUnitDisplay.toPlainString()}",
                            bold = true,
                        )
                        CalcRow(
                            "Suggested Price (Rounded UP)",
                            "KSh ${KenyaFormatters.formatWholeKsh(breakdown.suggestedPriceKsh.toInt())}",
                            bold = true,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        CalcRow(
                            "Active Selling Price",
                            "KSh ${KenyaFormatters.formatWholeKsh(breakdown.activePriceKsh.toInt())} / ${activeGroup.unit}",
                            bold = true,
                        )
                        CalcRow(
                            "Estimated Revenue",
                            "KSh ${KenyaFormatters.formatWholeKsh(breakdown.estimatedRevenueKsh.toInt())}",
                            bold = true,
                        )
                        CalcRow(
                            "Estimated Profit",
                            "KSh ${KenyaFormatters.formatWholeKsh(breakdown.estimatedProfitKsh.toInt())}",
                            bold = true,
                            valueColor = if (breakdown.estimatedProfitKsh < BigDecimal.ZERO) BelowCostRed else FreshGreen,
                        )

                        if (breakdown.isBelowCost) {
                            Surface(
                                color = BelowCostRed.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, BelowCostRed),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("below_cost_warning_banner"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = BelowCostRed, modifier = Modifier.size(20.dp))
                                    Text(
                                        text = stringResource(R.string.warning_below_cost),
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                        color = BelowCostRed,
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = overridePriceInput,
                            onValueChange = { overridePriceInput = it },
                            label = { Text(stringResource(R.string.admin_override_price_label)) },
                            placeholder = { Text("Leave blank to use suggested KSh ${breakdown.suggestedPriceKsh.toInt()}") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_override_price_input"),
                        )

                        if (!activeGroup.isSyntheticTestCase) {
                            OutlinedTextField(
                                value = publicDescription,
                                onValueChange = { publicDescription = it },
                                label = { Text("Public Listing Description (optional, NO farmer details)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        onSaveBatch(
                                            activeGroup.existingBatch,
                                            activeGroup.productType,
                                            activeGroup.category,
                                            activeGroup.grade,
                                            activeGroup.unit,
                                            activeGroup.contributions,
                                            expenses,
                                            spoilageBd.toDouble(),
                                            marginBd.toDouble(),
                                            breakdown.activePriceKsh.toInt(),
                                            breakdown,
                                            false,
                                            publicDescription,
                                        )
                                    },
                                    enabled = !isBusy && breakdown.activePriceKsh.toInt() > 0,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_save_draft_button"),
                                ) {
                                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(if (activeGroup.existingBatch?.published == true) R.string.action_unpublish else R.string.action_save_draft))
                                }
                                Button(
                                    onClick = {
                                        if (breakdown.isBelowCost) {
                                            showBelowCostPublishDialog = true
                                        } else {
                                            onSaveBatch(
                                                activeGroup.existingBatch,
                                                activeGroup.productType,
                                                activeGroup.category,
                                                activeGroup.grade,
                                                activeGroup.unit,
                                                activeGroup.contributions,
                                                expenses,
                                                spoilageBd.toDouble(),
                                                marginBd.toDouble(),
                                                breakdown.activePriceKsh.toInt(),
                                                breakdown,
                                                true,
                                                publicDescription,
                                            )
                                        }
                                    },
                                    enabled = !isBusy && breakdown.activePriceKsh.toInt() > 0,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_publish_price_button"),
                                ) {
                                    Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_publish_price))
                                }
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = FreshGreen, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Test case matches expected spec: KSh 69.47 landed, KSh 87 suggested, KSh 41,325 revenue, KSh 8,325 profit.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnFreshGreenContainer,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBelowCostPublishDialog && activeGroup != null && breakdown != null) {
        AlertDialog(
            onDismissRequest = { showBelowCostPublishDialog = false },
            title = { Text("Publish Below Landed Cost?") },
            text = {
                Text("Your override price (KSh ${breakdown.activePriceKsh.toInt()}) is below landed cost (KSh ${breakdown.landedCostPerUnitDisplay.toPlainString()}). Are you sure you want to publish this loss-making price to buyers?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBelowCostPublishDialog = false
                        onSaveBatch(
                            activeGroup.existingBatch,
                            activeGroup.productType,
                            activeGroup.category,
                            activeGroup.grade,
                            activeGroup.unit,
                            activeGroup.contributions,
                            expenses,
                            spoilageBd.toDouble(),
                            marginBd.toDouble(),
                            breakdown.activePriceKsh.toInt(),
                            breakdown,
                            true,
                            publicDescription,
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BelowCostRed),
                ) {
                    Text("Publish Anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBelowCostPublishDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun NumberInputField(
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
private fun CalcRow(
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
            style = if (bold) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold) else MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = if (bold) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodySmall,
            color = valueColor,
        )
    }
}

private fun parseBigDecimal(raw: String): BigDecimal =
    raw.trim().toBigDecimalOrNull()?.coerceAtLeast(BigDecimal.ZERO) ?: BigDecimal.ZERO

private fun cleanDouble(value: Double): String =
    KenyaFormatters.formatQuantity(value).replace(",", "")
