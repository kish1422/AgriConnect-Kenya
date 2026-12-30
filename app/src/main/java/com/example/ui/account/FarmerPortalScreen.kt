package com.example.ui.account

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firestore.FarmerApprovalStatus
import com.example.data.firestore.FarmerOrderAllocationDoc
import com.example.data.firestore.FarmerProfileDoc
import com.example.data.firestore.FarmerSubmissionDoc
import com.example.data.firestore.NotificationOutboxDoc
import com.example.data.firestore.PickupOutletDoc
import com.example.data.firestore.PublicCatalogDoc
import com.example.domain.model.ProduceCategory
import com.example.domain.model.ProduceGrade
import com.example.domain.util.KenyaFormatters
import com.example.ui.theme.BelowCostBg
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.DemoAmberBg
import com.example.ui.theme.DemoAmberBorder
import com.example.ui.theme.DemoAmberText
import com.example.ui.theme.FreshGreen
import com.example.ui.theme.FreshGreenContainer
import com.example.ui.theme.OnFreshGreenContainer

private fun resolveDisplayName(context: Context, uri: Uri): String {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else {
                null
            }
        } ?: "selected_image.jpg"
    } catch (_: Exception) {
        "selected_image.jpg"
    }
}

@Composable
fun FarmerPortalScreen(
    email: String,
    isEmailVerified: Boolean,
    defaultDisplayName: String,
    existingProfile: FarmerProfileDoc?,
    submissions: List<FarmerSubmissionDoc>,
    smsState: SmsVerificationUiState,
    isBusy: Boolean,
    feedback: AccountActionFeedback?,
    onDismissFeedback: () -> Unit,
    onSendVerificationEmail: () -> Unit,
    onSendSmsCode: (Context, String) -> Unit,
    onVerifySmsCode: (String, String) -> Unit,
    onSubmitProfile: (
        fullName: String,
        phone: String,
        county: String,
        farmName: String,
        farmSize: String,
        primaryProduce: String,
        idDocRef: String?,
        farmPhotoRef: String?,
    ) -> Unit,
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
    myCatalogListings: List<PublicCatalogDoc> = emptyList(),
    farmerAllocations: List<FarmerOrderAllocationDoc> = emptyList(),
    pickupOutlets: List<PickupOutletDoc> = emptyList(),
    farmerNotifications: List<NotificationOutboxDoc> = emptyList(),
    onPublishDirectProduct: (
        existingListingId: String?,
        existingInitialQuantity: Double,
        farmName: String,
        county: String,
        name: String,
        category: ProduceCategory,
        grade: ProduceGrade,
        unit: String,
        priceKsh: Int,
        quantity: Double,
        shortDescription: String,
        deliveryScope: String,
        deliveryDestinations: String?,
        pickupOutlet: PickupOutletDoc?,
        imageDataUrl: String?,
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteDirectProduct: (PublicCatalogDoc) -> Unit = {},
    onMarkNotificationRead: (String) -> Unit = {},
    onRespondToAllocation: (FarmerOrderAllocationDoc, Boolean, String) -> Unit = { _, _, _ -> },
    onOpenGuides: () -> Unit = {},
    onBackHome: () -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(if (existingProfile?.approvalStatus == FarmerApprovalStatus.APPROVED) 1 else 0) }

    var fullName by remember(existingProfile?.userId, defaultDisplayName) {
        mutableStateOf(existingProfile?.fullName?.ifBlank { defaultDisplayName } ?: defaultDisplayName)
    }
    var phoneInput by remember(existingProfile?.userId) {
        mutableStateOf(existingProfile?.phoneE164 ?: "")
    }
    var smsCode by remember { mutableStateOf("") }
    var county by remember(existingProfile?.userId) {
        mutableStateOf(existingProfile?.county?.ifBlank { KenyaFormatters.kenyanCounties.first() } ?: "Kiambu")
    }
    var farmName by remember(existingProfile?.userId) {
        mutableStateOf(existingProfile?.farmName ?: "")
    }
    var farmSize by remember(existingProfile?.userId) {
        mutableStateOf(existingProfile?.farmSizeAcres?.takeIf { it > 0.0 }?.toString() ?: "")
    }
    var primaryProduce by remember(existingProfile?.userId) {
        mutableStateOf(existingProfile?.primaryProduce ?: "")
    }
    var idDocRef by remember(existingProfile?.userId) {
        mutableStateOf(existingProfile?.idDocumentRef)
    }
    var farmPhotoRef by remember(existingProfile?.userId) {
        mutableStateOf(existingProfile?.farmPhotoRef)
    }

    // Zero-permission Android Photo Picker (no READ_MEDIA_IMAGES / READ_EXTERNAL_STORAGE)
    val idPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            idDocRef = resolveDisplayName(context, uri)
        }
    }
    val farmPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            farmPhotoRef = resolveDisplayName(context, uri)
        }
    }

    val approvalStatus = existingProfile?.approvalStatus ?: FarmerApprovalStatus.PENDING
    val isApproved = existingProfile != null && approvalStatus == FarmerApprovalStatus.APPROVED
    val isPhoneVerified = (existingProfile?.phoneVerified == true) || smsState is SmsVerificationUiState.Verified

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            AccountTopBar(
                title = stringResource(R.string.farmer_portal_title),
                subtitle = email,
                showSignOut = true,
                onBackClick = onBackHome,
                onSignOutClick = onSignOut,
            )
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
                modifier = Modifier.widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (feedback != null) {
                    FeedbackBanner(feedback = feedback, onDismiss = onDismissFeedback)
                }

                // Prominent verification status banner
                FarmerStatusBanner(
                    hasSubmitted = existingProfile != null,
                    status = approvalStatus,
                    rejectionReason = existingProfile?.rejectionReason,
                )

                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text(stringResource(R.string.farmer_tab_profile)) },
                        modifier = Modifier.testTag("farmer_tab_profile"),
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("${stringResource(R.string.farmer_tab_produce)} (${myCatalogListings.size + submissions.size})") },
                        modifier = Modifier.testTag("farmer_tab_produce"),
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Orders (${farmerAllocations.size})") },
                        modifier = Modifier.testTag("farmer_tab_orders"),
                    )
                }

                if (selectedTab == 2) {
                    FarmerOrdersSection(
                        allocations = farmerAllocations,
                        isBusy = isBusy,
                        onAccept = { alloc -> onRespondToAllocation(alloc, true, "") },
                        onRefuse = { alloc, reason -> onRespondToAllocation(alloc, false, reason) },
                    )
                } else if (selectedTab == 1) {
                    if (isApproved && existingProfile != null) {
                        FarmerDirectListingCard(
                            farmerProfile = existingProfile,
                            myListings = myCatalogListings,
                            pickupOutlets = pickupOutlets,
                            farmerNotifications = farmerNotifications,
                            isBusy = isBusy,
                            onPublish = onPublishDirectProduct,
                            onDeleteListing = onDeleteDirectProduct,
                            onMarkNotificationRead = onMarkNotificationRead,
                            onOpenGuides = onOpenGuides,
                        )
                    } else {
                        FarmerProduceSection(
                            isApproved = isApproved,
                            defaultCounty = county,
                            submissions = submissions,
                            isBusy = isBusy,
                            onSubmitProduce = onSubmitProduce,
                        )
                    }
                } else {
                // 1. Email & Phone Verification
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
                            text = stringResource(R.string.farmer_section_verification),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )

                        // Email row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.farmer_email_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(text = email, style = MaterialTheme.typography.bodyMedium)
                            }
                            VerificationBadge(
                                verified = isEmailVerified,
                                label = stringResource(
                                    if (isEmailVerified) R.string.status_verified else R.string.status_unverified
                                ),
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Phone row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.farmer_phone_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            VerificationBadge(
                                verified = isPhoneVerified,
                                label = stringResource(
                                    if (isPhoneVerified) R.string.status_verified else R.string.status_unverified
                                ),
                            )
                        }
                        OutlinedTextField(
                            value = phoneInput,
                            onValueChange = { phoneInput = it },
                            enabled = !isApproved,
                            placeholder = { Text("0712 345 678") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("farmer_phone_input"),
                        )

                        if (!isApproved && !isPhoneVerified) {
                            OutlinedButton(
                                onClick = { onSendSmsCode(context, phoneInput) },
                                enabled = smsState !is SmsVerificationUiState.Sending &&
                                    smsState !is SmsVerificationUiState.Verifying,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("send_sms_code_button"),
                            ) {
                                if (smsState is SmsVerificationUiState.Sending) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                } else {
                                    Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.action_send_sms_code))
                                }
                            }
                        }

                        if (smsState is SmsVerificationUiState.CodeSent) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = smsCode,
                                    onValueChange = { if (it.length <= 6) smsCode = it },
                                    label = { Text(stringResource(R.string.farmer_sms_code_label)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sms_code_input"),
                                )
                                Button(
                                    onClick = { onVerifySmsCode(smsState.verificationId, smsCode) },
                                    modifier = Modifier
                                        .heightIn(min = 52.dp)
                                        .testTag("verify_sms_code_button"),
                                ) {
                                    Text(stringResource(R.string.action_verify_code))
                                }
                            }
                        }

                        if (smsState is SmsVerificationUiState.Error) {
                            HonestNoticeBox(text = smsState.message, isWarning = true)
                        }
                    }
                }

                // 2. Farmer & Farm Details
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
                            text = stringResource(R.string.farmer_section_farm_details),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            enabled = !isApproved,
                            label = { Text(stringResource(R.string.field_full_name)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("farmer_full_name_input"),
                        )
                        CountyDropdownField(
                            selectedCounty = county,
                            onCountySelected = { if (!isApproved) county = it },
                        )
                        OutlinedTextField(
                            value = farmName,
                            onValueChange = { farmName = it },
                            enabled = !isApproved,
                            label = { Text(stringResource(R.string.field_farm_name)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("farmer_farm_name_input"),
                        )
                        OutlinedTextField(
                            value = farmSize,
                            onValueChange = { farmSize = it },
                            enabled = !isApproved,
                            label = { Text(stringResource(R.string.field_farm_size)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("farmer_size_input"),
                        )
                        OutlinedTextField(
                            value = primaryProduce,
                            onValueChange = { primaryProduce = it },
                            enabled = !isApproved,
                            label = { Text(stringResource(R.string.field_primary_produce)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("farmer_produce_input"),
                        )
                    }
                }

                // 3. ID & Farm Photos via zero-permission Android Photo Picker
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
                            text = stringResource(R.string.farmer_section_documents),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        DocumentPickerRow(
                            icon = Icons.Rounded.Badge,
                            buttonLabel = stringResource(R.string.action_pick_id_photo),
                            selectedFile = idDocRef,
                            enabled = !isApproved,
                            testTag = "pick_id_photo_button",
                            onClick = {
                                idPhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                        )
                        DocumentPickerRow(
                            icon = Icons.Rounded.Image,
                            buttonLabel = stringResource(R.string.action_pick_farm_photo),
                            selectedFile = farmPhotoRef,
                            enabled = !isApproved,
                            testTag = "pick_farm_photo_button",
                            onClick = {
                                farmPhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                        )
                        HonestNoticeBox(text = stringResource(R.string.doc_storage_setup_note))
                    }
                }

                if (!isApproved) {
                    Button(
                        onClick = {
                            onSubmitProfile(
                                fullName,
                                phoneInput,
                                county,
                                farmName,
                                farmSize,
                                primaryProduce,
                                idDocRef,
                                farmPhotoRef,
                            )
                        },
                        enabled = !isBusy,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .testTag("submit_farmer_application_button"),
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            Text(
                                text = stringResource(
                                    if (existingProfile == null) R.string.action_submit_farmer_application
                                    else R.string.action_resubmit_farmer_application
                                ),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun FarmerStatusBanner(
    hasSubmitted: Boolean,
    status: FarmerApprovalStatus,
    rejectionReason: String?,
) {
    if (!hasSubmitted) {
        HonestNoticeBox(
            text = stringResource(R.string.farmer_pending_body),
            isWarning = false,
        )
        return
    }
    val (bg, border, fg, icon, titleRes, bodyRes) = when (status) {
        FarmerApprovalStatus.PENDING -> StatusStyle(
            DemoAmberBg, DemoAmberBorder, DemoAmberText, Icons.Rounded.HourglassTop,
            R.string.farmer_pending_title, R.string.farmer_pending_body,
        )
        FarmerApprovalStatus.APPROVED -> StatusStyle(
            FreshGreenContainer, FreshGreen, OnFreshGreenContainer, Icons.Rounded.CheckCircle,
            R.string.farmer_approved_title, R.string.farmer_approved_body,
        )
        FarmerApprovalStatus.REJECTED -> StatusStyle(
            BelowCostBg, BelowCostRed, BelowCostRed, Icons.Rounded.ErrorOutline,
            R.string.farmer_rejected_title, R.string.farmer_rejected_body,
        )
    }
    Surface(
        color = bg,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("farmer_status_banner"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
                Text(text = stringResource(titleRes), style = MaterialTheme.typography.titleMedium, color = fg)
            }
            if (status == FarmerApprovalStatus.REJECTED && !rejectionReason.isNullOrBlank()) {
                Text(
                    text = "${stringResource(R.string.farmer_rejected_reason_label)} $rejectionReason",
                    style = MaterialTheme.typography.bodyMedium,
                    color = fg,
                )
            }
            Text(text = stringResource(bodyRes), style = MaterialTheme.typography.bodySmall, color = fg)
        }
    }
}

@Composable
private fun DocumentPickerRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    buttonLabel: String,
    selectedFile: String?,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = selectedFile ?: stringResource(R.string.doc_not_selected),
            style = MaterialTheme.typography.bodySmall,
            color = if (selectedFile != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(testTag),
        ) {
            Text(buttonLabel, style = MaterialTheme.typography.labelMedium)
        }
    }
}

private data class StatusStyle(
    val bg: androidx.compose.ui.graphics.Color,
    val border: androidx.compose.ui.graphics.Color,
    val fg: androidx.compose.ui.graphics.Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val titleRes: Int,
    val bodyRes: Int,
)
