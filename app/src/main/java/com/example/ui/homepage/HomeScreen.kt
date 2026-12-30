package com.example.ui.homepage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.DemoMarketplaceRepository
import com.example.data.firestore.TradeRepository
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    isSignedIn: Boolean = false,
    onOpenAccount: () -> Unit = {},
    onOpenFarmerRegistration: () -> Unit = {},
    onOpenProductPage: (com.example.domain.model.PublicProductListing) -> Unit = {},
    onOpenCart: () -> Unit = {},
    onOpenKnowledgeHub: (initialTab: Int) -> Unit = {},
    viewModel: HomeViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]
                val liveFlow = if (app != null) {
                    runCatching {
                        val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                        TradeRepository(db).observeLivePublicCatalog()
                    }.getOrElse { kotlinx.coroutines.flow.flowOf(emptyList()) }
                } else {
                    kotlinx.coroutines.flow.flowOf(emptyList())
                }
                HomeViewModel(
                    repository = DemoMarketplaceRepository(),
                    liveCatalogFlow = liveFlow,
                )
            }
        }
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            AgriTopBar(
                isSignedIn = isSignedIn,
                cartCount = uiState.cartCount,
                onCartClick = onOpenCart,
                onAccountClick = onOpenAccount,
                onPrivacyClick = viewModel::openPrivacySheet,
            )
        },
        floatingActionButton = {
            androidx.compose.material3.ExtendedFloatingActionButton(
                onClick = viewModel::openOrderBotSheet,
                icon = {
                    androidx.compose.material3.Icon(
                        imageVector = androidx.compose.material.icons.Icons.Rounded.AutoAwesome,
                        contentDescription = "Open Order Bot",
                    )
                },
                text = { androidx.compose.material3.Text("Order Bot") },
                modifier = Modifier.testTag("open_order_bot_fab"),
            )
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val isWide = maxWidth >= 600.dp
            val columns = if (isWide) 2 else 1

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("home_lazy_column"),
            ) {
                // Index 0: Hero
                item(key = "hero") {
                    HeroSection(
                        isWide = isWide,
                        onExploreClick = {
                            coroutineScope.launch {
                                listState.animateScrollToItem(
                                    index = if (uiState.liveModeEnabled) 1 else 2
                                )
                            }
                        },
                        onBecomeFarmerClick = viewModel::openBecomeFarmerSheet,
                        modifier = Modifier.widthIn(max = 900.dp),
                    )
                }

                // Index 1: Honest DEMO transparency banner (hidden automatically in LIVE MODE)
                if (!uiState.liveModeEnabled) {
                    item(key = "demo_banner") {
                        DemoNoticeBanner(modifier = Modifier.widthIn(max = 900.dp))
                    }
                }

                // Index 2: Categories + Search + Price/Sort/Favourites Filters
                item(key = "categories") {
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.widthIn(max = 900.dp),
                    ) {
                        androidx.compose.foundation.layout.Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SectionHeader(
                                title = stringResource(R.string.section_categories_title),
                                subtitle = stringResource(R.string.section_categories_subtitle),
                            )
                            MarketplaceSearchAndFilters(
                                searchQuery = uiState.searchQuery,
                                priceFilter = uiState.priceFilter,
                                sortOrder = uiState.sortOrder,
                                favoritesOnly = uiState.favoritesOnly,
                                favoriteCount = uiState.favoriteIds.size,
                                onSearchChange = viewModel::updateSearchQuery,
                                onPriceFilterChange = viewModel::selectPriceFilter,
                                onSortChange = viewModel::selectSortOrder,
                                onToggleFavoritesOnly = viewModel::toggleFavoritesOnly,
                            )
                            CategoryFilterStrip(
                                categories = uiState.categories,
                                selectedCategory = uiState.selectedCategory,
                                onSelectCategory = viewModel::selectCategory,
                            )
                        }
                    }
                }

                // Index 3: Marketplace header
                item(key = "marketplace_header") {
                    val count = (uiState.marketplaceState as? MarketplaceUiState.Success)?.listings?.size ?: 0
                    SectionHeader(
                        title = stringResource(R.string.section_marketplace_title),
                        subtitle = stringResource(R.string.section_marketplace_subtitle),
                        trailing = {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text(
                                    text = stringResource(R.string.marketplace_count_format, count),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        },
                        modifier = Modifier.widthIn(max = 900.dp),
                    )
                }

                // Marketplace items
                when (val state = uiState.marketplaceState) {
                    is MarketplaceUiState.Loading -> {
                        item(key = "marketplace_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    is MarketplaceUiState.Error -> {
                        item(key = "marketplace_error") {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.widthIn(max = 900.dp),
                            )
                        }
                    }

                    is MarketplaceUiState.Success -> {
                        if (state.listings.isEmpty()) {
                            item(key = "marketplace_empty") {
                                EmptyMarketplaceState(
                                    onClearFilter = viewModel::clearAllFilters,
                                    liveModeEnabled = uiState.liveModeEnabled,
                                    modifier = Modifier.widthIn(max = 900.dp),
                                )
                            }
                        } else {
                            val rows = state.listings.chunked(columns)
                            rows.forEachIndexed { rowIndex, rowListings ->
                                item(key = "products_row_${rowIndex}_${rowListings.first().id}") {
                                    Row(
                                        modifier = Modifier
                                            .widthIn(max = 900.dp)
                                            .fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        rowListings.forEach { listing ->
                                            ProductListingCard(
                                                listing = listing,
                                                isFavorite = listing.id in uiState.favoriteIds,
                                                onToggleFavorite = { viewModel.toggleFavorite(listing.id) },
                                                onOrderNow = {
                                                    viewModel.addToCart(listing, 1)
                                                    onOpenCart()
                                                },
                                                onAddToCart = {
                                                    viewModel.addToCart(listing, 1)
                                                },
                                                onClick = { onOpenProductPage(listing) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (columns == 2 && rowListings.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // How It Works
                item(key = "how_it_works") {
                    HowItWorksSection(
                        isWide = isWide,
                        modifier = Modifier
                            .widthIn(max = 900.dp)
                            .padding(top = 6.dp),
                    )
                }

                // Benefits
                item(key = "benefits") {
                    BenefitsSection(
                        isWide = isWide,
                        modifier = Modifier.widthIn(max = 900.dp),
                    )
                }

                // Knowledge Hub, Gemini Farming AI & Support
                item(key = "knowledge_hub_cta") {
                    Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier
                            .widthIn(max = 900.dp)
                            .fillMaxWidth(),
                    ) {
                        androidx.compose.foundation.layout.Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Knowledge Hub, AI Assistant & Support",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = "Practical Kenyan farming guides, an AI assistant clearly labeled as AI (never invents weather, prices, or diagnoses), and direct escalation to certified extension officers.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                androidx.compose.material3.Button(
                                    onClick = { onOpenKnowledgeHub(0) },
                                    modifier = Modifier.weight(1f).testTag("home_open_guides_button"),
                                ) {
                                    Text("Guides")
                                }
                                androidx.compose.material3.OutlinedButton(
                                    onClick = { onOpenKnowledgeHub(1) },
                                    modifier = Modifier.weight(1f).testTag("home_open_ai_button"),
                                ) {
                                    Text("Ask AI")
                                }
                                androidx.compose.material3.OutlinedButton(
                                    onClick = { onOpenKnowledgeHub(2) },
                                    modifier = Modifier.weight(1f).testTag("home_open_support_button"),
                                ) {
                                    Text("Support")
                                }
                            }
                        }
                    }
                }

                // Kenya & localization standards
                item(key = "standards") {
                    StandardsSection(
                        isWide = isWide,
                        modifier = Modifier.widthIn(max = 900.dp),
                    )
                }

                // Footer
                item(key = "footer") {
                    AgriFooter(
                        onPrivacyClick = viewModel::openPrivacySheet,
                        onBackToTop = {
                            coroutineScope.launch {
                                listState.animateScrollToItem(index = 0)
                            }
                        },
                        liveModeEnabled = uiState.liveModeEnabled,
                        modifier = Modifier.widthIn(max = 900.dp),
                    )
                }

                item(key = "nav_bar_spacer") {
                    Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            }
        }
    }

    when (val sheet = uiState.activeSheet) {
        is HomeSheet.None -> Unit
        is HomeSheet.ProductDetail -> ProductDetailSheet(
            listing = sheet.listing,
            onDismiss = viewModel::dismissSheet,
        )
        is HomeSheet.BecomeFarmer -> BecomeFarmerSheet(
            onStartRegistration = onOpenFarmerRegistration,
            onDismiss = viewModel::dismissSheet,
        )
        is HomeSheet.PrivacyModel -> PrivacyModelSheet(
            onDismiss = viewModel::dismissSheet,
        )
        is HomeSheet.OrderBot -> OrderBotSheet(
            listings = uiState.allListings,
            defaultCounty = uiState.buyerCounty,
            onAddItemsToCart = { items ->
                items.forEach { (listing, qty) -> viewModel.addToCart(listing, qty) }
                viewModel.dismissSheet()
                onOpenCart()
            },
            onDismiss = viewModel::dismissSheet,
        )
    }
}
