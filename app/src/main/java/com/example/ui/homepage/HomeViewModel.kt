package com.example.ui.homepage

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DemoMarketplaceRepository
import com.example.data.firestore.AccountRepository
import com.example.data.firestore.CartItem
import com.example.data.firestore.ChequeBankDetailsDoc
import com.example.data.firestore.DeliveryMethod
import com.example.data.firestore.OrderRepository
import com.example.data.firestore.OutletAndReviewRepository
import com.example.data.firestore.PaymentChannel
import com.example.data.firestore.PaymentPlan
import com.example.data.firestore.PaymentRepository
import com.example.data.firestore.PlatformConfigDoc
import com.example.data.firestore.computeProductRatingMap
import com.example.domain.model.ProduceCategory
import com.example.domain.model.PublicProductListing
import com.example.domain.repository.MarketplaceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.floor

class HomeViewModel(
    private val repository: MarketplaceRepository = DemoMarketplaceRepository(),
    private val liveCatalogFlow: Flow<List<PublicProductListing>> = flowOf(emptyList()),
    private val platformConfigFlow: Flow<PlatformConfigDoc> = flowOf(PlatformConfigDoc()),
    private val orderRepository: OrderRepository? = null,
    private val paymentRepository: PaymentRepository? = null,
    private val accountRepository: AccountRepository? = null,
    private val outletAndReviewRepository: OutletAndReviewRepository? = null,
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _selectedCategory = MutableStateFlow<ProduceCategory?>(null)
    private val _priceFilter = MutableStateFlow(PriceFilter.ALL)
    private val _sortOrder = MutableStateFlow(SortOrder.DEFAULT)
    private val _favoritesOnly = MutableStateFlow(false)
    private val _favoriteIds = MutableStateFlow<Set<String>>(emptySet())
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var activeBuyerUid: String? = null
    private var favoritesJob: kotlinx.coroutines.Job? = null
    private var buyerEligibilityJob: kotlinx.coroutines.Job? = null

    init {
        observeMarketplace()
        observePaymentConfig()
        observeReviews()
    }

    private fun observeReviews() {
        val repo = outletAndReviewRepository ?: return
        viewModelScope.launch {
            repo.observeReviews()
                .catch { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "Reviews unavailable", err)
                }
                .collect { reviews ->
                    _uiState.update {
                        it.copy(
                            reviews = reviews,
                            productRatings = computeProductRatingMap(reviews),
                        )
                    }
                }
        }
    }

    fun submitPlatformReview(authorName: String, authorRole: String, rating: Int, comment: String) {
        val repo = outletAndReviewRepository ?: return
        viewModelScope.launch {
            repo.submitPlatformReview(authorName, authorRole, rating, comment).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(marketplaceFeedback = MarketplaceFeedback("Thank you! Your review has been published."))
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            marketplaceFeedback = MarketplaceFeedback(
                                err.message ?: "Could not post review. Please sign in first.",
                                isError = true,
                            )
                        )
                    }
                },
            )
        }
    }

    private fun observePaymentConfig() {
        val repo = paymentRepository ?: return
        viewModelScope.launch {
            repo.observeCompanyPaymentConfig()
                .catch { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "Payment config unavailable", err)
                }
                .collect { config ->
                    _uiState.update { it.copy(paymentConfig = config) }
                }
        }
    }

    fun attachBuyerFavorites(buyerUid: String?) {
        if (buyerUid == activeBuyerUid) return
        activeBuyerUid = buyerUid
        favoritesJob?.cancel()
        buyerEligibilityJob?.cancel()
        if (buyerUid == null) {
            _uiState.update { it.copy(allowPayAfterDelivery = false) }
            return
        }
        orderRepository?.let { repo ->
            favoritesJob = viewModelScope.launch {
                repo.observeBuyerFavorites(buyerUid)
                    .catch { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "Favorites sync unavailable", err)
                    }
                    .collect { remoteFavs ->
                        _favoriteIds.value = remoteFavs
                        _uiState.update { it.copy(favoriteIds = remoteFavs) }
                    }
            }
        }
        accountRepository?.let { repo ->
            buyerEligibilityJob = viewModelScope.launch {
                repo.observeBuyerProfile(buyerUid)
                    .catch { err ->
                        if (err is CancellationException) throw err
                        emit(null)
                    }
                    .collect { profile ->
                        _uiState.update {
                            it.copy(
                                allowPayAfterDelivery = profile?.allowPayAfterDelivery == true,
                                buyerCounty = profile?.county?.takeIf { c -> c.isNotBlank() } ?: it.buyerCounty,
                                buyerChequeBankName = profile?.companyBankName.orEmpty(),
                                buyerChequeAccountName = profile?.companyBankAccountName.orEmpty(),
                                buyerChequeAccountNumber = profile?.companyBankAccountNumber.orEmpty(),
                                buyerChequeBranch = profile?.companyBankBranch.orEmpty(),
                            )
                        }
                    }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectCategory(category: ProduceCategory?) {
        _selectedCategory.value = category
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun selectPriceFilter(filter: PriceFilter) {
        _priceFilter.value = filter
        _uiState.update { it.copy(priceFilter = filter) }
    }

    fun selectSortOrder(order: SortOrder) {
        _sortOrder.value = order
        _uiState.update { it.copy(sortOrder = order) }
    }

    fun toggleFavoritesOnly() {
        val next = !_favoritesOnly.value
        _favoritesOnly.value = next
        _uiState.update { it.copy(favoritesOnly = next) }
    }

    fun clearAllFilters() {
        _searchQuery.value = ""
        _selectedCategory.value = null
        _priceFilter.value = PriceFilter.ALL
        _sortOrder.value = SortOrder.DEFAULT
        _favoritesOnly.value = false
        _uiState.update {
            it.copy(
                searchQuery = "",
                selectedCategory = null,
                priceFilter = PriceFilter.ALL,
                sortOrder = SortOrder.DEFAULT,
                favoritesOnly = false,
            )
        }
    }

    fun toggleFavorite(listingId: String) {
        val current = _favoriteIds.value
        val next = if (listingId in current) current - listingId else current + listingId
        _favoriteIds.value = next
        _uiState.update { it.copy(favoriteIds = next) }

        val repo = orderRepository
        if (activeBuyerUid != null && repo != null) {
            viewModelScope.launch {
                repo.toggleFavorite(listingId, current)
                    .onFailure {
                        // Revert gracefully if rules deny (e.g. farmer role)
                        _favoriteIds.value = current
                        _uiState.update {
                            it.copy(
                                favoriteIds = current,
                                marketplaceFeedback = MarketplaceFeedback(
                                    "Favourites can be saved with a Buyer account.",
                                    isError = true,
                                )
                            )
                        }
                    }
            }
        }
    }

    fun addToCart(listing: PublicProductListing, quantity: Int = 1) {
        if (quantity <= 0) return

        _uiState.update { state ->
            val existing = state.cartItems.firstOrNull { it.listing.id == listing.id }
            val desired = (existing?.quantity ?: 0) + quantity
            val updatedCart = if (existing == null) {
                state.cartItems + CartItem(listing, desired)
            } else {
                state.cartItems.map { item ->
                    if (item.listing.id == listing.id) item.copy(listing = listing, quantity = desired) else item
                }
            }
            state.copy(
                cartItems = updatedCart,
                lastPlacedOrderId = null,
                marketplaceFeedback = MarketplaceFeedback(
                    "Added $quantity ${listing.unit} of ${listing.name} to cart.",
                    isError = false,
                ),
            )
        }
    }

    fun updateCartQuantity(listingId: String, newQuantity: Int) {
        _uiState.update { state ->
            if (newQuantity <= 0) {
                return@update state.copy(cartItems = state.cartItems.filterNot { it.listing.id == listingId })
            }
            val updated = state.cartItems.map { item ->
                if (item.listing.id == listingId) {
                    item.copy(quantity = newQuantity)
                } else {
                    item
                }
            }
            state.copy(cartItems = updated)
        }
    }

    fun removeFromCart(listingId: String) {
        _uiState.update { state ->
            state.copy(cartItems = state.cartItems.filterNot { it.listing.id == listingId })
        }
    }

    fun clearLastPlacedOrder() {
        _uiState.update { it.copy(lastPlacedOrderId = null, lastPlacedPaymentAccountCode = null) }
    }

    fun placeOrder(
        buyerName: String,
        deliveryAddress: String,
        deliveryCounty: String,
        deliveryPhoneInput: String,
        deliveryMethod: DeliveryMethod,
        deliveryNotes: String,
        paymentPlan: PaymentPlan = PaymentPlan.FULL,
        paymentChannel: PaymentChannel = PaymentChannel.MPESA_PAYBILL,
        chequeBankDetails: ChequeBankDetailsDoc? = null,
    ) {
        val repo = orderRepository
        if (repo == null) {
            _uiState.update {
                it.copy(marketplaceFeedback = MarketplaceFeedback("Orders require a live connection.", isError = true))
            }
            return
        }
        val items = _uiState.value.cartItems
        val depositPercent = _uiState.value.paymentConfig.defaultDepositPercent
        val smsEnabled = _uiState.value.smsNotificationsEnabled
        viewModelScope.launch {
            _uiState.update { it.copy(isPlacingOrder = true, marketplaceFeedback = null) }
            val result = repo.placeOrderAtomic(
                buyerName = buyerName,
                cartItems = items,
                deliveryAddress = deliveryAddress,
                deliveryCounty = deliveryCounty,
                deliveryPhoneInput = deliveryPhoneInput,
                deliveryMethod = deliveryMethod,
                deliveryNotes = deliveryNotes,
                paymentPlan = paymentPlan,
                paymentChannel = paymentChannel,
                depositPercent = depositPercent,
                smsNotificationsEnabled = smsEnabled,
                chequeBankDetails = chequeBankDetails,
            )
            result.fold(
                onSuccess = { placed ->
                    _uiState.update {
                        it.copy(
                            isPlacingOrder = false,
                            cartItems = emptyList(),
                            lastPlacedOrderId = placed.orderId,
                            lastPlacedPaymentAccountCode = placed.paymentAccountCode,
                            marketplaceFeedback = MarketplaceFeedback(
                                "Order ${placed.orderId} placed! M-Pesa Paybill Account No: ${placed.paymentAccountCode}"
                            ),
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isPlacingOrder = false,
                            marketplaceFeedback = MarketplaceFeedback(
                                err.message ?: "Could not place order. Please check stock and try again.",
                                isError = true,
                            ),
                        )
                    }
                },
            )
        }
    }

    fun dismissFeedback() {
        _uiState.update { it.copy(marketplaceFeedback = null) }
    }

    fun openProductDetail(listing: PublicProductListing) {
        _uiState.update { it.copy(activeSheet = HomeSheet.ProductDetail(listing)) }
    }

    fun openBecomeFarmerSheet() {
        _uiState.update { it.copy(activeSheet = HomeSheet.BecomeFarmer) }
    }

    fun openPrivacySheet() {
        _uiState.update { it.copy(activeSheet = HomeSheet.PrivacyModel) }
    }

    fun openOrderBotSheet() {
        _uiState.update { it.copy(activeSheet = HomeSheet.OrderBot) }
    }

    fun dismissSheet() {
        _uiState.update { it.copy(activeSheet = HomeSheet.None) }
    }

    private fun observeMarketplace() {
        val safeLiveFlow = liveCatalogFlow.catch { err ->
            if (err is CancellationException) throw err
            Log.w(TAG, "Remote catalog unavailable; showing bundled live catalog.", err)
            emit(emptyList())
        }

        val safePlatformConfigFlow = platformConfigFlow.catch { err ->
            if (err is CancellationException) throw err
            emit(PlatformConfigDoc(liveModeEnabled = true))
        }

        val combinedCatalogFlow = combine(
            safeLiveFlow,
            repository.observePublicListings(null),
            safePlatformConfigFlow,
        ) { remoteLiveItems, bundledLiveItems, cfg ->
            // Once Firestore public_catalog is populated, treat it as the single source of truth
            // so Admin/Staff edits, pauses, and deletes immediately take effect for buyers.
            val catalog = if (remoteLiveItems.isNotEmpty()) remoteLiveItems else bundledLiveItems
            _uiState.update { it.copy(smsNotificationsEnabled = cfg.smsNotificationsEnabled) }
            Triple(catalog, 0, true)
        }

        val filtersFlow = combine(
            _searchQuery,
            _selectedCategory,
            _priceFilter,
            _sortOrder,
            _favoritesOnly,
        ) { query, cat, price, sort, favOnly ->
            FilterParams(query, cat, price, sort, favOnly)
        }

        viewModelScope.launch {
            combine(combinedCatalogFlow, filtersFlow, _favoriteIds) { (allItems, demoCount, liveMode), filters, favIds ->
                val trimmed = filters.query.trim().lowercase()
                var filtered = allItems
                if (filters.category != null) {
                    filtered = filtered.filter { it.category == filters.category }
                }
                if (filters.favoritesOnly) {
                    filtered = filtered.filter { it.id in favIds }
                }
                filtered = filtered.filter { filters.priceFilter.matches(it.approvedPriceKsh) }
                if (trimmed.isNotEmpty()) {
                    filtered = filtered.filter { item ->
                        item.name.lowercase().contains(trimmed) ||
                            item.shortDescription.lowercase().contains(trimmed) ||
                            item.category.name.lowercase().replace("_", " ").contains(trimmed)
                    }
                }
                filtered = when (filters.sortOrder) {
                    SortOrder.DEFAULT -> filtered
                    SortOrder.PRICE_LOW_HIGH -> filtered.sortedBy { it.approvedPriceKsh }
                    SortOrder.PRICE_HIGH_LOW -> filtered.sortedByDescending { it.approvedPriceKsh }
                }
                Quadruple(allItems, filtered, demoCount, liveMode)
            }.flowOn(Dispatchers.Default).catch { error ->
                if (error is CancellationException) throw error
                _uiState.update {
                    it.copy(
                        marketplaceState = MarketplaceUiState.Error(
                            error.message ?: "Unable to load marketplace listings."
                        )
                    )
                }
            }.collect { (allItems, filtered, demoCount, liveMode) ->
                _uiState.update { state ->
                    // Refresh cart item price/metadata snapshots dynamically without capping quantities
                    val freshMap = allItems.associateBy { it.id }
                    val syncedCart = state.cartItems
                        .filter { !liveMode || !it.listing.isDemo }
                        .map { cartItem ->
                            val fresh = freshMap[cartItem.listing.id] ?: cartItem.listing
                            cartItem.copy(listing = fresh)
                        }
                    state.copy(
                        allListings = allItems,
                        cartItems = syncedCart,
                        liveModeEnabled = liveMode,
                        marketplaceState = MarketplaceUiState.Success(
                            listings = filtered,
                            totalDemoCount = demoCount,
                        ),
                    )
                }
            }
        }
    }

    private data class Quadruple<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
    )

    private data class FilterParams(
        val query: String,
        val category: ProduceCategory?,
        val priceFilter: PriceFilter,
        val sortOrder: SortOrder,
        val favoritesOnly: Boolean,
    )

    private companion object {
        const val TAG = "HomeVM"
    }
}
