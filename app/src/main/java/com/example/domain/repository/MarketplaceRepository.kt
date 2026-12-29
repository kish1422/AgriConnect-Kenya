package com.example.domain.repository

import com.example.domain.model.ProduceCategory
import com.example.domain.model.PublicProductListing
import kotlinx.coroutines.flow.Flow

/**
 * Abstraction for the public combined catalog.
 *
 * Stage 1 uses [com.example.data.DemoMarketplaceRepository] (clearly marked DEMO).
 * Stage 2 swaps in a Firestore-backed repository reading only `public_catalog`.
 */
interface MarketplaceRepository {
    fun observePublicListings(category: ProduceCategory? = null): Flow<List<PublicProductListing>>
}
