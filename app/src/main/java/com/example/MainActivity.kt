package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.DemoMarketplaceRepository
import com.example.data.ai.configureAppCheck
import com.example.data.auth.attemptAutoSignIn
import com.example.data.auth.authStateFlow
import com.example.data.firestore.AccountRepository
import com.example.data.firestore.OrderRepository
import com.example.data.firestore.OutletAndReviewRepository
import com.example.data.firestore.PaymentRepository
import com.example.data.firestore.PlatformConfigDoc
import com.example.data.firestore.PlatformConfigRepository
import com.example.data.firestore.SelectableRole
import com.example.data.firestore.SupportRepository
import com.example.data.firestore.TradeRepository
import com.example.domain.model.PublicProductListing
import com.example.ui.account.AccountFlowHost
import com.example.ui.homepage.CartCheckoutScreen
import com.example.ui.homepage.HomeScreen
import com.example.ui.homepage.HomeViewModel
import com.example.ui.homepage.ProductDetailScreen
import com.example.ui.hub.KnowledgeHubScreen
import com.example.ui.hub.KnowledgeHubViewModel
import com.example.ui.components.TopPopupNotificationHost
import com.example.ui.theme.AgriConnectTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf

private enum class AppDestination {
    HOME,
    PRODUCT_DETAIL,
    CART,
    ACCOUNT,
    KNOWLEDGE_HUB,
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            AgriConnectTheme {
                val context = LocalContext.current
                val scope = rememberCoroutineScope()
                val auth = remember { Firebase.auth }
                val authFlow = remember(auth) { auth.authStateFlow() }
                val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = auth.currentUser)

                val sharedDb = remember(context) {
                    runCatching {
                        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
                    }.getOrNull()
                }

                val homeViewModel: HomeViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            HomeViewModel(
                                repository = DemoMarketplaceRepository(),
                                liveCatalogFlow = sharedDb?.let { TradeRepository(it).observeLivePublicCatalog() }
                                    ?: flowOf(emptyList()),
                                platformConfigFlow = sharedDb?.let { PlatformConfigRepository(it).observePlatformConfig() }
                                    ?: flowOf(PlatformConfigDoc()),
                                orderRepository = sharedDb?.let { OrderRepository(it) },
                                paymentRepository = sharedDb?.let { PaymentRepository(it) },
                                accountRepository = sharedDb?.let { AccountRepository(it) },
                                outletAndReviewRepository = sharedDb?.let { OutletAndReviewRepository(it) },
                            )
                        }
                    }
                )
                val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()

                var destination by remember { mutableStateOf(AppDestination.HOME) }
                var preferredRole by remember { mutableStateOf<SelectableRole?>(null) }
                var selectedListing by remember { mutableStateOf<PublicProductListing?>(null) }
                var openBuyerOrdersOnAccount by remember { mutableStateOf(false) }
                var hubInitialTab by remember { mutableStateOf(0) }

                // Defer CredentialManager IPC until after the first frame draws so SurfaceSyncGroup is never stalled.
                LaunchedEffect(Unit) {
                    if (auth.currentUser != null) return@LaunchedEffect
                    withFrameNanos { }
                    delay(800L)
                    if (auth.currentUser == null) {
                        val credentialManager = CredentialManager.create(context)
                        attemptAutoSignIn(context, credentialManager, scope)
                    }
                }

                LaunchedEffect(currentUser?.uid) {
                    homeViewModel.attachBuyerFavorites(currentUser?.uid)
                }

                Box(modifier = Modifier.fillMaxSize()) {
                when (destination) {
                    AppDestination.HOME -> HomeScreen(
                        isSignedIn = currentUser != null,
                        onOpenAccount = {
                            preferredRole = null
                            openBuyerOrdersOnAccount = false
                            destination = AppDestination.ACCOUNT
                        },
                        onOpenFarmerRegistration = {
                            preferredRole = SelectableRole.FARMER
                            openBuyerOrdersOnAccount = false
                            destination = AppDestination.ACCOUNT
                        },
                        onOpenProductPage = { listing ->
                            homeViewModel.dismissFeedback()
                            selectedListing = listing
                            destination = AppDestination.PRODUCT_DETAIL
                        },
                        onOpenCart = {
                            homeViewModel.dismissFeedback()
                            destination = AppDestination.CART
                        },
                        onOpenKnowledgeHub = { tab ->
                            hubInitialTab = tab
                            destination = AppDestination.KNOWLEDGE_HUB
                        },
                        viewModel = homeViewModel,
                    )

                    AppDestination.PRODUCT_DETAIL -> {
                        val activeListing = selectedListing?.let { current ->
                            homeState.allListings.firstOrNull { it.id == current.id } ?: current
                        }
                        if (activeListing == null) {
                            destination = AppDestination.HOME
                        } else {
                            ProductDetailScreen(
                                listing = activeListing,
                                allListings = homeState.allListings,
                                isFavorite = activeListing.id in homeState.favoriteIds,
                                cartCount = homeState.cartCount,
                                feedback = homeState.marketplaceFeedback,
                                onDismissFeedback = homeViewModel::dismissFeedback,
                                onToggleFavorite = homeViewModel::toggleFavorite,
                                onAddToCart = homeViewModel::addToCart,
                                onOrderNow = { listing, qty ->
                                    homeViewModel.addToCart(listing, qty)
                                    homeViewModel.dismissFeedback()
                                    destination = AppDestination.CART
                                },
                                onOpenRelated = { related ->
                                    homeViewModel.dismissFeedback()
                                    selectedListing = related
                                },
                                onOpenCart = {
                                    homeViewModel.dismissFeedback()
                                    destination = AppDestination.CART
                                },
                                onBack = {
                                    homeViewModel.dismissFeedback()
                                    destination = AppDestination.HOME
                                },
                            )
                        }
                    }

                    AppDestination.CART -> CartCheckoutScreen(
                        cartItems = homeState.cartItems,
                        cartTotalKsh = homeState.cartTotalKsh,
                        paymentConfig = homeState.paymentConfig,
                        allowPayAfterDelivery = homeState.allowPayAfterDelivery,
                        defaultBuyerCounty = homeState.buyerCounty,
                        defaultBankName = homeState.buyerChequeBankName,
                        defaultBankAccountName = homeState.buyerChequeAccountName,
                        defaultBankAccountNumber = homeState.buyerChequeAccountNumber,
                        defaultBankBranch = homeState.buyerChequeBranch,
                        isSignedIn = currentUser != null,
                        defaultBuyerName = currentUser?.displayName.orEmpty(),
                        isPlacingOrder = homeState.isPlacingOrder,
                        lastPlacedOrderId = homeState.lastPlacedOrderId,
                        lastPlacedPaymentAccountCode = homeState.lastPlacedPaymentAccountCode,
                        feedback = homeState.marketplaceFeedback,
                        onDismissFeedback = homeViewModel::dismissFeedback,
                        onUpdateQuantity = homeViewModel::updateCartQuantity,
                        onRemoveItem = homeViewModel::removeFromCart,
                        onPlaceOrder = { buyerName, address, county, phone, method, notes, plan, channel, cheque ->
                            homeViewModel.placeOrder(
                                buyerName = buyerName,
                                deliveryAddress = address,
                                deliveryCounty = county,
                                deliveryPhoneInput = phone,
                                deliveryMethod = method,
                                deliveryNotes = notes,
                                paymentPlan = plan,
                                paymentChannel = channel,
                                chequeBankDetails = cheque,
                            )
                        },
                        onOpenAccount = {
                            preferredRole = SelectableRole.BUYER
                            openBuyerOrdersOnAccount = homeState.lastPlacedOrderId != null
                            homeViewModel.clearLastPlacedOrder()
                            homeViewModel.dismissFeedback()
                            destination = AppDestination.ACCOUNT
                        },
                        onBack = {
                            homeViewModel.dismissFeedback()
                            destination = AppDestination.HOME
                        },
                    )

                    AppDestination.ACCOUNT -> AccountFlowHost(
                        preferredRole = preferredRole,
                        initialBuyerTab = if (openBuyerOrdersOnAccount) 1 else 0,
                        onOpenGuides = {
                            openBuyerOrdersOnAccount = false
                            hubInitialTab = 0
                            destination = AppDestination.KNOWLEDGE_HUB
                        },
                        onBackHome = {
                            openBuyerOrdersOnAccount = false
                            destination = AppDestination.HOME
                        },
                    )

                    AppDestination.KNOWLEDGE_HUB -> {
                        val hubViewModel: KnowledgeHubViewModel = viewModel(
                            factory = viewModelFactory {
                                initializer {
                                    KnowledgeHubViewModel(supportRepository = sharedDb?.let { SupportRepository(it) })
                                }
                            }
                        )
                        KnowledgeHubScreen(
                            viewModel = hubViewModel,
                            currentUserId = currentUser?.uid,
                            defaultUserName = currentUser?.displayName.orEmpty(),
                            initialTab = hubInitialTab,
                            liveModeEnabled = homeState.liveModeEnabled,
                            onOpenSignIn = {
                                preferredRole = null
                                destination = AppDestination.ACCOUNT
                            },
                            onBack = { destination = AppDestination.HOME },
                        )
                    }
                }
                TopPopupNotificationHost(
                    modifier = Modifier.align(Alignment.TopCenter),
                )
                }
            }
        }
    }
}
