package com.example.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firestore.AdminAccessProfile
import com.example.data.firestore.AdminBatchDoc
import com.example.data.firestore.AdminAuditLogDoc
import com.example.data.firestore.AdminEmailQueueDoc
import com.example.data.firestore.AdminReportSettingsDoc
import com.example.data.firestore.AdminReportSnapshotDoc
import com.example.data.firestore.BackendIntegration
import com.example.data.firestore.BankWebhookEventDoc
import com.example.data.firestore.IntegrationConfigDoc
import com.example.data.firestore.PlatformConfigDoc
import com.example.data.firestore.BatchContributionDoc
import com.example.data.firestore.BuyerComplaintDoc
import com.example.data.firestore.BuyerOrderDoc
import com.example.data.firestore.BuyerProfileDoc
import com.example.data.firestore.CompanyPaymentConfigDoc
import com.example.data.firestore.ComplaintStatus
import com.example.data.firestore.CreditNoteDoc
import com.example.data.firestore.FarmerApprovalStatus
import com.example.data.firestore.FarmerOrderAllocationDoc
import com.example.data.firestore.FarmerProfileDoc
import com.example.data.firestore.FarmerSubmissionDoc
import com.example.data.firestore.FiscalInvoiceDoc
import com.example.data.firestore.OrderFulfillmentStatus
import com.example.data.firestore.PaymentChannel
import com.example.data.firestore.PaymentClaimDoc
import com.example.data.firestore.PaymentReceiptDoc
import com.example.data.firestore.PaymentTransactionDoc
import com.example.data.firestore.PublicCatalogDoc
import com.example.data.firestore.StaffDuty
import com.example.data.firestore.StaffMemberDoc
import com.example.data.firestore.SupportStatus
import com.example.data.firestore.SupportTicketDoc
import com.example.data.firestore.TaxFilingDateDoc
import com.example.data.firestore.UserAccountDoc
import com.example.domain.analytics.EveningReportSummary
import com.example.domain.analytics.MonthlyReportSummary
import com.example.domain.model.BatchExpenses
import com.example.domain.model.ProduceCategory
import com.example.domain.model.ProduceGrade
import com.example.domain.pricing.BatchPricingBreakdown
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.FreshGreen

private enum class AdminTabKey(val testTag: String) {
    FARMERS("admin_tab_farmers"),
    BUYERS("admin_tab_buyers"),
    SUBMISSIONS("admin_tab_submissions"),
    PRICING("admin_tab_pricing"),
    ORDERS("admin_tab_orders"),
    PAYMENTS("admin_tab_payments"),
    DISPUTES("admin_tab_disputes"),
    REPORTS("admin_tab_reports"),
    SUPPORT("admin_tab_support"),
    STAFF("admin_tab_staff"),
    PLATFORM("admin_tab_platform"),
}

@Composable
fun AdminPortalScreen(
    adminEmail: String,
    adminAccess: AdminAccessProfile = AdminAccessProfile(isSuperAdmin = true),
    farmers: List<FarmerProfileDoc>,
    buyers: List<BuyerProfileDoc>,
    submissions: List<FarmerSubmissionDoc>,
    batches: List<AdminBatchDoc>,
    orders: List<BuyerOrderDoc>,
    complaints: List<BuyerComplaintDoc>,
    paymentConfig: CompanyPaymentConfigDoc = CompanyPaymentConfigDoc(),
    paymentTransactions: List<PaymentTransactionDoc> = emptyList(),
    invoices: List<FiscalInvoiceDoc> = emptyList(),
    receipts: List<PaymentReceiptDoc> = emptyList(),
    creditNotes: List<CreditNoteDoc> = emptyList(),
    bankEvents: List<BankWebhookEventDoc> = emptyList(),
    staffMembers: List<StaffMemberDoc> = emptyList(),
    signedInUsers: List<UserAccountDoc> = emptyList(),
    defaultTargetMarginPercent: Double,
    isBusy: Boolean,
    feedback: AccountActionFeedback?,
    onDismissFeedback: () -> Unit,
    onApproveFarmer: (FarmerProfileDoc) -> Unit,
    onRejectFarmer: (FarmerProfileDoc, String) -> Unit,
    onToggleBuyerPayAfterDelivery: (buyerUid: String, allowed: Boolean) -> Unit = { _, _ -> },
    onAcceptSubmission: (FarmerSubmissionDoc, String, String) -> Unit,
    onRejectSubmission: (String, String) -> Unit,
    onRecordPayment: (FarmerSubmissionDoc, String, String) -> Unit,
    onSaveDefaultMargin: (String) -> Unit,
    onSaveBatchPricing: (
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
    onUpdateOrder: (
        order: BuyerOrderDoc,
        newStatus: OrderFulfillmentStatus,
        note: String,
        markPaid: Boolean,
        paymentRef: String?,
        restoreStock: Boolean,
    ) -> Unit,
    onResolveComplaint: (BuyerComplaintDoc, ComplaintStatus, String) -> Unit,
    onSavePaymentConfig: (String, String, String, String, String, String, String, Boolean) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onRecordConfirmedOrderPayment: (BuyerOrderDoc, PaymentChannel, String, String, Boolean) -> Unit = { _, _, _, _, _ -> },
    onRecordFailedCallback: (BuyerOrderDoc, String, String) -> Unit = { _, _, _ -> },
    onIssueCreditNote: (FiscalInvoiceDoc, String, String, Int) -> Unit = { _, _, _, _ -> },
    onCheckEtimsStatus: (String) -> Unit = {},
    onMatchBankDeposit: (BankWebhookEventDoc, BuyerOrderDoc) -> Unit = { _, _ -> },
    reportSettings: AdminReportSettingsDoc = AdminReportSettingsDoc(),
    auditLogs: List<AdminAuditLogDoc> = emptyList(),
    savedReports: List<AdminReportSnapshotDoc> = emptyList(),
    emailQueue: List<AdminEmailQueueDoc> = emptyList(),
    eveningAiState: AiExplanationState = AiExplanationState.Idle,
    monthlyAiState: AiExplanationState = AiExplanationState.Idle,
    onExplainEveningReport: (EveningReportSummary) -> Unit = {},
    onExplainMonthlyReport: (MonthlyReportSummary) -> Unit = {},
    onQueueCeoEmail: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onSaveReportSnapshot: (String, String, String, String, String?) -> Unit = { _, _, _, _, _ -> },
    onSaveReportSettings: (String, Int, Int, Boolean, List<TaxFilingDateDoc>) -> Unit = { _, _, _, _, _ -> },
    supportTickets: List<SupportTicketDoc> = emptyList(),
    onRespondSupportTicket: (String, SupportStatus, String) -> Unit = { _, _, _ -> },
    onAppointOrUpdateStaff: (String, String, String, String, Set<StaffDuty>, Boolean, Boolean) -> Unit = { _, _, _, _, _, _, _ -> },
    onToggleStaffActive: (StaffMemberDoc, Boolean) -> Unit = { _, _ -> },
    platformConfig: PlatformConfigDoc = PlatformConfigDoc(),
    integrationConfigs: Map<String, IntegrationConfigDoc> = emptyMap(),
    onToggleLiveMode: (Boolean) -> Unit = {},
    onSaveVaultEndpoint: (String) -> Unit = {},
    onSaveIntegration: (BackendIntegration, String, String, Boolean, Map<String, String>, Map<String, String>) -> Unit = { _, _, _, _, _, _ -> },
    catalogProducts: List<PublicCatalogDoc> = emptyList(),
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
    allAllocations: List<FarmerOrderAllocationDoc> = emptyList(),
    allPaymentClaims: List<PaymentClaimDoc> = emptyList(),
    pickupOutlets: List<com.example.data.firestore.PickupOutletDoc> = emptyList(),
    onSavePickupOutlet: (existingId: String?, name: String, county: String, address: String, hours: String, phone: String?, active: Boolean) -> Unit = { _, _, _, _, _, _, _ -> },
    onDeletePickupOutlet: (outletId: String, name: String) -> Unit = { _, _ -> },
    onMarkAllocationPayoutPaid: (FarmerOrderAllocationDoc, String, String, String) -> Unit = { _, _, _, _ -> },
    onRelabelOrderPaymentStatus: (BuyerOrderDoc, Boolean, String, String) -> Unit = { _, _, _, _ -> },
    onReviewPaymentClaim: (PaymentClaimDoc, Boolean, String) -> Unit = { _, _, _ -> },
    onToggleSmsNotifications: (Boolean) -> Unit = {},
    onBackHome: () -> Unit,
    onSignOut: () -> Unit,
) {
    val allowedTabs = remember(adminAccess) {
        buildList {
            if (adminAccess.hasDuty(StaffDuty.FARMER_VERIFICATION)) add(AdminTabKey.FARMERS)
            if (adminAccess.hasDuty(StaffDuty.PAYMENTS_AND_BILLING) || adminAccess.hasDuty(StaffDuty.ORDERS_AND_DISPATCH) || adminAccess.hasDuty(StaffDuty.ANALYTICS_AND_REPORTS)) {
                add(AdminTabKey.BUYERS)
            }
            if (adminAccess.hasDuty(StaffDuty.STOCK_AND_PRICING)) {
                add(AdminTabKey.SUBMISSIONS)
                add(AdminTabKey.PRICING)
            }
            if (adminAccess.hasDuty(StaffDuty.ORDERS_AND_DISPATCH)) add(AdminTabKey.ORDERS)
            if (adminAccess.hasDuty(StaffDuty.PAYMENTS_AND_BILLING)) add(AdminTabKey.PAYMENTS)
            if (adminAccess.hasDuty(StaffDuty.ORDERS_AND_DISPATCH)) add(AdminTabKey.DISPUTES)
            if (adminAccess.hasDuty(StaffDuty.ANALYTICS_AND_REPORTS)) add(AdminTabKey.REPORTS)
            if (adminAccess.hasDuty(StaffDuty.SUPPORT_AND_EXTENSION)) add(AdminTabKey.SUPPORT)
            if (adminAccess.isSuperAdmin) {
                add(AdminTabKey.STAFF)
                add(AdminTabKey.PLATFORM)
            }
        }
    }
    var selectedTab by remember(allowedTabs) { mutableIntStateOf(0) }
    val safeSelectedIdx = selectedTab.coerceIn(0, (allowedTabs.size - 1).coerceAtLeast(0))
    val activeTab = allowedTabs.getOrNull(safeSelectedIdx)
    var statusFilter by remember { mutableStateOf<FarmerApprovalStatus?>(null) }
    var farmerToReject by remember { mutableStateOf<FarmerProfileDoc?>(null) }
    var rejectReason by remember { mutableStateOf("") }

    val pendingCount = farmers.count { it.approvalStatus == FarmerApprovalStatus.PENDING }
    val approvedCount = farmers.count { it.approvalStatus == FarmerApprovalStatus.APPROVED }
    val rejectedCount = farmers.count { it.approvalStatus == FarmerApprovalStatus.REJECTED }

    val filteredFarmers = remember(farmers, statusFilter) {
        if (statusFilter == null) farmers else farmers.filter { it.approvalStatus == statusFilter }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            AccountTopBar(
                title = stringResource(R.string.admin_portal_title),
                subtitle = adminEmail,
                showSignOut = true,
                onBackClick = onBackHome,
                onSignOutClick = onSignOut,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Spacer(Modifier.height(4.dp))
                Column(
                    modifier = Modifier.widthIn(max = 760.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = if (adminAccess.isSuperAdmin) {
                                            "SUPER ADMIN / CEO CONSOLE"
                                        } else {
                                            "DUTY-LOCKED STAFF • ${adminAccess.staffMember?.jobTitle?.uppercase() ?: "STAFF"}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Surface(
                                        color = com.example.ui.theme.FreshGreenContainer,
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier.testTag("admin_live_sync_badge"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .background(FreshGreen, CircleShape)
                                            )
                                            Text(
                                                text = "Live Sync",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = com.example.ui.theme.OnFreshGreenContainer,
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = if (adminAccess.isSuperAdmin) {
                                        stringResource(R.string.admin_portal_subtitle)
                                    } else {
                                        "Granted duties: ${adminAccess.effectiveDuties.joinToString(", ") { it.shortLabel }}. All other areas are locked."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }

                    if (feedback != null) {
                        FeedbackBanner(feedback = feedback, onDismiss = onDismissFeedback)
                    }

                    // Summary KPIs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatCard(label = stringResource(R.string.admin_stat_pending), value = pendingCount, modifier = Modifier.weight(1f))
                        StatCard(label = stringResource(R.string.admin_stat_approved), value = approvedCount, modifier = Modifier.weight(1f))
                        StatCard(label = stringResource(R.string.admin_stat_rejected), value = rejectedCount, modifier = Modifier.weight(1f))
                        StatCard(label = stringResource(R.string.admin_stat_buyers), value = buyers.size, modifier = Modifier.weight(1f))
                    }

                    if (allowedTabs.isNotEmpty()) {
                        ScrollableTabRow(selectedTabIndex = safeSelectedIdx, edgePadding = 0.dp) {
                            allowedTabs.forEachIndexed { index, tabKey ->
                                val label = when (tabKey) {
                                    AdminTabKey.FARMERS -> "${stringResource(R.string.admin_tab_farmers)} (${farmers.size})"
                                    AdminTabKey.BUYERS -> "${stringResource(R.string.admin_tab_buyers)} (${buyers.size})"
                                    AdminTabKey.SUBMISSIONS -> "${stringResource(R.string.admin_tab_submissions)} (${submissions.size})"
                                    AdminTabKey.PRICING -> stringResource(R.string.admin_tab_pricing)
                                    AdminTabKey.ORDERS -> "${stringResource(R.string.admin_tab_orders)} (${orders.size})"
                                    AdminTabKey.PAYMENTS -> "Payments (${receipts.size})"
                                    AdminTabKey.DISPUTES -> "${stringResource(R.string.admin_tab_disputes)} (${complaints.size})"
                                    AdminTabKey.REPORTS -> "Reports & AI"
                                    AdminTabKey.SUPPORT -> "Support (${supportTickets.size})"
                                    AdminTabKey.STAFF -> "Staff & Duties (${staffMembers.size})"
                                    AdminTabKey.PLATFORM -> "Go-Live & API Keys"
                                }
                                Tab(
                                    selected = safeSelectedIdx == index,
                                    onClick = { selectedTab = index },
                                    text = { Text(label) },
                                    modifier = Modifier.testTag(tabKey.testTag),
                                )
                            }
                        }
                    }

                    if (activeTab == AdminTabKey.FARMERS) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = statusFilter == null,
                                onClick = { statusFilter = null },
                                label = { Text(stringResource(R.string.admin_filter_all)) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                            FilterChip(
                                selected = statusFilter == FarmerApprovalStatus.PENDING,
                                onClick = { statusFilter = FarmerApprovalStatus.PENDING },
                                label = { Text(stringResource(R.string.admin_filter_pending)) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                            FilterChip(
                                selected = statusFilter == FarmerApprovalStatus.APPROVED,
                                onClick = { statusFilter = FarmerApprovalStatus.APPROVED },
                                label = { Text(stringResource(R.string.admin_filter_approved)) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                            FilterChip(
                                selected = statusFilter == FarmerApprovalStatus.REJECTED,
                                onClick = { statusFilter = FarmerApprovalStatus.REJECTED },
                                label = { Text(stringResource(R.string.admin_filter_rejected)) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                }
            }

            if (activeTab == AdminTabKey.FARMERS) {
                if (signedInUsers.isNotEmpty()) {
                    item {
                        Column(modifier = Modifier.widthIn(max = 760.dp)) {
                            AdminSignedInAccountsCard(signedInUsers = signedInUsers)
                        }
                    }
                }
                if (filteredFarmers.isEmpty()) {
                    item {
                        EmptyListNotice(
                            text = stringResource(R.string.admin_empty_farmers),
                            modifier = Modifier.widthIn(max = 760.dp),
                        )
                    }
                } else {
                    items(filteredFarmers, key = { it.id.ifBlank { it.userId } }) { farmer ->
                        AdminFarmerCard(
                            farmer = farmer,
                            isBusy = isBusy,
                            onApprove = { onApproveFarmer(farmer) },
                            onRejectClick = {
                                rejectReason = farmer.rejectionReason.orEmpty()
                                farmerToReject = farmer
                            },
                            modifier = Modifier.widthIn(max = 760.dp),
                        )
                    }
                }
            } else if (activeTab == AdminTabKey.BUYERS) {
                if (buyers.isEmpty()) {
                    item {
                        EmptyListNotice(
                            text = stringResource(R.string.admin_empty_buyers),
                            modifier = Modifier.widthIn(max = 760.dp),
                        )
                    }
                } else {
                    items(buyers, key = { it.id.ifBlank { it.userId } }) { buyer ->
                        AdminBuyerCard(
                            buyer = buyer,
                            isBusy = isBusy,
                            onTogglePayAfterDelivery = { allowed ->
                                onToggleBuyerPayAfterDelivery(buyer.userId, allowed)
                            },
                            modifier = Modifier.widthIn(max = 760.dp),
                        )
                    }
                }
            } else if (activeTab == AdminTabKey.SUBMISSIONS) {
                item {
                    AdminSubmissionsContent(
                        submissions = submissions,
                        isBusy = isBusy,
                        onAcceptSubmission = onAcceptSubmission,
                        onRejectSubmission = onRejectSubmission,
                        onRecordPayment = onRecordPayment,
                        modifier = Modifier.widthIn(max = 760.dp),
                    )
                }
            } else if (activeTab == AdminTabKey.PRICING) {
                item {
                    Column(
                        modifier = Modifier.widthIn(max = 760.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AdminPickupOutletsCard(
                            outlets = pickupOutlets,
                            isBusy = isBusy,
                            onSaveOutlet = onSavePickupOutlet,
                            onDeleteOutlet = onDeletePickupOutlet,
                        )
                        AdminStockPricingContent(
                            submissions = submissions,
                            savedBatches = batches,
                            orders = orders,
                            catalogProducts = catalogProducts,
                            isSuperAdmin = adminAccess.isSuperAdmin,
                            defaultTargetMarginPercent = defaultTargetMarginPercent,
                            isBusy = isBusy,
                            onSaveManagedProduct = onSaveManagedProduct,
                            onDeleteManagedProduct = onDeleteManagedProduct,
                            onSetProductVerificationStatus = onSetProductVerificationStatus,
                            onSaveDefaultMargin = onSaveDefaultMargin,
                            onSaveBatch = onSaveBatchPricing,
                        )
                    }
                }
            } else if (activeTab == AdminTabKey.ORDERS) {
                item {
                    Column(
                        modifier = Modifier.widthIn(max = 760.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AdminAllocationsAndPayoutsCard(
                            orders = orders,
                            allocations = allAllocations,
                            isBusy = isBusy,
                            onMarkPayoutPaid = onMarkAllocationPayoutPaid,
                            onRelabelOrder = onRelabelOrderPaymentStatus,
                        )
                        AdminOrdersContent(
                            orders = orders,
                            batches = batches,
                            allocations = allAllocations,
                            isBusy = isBusy,
                            onUpdateOrder = onUpdateOrder,
                        )
                    }
                }
            } else if (activeTab == AdminTabKey.PAYMENTS) {
                item {
                    Column(
                        modifier = Modifier.widthIn(max = 760.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AccountantFinancialLedgerCard(
                            orders = orders,
                            allocations = allAllocations,
                        )
                        AdminPaymentClaimsCard(
                            claims = allPaymentClaims,
                            isBusy = isBusy,
                            onReviewClaim = onReviewPaymentClaim,
                        )
                        AdminPaymentsContent(
                            config = paymentConfig,
                            orders = orders,
                            transactions = paymentTransactions,
                            invoices = invoices,
                            receipts = receipts,
                            creditNotes = creditNotes,
                            bankEvents = bankEvents,
                            isBusy = isBusy,
                            onSaveConfig = onSavePaymentConfig,
                            onRecordConfirmedPayment = onRecordConfirmedOrderPayment,
                            onRecordFailedCallback = onRecordFailedCallback,
                            onIssueCreditNote = onIssueCreditNote,
                            onCheckEtimsStatus = onCheckEtimsStatus,
                            onMatchDepositToOrder = onMatchBankDeposit,
                        )
                    }
                }
            } else if (activeTab == AdminTabKey.DISPUTES) {
                item {
                    AdminDisputesContent(
                        complaints = complaints,
                        isBusy = isBusy,
                        onResolveComplaint = onResolveComplaint,
                        modifier = Modifier.widthIn(max = 760.dp),
                    )
                }
            } else if (activeTab == AdminTabKey.REPORTS) {
                item {
                    Column(
                        modifier = Modifier.widthIn(max = 760.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AccountantFinancialLedgerCard(
                            orders = orders,
                            allocations = allAllocations,
                        )
                        AdminAnalyticsContent(
                            adminEmail = adminEmail,
                            buyers = buyers,
                            submissions = submissions,
                            batches = batches,
                            orders = orders,
                            transactions = paymentTransactions,
                            receipts = receipts,
                            creditNotes = creditNotes,
                            reportSettings = reportSettings,
                            auditLogs = auditLogs,
                            savedReports = savedReports,
                            emailQueue = emailQueue,
                            eveningAiState = eveningAiState,
                            monthlyAiState = monthlyAiState,
                            isBusy = isBusy,
                            onExplainEvening = onExplainEveningReport,
                            onExplainMonthly = onExplainMonthlyReport,
                            onQueueCeoEmail = onQueueCeoEmail,
                            onSaveReportSnapshot = onSaveReportSnapshot,
                            onSaveReportSettings = onSaveReportSettings,
                        )
                    }
                }
            } else if (activeTab == AdminTabKey.SUPPORT) {
                item {
                    Column(modifier = Modifier.widthIn(max = 760.dp)) {
                        AdminSupportContent(
                            tickets = supportTickets,
                            isBusy = isBusy,
                            onRespondTicket = onRespondSupportTicket,
                        )
                    }
                }
            } else if (activeTab == AdminTabKey.STAFF && adminAccess.isSuperAdmin) {
                item {
                    Column(modifier = Modifier.widthIn(max = 760.dp)) {
                        AdminStaffContent(
                            superAdminEmail = adminEmail,
                            staffMembers = staffMembers,
                            signedInUsers = signedInUsers,
                            isBusy = isBusy,
                            onAppointOrUpdateStaff = onAppointOrUpdateStaff,
                            onToggleStaffActive = onToggleStaffActive,
                        )
                    }
                }
            } else if (activeTab == AdminTabKey.PLATFORM && adminAccess.isSuperAdmin) {
                item {
                    Column(modifier = Modifier.widthIn(max = 760.dp)) {
                        AdminPlatformControlContent(
                            platformConfig = platformConfig,
                            integrationConfigs = integrationConfigs,
                            isBusy = isBusy,
                            onToggleLiveMode = onToggleLiveMode,
                            onToggleSmsNotifications = onToggleSmsNotifications,
                            paymentConfig = paymentConfig,
                            onSavePaymentConfig = onSavePaymentConfig,
                            onSaveVaultEndpoint = onSaveVaultEndpoint,
                            onSaveIntegration = onSaveIntegration,
                        )
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .padding(vertical = 12.dp),
                ) {
                    HonestNoticeBox(
                        text = stringResource(R.string.admin_add_staff_note),
                        isWarning = false,
                    )
                }
            }
        }
    }

    val target = farmerToReject
    if (target != null) {
        AlertDialog(
            onDismissRequest = { farmerToReject = null },
            title = { Text(stringResource(R.string.admin_reject_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.admin_reject_dialog_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = rejectReason,
                        onValueChange = { rejectReason = it },
                        placeholder = { Text(stringResource(R.string.admin_reject_reason_hint)) },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_reject_reason_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRejectFarmer(target, rejectReason)
                        farmerToReject = null
                    },
                    enabled = rejectReason.trim().length >= 3 && !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = BelowCostRed),
                    modifier = Modifier.testTag("admin_confirm_reject_button"),
                ) {
                    Text(stringResource(R.string.admin_confirm_reject))
                }
            },
            dismissButton = {
                TextButton(onClick = { farmerToReject = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun StatCard(label: String, value: Int, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AdminFarmerCard(
    farmer: FarmerProfileDoc,
    isBusy: Boolean,
    onApprove: () -> Unit,
    onRejectClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("admin_farmer_card_${farmer.userId}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = farmer.fullName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${farmer.farmName} • ${farmer.county}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ApprovalStatusPill(farmer.approvalStatus)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                VerificationBadge(
                    verified = farmer.emailVerified,
                    label = if (farmer.emailVerified) "Email verified" else "Email pending",
                )
                VerificationBadge(
                    verified = farmer.phoneVerified,
                    label = if (farmer.phoneVerified) "Phone SMS verified" else "Phone pending",
                )
            }

            Text(
                text = "${farmer.email} • ${farmer.phoneE164}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "${farmer.farmSizeAcres} acres • ${farmer.primaryProduce}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "ID: ${farmer.idDocumentRef ?: "None"} (${farmer.idDocumentStatus})  |  Farm photo: ${farmer.farmPhotoRef ?: "None"} (${farmer.farmPhotoStatus})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (!farmer.rejectionReason.isNullOrBlank()) {
                Text(
                    text = "Rejection reason: ${farmer.rejectionReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = BelowCostRed,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onApprove,
                    enabled = !isBusy && farmer.approvalStatus != FarmerApprovalStatus.APPROVED,
                    colors = ButtonDefaults.buttonColors(containerColor = FreshGreen),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_approve_button_${farmer.userId}"),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_approve))
                }
                OutlinedButton(
                    onClick = onRejectClick,
                    enabled = !isBusy,
                    border = BorderStroke(1.dp, BelowCostRed),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = BelowCostRed),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_reject_button_${farmer.userId}"),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_reject))
                }
            }
        }
    }
}

@Composable
private fun AdminBuyerCard(
    buyer: BuyerProfileDoc,
    isBusy: Boolean = false,
    onTogglePayAfterDelivery: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = buyer.fullName, style = MaterialTheme.typography.titleMedium)
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = stringResource(buyer.parsedBuyerType.labelRes()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            if (!buyer.organizationName.isNullOrBlank()) {
                Text(text = buyer.organizationName, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                text = "${buyer.email} • ${buyer.phoneE164} • ${buyer.county}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Qualified for Pay After Delivery",
                    style = MaterialTheme.typography.bodySmall,
                )
                androidx.compose.material3.Switch(
                    checked = buyer.allowPayAfterDelivery,
                    onCheckedChange = onTogglePayAfterDelivery,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("toggle_pad_${buyer.userId}"),
                )
            }
        }
    }
}

@Composable
private fun EmptyListNotice(text: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(24.dp),
        )
    }
}
