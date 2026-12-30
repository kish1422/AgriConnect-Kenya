package com.example.ui.account

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.ReportAiExplainer
import com.example.data.auth.linkVerifiedPhoneCredential
import com.example.data.auth.sendCurrentUserVerificationEmail
import com.example.data.auth.startPhoneSmsVerification
import com.example.data.firestore.AccountRepository
import com.example.data.firestore.AdminAuditLogDoc
import com.example.data.firestore.AdminBatchDoc
import com.example.data.firestore.AdminEmailQueueDoc
import com.example.data.firestore.AdminReportSettingsDoc
import com.example.data.firestore.AdminReportSnapshotDoc
import com.example.data.firestore.BatchContributionDoc
import com.example.data.firestore.BuyerComplaintDoc
import com.example.data.firestore.BuyerNotificationDoc
import com.example.data.firestore.BuyerOrderDoc
import com.example.data.firestore.BuyerProfileDoc
import com.example.data.firestore.CompanyPaymentConfigDoc
import com.example.data.firestore.ComplaintCategory
import com.example.data.firestore.ComplaintStatus
import com.example.data.firestore.CreditNoteDoc
import com.example.data.firestore.DocumentUploadStatus
import com.example.data.firestore.FarmerApprovalStatus
import com.example.data.firestore.FarmerProfileDoc
import com.example.data.firestore.FarmerSubmissionDoc
import com.example.data.firestore.FiscalInvoiceDoc
import com.example.data.firestore.OrderFulfillmentStatus
import com.example.data.firestore.OrderRepository
import com.example.data.firestore.PaymentChannel
import com.example.data.firestore.PaymentReceiptDoc
import com.example.data.firestore.PaymentRepository
import com.example.data.firestore.PaymentTransactionDoc
import com.example.data.firestore.AdminAccessProfile
import com.example.data.firestore.BackendIntegration
import com.example.data.firestore.BankWebhookEventDoc
import com.example.data.firestore.IntegrationConfigDoc
import com.example.data.firestore.PlatformConfigDoc
import com.example.data.firestore.PlatformConfigRepository
import com.example.data.firestore.PublicCatalogDoc
import com.example.data.firestore.ReportRepository
import com.example.data.firestore.SelectableRole
import com.example.data.firestore.VaultSaveResult
import com.example.data.firestore.StaffDuty
import com.example.data.firestore.StaffMemberDoc
import com.example.data.firestore.StaffRepository
import com.example.data.firestore.SupportRepository
import com.example.data.firestore.SupportStatus
import com.example.data.firestore.SupportTicketDoc
import com.example.data.firestore.TaxFilingDateDoc
import com.example.data.firestore.TradeRepository
import com.example.data.firestore.UserAccountDoc
import com.example.data.firestore.FarmerOrderAllocationDoc
import com.example.data.firestore.NotificationOutboxDoc
import com.example.data.firestore.OutletAndReviewRepository
import com.example.data.firestore.PaymentClaimChannel
import com.example.data.firestore.PaymentClaimDoc
import com.example.data.firestore.PickupOutletDoc
import com.example.domain.analytics.AnalyticsEngine
import com.example.domain.analytics.EveningReportSummary
import com.example.domain.analytics.MonthlyReportSummary
import com.example.domain.model.BatchExpenses
import com.example.domain.model.BuyerType
import com.example.domain.model.ProduceCategory
import com.example.domain.model.ProduceGrade
import com.example.domain.pricing.BatchPricingBreakdown
import com.example.domain.util.KenyaFormatters
import com.google.firebase.Firebase
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SmsVerificationUiState {
    data object Idle : SmsVerificationUiState
    data object Sending : SmsVerificationUiState
    data class CodeSent(val verificationId: String, val phoneE164: String) : SmsVerificationUiState
    data object Verifying : SmsVerificationUiState
    data class Verified(val phoneE164: String) : SmsVerificationUiState
    data class Error(val message: String, val providerNotConfigured: Boolean) : SmsVerificationUiState
}

sealed interface PortalDataState {
    data object Loading : PortalDataState
    data class Ready(
        val isAdmin: Boolean,
        val userAccount: UserAccountDoc?,
        val farmerProfile: FarmerProfileDoc?,
        val buyerProfile: BuyerProfileDoc?,
        val allFarmers: List<FarmerProfileDoc>,
        val allBuyers: List<BuyerProfileDoc>,
        val mySubmissions: List<FarmerSubmissionDoc> = emptyList(),
        val allSubmissions: List<FarmerSubmissionDoc> = emptyList(),
        val adminBatches: List<AdminBatchDoc> = emptyList(),
        val defaultTargetMarginPercent: Double = 20.0,
        val buyerOrders: List<BuyerOrderDoc> = emptyList(),
        val buyerNotifications: List<BuyerNotificationDoc> = emptyList(),
        val buyerComplaints: List<BuyerComplaintDoc> = emptyList(),
        val allOrders: List<BuyerOrderDoc> = emptyList(),
        val allComplaints: List<BuyerComplaintDoc> = emptyList(),
        val paymentConfig: CompanyPaymentConfigDoc = CompanyPaymentConfigDoc(),
        val buyerTransactions: List<PaymentTransactionDoc> = emptyList(),
        val buyerInvoices: List<FiscalInvoiceDoc> = emptyList(),
        val buyerReceipts: List<PaymentReceiptDoc> = emptyList(),
        val buyerCreditNotes: List<CreditNoteDoc> = emptyList(),
        val allTransactions: List<PaymentTransactionDoc> = emptyList(),
        val allInvoices: List<FiscalInvoiceDoc> = emptyList(),
        val allReceipts: List<PaymentReceiptDoc> = emptyList(),
        val allCreditNotes: List<CreditNoteDoc> = emptyList(),
        val reportSettings: AdminReportSettingsDoc = AdminReportSettingsDoc(),
        val auditLogs: List<AdminAuditLogDoc> = emptyList(),
        val savedReports: List<AdminReportSnapshotDoc> = emptyList(),
        val emailQueue: List<AdminEmailQueueDoc> = emptyList(),
        val supportTickets: List<SupportTicketDoc> = emptyList(),
        val adminAccess: AdminAccessProfile = AdminAccessProfile(),
        val staffMembers: List<StaffMemberDoc> = emptyList(),
        val signedInUsers: List<UserAccountDoc> = emptyList(),
        val bankEvents: List<BankWebhookEventDoc> = emptyList(),
        val platformConfig: PlatformConfigDoc = PlatformConfigDoc(),
        val integrationConfigs: Map<String, IntegrationConfigDoc> = emptyMap(),
        val catalogProducts: List<PublicCatalogDoc> = emptyList(),
        val myCatalogListings: List<PublicCatalogDoc> = emptyList(),
        val farmerAllocations: List<FarmerOrderAllocationDoc> = emptyList(),
        val buyerAllocations: List<FarmerOrderAllocationDoc> = emptyList(),
        val allAllocations: List<FarmerOrderAllocationDoc> = emptyList(),
        val buyerPaymentClaims: List<PaymentClaimDoc> = emptyList(),
        val allPaymentClaims: List<PaymentClaimDoc> = emptyList(),
        val pickupOutlets: List<PickupOutletDoc> = emptyList(),
        val farmerNotifications: List<NotificationOutboxDoc> = emptyList(),
    ) : PortalDataState
    data class Error(val message: String) : PortalDataState
}

data class AccountActionFeedback(
    val message: String,
    val isError: Boolean,
)

class AccountViewModel(
    private val repository: AccountRepository,
    private val tradeRepository: TradeRepository,
    private val orderRepository: OrderRepository,
    private val paymentRepository: PaymentRepository,
    private val reportRepository: ReportRepository,
    private val supportRepository: SupportRepository,
    private val staffRepository: StaffRepository,
    private val platformConfigRepository: PlatformConfigRepository,
    private val outletAndReviewRepository: OutletAndReviewRepository? = null,
    private val reportAiExplainer: ReportAiExplainer = ReportAiExplainer(),
    val currentUserId: String,
) : ViewModel() {

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _feedback = MutableStateFlow<AccountActionFeedback?>(null)
    val feedback: StateFlow<AccountActionFeedback?> = _feedback.asStateFlow()

    private val _eveningAiState = MutableStateFlow<AiExplanationState>(AiExplanationState.Idle)
    val eveningAiState: StateFlow<AiExplanationState> = _eveningAiState.asStateFlow()

    private val _monthlyAiState = MutableStateFlow<AiExplanationState>(AiExplanationState.Idle)
    val monthlyAiState: StateFlow<AiExplanationState> = _monthlyAiState.asStateFlow()

    private val _smsState = MutableStateFlow<SmsVerificationUiState>(
        Firebase.auth.currentUser?.phoneNumber?.takeIf { it.isNotBlank() }?.let {
            SmsVerificationUiState.Verified(it)
        } ?: SmsVerificationUiState.Idle
    )
    val smsState: StateFlow<SmsVerificationUiState> = _smsState.asStateFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val portalState: StateFlow<PortalDataState> = combine(
        repository.observeIsAdmin(currentUserId),
        staffRepository.observeMyStaffMember(currentUserId),
        repository.observeUserAccount(currentUserId),
        repository.observeFarmerProfile(currentUserId),
        repository.observeBuyerProfile(currentUserId),
    ) { isSuperAdmin, staffMember, account, farmer, buyer ->
        IdentityBundle(AdminAccessProfile(isSuperAdmin, staffMember), account, farmer, buyer)
    }.flatMapLatest { (access, account, farmer, buyer) ->
        if (access.isLockedNoDuties) {
            flowOf(
                PortalDataState.Ready(
                    isAdmin = false,
                    userAccount = account,
                    farmerProfile = farmer,
                    buyerProfile = buyer,
                    allFarmers = emptyList(),
                    allBuyers = emptyList(),
                    adminAccess = access,
                ) as PortalDataState
            )
        } else if (access.isActiveStaffOrAdmin) {
            val canVerifyFarmers = access.hasDuty(StaffDuty.FARMER_VERIFICATION)
            val canStockPricing = access.hasDuty(StaffDuty.STOCK_AND_PRICING)
            val canOrders = access.hasDuty(StaffDuty.ORDERS_AND_DISPATCH)
            val canPayments = access.hasDuty(StaffDuty.PAYMENTS_AND_BILLING)
            val canAnalytics = access.hasDuty(StaffDuty.ANALYTICS_AND_REPORTS)
            val canSupport = access.hasDuty(StaffDuty.SUPPORT_AND_EXTENSION)
            val isSuper = access.isSuperAdmin

            // STRICT DUTY-LOCK: only subscribe to Firestore collections permitted for this staff member's duties!
            val supplyFlow = combine(
                if (canVerifyFarmers) repository.observeAllFarmerProfilesForAdmin() else flowOf(emptyList()),
                if (canPayments || canOrders || canAnalytics) repository.observeAllBuyerProfilesForAdmin() else flowOf(emptyList()),
                if (canStockPricing || canAnalytics) tradeRepository.observeAllSubmissionsForAdmin() else flowOf(emptyList()),
                if (canStockPricing || canOrders || canAnalytics) tradeRepository.observeAdminBatches() else flowOf(emptyList()),
                if (canStockPricing) tradeRepository.observeTargetMarginSetting() else flowOf(20.0),
            ) { allFarmers, allBuyers, allSubmissions, adminBatches, targetMargin ->
                AdminSupplyBundle(allFarmers, allBuyers, allSubmissions, adminBatches, targetMargin)
            }
            val ordersFlow = combine(
                if (canOrders || canPayments || canStockPricing || canAnalytics) orderRepository.observeAllOrdersForAdmin() else flowOf(emptyList()),
                if (canOrders) orderRepository.observeAllComplaintsForAdmin() else flowOf(emptyList()),
            ) { allOrders, allComplaints -> allOrders to allComplaints }
            val paymentFlow = combine(
                paymentRepository.observeCompanyPaymentConfig(),
                if (canPayments || canAnalytics) paymentRepository.observeAllTransactionsForAdmin() else flowOf(emptyList()),
                if (canPayments || canAnalytics) paymentRepository.observeAllInvoicesForAdmin() else flowOf(emptyList()),
                if (canPayments || canAnalytics) paymentRepository.observeAllReceiptsForAdmin() else flowOf(emptyList()),
                if (canPayments || canAnalytics) paymentRepository.observeAllCreditNotesForAdmin() else flowOf(emptyList()),
            ) { config, txs, invoices, receipts, creditNotes ->
                PaymentBundle(config, txs, invoices, receipts, creditNotes)
            }
            val reportFlow = combine(
                if (canAnalytics) reportRepository.observeReportSettings() else flowOf(AdminReportSettingsDoc()),
                if (canAnalytics) reportRepository.observeAuditLogs() else flowOf(emptyList()),
                if (canAnalytics) reportRepository.observeSavedReports() else flowOf(emptyList()),
                if (canAnalytics) reportRepository.observeEmailQueue() else flowOf(emptyList()),
                if (canSupport) supportRepository.observeAllTicketsForAdmin() else flowOf(emptyList()),
            ) { settings, audits, saved, queue, tickets ->
                ReportBundle(settings, audits, saved, queue, tickets)
            }
            val extraAdminFlow = combine(
                if (isSuper) staffRepository.observeAllStaffMembers() else flowOf(emptyList()),
                if (isSuper) staffRepository.observeAllUserAccounts() else flowOf(emptyList()),
                if (canPayments || canAnalytics) paymentRepository.observeBankWebhookEventsForAdmin() else flowOf(emptyList()),
                if (isSuper) platformConfigRepository.observePlatformConfig() else flowOf(PlatformConfigDoc()),
                if (isSuper) platformConfigRepository.observeIntegrationConfigs() else flowOf(emptyMap()),
            ) { staff, users, bankEvents, platformCfg, integrationCfgs ->
                ExtraAdminBundle(staff, users, bankEvents, platformCfg, integrationCfgs)
            }

            val catalogFlow = if (canStockPricing || isSuper) {
                tradeRepository.observeAllCatalogForAdmin()
            } else {
                flowOf(emptyList())
            }
            val outletsFlow = outletAndReviewRepository?.observePickupOutlets() ?: flowOf(emptyList())
            val extraMarketplaceFlow = combine(
                catalogFlow,
                if (canOrders || canPayments || canAnalytics) orderRepository.observeAllAllocationsForAdmin() else flowOf(emptyList()),
                if (canPayments || canOrders || canAnalytics) orderRepository.observeAllPaymentClaimsForAdmin() else flowOf(emptyList()),
                outletsFlow,
            ) { catalog, allAllocs, allClaims, outlets ->
                AdminExtraMarketplace(catalog, allAllocs, allClaims, outlets)
            }
            val supplyWithCatalogFlow = combine(supplyFlow, extraMarketplaceFlow) { supply, extraMkt ->
                supply.copy(
                    catalogProducts = extraMkt.catalog,
                    allAllocations = extraMkt.allocations,
                    allPaymentClaims = extraMkt.claims,
                    pickupOutlets = extraMkt.outlets,
                )
            }

            combine(supplyWithCatalogFlow, ordersFlow, paymentFlow, reportFlow, extraAdminFlow) { supply, (allOrders, allComplaints), pay, rep, extra ->
                PortalDataState.Ready(
                    isAdmin = true,
                    userAccount = account,
                    farmerProfile = farmer,
                    buyerProfile = buyer,
                    allFarmers = supply.farmers,
                    allBuyers = supply.buyers,
                    allSubmissions = supply.submissions,
                    adminBatches = supply.batches,
                    defaultTargetMarginPercent = supply.targetMargin,
                    allOrders = allOrders,
                    allComplaints = allComplaints,
                    paymentConfig = pay.config,
                    allTransactions = pay.transactions,
                    allInvoices = pay.invoices,
                    allReceipts = pay.receipts,
                    allCreditNotes = pay.creditNotes,
                    reportSettings = rep.settings,
                    auditLogs = rep.auditLogs,
                    savedReports = rep.savedReports,
                    emailQueue = rep.emailQueue,
                    supportTickets = rep.supportTickets,
                    adminAccess = access,
                    staffMembers = extra.staff,
                    signedInUsers = extra.users,
                    bankEvents = extra.bankEvents,
                    platformConfig = extra.platformConfig,
                    integrationConfigs = extra.integrationConfigs,
                    catalogProducts = supply.catalogProducts,
                    allAllocations = supply.allAllocations,
                    allPaymentClaims = supply.allPaymentClaims,
                    pickupOutlets = supply.pickupOutlets,
                ) as PortalDataState
            }
        } else if (account?.parsedRole == SelectableRole.FARMER) {
            // Strict privacy: farmer sees ONLY own submissions, own direct listings, own allocations, and own stock alerts (ZERO buyer phone/email!).
            combine(
                tradeRepository.observeMySubmissions(currentUserId),
                tradeRepository.observeMyCatalogListings(currentUserId),
                orderRepository.observeFarmerAllocations(currentUserId),
                outletAndReviewRepository?.observePickupOutlets() ?: flowOf(emptyList()),
                outletAndReviewRepository?.observeFarmerNotifications(currentUserId) ?: flowOf(emptyList()),
            ) { mySubmissions, myListings, myAllocs, outlets, farmerNotifs ->
                PortalDataState.Ready(
                    isAdmin = false,
                    userAccount = account,
                    farmerProfile = farmer,
                    buyerProfile = buyer,
                    allFarmers = emptyList(),
                    allBuyers = emptyList(),
                    mySubmissions = mySubmissions,
                    myCatalogListings = myListings,
                    farmerAllocations = myAllocs,
                    pickupOutlets = outlets,
                    farmerNotifications = farmerNotifs,
                ) as PortalDataState
            }
        } else if (account?.parsedRole == SelectableRole.BUYER) {
            val buyerOrdersFlow = combine(
                orderRepository.observeBuyerOrders(currentUserId),
                orderRepository.observeBuyerNotifications(currentUserId),
                orderRepository.observeBuyerComplaints(currentUserId),
                orderRepository.observeBuyerAllocations(currentUserId),
                orderRepository.observeBuyerPaymentClaims(currentUserId),
            ) { orders, notifs, complaints, allocs, claims ->
                BuyerOrdersBundle(orders, notifs, complaints, allocs, claims)
            }
            val buyerPaymentFlow = combine(
                paymentRepository.observeCompanyPaymentConfig(),
                paymentRepository.observeBuyerTransactions(currentUserId),
                paymentRepository.observeBuyerInvoices(currentUserId),
                paymentRepository.observeBuyerReceipts(currentUserId),
                paymentRepository.observeBuyerCreditNotes(currentUserId),
            ) { config, txs, invoices, receipts, creditNotes ->
                PaymentBundle(config, txs, invoices, receipts, creditNotes)
            }

            combine(buyerOrdersFlow, buyerPaymentFlow) { b, pay ->
                PortalDataState.Ready(
                    isAdmin = false,
                    userAccount = account,
                    farmerProfile = farmer,
                    buyerProfile = buyer,
                    allFarmers = emptyList(),
                    allBuyers = emptyList(),
                    buyerOrders = b.orders,
                    buyerNotifications = b.notifications,
                    buyerComplaints = b.complaints,
                    buyerAllocations = b.allocations,
                    buyerPaymentClaims = b.claims,
                    paymentConfig = pay.config,
                    buyerTransactions = pay.transactions,
                    buyerInvoices = pay.invoices,
                    buyerReceipts = pay.receipts,
                    buyerCreditNotes = pay.creditNotes,
                ) as PortalDataState
            }
        } else {
            flowOf(
                PortalDataState.Ready(
                    isAdmin = false,
                    userAccount = account,
                    farmerProfile = farmer,
                    buyerProfile = buyer,
                    allFarmers = emptyList(),
                    allBuyers = emptyList(),
                ) as PortalDataState
            )
        }
    }.catch { error ->
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        val root = fsError ?: error
        Log.w(TAG, "Error observing account state", root)
        emit(PortalDataState.Error(root.message ?: "Unable to load account details right now."))
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = PortalDataState.Loading,
    )

    fun clearFeedback() {
        _feedback.value = null
    }

    fun selectRole(role: SelectableRole, displayName: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = repository.registerRole(role, displayName)
            _isBusy.value = false
            result.onFailure { err ->
                _feedback.value = AccountActionFeedback(
                    err.message ?: "Could not save your account type.",
                    isError = true,
                )
            }
        }
    }

    fun sendEmailVerification() {
        viewModelScope.launch {
            _isBusy.value = true
            val result = sendCurrentUserVerificationEmail()
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = {
                    AccountActionFeedback(
                        "Verification email sent. Check your inbox and reopen this screen after confirming.",
                        isError = false,
                    )
                },
                onFailure = { err ->
                    AccountActionFeedback(
                        err.localizedMessage ?: "Could not send verification email.",
                        isError = true,
                    )
                },
            )
        }
    }

    fun sendSmsCode(context: Context, phoneInput: String) {
        val normalized = KenyaFormatters.normalizeKenyanPhoneToE164(phoneInput)
        if (normalized == null) {
            _smsState.value = SmsVerificationUiState.Error(
                "Enter a valid Kenyan mobile number (07XX, 01XX, or +254...).",
                providerNotConfigured = false,
            )
            return
        }
        _smsState.value = SmsVerificationUiState.Sending
        startPhoneSmsVerification(
            context = context,
            phoneE164 = normalized,
            onCodeSent = { verificationId ->
                _smsState.value = SmsVerificationUiState.CodeSent(verificationId, normalized)
                _feedback.value = AccountActionFeedback(
                    "SMS code sent to $normalized. Enter the 6-digit code below.",
                    isError = false,
                )
            },
            onInstantVerified = { credential ->
                completePhoneLinking(credential)
            },
            onError = { message, providerNotConfigured ->
                _smsState.value = SmsVerificationUiState.Error(message, providerNotConfigured)
            },
        )
    }

    fun verifySmsCode(verificationId: String, smsCode: String) {
        val trimmed = smsCode.trim()
        if (trimmed.length != 6 || !trimmed.all { it.isDigit() }) {
            _feedback.value = AccountActionFeedback("Enter the 6-digit code from your SMS.", isError = true)
            return
        }
        val credential = PhoneAuthProvider.getCredential(verificationId, trimmed)
        completePhoneLinking(credential)
    }

    private fun completePhoneLinking(credential: PhoneAuthCredential) {
        viewModelScope.launch {
            _smsState.value = SmsVerificationUiState.Verifying
            val result = linkVerifiedPhoneCredential(credential)
            result.fold(
                onSuccess = { verifiedNumber ->
                    _smsState.value = SmsVerificationUiState.Verified(verifiedNumber)
                    _feedback.value = AccountActionFeedback("Phone $verifiedNumber verified.", isError = false)
                },
                onFailure = { err ->
                    _smsState.value = SmsVerificationUiState.Error(
                        err.localizedMessage ?: "Code verification failed. Please try again.",
                        providerNotConfigured = false,
                    )
                },
            )
        }
    }

    fun saveFarmerProfile(
        existing: FarmerProfileDoc?,
        fullName: String,
        phoneInput: String,
        county: String,
        farmName: String,
        farmSizeInput: String,
        primaryProduce: String,
        idDocumentRef: String?,
        farmPhotoRef: String?,
    ) {
        val farmSize = farmSizeInput.trim().toDoubleOrNull()
        if (farmSize == null || farmSize <= 0.0) {
            _feedback.value = AccountActionFeedback("Enter a valid farm size in acres (greater than 0).", isError = true)
            return
        }
        val idStatus = if (!idDocumentRef.isNullOrBlank()) {
            DocumentUploadStatus.PENDING_STORAGE_SETUP
        } else {
            existing?.idDocStatusEnum ?: DocumentUploadStatus.NOT_UPLOADED
        }
        val farmStatus = if (!farmPhotoRef.isNullOrBlank()) {
            DocumentUploadStatus.PENDING_STORAGE_SETUP
        } else {
            existing?.farmPhotoStatusEnum ?: DocumentUploadStatus.NOT_UPLOADED
        }
        val phoneVerifiedFromAuth = _smsState.value is SmsVerificationUiState.Verified ||
            !Firebase.auth.currentUser?.phoneNumber.isNullOrBlank()

        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            try {
                val result = repository.saveFarmerProfile(
                    existing = existing,
                    fullName = fullName,
                    phoneInput = phoneInput,
                    county = county,
                    farmName = farmName,
                    farmSizeAcres = farmSize,
                    primaryProduce = primaryProduce,
                    idDocumentRef = idDocumentRef,
                    farmPhotoRef = farmPhotoRef,
                    idDocumentStatus = idStatus,
                    farmPhotoStatus = farmStatus,
                    phoneVerifiedFromAuth = phoneVerifiedFromAuth,
                )
                _feedback.value = result.fold(
                    onSuccess = {
                        AccountActionFeedback(
                            "Application saved as Pending Review. An admin will verify your details.",
                            isError = false,
                        )
                    },
                    onFailure = { err ->
                        AccountActionFeedback(
                            err.message ?: "Could not save farmer application.",
                            isError = true,
                        )
                    },
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun saveBuyerProfile(
        existing: BuyerProfileDoc?,
        fullName: String,
        organizationName: String,
        buyerType: BuyerType,
        phoneInput: String,
        county: String,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            try {
                val result = repository.saveBuyerProfile(
                    existing = existing,
                    fullName = fullName,
                    organizationName = organizationName,
                    buyerType = buyerType,
                    phoneInput = phoneInput,
                    county = county,
                )
                _feedback.value = result.fold(
                    onSuccess = {
                        AccountActionFeedback("Buyer profile saved securely.", isError = false)
                    },
                    onFailure = { err ->
                        AccountActionFeedback(
                            err.message ?: "Could not save buyer profile.",
                            isError = true,
                        )
                    },
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun reviewFarmer(
        farmerUid: String,
        status: FarmerApprovalStatus,
        reason: String?,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = repository.reviewFarmerApplication(farmerUid, status, reason)
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = {
                    val label = if (status == FarmerApprovalStatus.APPROVED) "approved" else "rejected"
                    AccountActionFeedback("Farmer application $label.", isError = false)
                },
                onFailure = { err ->
                    AccountActionFeedback(
                        err.message ?: "Could not update farmer status.",
                        isError = true,
                    )
                },
            )
        }
    }

    fun submitProduce(
        farmerName: String,
        productType: String,
        category: ProduceCategory,
        grade: ProduceGrade,
        unit: String,
        quantityInput: String,
        askingPriceInput: String,
        county: String,
        harvestDateIso: String,
        photoRefs: List<String>,
        imageDataUrl: String? = null,
        onSuccessClear: () -> Unit,
    ) {
        val qty = quantityInput.trim().toDoubleOrNull()
        val price = askingPriceInput.trim().toDoubleOrNull()
        if (qty == null || qty <= 0.0) {
            _feedback.value = AccountActionFeedback("Enter a valid quantity greater than 0.", isError = true)
            return
        }
        if (price == null || price <= 0.0) {
            _feedback.value = AccountActionFeedback("Enter a valid asking price in KSh.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = tradeRepository.submitProduce(
                farmerName = farmerName,
                productType = productType,
                category = category,
                grade = grade,
                unit = unit,
                submittedQuantity = qty,
                askingPriceKsh = price,
                county = county,
                harvestDateIso = harvestDateIso.trim(),
                photoRefs = photoRefs,
                imageDataUrl = imageDataUrl,
            )
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    onSuccessClear()
                    _feedback.value = AccountActionFeedback(
                        "Produce submitted privately to AgriConnect for review.",
                        isError = false,
                    )
                },
                onFailure = { err ->
                    _feedback.value = AccountActionFeedback(
                        err.message ?: "Could not submit produce.",
                        isError = true,
                    )
                },
            )
        }
    }

    fun acceptSubmission(
        submission: FarmerSubmissionDoc,
        acceptedQtyInput: String,
        acceptedPriceInput: String,
    ) {
        val qty = acceptedQtyInput.trim().toDoubleOrNull()
        val price = acceptedPriceInput.trim().toDoubleOrNull()
        if (qty == null || qty <= 0.0 || price == null || price <= 0.0) {
            _feedback.value = AccountActionFeedback("Enter valid accepted quantity and price > 0.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = tradeRepository.acceptSubmission(submission, qty, price)
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = {
                    AccountActionFeedback(
                        "Submission accepted. Farmer balance owed updated.",
                        isError = false,
                    )
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not accept submission.", isError = true)
                },
            )
        }
    }

    fun rejectSubmission(submissionId: String, reason: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = tradeRepository.rejectSubmission(submissionId, reason)
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = {
                    AccountActionFeedback("Submission rejected with reason recorded.", isError = false)
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not reject submission.", isError = true)
                },
            )
        }
    }

    fun recordPayment(
        submission: FarmerSubmissionDoc,
        amountInput: String,
        reference: String,
    ) {
        val amount = amountInput.trim().toDoubleOrNull()
        if (amount == null || amount <= 0.0) {
            _feedback.value = AccountActionFeedback("Enter a valid payment amount greater than 0.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = tradeRepository.recordFarmerPayment(submission, amount, reference)
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = {
                    AccountActionFeedback("Payment recorded against farmer balance.", isError = false)
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not record payment.", isError = true)
                },
            )
        }
    }

    fun saveDefaultTargetMargin(marginInput: String) {
        val margin = marginInput.trim().toDoubleOrNull()
        if (margin == null || margin < 0.0 || margin >= 100.0) {
            _feedback.value = AccountActionFeedback("Target margin must be between 0% and 99.9%.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = tradeRepository.saveDefaultTargetMargin(margin)
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = {
                    AccountActionFeedback("Default target margin saved as ${KenyaFormatters.formatQuantity(margin)}%.", isError = false)
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not save target margin.", isError = true)
                },
            )
        }
    }

    fun saveBatchPricing(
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
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = tradeRepository.saveBatchPricing(
                existingBatch = existingBatch,
                productType = productType,
                category = category,
                grade = grade,
                unit = unit,
                contributions = contributions,
                expenses = expenses,
                spoilagePercent = spoilagePercent,
                targetMarginPercent = targetMarginPercent,
                approvedPriceKsh = approvedPriceKsh,
                breakdown = breakdown,
                publishToCatalog = publishToCatalog,
                publicDescription = publicDescription,
            )
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = {
                    val suggestedWhole = breakdown.suggestedPriceKsh.toInt()
                    if (approvedPriceKsh != suggestedWhole) {
                        viewModelScope.launch {
                            reportRepository.logAuditEvent(
                                actionType = "PRICE_OVERRIDE",
                                targetId = "$productType ($grade)",
                                summary = "Approved KSh $approvedPriceKsh/$unit vs suggested KSh $suggestedWhole/$unit (landed cost KSh ${breakdown.landedCostPerUnitDisplay}).",
                            )
                        }
                    }
                    AccountActionFeedback(
                        when {
                            publishToCatalog -> "Approved price (KSh $approvedPriceKsh/$unit) published to public catalog with zero farmer details."
                            existingBatch?.published == true -> "Listing unpublished and saved as private draft."
                            else -> "Batch pricing saved privately as draft."
                        },
                        isError = false,
                    )
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not save batch pricing.", isError = true)
                },
            )
        }
    }

    fun updateOrderByAdmin(
        order: BuyerOrderDoc,
        newStatus: OrderFulfillmentStatus,
        note: String,
        markPaid: Boolean,
        paymentReference: String?,
        restoreStockOnCancel: Boolean,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = orderRepository.updateOrderByAdmin(
                order = order,
                newStatus = newStatus,
                note = note,
                markPaid = markPaid,
                paymentReference = paymentReference,
                restoreStockOnCancel = restoreStockOnCancel,
            )
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = {
                    viewModelScope.launch {
                        val action = if (newStatus == OrderFulfillmentStatus.CANCELLED) "ORDER_CANCELLED" else "ORDER_EDITED"
                        reportRepository.logAuditEvent(
                            actionType = action,
                            targetId = order.orderId,
                            summary = "Changed ${order.orderId} from ${order.parsedStatus.displayLabel} to ${newStatus.displayLabel}.${if (markPaid) " Marked paid." else ""}",
                        )
                    }
                    AccountActionFeedback(
                        "Order ${order.orderId} updated to ${newStatus.displayLabel}. Buyer notified.",
                        isError = false,
                    )
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not update order.", isError = true)
                },
            )
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch { orderRepository.markNotificationRead(notificationId) }
    }

    fun markAllNotificationsRead(notifications: List<BuyerNotificationDoc>) {
        viewModelScope.launch { orderRepository.markAllNotificationsRead(notifications) }
    }

    fun fileComplaint(
        buyerName: String,
        orderId: String,
        category: ComplaintCategory,
        description: String,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = orderRepository.fileComplaint(buyerName, orderId, category, description)
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = {
                    AccountActionFeedback("Dispute submitted for $orderId. An admin will review it.", isError = false)
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not submit dispute.", isError = true)
                },
            )
        }
    }

    fun resolveComplaint(
        complaint: BuyerComplaintDoc,
        newStatus: ComplaintStatus,
        resolutionNote: String,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = orderRepository.resolveComplaintByAdmin(complaint, newStatus, resolutionNote)
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = {
                    AccountActionFeedback("Dispute updated to ${newStatus.displayLabel}. Buyer notified.", isError = false)
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not update dispute.", isError = true)
                },
            )
        }
    }

    fun toggleBuyerPayAfterDelivery(buyerUid: String, allowed: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = repository.setBuyerPayAfterDelivery(buyerUid, allowed)
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = {
                    val label = if (allowed) "qualified for Pay After Delivery." else "removed from Pay After Delivery."
                    AccountActionFeedback("Buyer $label", isError = false)
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not update buyer payment eligibility.", isError = true)
                },
            )
        }
    }

    fun saveCompanyPaymentConfig(
        paybillNumber: String,
        paybillAccountName: String,
        bankName: String,
        bankAccountName: String,
        bankAccountNumber: String,
        bankBranch: String,
        depositPercentInput: String,
        sandboxMode: Boolean,
    ) {
        val depositPct = depositPercentInput.trim().toDoubleOrNull()
        if (depositPct == null || depositPct !in 1.0..99.0) {
            _feedback.value = AccountActionFeedback("Deposit percentage must be between 1% and 99%.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = paymentRepository.saveCompanyPaymentConfig(
                paybillNumber = paybillNumber,
                paybillAccountName = paybillAccountName,
                bankName = bankName,
                bankAccountName = bankAccountName,
                bankAccountNumber = bankAccountNumber,
                bankBranch = bankBranch,
                defaultDepositPercent = depositPct,
                darajaSandboxMode = sandboxMode,
            )
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = {
                    AccountActionFeedback(
                        "Company Paybill, bank, and deposit settings (${KenyaFormatters.formatQuantity(depositPct)}%) saved.",
                        isError = false,
                    )
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not save payment settings.", isError = true)
                },
            )
        }
    }

    fun requestStkPushSandbox(order: BuyerOrderDoc, phone: String, amountKsh: Long) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = paymentRepository.requestStkPushSandbox(order, phone, amountKsh)
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = {
                    AccountActionFeedback(
                        "Sandbox STK Push queued for ${order.orderId} (KSh ${KenyaFormatters.formatWholeKsh(amountKsh.toInt())}). Awaiting server callback or admin confirmation — not marked paid yet.",
                        isError = false,
                    )
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not queue STK Push request.", isError = true)
                },
            )
        }
    }

    fun recordConfirmedOrderPayment(
        order: BuyerOrderDoc,
        channel: PaymentChannel,
        amountInput: String,
        reference: String,
        isSandbox: Boolean,
    ) {
        val amount = amountInput.trim().toLongOrNull()
        if (amount == null || amount <= 0L) {
            _feedback.value = AccountActionFeedback("Enter a valid whole-shilling amount greater than 0.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = paymentRepository.recordConfirmedPaymentAtomic(
                order = order,
                channel = channel,
                amountKsh = amount,
                providerReference = reference,
                isSandbox = isSandbox,
            )
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = { outcome ->
                    if (outcome.startsWith("DUPLICATE:")) {
                        AccountActionFeedback(
                            "Duplicate callback ignored — balance unchanged.",
                            isError = false,
                        )
                    } else {
                        AccountActionFeedback(
                            "Payment confirmed. Immutable 7-year receipt $outcome issued and buyer notified.",
                            isError = false,
                        )
                    }
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not confirm payment.", isError = true)
                },
            )
        }
    }

    fun recordFailedCallback(
        order: BuyerOrderDoc,
        amountInput: String,
        reason: String,
    ) {
        val amount = amountInput.trim().toLongOrNull() ?: order.effectiveBalanceDueKsh.coerceAtLeast(1L)
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = paymentRepository.recordFailedCallbackAudit(
                order = order,
                amountKsh = amount,
                resultCode = 1032,
                reason = reason,
            )
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = {
                    AccountActionFeedback(
                        "Failed sandbox callback logged for ${order.orderId}. Balance unchanged.",
                        isError = false,
                    )
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not log failed callback.", isError = true)
                },
            )
        }
    }

    fun issueCreditNote(
        invoice: FiscalInvoiceDoc,
        amountInput: String,
        reason: String,
        existingNotesCountForOrder: Int,
    ) {
        val amount = amountInput.trim().toLongOrNull()
        if (amount == null || amount <= 0L) {
            _feedback.value = AccountActionFeedback("Enter a valid credit note amount greater than KSh 0.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = paymentRepository.issueCreditNoteAtomic(
                invoice = invoice,
                amountKsh = amount,
                reason = reason,
                existingNotesCountForOrder = existingNotesCountForOrder,
            )
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = { creditNoteNumber ->
                    AccountActionFeedback(
                        "Immutable credit note $creditNoteNumber issued against ${invoice.invoiceNumber}. Original invoice unchanged.",
                        isError = false,
                    )
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not issue credit note.", isError = true)
                },
            )
        }
    }

    fun checkEtimsStatus(invoiceNumber: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = paymentRepository.logEtimsStatusCheck(invoiceNumber)
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = {
                    AccountActionFeedback(
                        "eTIMS status logged for $invoiceNumber: NOT CONFIGURED. Invoice remains labeled NOT AN eTIMS TAX INVOICE.",
                        isError = false,
                    )
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not log eTIMS status check.", isError = true)
                },
            )
        }
    }

    fun explainEveningReport(report: EveningReportSummary) {
        viewModelScope.launch {
            _eveningAiState.value = AiExplanationState.Loading
            try {
                val factsJson = AnalyticsEngine.eveningReportFactsJson(report)
                var finalText = ""
                reportAiExplainer.streamExplanation("Evening Report (${report.dateKeyEat} EAT)", factsJson)
                    .collect { partial ->
                        finalText = partial
                        _eveningAiState.value = AiExplanationState.Streaming(partial)
                    }
                _eveningAiState.value = if (finalText.isNotBlank()) {
                    AiExplanationState.Success(finalText)
                } else {
                    AiExplanationState.Error("AI returned an empty explanation.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Evening AI explanation failed", e)
                _eveningAiState.value = AiExplanationState.Error(
                    e.localizedMessage ?: "Unable to explain report right now."
                )
            }
        }
    }

    fun explainMonthlyReport(report: MonthlyReportSummary) {
        viewModelScope.launch {
            _monthlyAiState.value = AiExplanationState.Loading
            try {
                val factsJson = AnalyticsEngine.monthlyReportFactsJson(report)
                var finalText = ""
                reportAiExplainer.streamExplanation("Monthly Statement (${report.monthKeyEat} EAT)", factsJson)
                    .collect { partial ->
                        finalText = partial
                        _monthlyAiState.value = AiExplanationState.Streaming(partial)
                    }
                _monthlyAiState.value = if (finalText.isNotBlank()) {
                    AiExplanationState.Success(finalText)
                } else {
                    AiExplanationState.Error("AI returned an empty explanation.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Monthly AI explanation failed", e)
                _monthlyAiState.value = AiExplanationState.Error(
                    e.localizedMessage ?: "Unable to explain report right now."
                )
            }
        }
    }

    fun saveReportSettings(
        ceoEmail: String,
        eveningHourEat: Int,
        monthlyDay: Int,
        autoEnabled: Boolean,
        taxDates: List<TaxFilingDateDoc>,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val result = reportRepository.saveReportSettings(
                ceoEmail = ceoEmail,
                eveningReportHourEat = eveningHourEat,
                monthlyReportDay = monthlyDay,
                autoReportsEnabled = autoEnabled,
                taxFilingDates = taxDates,
            )
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = {
                    AccountActionFeedback("Report schedule and tax filing dates saved.", isError = false)
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not save report settings.", isError = true)
                },
            )
        }
    }

    fun saveReportSnapshot(
        reportType: String,
        periodKey: String,
        title: String,
        summaryText: String,
        aiExplanation: String?,
    ) {
        viewModelScope.launch {
            reportRepository.saveReportSnapshot(
                reportType = reportType,
                periodKey = periodKey,
                title = title,
                summaryText = summaryText,
                aiExplanation = aiExplanation,
                emailStatus = "NOT_CONFIGURED",
            )
        }
    }

    fun queueCeoReportEmail(
        reportType: String,
        periodKey: String,
        subject: String,
        body: String,
        recipientFallback: String,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val currentSettings = (portalState.value as? PortalDataState.Ready)?.reportSettings
            val recipient = currentSettings?.ceoEmail?.ifBlank { recipientFallback } ?: recipientFallback
            val result = reportRepository.queueCeoReportEmail(
                reportType = reportType,
                periodKey = periodKey,
                recipientEmail = recipient,
                subject = subject,
                plainTextBody = body,
            )
            _isBusy.value = false
            _feedback.value = result.fold(
                onSuccess = {
                    AccountActionFeedback(
                        "Report queued for $recipient (NOT SENT — server email credentials are not configured yet).",
                        isError = false,
                    )
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not queue CEO email.", isError = true)
                },
            )
        }
    }

    fun respondToSupportTicket(ticketId: String, status: SupportStatus, responseNote: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val res = supportRepository.respondToTicketAsAdmin(ticketId, status, responseNote)
            _isBusy.value = false
            _feedback.value = res.fold(
                onSuccess = {
                    AccountActionFeedback("Support ticket updated to ${status.displayLabel}.", isError = false)
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not update support ticket.", isError = true)
                },
            )
        }
    }

    fun appointOrUpdateStaff(
        uid: String,
        email: String,
        displayName: String,
        jobTitle: String,
        duties: Set<StaffDuty>,
        active: Boolean,
        isExisting: Boolean,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val res = staffRepository.appointOrUpdateStaff(uid, email, displayName, jobTitle, duties, active, isExisting)
            _isBusy.value = false
            _feedback.value = res.fold(
                onSuccess = {
                    AccountActionFeedback(
                        "Saved duty-locked access for $displayName (${duties.size} duties granted).",
                        isError = false,
                    )
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not save staff duties.", isError = true)
                },
            )
        }
    }

    fun setStaffActive(staff: StaffMemberDoc, active: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val res = staffRepository.setStaffActive(staff, active)
            _isBusy.value = false
            _feedback.value = res.fold(
                onSuccess = {
                    AccountActionFeedback(
                        if (active) "${staff.displayName} reactivated." else "${staff.displayName} locked out immediately.",
                        isError = false,
                    )
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not update staff status.", isError = true)
                },
            )
        }
    }

    fun matchUnmatchedBankDeposit(event: BankWebhookEventDoc, order: BuyerOrderDoc) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val res = paymentRepository.matchUnmatchedBankDeposit(event, order)
            _isBusy.value = false
            _feedback.value = res.fold(
                onSuccess = { rct ->
                    AccountActionFeedback(
                        "Bank deposit KSh ${KenyaFormatters.formatWholeKsh(event.amountKsh)} matched to ${order.orderId}. Receipt $rct issued.",
                        isError = false,
                    )
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not match bank deposit.", isError = true)
                },
            )
        }
    }

    fun setLiveMode(enabled: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val res = platformConfigRepository.setLiveMode(enabled)
            _isBusy.value = false
            _feedback.value = res.fold(
                onSuccess = {
                    AccountActionFeedback(
                        if (enabled) {
                            "LIVE MODE is now ON. All DEMO listings and banners are hidden immediately."
                        } else {
                            "DEMO MODE is now ON. Sample preview listings are visible again."
                        },
                        isError = false,
                    )
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Could not switch platform mode.", isError = true)
                },
            )
        }
    }

    fun saveVaultEndpointUrl(urlInput: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val res = platformConfigRepository.saveVaultEndpointUrl(urlInput)
            _isBusy.value = false
            _feedback.value = res.fold(
                onSuccess = { saved ->
                    AccountActionFeedback(
                        if (saved.isBlank()) "Vault endpoint URL cleared." else "Vault Cloud Function URL saved.",
                        isError = false,
                    )
                },
                onFailure = { err ->
                    AccountActionFeedback(err.message ?: "Invalid vault URL.", isError = true)
                },
            )
        }
    }

    fun saveIntegrationConfig(
        vaultEndpointUrl: String,
        integration: BackendIntegration,
        environment: String,
        provider: String,
        enabled: Boolean,
        metadata: Map<String, String>,
        secrets: Map<String, String>,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val res = platformConfigRepository.saveIntegrationConfigAndPushSecrets(
                vaultEndpointUrl = vaultEndpointUrl,
                integration = integration,
                environment = environment,
                provider = provider,
                enabled = enabled,
                metadata = metadata,
                secrets = secrets,
            )
            _isBusy.value = false
            _feedback.value = res.fold(
                onSuccess = { outcome ->
                    when (outcome) {
                        is VaultSaveResult.SecretsStoredOnServer -> AccountActionFeedback(
                            "${integration.title}: ${outcome.storedKeys.size} key(s) securely stored in backend Secret Manager (${outcome.storedKeys.joinToString(", ")}).",
                            isError = false,
                        )
                        is VaultSaveResult.MetadataOnlyVaultNotConnected -> AccountActionFeedback(
                            outcome.message,
                            isError = false,
                        )
                    }
                },
                onFailure = { err ->
                    AccountActionFeedback(
                        err.message ?: "Could not push API keys to backend vault.",
                        isError = true,
                    )
                },
            )
        }
    }

    private data class ExtraAdminBundle(
        val staff: List<StaffMemberDoc>,
        val users: List<UserAccountDoc>,
        val bankEvents: List<BankWebhookEventDoc>,
        val platformConfig: PlatformConfigDoc,
        val integrationConfigs: Map<String, IntegrationConfigDoc>,
    )

    private data class IdentityBundle(
        val access: AdminAccessProfile,
        val account: UserAccountDoc?,
        val farmer: FarmerProfileDoc?,
        val buyer: BuyerProfileDoc?,
    )

    fun saveManagedProduct(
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
        imageDataUrl: String? = null,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            try {
                val res = tradeRepository.upsertManagedProduct(
                    existingListingId = existingListingId,
                    name = name,
                    category = category,
                    grade = grade,
                    unit = unit,
                    stockQuantity = stockQuantity,
                    buyingUnitCostKsh = buyingUnitCostKsh,
                    expenses = expenses,
                    spoilagePercent = spoilagePercent,
                    targetMarginPercent = targetMarginPercent,
                    finalSellingPriceKsh = finalSellingPriceKsh,
                    shortDescription = shortDescription,
                    active = active,
                    imageDataUrl = imageDataUrl,
                )
                res.fold(
                    onSuccess = { savedId ->
                        onSuccess()
                        viewModelScope.launch {
                            reportRepository.logAuditEvent(
                                actionType = if (existingListingId == null) "PRODUCT_ADDED" else "PRODUCT_EDITED",
                                targetId = savedId,
                                summary = "${if (existingListingId == null) "Added" else "Updated"} $name at KSh $finalSellingPriceKsh/$unit (${if (active) "LIVE" else "PAUSED"}).",
                            )
                        }
                        _feedback.value = AccountActionFeedback(
                            message = if (existingListingId == null) {
                                "$name added and saved with expenses & pricing."
                            } else {
                                "$name updated successfully."
                            },
                            isError = false,
                        )
                    },
                    onFailure = { err ->
                        _feedback.value = AccountActionFeedback(
                            message = err.message ?: "Could not save product.",
                            isError = true,
                        )
                    },
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deleteManagedProduct(listingId: String, name: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            try {
                val res = tradeRepository.deleteManagedProduct(listingId)
                res.fold(
                    onSuccess = {
                        viewModelScope.launch {
                            reportRepository.logAuditEvent(
                                actionType = "PRODUCT_DELETED",
                                targetId = listingId,
                                summary = "Deleted catalog product $name.",
                            )
                        }
                        _feedback.value = AccountActionFeedback(
                            message = "$name deleted from product list.",
                            isError = false,
                        )
                    },
                    onFailure = { err ->
                        _feedback.value = AccountActionFeedback(
                            message = err.message ?: "Could not delete product.",
                            isError = true,
                        )
                    },
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    // --- NEW MARKETPLACE, ALLOCATION, CLAIMS, BANK & SMS TOGGLE ACTIONS ---
    fun publishFarmerProduct(
        existingListingId: String? = null,
        existingInitialQuantity: Double = 0.0,
        farmName: String,
        farmerCounty: String,
        name: String,
        category: ProduceCategory,
        grade: ProduceGrade,
        unit: String,
        priceKsh: Int,
        availableQuantity: Double,
        shortDescription: String,
        farmerCoversDelivery: Boolean,
        deliveryScope: String = if (farmerCoversDelivery) "COUNTRYWIDE" else "PICKUP_ONLY",
        deliveryDestinations: String? = null,
        pickupOutletId: String? = null,
        pickupOutletName: String? = null,
        pickupOutletCounty: String? = null,
        pickupOutletAddress: String? = null,
        imageDataUrl: String?,
        onSaved: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            try {
                tradeRepository.publishFarmerProduct(
                    existingListingId = existingListingId,
                    existingInitialQuantity = existingInitialQuantity,
                    farmName = farmName,
                    farmerCounty = farmerCounty,
                    name = name,
                    category = category,
                    grade = grade,
                    unit = unit,
                    priceKsh = priceKsh,
                    availableQuantity = availableQuantity,
                    shortDescription = shortDescription,
                    farmerCoversDelivery = farmerCoversDelivery,
                    deliveryScope = deliveryScope,
                    deliveryDestinations = deliveryDestinations,
                    pickupOutletId = pickupOutletId,
                    pickupOutletName = pickupOutletName,
                    pickupOutletCounty = pickupOutletCounty,
                    pickupOutletAddress = pickupOutletAddress,
                    imageDataUrl = imageDataUrl,
                ).fold(
                    onSuccess = {
                        val msg = if (existingListingId.isNullOrBlank()) {
                            "Product published live immediately! Buyers can see and order it now."
                        } else {
                            "Product listing updated live."
                        }
                        _feedback.value = AccountActionFeedback(msg, false)
                        onSaved()
                    },
                    onFailure = { err ->
                        _feedback.value = AccountActionFeedback(err.message ?: "Could not publish product.", true)
                    },
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deleteFarmerProduct(listingId: String, name: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            try {
                tradeRepository.deleteFarmerProduct(listingId).fold(
                    onSuccess = {
                        _feedback.value = AccountActionFeedback("Removed $name from the live marketplace.", false)
                    },
                    onFailure = { err ->
                        _feedback.value = AccountActionFeedback(err.message ?: "Could not delete listing.", true)
                    },
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun setProductVerificationStatus(listingId: String, name: String, newStatus: String, active: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            try {
                tradeRepository.setProductVerificationStatus(listingId, newStatus, active).fold(
                    onSuccess = {
                        _feedback.value = AccountActionFeedback("$name marked $newStatus.", false)
                    },
                    onFailure = { err ->
                        _feedback.value = AccountActionFeedback(err.message ?: "Could not update product status.", true)
                    },
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun respondToFarmerAllocation(allocation: FarmerOrderAllocationDoc, accept: Boolean, refusalReason: String = "") {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            try {
                orderRepository.respondToAllocation(allocation, accept, refusalReason).fold(
                    onSuccess = {
                        val msg = if (accept) {
                            "Order ${allocation.orderId} accepted! Your settlement invoice is ready to download."
                        } else {
                            "Order ${allocation.orderId} refused. Buyer will be notified to choose another option."
                        }
                        _feedback.value = AccountActionFeedback(msg, false)
                    },
                    onFailure = { err ->
                        _feedback.value = AccountActionFeedback(err.message ?: "Could not respond to order.", true)
                    },
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun cancelRefusedAllocation(allocation: FarmerOrderAllocationDoc) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            try {
                orderRepository.cancelRefusedAllocation(allocation).fold(
                    onSuccess = {
                        _feedback.value = AccountActionFeedback("Refused item from ${allocation.farmName} removed from your order.", false)
                    },
                    onFailure = { err ->
                        _feedback.value = AccountActionFeedback(err.message ?: "Could not remove refused item.", true)
                    },
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun markAllocationPayoutPaid(
        allocation: FarmerOrderAllocationDoc,
        payoutRef: String,
        payoutMethod: String = "MPESA_B2C",
        payoutNote: String = "",
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            try {
                orderRepository.markAllocationPayoutPaid(allocation, payoutRef, payoutMethod, payoutNote).fold(
                    onSuccess = {
                        _feedback.value = AccountActionFeedback(
                            "Payout marked PAID for ${allocation.farmName} via $payoutMethod (Ref: $payoutRef).",
                            false,
                        )
                    },
                    onFailure = { err ->
                        _feedback.value = AccountActionFeedback(err.message ?: "Could not mark payout paid.", true)
                    },
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun submitPaymentClaim(
        orderId: String,
        buyerName: String,
        channel: PaymentClaimChannel,
        amountKsh: Long,
        mpesaMessage: String? = null,
        chequeNumber: String? = null,
        bankName: String? = null,
        bankAccountNumber: String? = null,
        bankBranch: String? = null,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            try {
                orderRepository.submitPaymentClaim(
                    orderId = orderId,
                    buyerName = buyerName,
                    channel = channel,
                    amountKsh = amountKsh,
                    mpesaMessage = mpesaMessage,
                    chequeNumber = chequeNumber,
                    bankName = bankName,
                    bankAccountNumber = bankAccountNumber,
                    bankBranch = bankBranch,
                ).fold(
                    onSuccess = { code ->
                        val extra = if (!code.isNullOrBlank()) " (Detected M-Pesa code: $code)" else ""
                        _feedback.value = AccountActionFeedback("Payment claim submitted for tracking$extra.", false)
                    },
                    onFailure = { err ->
                        _feedback.value = AccountActionFeedback(err.message ?: "Could not submit payment claim.", true)
                    },
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun reviewPaymentClaim(claim: PaymentClaimDoc, confirm: Boolean, note: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            try {
                orderRepository.reviewPaymentClaim(claim, confirm, note).fold(
                    onSuccess = {
                        _feedback.value = AccountActionFeedback("Payment claim ${if (confirm) "confirmed" else "rejected"}.", false)
                    },
                    onFailure = { err ->
                        _feedback.value = AccountActionFeedback(err.message ?: "Could not review claim.", true)
                    },
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun relabelOrderPaymentStatus(order: BuyerOrderDoc, markAsPaid: Boolean, reference: String, note: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            try {
                orderRepository.relabelOrderPaymentStatus(order, markAsPaid, reference, note).fold(
                    onSuccess = {
                        _feedback.value = AccountActionFeedback("Order ${order.orderId} relabeled as ${if (markAsPaid) "PAID" else "UNPAID"}.", false)
                    },
                    onFailure = { err ->
                        _feedback.value = AccountActionFeedback(err.message ?: "Could not relabel payment status.", true)
                    },
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun saveBuyerCompanyBankDetails(bankName: String, accountName: String, accountNumber: String, branch: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            try {
                repository.saveBuyerCompanyBankDetails(bankName, accountName, accountNumber, branch).fold(
                    onSuccess = {
                        _feedback.value = AccountActionFeedback("Company bank details saved for cheque payments.", false)
                    },
                    onFailure = { err ->
                        _feedback.value = AccountActionFeedback(err.message ?: "Could not save bank details.", true)
                    },
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun toggleSmsNotifications(enabled: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            try {
                platformConfigRepository.setSmsNotificationsEnabled(enabled).fold(
                    onSuccess = {
                        _feedback.value = AccountActionFeedback(
                            if (enabled) "SMS notifications ENABLED for farmer orders." else "SMS notifications DISABLED (email-first active).",
                            false,
                        )
                    },
                    onFailure = { err ->
                        _feedback.value = AccountActionFeedback(err.message ?: "Could not update SMS toggle.", true)
                    },
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun savePickupOutlet(
        existingId: String? = null,
        name: String,
        county: String,
        address: String,
        hours: String,
        phone: String?,
        active: Boolean = true,
    ) {
        val repo = outletAndReviewRepository ?: return
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            try {
                repo.savePickupOutlet(existingId, name, county, address, hours, phone, active).fold(
                    onSuccess = {
                        _feedback.value = AccountActionFeedback(
                            if (existingId.isNullOrBlank()) "Pickup outlet \"$name\" added." else "Pickup outlet \"$name\" updated.",
                            false,
                        )
                    },
                    onFailure = { err ->
                        _feedback.value = AccountActionFeedback(err.message ?: "Could not save outlet.", true)
                    },
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deletePickupOutlet(outletId: String, name: String) {
        val repo = outletAndReviewRepository ?: return
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            try {
                repo.deletePickupOutlet(outletId).fold(
                    onSuccess = {
                        _feedback.value = AccountActionFeedback("Deleted pickup outlet \"$name\".", false)
                    },
                    onFailure = { err ->
                        _feedback.value = AccountActionFeedback(err.message ?: "Could not delete outlet.", true)
                    },
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun submitProductReview(
        authorName: String,
        listingId: String,
        listingName: String,
        orderId: String,
        rating: Int,
        comment: String,
    ) {
        val repo = outletAndReviewRepository ?: return
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            try {
                repo.submitProductReview(authorName, listingId, listingName, orderId, rating, comment).fold(
                    onSuccess = {
                        _feedback.value = AccountActionFeedback("Thanks! Your rating for $listingName is now live.", false)
                    },
                    onFailure = { err ->
                        _feedback.value = AccountActionFeedback(err.message ?: "Could not submit item rating.", true)
                    },
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun markOutboxNotificationRead(notificationId: String) {
        val repo = outletAndReviewRepository ?: return
        viewModelScope.launch {
            repo.markOutboxNotificationRead(notificationId)
        }
    }

    private data class AdminExtraMarketplace(
        val catalog: List<PublicCatalogDoc>,
        val allocations: List<FarmerOrderAllocationDoc>,
        val claims: List<PaymentClaimDoc>,
        val outlets: List<PickupOutletDoc>,
    )

    private data class BuyerOrdersBundle(
        val orders: List<BuyerOrderDoc>,
        val notifications: List<BuyerNotificationDoc>,
        val complaints: List<BuyerComplaintDoc>,
        val allocations: List<FarmerOrderAllocationDoc>,
        val claims: List<PaymentClaimDoc>,
    )

    private data class AdminSupplyBundle(
        val farmers: List<FarmerProfileDoc>,
        val buyers: List<BuyerProfileDoc>,
        val submissions: List<FarmerSubmissionDoc>,
        val batches: List<AdminBatchDoc>,
        val targetMargin: Double,
        val catalogProducts: List<PublicCatalogDoc> = emptyList(),
        val allAllocations: List<FarmerOrderAllocationDoc> = emptyList(),
        val allPaymentClaims: List<PaymentClaimDoc> = emptyList(),
        val pickupOutlets: List<PickupOutletDoc> = emptyList(),
    )

    private data class PaymentBundle(
        val config: CompanyPaymentConfigDoc,
        val transactions: List<PaymentTransactionDoc>,
        val invoices: List<FiscalInvoiceDoc>,
        val receipts: List<PaymentReceiptDoc>,
        val creditNotes: List<CreditNoteDoc>,
    )

    private data class ReportBundle(
        val settings: AdminReportSettingsDoc,
        val auditLogs: List<AdminAuditLogDoc>,
        val savedReports: List<AdminReportSnapshotDoc>,
        val emailQueue: List<AdminEmailQueueDoc>,
        val supportTickets: List<SupportTicketDoc>,
    )

    private companion object {
        const val TAG = "AccountVM"
    }
}
