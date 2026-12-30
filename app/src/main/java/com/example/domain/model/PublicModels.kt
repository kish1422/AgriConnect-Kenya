package com.example.domain.model

import androidx.annotation.DrawableRes

/**
 * Public catalog listing exposed to buyers and visitors.
 *
 * PRIVACY RULE: Never add farmer names, phones, counties, submission IDs,
 * or farm-gate prices to this model or its backing Firestore collection.
 */
data class PublicProductListing(
    val id: String,
    val name: String,
    val category: ProduceCategory,
    val grade: ProduceGrade,
    val unit: String,
    val approvedPriceKsh: Int,
    val availableQuantity: Double,
    val isDemo: Boolean = false,
    @param:DrawableRes val imageResId: Int? = null,
    val imageDataUrl: String? = null,
    val shortDescription: String,
    val farmerUid: String? = null,
    val farmName: String? = null,
    val farmerCounty: String? = null,
    val farmerCoversDelivery: Boolean = false,
    val deliveryScope: String = "COUNTRYWIDE",
    val deliveryDestinations: String? = null,
    val verificationStatus: String = "VERIFIED",
    val farmerListing: Boolean = false,
) {
    fun deliveryCoverageLabel(): String {
        val scope = deliveryScope.ifBlank { if (farmerCoversDelivery) "COUNTRYWIDE" else "PICKUP_ONLY" }
        val dest = deliveryDestinations?.trim().orEmpty()
        return when (scope) {
            "COUNTRYWIDE" -> "Delivers Countrywide"
            "SPECIFIC_DESTINATIONS" -> if (dest.isNotBlank()) "Delivers to: $dest" else "Specific Destinations"
            else -> "Farm Pickup Only"
        }
    }
}

