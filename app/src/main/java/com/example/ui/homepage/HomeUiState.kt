package com.example.ui.homepage

import com.example.data.firestore.CartItem
import com.example.data.firestore.CompanyPaymentConfigDoc
import com.example.domain.model.ProduceCategory
import com.example.domain.model.PublicProductListing

enum class PriceFilter(val label: String) {
    ALL("Any Price"),
    UNDER_200("Under KSh 200"),
    BETWEEN_200_1000("KSh 200–1,000"),
    OVER_1000("Over KSh 1,000");

    fun matches(priceKsh: Int): Boolean = when (this) {
        ALL -> true
        UNDER_200 -> priceKsh < 200
        BETWEEN_200_1000 -> priceKsh in 200..1000
        OVER_1000 -> priceKsh > 1000
    }
}

enum class SortOrder(val label: String) {
    DEFAULT("Featured"),
    PRICE_LOW_HIGH("Low–High"),
    PRICE_HIGH_LOW("High–Low"),
}

sealed interface HomeSheet {
    data object None : HomeSheet
    data class ProductDetail(val listing: PublicProductListing) : HomeSheet
    data object BecomeFarmer : HomeSheet
    data object PrivacyModel : HomeSheet
    data object OrderBot : HomeSheet
}

sealed interface MarketplaceUiState {
    data object Loading : MarketplaceUiState
    data class Success(
        val listings: List<PublicProductListing>,
        val totalDemoCount: Int,
    ) : MarketplaceUiState
    data class Error(val message: String) : MarketplaceUiState
}

data class MarketplaceFeedback(
    val message: String,
    val isError: Boolean = false,
)

data class HomeUiState(
    val searchQuery: String = "",
    val selectedCategory: ProduceCategory? = null,
    val priceFilter: PriceFilter = PriceFilter.ALL,
    val sortOrder: SortOrder = SortOrder.DEFAULT,
    val favoritesOnly: Boolean = false,
    val favoriteIds: Set<String> = emptySet(),
    val allListings: List<PublicProductListing> = emptyList(),
    val cartItems: List<CartItem> = emptyList(),
    val paymentConfig: CompanyPaymentConfigDoc = CompanyPaymentConfigDoc(),
    val allowPayAfterDelivery: Boolean = false,
    val smsNotificationsEnabled: Boolean = false,
    val buyerCounty: String = "Nairobi",
    val buyerChequeBankName: String = "",
    val buyerChequeAccountName: String = "",
    val buyerChequeAccountNumber: String = "",
    val buyerChequeBranch: String = "",
    val isPlacingOrder: Boolean = false,
    val lastPlacedOrderId: String? = null,
    val lastPlacedPaymentAccountCode: String? = null,
    val reviews: List<com.example.data.firestore.ReviewDoc> = emptyList(),
    val productRatings: Map<String, com.example.data.firestore.ProductRatingSummary> = emptyMap(),
    val marketplaceFeedback: MarketplaceFeedback? = null,
    val marketplaceState: MarketplaceUiState = MarketplaceUiState.Loading,
    val liveModeEnabled: Boolean = true,
    val activeSheet: HomeSheet = HomeSheet.None,
    val categories: List<ProduceCategory> = ProduceCategory.entries,
) {
    val cartCount: Int
        get() = cartItems.sumOf { it.quantity }
    val cartTotalKsh: Int
        get() = cartItems.sumOf { it.lineTotalKsh }
}
