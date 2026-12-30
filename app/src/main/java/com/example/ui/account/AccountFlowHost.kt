package com.example.ui.account

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.auth.authStateFlow
import com.example.data.auth.signOutUser
import com.example.data.firestore.AccountRepository
import com.example.data.firestore.FarmerApprovalStatus
import com.example.data.firestore.OrderRepository
import com.example.data.firestore.OutletAndReviewRepository
import com.example.data.firestore.PaymentRepository
import com.example.data.firestore.PlatformConfigRepository
import com.example.data.firestore.ReportRepository
import com.example.data.firestore.SelectableRole
import com.example.data.firestore.StaffRepository
import com.example.data.firestore.SupportRepository
import com.example.data.firestore.TradeRepository
import com.example.ui.components.PopupNotificationCenter
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun AccountFlowHost(
    preferredRole: SelectableRole?,
    initialBuyerTab: Int = 0,
    onOpenGuides: () -> Unit = {},
    onBackHome: () -> Unit,
) {
    BackHandler { onBackHome() }

    val auth = remember { Firebase.auth }
    val authFlow = remember(auth) { auth.authStateFlow() }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        val context = LocalContext.current
        val entryDb = remember(context) {
            runCatching {
                FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
            }.getOrNull()
        }
        AccountEntryScreen(
            preferredRole = preferredRole,
            db = entryDb,
            onBackHome = onBackHome,
            onSignedIn = {},
        )
    } else {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val credentialManager = remember(context) { CredentialManager.create(context) }
        var verificationCheckTick by remember(user.uid) { mutableIntStateOf(0) }
        var isCheckingVerification by remember(user.uid) { mutableStateOf(false) }

        val requiresEmailVerification = remember(user.uid, user.isEmailVerified, verificationCheckTick) {
            user.providerData.any { it.providerId == "password" } && !user.isEmailVerified
        }

        val reloadVerification: (Boolean) -> Unit = { showUnverifiedPopup ->
            scope.launch {
                isCheckingVerification = true
                runCatching { user.reload().await() }
                isCheckingVerification = false
                verificationCheckTick++
                if (user.isEmailVerified) {
                    PopupNotificationCenter.showSuccess("Email verified. Welcome to AgriConnect.")
                } else if (showUnverifiedPopup) {
                    PopupNotificationCenter.showError("Email not verified yet. Open the link in your inbox first.")
                }
            }
        }

        if (requiresEmailVerification) {
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                reloadVerification(false)
            }
            EmailVerificationRequiredScreen(
                email = user.email.orEmpty(),
                isChecking = isCheckingVerification,
                onCheckVerified = { reloadVerification(true) },
                onBackHome = onBackHome,
                onSignOut = {
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope,
                        onComplete = onBackHome,
                    )
                },
            )
        } else {
            key(user.uid) {
                AuthenticatedAccountPortal(
                    currentUserId = user.uid,
                    email = user.email.orEmpty(),
                    isEmailVerified = user.isEmailVerified,
                    displayName = user.displayName.orEmpty(),
                    preferredRole = preferredRole,
                    initialBuyerTab = initialBuyerTab,
                    onOpenGuides = onOpenGuides,
                    onBackHome = onBackHome,
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedAccountPortal(
    currentUserId: String,
    email: String,
    isEmailVerified: Boolean,
    displayName: String,
    preferredRole: SelectableRole?,
    initialBuyerTab: Int,
    onOpenGuides: () -> Unit,
    onBackHome: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val accountViewModel: AccountViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                AccountViewModel(
                    repository = AccountRepository(db),
                    tradeRepository = TradeRepository(db),
                    orderRepository = OrderRepository(db),
                    paymentRepository = PaymentRepository(db),
                    reportRepository = ReportRepository(db),
                    supportRepository = SupportRepository(db),
                    staffRepository = StaffRepository(db),
                    platformConfigRepository = PlatformConfigRepository(db),
                    outletAndReviewRepository = OutletAndReviewRepository(db),
                    currentUserId = currentUserId,
                )
            }
        },
    )

    val portalState by accountViewModel.portalState.collectAsStateWithLifecycle()
    val smsState by accountViewModel.smsState.collectAsStateWithLifecycle()
    val isBusy by accountViewModel.isBusy.collectAsStateWithLifecycle()
    val feedback by accountViewModel.feedback.collectAsStateWithLifecycle()
    val eveningAiState by accountViewModel.eveningAiState.collectAsStateWithLifecycle()
    val monthlyAiState by accountViewModel.monthlyAiState.collectAsStateWithLifecycle()

    val handleSignOut: () -> Unit = {
        signOutUser(
            credentialManager = credentialManager,
            scope = scope,
            onComplete = onBackHome,
        )
    }

    when (val state = portalState) {
        is PortalDataState.Loading -> {
            Scaffold(
                topBar = {
                    AccountTopBar(
                        title = "Loading Account…",
                        subtitle = email,
                        showSignOut = true,
                        onBackClick = onBackHome,
                        onSignOutClick = handleSignOut,
                    )
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        is PortalDataState.Error -> {
            Scaffold(
                topBar = {
                    AccountTopBar(
                        title = "Account Error",
                        subtitle = email,
                        showSignOut = true,
                        onBackClick = onBackHome,
                        onSignOutClick = handleSignOut,
                    )
                },
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(20.dp),
                ) {
                    HonestNoticeBox(text = state.message, isWarning = true)
                }
            }
        }

        is PortalDataState.Ready -> {
            when {
                state.adminAccess.isLockedNoDuties -> {
                    Scaffold(
                        topBar = {
                            AccountTopBar(
                                title = "Staff Access Locked",
                                subtitle = email,
                                showSignOut = true,
                                onBackClick = onBackHome,
                                onSignOutClick = handleSignOut,
                            )
                        },
                    ) { innerPadding ->
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .padding(20.dp),
                        ) {
                            HonestNoticeBox(
                                text = if (state.adminAccess.staffMember?.active == false) {
                                    "Your staff account has been suspended by the Super Admin / CEO. Contact management to restore access."
                                } else {
                                    "Your staff account is active, but no duties have been assigned yet. Contact the Super Admin / CEO to unlock your assigned duties."
                                },
                                isWarning = true,
                            )
                        }
                    }
                }

                state.isAdmin -> {
                    AdminPortalScreen(
                        adminEmail = email,
                        adminAccess = state.adminAccess,
                        farmers = state.allFarmers,
                        buyers = state.allBuyers,
                        submissions = state.allSubmissions,
                        batches = state.adminBatches,
                        orders = state.allOrders,
                        complaints = state.allComplaints,
                        paymentConfig = state.paymentConfig,
                        paymentTransactions = state.allTransactions,
                        invoices = state.allInvoices,
                        receipts = state.allReceipts,
                        creditNotes = state.allCreditNotes,
                        bankEvents = state.bankEvents,
                        staffMembers = state.staffMembers,
                        signedInUsers = state.signedInUsers,
                        defaultTargetMarginPercent = state.defaultTargetMarginPercent,
                        isBusy = isBusy,
                        feedback = feedback,
                        onDismissFeedback = accountViewModel::clearFeedback,
                        onApproveFarmer = { farmer ->
                            accountViewModel.reviewFarmer(farmer.userId, FarmerApprovalStatus.APPROVED, null)
                        },
                        onRejectFarmer = { farmer, reason ->
                            accountViewModel.reviewFarmer(farmer.userId, FarmerApprovalStatus.REJECTED, reason)
                        },
                        onToggleBuyerPayAfterDelivery = accountViewModel::toggleBuyerPayAfterDelivery,
                        onAcceptSubmission = accountViewModel::acceptSubmission,
                        onRejectSubmission = accountViewModel::rejectSubmission,
                        onRecordPayment = accountViewModel::recordPayment,
                        onSaveDefaultMargin = accountViewModel::saveDefaultTargetMargin,
                        onSaveBatchPricing = accountViewModel::saveBatchPricing,
                        onUpdateOrder = accountViewModel::updateOrderByAdmin,
                        onResolveComplaint = accountViewModel::resolveComplaint,
                        onSavePaymentConfig = accountViewModel::saveCompanyPaymentConfig,
                        onRecordConfirmedOrderPayment = accountViewModel::recordConfirmedOrderPayment,
                        onRecordFailedCallback = accountViewModel::recordFailedCallback,
                        onIssueCreditNote = accountViewModel::issueCreditNote,
                        onCheckEtimsStatus = accountViewModel::checkEtimsStatus,
                        onMatchBankDeposit = accountViewModel::matchUnmatchedBankDeposit,
                        reportSettings = state.reportSettings,
                        auditLogs = state.auditLogs,
                        savedReports = state.savedReports,
                        emailQueue = state.emailQueue,
                        eveningAiState = eveningAiState,
                        monthlyAiState = monthlyAiState,
                        onExplainEveningReport = accountViewModel::explainEveningReport,
                        onExplainMonthlyReport = accountViewModel::explainMonthlyReport,
                        onQueueCeoEmail = { type, key, subject, body ->
                            accountViewModel.queueCeoReportEmail(type, key, subject, body, email)
                        },
                        onSaveReportSnapshot = accountViewModel::saveReportSnapshot,
                        onSaveReportSettings = accountViewModel::saveReportSettings,
                        supportTickets = state.supportTickets,
                        onRespondSupportTicket = accountViewModel::respondToSupportTicket,
                        onAppointOrUpdateStaff = accountViewModel::appointOrUpdateStaff,
                        onToggleStaffActive = accountViewModel::setStaffActive,
                        platformConfig = state.platformConfig,
                        integrationConfigs = state.integrationConfigs,
                        onToggleLiveMode = accountViewModel::setLiveMode,
                        onSaveVaultEndpoint = accountViewModel::saveVaultEndpointUrl,
                        onSaveIntegration = { integration, env, provider, enabled, meta, secrets ->
                            accountViewModel.saveIntegrationConfig(
                                vaultEndpointUrl = state.platformConfig.vaultEndpointUrl,
                                integration = integration,
                                environment = env,
                                provider = provider,
                                enabled = enabled,
                                metadata = meta,
                                secrets = secrets,
                            )
                        },
                        catalogProducts = state.catalogProducts,
                        onSaveManagedProduct = accountViewModel::saveManagedProduct,
                        onDeleteManagedProduct = accountViewModel::deleteManagedProduct,
                        onSetProductVerificationStatus = accountViewModel::setProductVerificationStatus,
                        allAllocations = state.allAllocations,
                        allPaymentClaims = state.allPaymentClaims,
                        pickupOutlets = state.pickupOutlets,
                        onSavePickupOutlet = accountViewModel::savePickupOutlet,
                        onDeletePickupOutlet = accountViewModel::deletePickupOutlet,
                        onMarkAllocationPayoutPaid = accountViewModel::markAllocationPayoutPaid,
                        onRelabelOrderPaymentStatus = accountViewModel::relabelOrderPaymentStatus,
                        onReviewPaymentClaim = accountViewModel::reviewPaymentClaim,
                        onToggleSmsNotifications = accountViewModel::toggleSmsNotifications,
                        onBackHome = onBackHome,
                        onSignOut = handleSignOut,
                    )
                }

                state.userAccount == null -> {
                    RoleSelectionScreen(
                        initialDisplayName = displayName,
                        email = email,
                        preferredRole = preferredRole,
                        isBusy = isBusy,
                        feedback = feedback,
                        onDismissFeedback = accountViewModel::clearFeedback,
                        onBackHome = onBackHome,
                        onSignOut = handleSignOut,
                        onConfirmRole = { role, name ->
                            accountViewModel.selectRole(role, name)
                        },
                    )
                }

                state.userAccount.parsedRole == SelectableRole.FARMER -> {
                    FarmerPortalScreen(
                        email = email,
                        isEmailVerified = isEmailVerified,
                        defaultDisplayName = state.userAccount.displayName.ifBlank { displayName },
                        existingProfile = state.farmerProfile,
                        submissions = state.mySubmissions,
                        smsState = smsState,
                        isBusy = isBusy,
                        feedback = feedback,
                        onDismissFeedback = accountViewModel::clearFeedback,
                        onSendVerificationEmail = accountViewModel::sendEmailVerification,
                        onSendSmsCode = accountViewModel::sendSmsCode,
                        onVerifySmsCode = accountViewModel::verifySmsCode,
                        onSubmitProfile = { fullName, phone, county, farmName, farmSize, produce, idRef, farmRef ->
                            accountViewModel.saveFarmerProfile(
                                existing = state.farmerProfile,
                                fullName = fullName,
                                phoneInput = phone,
                                county = county,
                                farmName = farmName,
                                farmSizeInput = farmSize,
                                primaryProduce = produce,
                                idDocumentRef = idRef,
                                farmPhotoRef = farmRef,
                            )
                        },
                        onSubmitProduce = { productType, category, grade, unit, qty, price, county, harvestDate, photos, imageDataUrl, onClear ->
                            accountViewModel.submitProduce(
                                farmerName = state.farmerProfile?.fullName?.ifBlank { displayName } ?: displayName,
                                productType = productType,
                                category = category,
                                grade = grade,
                                unit = unit,
                                quantityInput = qty,
                                askingPriceInput = price,
                                county = county,
                                harvestDateIso = harvestDate,
                                photoRefs = photos,
                                imageDataUrl = imageDataUrl,
                                onSuccessClear = onClear,
                            )
                        },
                        myCatalogListings = state.myCatalogListings,
                        farmerAllocations = state.farmerAllocations,
                        pickupOutlets = state.pickupOutlets,
                        farmerNotifications = state.farmerNotifications,
                        onPublishDirectProduct = { existingId, existingInitQty, farmName, county, name, category, grade, unit, price, qty, desc, deliveryScope, deliveryDestinations, pickupOutlet, imageDataUrl ->
                            accountViewModel.publishFarmerProduct(
                                existingListingId = existingId,
                                existingInitialQuantity = existingInitQty,
                                farmName = farmName,
                                farmerCounty = county,
                                name = name,
                                category = category,
                                grade = grade,
                                unit = unit,
                                priceKsh = price,
                                availableQuantity = qty,
                                shortDescription = desc,
                                farmerCoversDelivery = deliveryScope != "PICKUP_ONLY",
                                deliveryScope = deliveryScope,
                                deliveryDestinations = deliveryDestinations,
                                pickupOutletId = pickupOutlet?.id,
                                pickupOutletName = pickupOutlet?.name,
                                pickupOutletCounty = pickupOutlet?.county,
                                pickupOutletAddress = pickupOutlet?.address,
                                imageDataUrl = imageDataUrl,
                            )
                        },
                        onDeleteDirectProduct = { item ->
                            accountViewModel.deleteFarmerProduct(item.id, item.name)
                        },
                        onMarkNotificationRead = accountViewModel::markOutboxNotificationRead,
                        onRespondToAllocation = accountViewModel::respondToFarmerAllocation,
                        onOpenGuides = onOpenGuides,
                        onBackHome = onBackHome,
                        onSignOut = handleSignOut,
                    )
                }

                else -> {
                    BuyerPortalScreen(
                        email = email,
                        isEmailVerified = isEmailVerified,
                        defaultDisplayName = state.userAccount.displayName.ifBlank { displayName },
                        existingProfile = state.buyerProfile,
                        orders = state.buyerOrders,
                        notifications = state.buyerNotifications,
                        complaints = state.buyerComplaints,
                        paymentConfig = state.paymentConfig,
                        invoices = state.buyerInvoices,
                        receipts = state.buyerReceipts,
                        creditNotes = state.buyerCreditNotes,
                        paymentTransactions = state.buyerTransactions,
                        buyerAllocations = state.buyerAllocations,
                        buyerPaymentClaims = state.buyerPaymentClaims,
                        initialTab = initialBuyerTab,
                        isBusy = isBusy,
                        feedback = feedback,
                        onDismissFeedback = accountViewModel::clearFeedback,
                        onSaveProfile = { fullName, org, type, phone, county ->
                            accountViewModel.saveBuyerProfile(
                                existing = state.buyerProfile,
                                fullName = fullName,
                                organizationName = org,
                                buyerType = type,
                                phoneInput = phone,
                                county = county,
                            )
                        },
                        onSaveCompanyBankDetails = accountViewModel::saveBuyerCompanyBankDetails,
                        onSubmitPaymentClaim = accountViewModel::submitPaymentClaim,
                        onCancelRefusedAllocation = accountViewModel::cancelRefusedAllocation,
                        onSubmitProductReview = accountViewModel::submitProductReview,
                        onSendVerificationEmail = accountViewModel::sendEmailVerification,
                        onRequestStkSandbox = accountViewModel::requestStkPushSandbox,
                        onFileComplaint = { orderId, category, description ->
                            accountViewModel.fileComplaint(
                                buyerName = state.buyerProfile?.fullName?.ifBlank { displayName } ?: displayName,
                                orderId = orderId,
                                category = category,
                                description = description,
                            )
                        },
                        onMarkNotificationRead = accountViewModel::markNotificationRead,
                        onMarkAllNotificationsRead = {
                            accountViewModel.markAllNotificationsRead(state.buyerNotifications)
                        },
                        onBackHome = onBackHome,
                        onSignOut = handleSignOut,
                    )
                }
            }
        }
    }
}
