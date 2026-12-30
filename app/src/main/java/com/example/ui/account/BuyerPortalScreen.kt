package com.example.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firestore.BuyerComplaintDoc
import com.example.data.firestore.BuyerNotificationDoc
import com.example.data.firestore.BuyerOrderDoc
import com.example.data.firestore.BuyerProfileDoc
import com.example.data.firestore.CompanyPaymentConfigDoc
import com.example.data.firestore.ComplaintCategory
import com.example.data.firestore.CreditNoteDoc
import com.example.data.firestore.FarmerOrderAllocationDoc
import com.example.data.firestore.FiscalInvoiceDoc
import com.example.data.firestore.PaymentClaimChannel
import com.example.data.firestore.PaymentClaimDoc
import com.example.data.firestore.PaymentReceiptDoc
import com.example.data.firestore.PaymentTransactionDoc
import com.example.domain.model.BuyerType

fun BuyerType.labelRes(): Int = when (this) {
    BuyerType.INDIVIDUAL -> R.string.buyer_type_individual
    BuyerType.COMPANY -> R.string.buyer_type_company
    BuyerType.INSTITUTION -> R.string.buyer_type_institution
    BuyerType.RESTAURANT -> R.string.buyer_type_restaurant
    BuyerType.RETAILER -> R.string.buyer_type_retailer
    BuyerType.WHOLESALER -> R.string.buyer_type_wholesaler
    BuyerType.OTHER -> R.string.buyer_type_other
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuyerPortalScreen(
    email: String,
    isEmailVerified: Boolean,
    defaultDisplayName: String,
    existingProfile: BuyerProfileDoc?,
    orders: List<BuyerOrderDoc>,
    notifications: List<BuyerNotificationDoc>,
    complaints: List<BuyerComplaintDoc>,
    paymentConfig: CompanyPaymentConfigDoc = CompanyPaymentConfigDoc(),
    invoices: List<FiscalInvoiceDoc> = emptyList(),
    receipts: List<PaymentReceiptDoc> = emptyList(),
    creditNotes: List<CreditNoteDoc> = emptyList(),
    paymentTransactions: List<PaymentTransactionDoc> = emptyList(),
    buyerAllocations: List<FarmerOrderAllocationDoc> = emptyList(),
    buyerPaymentClaims: List<PaymentClaimDoc> = emptyList(),
    initialTab: Int = 0,
    isBusy: Boolean,
    feedback: AccountActionFeedback?,
    onDismissFeedback: () -> Unit,
    onSaveProfile: (
        fullName: String,
        orgName: String,
        buyerType: BuyerType,
        phone: String,
        county: String,
    ) -> Unit,
    onSaveCompanyBankDetails: (bankName: String, accountName: String, accountNumber: String, branch: String) -> Unit = { _, _, _, _ -> },
    onSubmitPaymentClaim: (
        orderId: String,
        buyerName: String,
        channel: PaymentClaimChannel,
        amountKsh: Long,
        mpesaMsg: String?,
        chequeNum: String?,
        bankName: String?,
        acctNum: String?,
        branch: String?,
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onCancelRefusedAllocation: (FarmerOrderAllocationDoc) -> Unit = {},
    onSubmitProductReview: (authorName: String, listingId: String, listingName: String, orderId: String, rating: Int, comment: String) -> Unit = { _, _, _, _, _, _ -> },
    onRequestStkSandbox: (BuyerOrderDoc, String, Long) -> Unit = { _, _, _ -> },
    onSendVerificationEmail: () -> Unit = {},
    onFileComplaint: (orderId: String, category: ComplaintCategory, description: String) -> Unit,
    onMarkNotificationRead: (String) -> Unit,
    onMarkAllNotificationsRead: () -> Unit,
    onBackHome: () -> Unit,
    onSignOut: () -> Unit,
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var selectedOrderForDetail by remember { mutableStateOf<BuyerOrderDoc?>(null) }
    val unreadAlerts = notifications.count { !it.read }
    var fullName by remember(existingProfile?.userId, defaultDisplayName) {
        mutableStateOf(existingProfile?.fullName?.ifBlank { defaultDisplayName } ?: defaultDisplayName)
    }
    var organizationName by remember(existingProfile?.userId) {
        mutableStateOf(existingProfile?.organizationName ?: "")
    }
    var buyerType by remember(existingProfile?.userId) {
        mutableStateOf(existingProfile?.parsedBuyerType ?: BuyerType.INDIVIDUAL)
    }
    var buyerMenuExpanded by remember { mutableStateOf(false) }
    var phoneInput by remember(existingProfile?.userId) {
        mutableStateOf(existingProfile?.phoneE164 ?: "")
    }
    var county by remember(existingProfile?.userId) {
        mutableStateOf(existingProfile?.county?.ifBlank { "Nairobi" } ?: "Nairobi")
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            AccountTopBar(
                title = stringResource(R.string.buyer_portal_title),
                subtitle = stringResource(R.string.buyer_portal_subtitle),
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

                HonestNoticeBox(
                    text = stringResource(R.string.buyer_privacy_banner),
                    isWarning = false,
                )

                if (unreadAlerts > 0 && selectedTab != 3) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "$unreadAlerts new order alert(s)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            androidx.compose.material3.TextButton(
                                onClick = { selectedTab = 3 },
                                modifier = Modifier.testTag("buyer_view_alerts_button"),
                            ) {
                                Text("View Alerts")
                            }
                        }
                    }
                }

                ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text(stringResource(R.string.buyer_tab_profile)) },
                        modifier = Modifier.testTag("buyer_tab_profile"),
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("${stringResource(R.string.buyer_tab_orders)} (${orders.size})") },
                        modifier = Modifier.testTag("buyer_tab_orders"),
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Docs (${invoices.size + receipts.size})") },
                        modifier = Modifier.testTag("buyer_tab_docs"),
                    )
                    Tab(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        text = {
                            Text(
                                if (unreadAlerts > 0) "${stringResource(R.string.buyer_tab_alerts)} ($unreadAlerts)"
                                else stringResource(R.string.buyer_tab_alerts)
                            )
                        },
                        modifier = Modifier.testTag("buyer_tab_alerts"),
                    )
                    Tab(
                        selected = selectedTab == 4,
                        onClick = { selectedTab = 4 },
                        text = { Text("${stringResource(R.string.buyer_tab_disputes)} (${complaints.size})") },
                        modifier = Modifier.testTag("buyer_tab_disputes"),
                    )
                }

                if (selectedTab == 1) {
                    BuyerOrdersContent(
                        orders = orders,
                        paymentConfig = paymentConfig,
                        isBusy = isBusy,
                        onRequestStkSandbox = onRequestStkSandbox,
                        onOpenDocuments = { selectedTab = 2 },
                        onOrderClick = { selectedOrderForDetail = it },
                        onFileComplaint = onFileComplaint,
                    )
                } else if (selectedTab == 2) {
                    BuyerDocumentsContent(
                        invoices = invoices,
                        receipts = receipts,
                        creditNotes = creditNotes,
                        transactions = paymentTransactions,
                    )
                } else if (selectedTab == 3) {
                    BuyerNotificationsContent(
                        notifications = notifications,
                        onMarkRead = onMarkNotificationRead,
                        onMarkAllRead = onMarkAllNotificationsRead,
                    )
                } else if (selectedTab == 4) {
                    BuyerComplaintsContent(complaints = complaints)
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
                        androidx.compose.foundation.layout.Row(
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

                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text(stringResource(R.string.field_full_name)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("buyer_full_name_input"),
                        )

                        ExposedDropdownMenuBox(
                            expanded = buyerMenuExpanded,
                            onExpandedChange = { buyerMenuExpanded = !buyerMenuExpanded },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            OutlinedTextField(
                                value = stringResource(buyerType.labelRes()),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.field_buyer_type)) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = buyerMenuExpanded) },
                                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .testTag("buyer_type_dropdown"),
                            )
                            ExposedDropdownMenu(
                                expanded = buyerMenuExpanded,
                                onDismissRequest = { buyerMenuExpanded = false },
                                modifier = Modifier.background(MaterialTheme.colorScheme.surface),
                            ) {
                                BuyerType.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(option.labelRes())) },
                                        onClick = {
                                            buyerType = option
                                            buyerMenuExpanded = false
                                        },
                                    )
                                }
                            }
                        }

                        if (buyerType != BuyerType.INDIVIDUAL) {
                            OutlinedTextField(
                                value = organizationName,
                                onValueChange = { organizationName = it },
                                label = { Text(stringResource(R.string.field_org_optional)) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("buyer_org_input"),
                            )
                        }

                        OutlinedTextField(
                            value = phoneInput,
                            onValueChange = { phoneInput = it },
                            label = { Text(stringResource(R.string.farmer_phone_label)) },
                            placeholder = { Text("0722 111 222") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("buyer_phone_input"),
                        )

                        CountyDropdownField(
                            selectedCounty = county,
                            onCountySelected = { county = it },
                        )
                    }
                }

                Button(
                    onClick = {
                        onSaveProfile(fullName, organizationName, buyerType, phoneInput, county)
                    },
                    enabled = !isBusy,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("save_buyer_profile_button"),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Text(stringResource(R.string.action_save_buyer_profile))
                    }
                }

                BuyerCompanyBankDetailsCard(
                    profile = existingProfile,
                    isBusy = isBusy,
                    onSave = onSaveCompanyBankDetails,
                )

                OutlinedButton(
                    onClick = onBackHome,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("buyer_browse_marketplace_button"),
                ) {
                    Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_explore_marketplace))
                }
                }

                Spacer(Modifier.height(12.dp))
            }
        }
    }

    val activeDetailOrder = selectedOrderForDetail?.let { prev ->
        orders.firstOrNull { it.orderId == prev.orderId } ?: prev
    }
    if (activeDetailOrder != null) {
        BuyerOrderDetailDialog(
            order = activeDetailOrder,
            allocations = buyerAllocations,
            receipts = receipts,
            claims = buyerPaymentClaims,
            paymentConfig = paymentConfig,
            buyerProfile = existingProfile,
            isBusy = isBusy,
            onSubmitClaim = { orderId, channel, amountKsh, mpesaMsg, chequeNum, bankName, acctNum, branch ->
                onSubmitPaymentClaim(
                    orderId,
                    existingProfile?.fullName?.ifBlank { defaultDisplayName } ?: defaultDisplayName,
                    channel,
                    amountKsh,
                    mpesaMsg,
                    chequeNum,
                    bankName,
                    acctNum,
                    branch,
                )
            },
            onCancelRefusedAllocation = onCancelRefusedAllocation,
            onSubmitProductReview = { listingId, listingName, orderId, rating, comment ->
                onSubmitProductReview(
                    existingProfile?.fullName?.ifBlank { defaultDisplayName } ?: defaultDisplayName,
                    listingId,
                    listingName,
                    orderId,
                    rating,
                    comment,
                )
            },
            onDismiss = { selectedOrderForDetail = null },
        )
    }
}
