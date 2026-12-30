package com.example.domain.delivery

import com.example.data.firestore.CartItem
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

const val PLATFORM_COMMISSION_RATE = 0.05
const val PLATFORM_COMMISSION_PERCENT = 5.0

data class CountyCoord(val lat: Double, val lng: Double)

data class FarmerDeliveryBreakdown(
    val farmerKey: String,
    val farmerUid: String?,
    val farmName: String,
    val originCounty: String,
    val destinationCounty: String,
    val distanceKm: Double,
    val totalWeightKg: Double,
    val loadUnits: Int,
    val bulkDiscountPercent: Int,
    val farmerCoversDelivery: Boolean,
    val rawFeeKsh: Long,
    val buyerDeliveryFeeKsh: Long,
    val itemsSubtotalKsh: Long,
    val commissionKsh: Long,
    val netFarmerPayoutKsh: Long,
    val items: List<CartItem>,
)

data class CartDeliverySummary(
    val groups: List<FarmerDeliveryBreakdown>,
    val itemsSubtotalKsh: Long,
    val totalBuyerDeliveryFeeKsh: Long,
    val totalCommissionKsh: Long,
    val grandTotalKsh: Long,
)

/**
 * Automated distance & weight delivery calculator across all 47 Kenyan counties.
 * - Charges at least KSh 100 per <= 2.5 km for goods <= 90 kg.
 * - Tapers inter-county trucking rates beyond 15 km so long-distance orders stay reasonable.
 * - Applies a 5% bulk discount per extra 90 kg load (capped at 35%).
 * - Sets buyer delivery fee to KSh 0 whenever the farmer covers delivery.
 */
object DeliveryCalculator {

    private val COUNTY_COORDS: Map<String, CountyCoord> = mapOf(
        "Mombasa" to CountyCoord(-4.0435, 39.6682),
        "Kwale" to CountyCoord(-4.1737, 39.4521),
        "Kilifi" to CountyCoord(-3.6305, 39.8499),
        "Tana River" to CountyCoord(-1.5000, 40.0000),
        "Lamu" to CountyCoord(-2.2717, 40.9020),
        "Taita Taveta" to CountyCoord(-3.3161, 38.4850),
        "Garissa" to CountyCoord(-0.4532, 39.6460),
        "Wajir" to CountyCoord(1.7471, 40.0573),
        "Mandera" to CountyCoord(3.9373, 41.8569),
        "Marsabit" to CountyCoord(2.3347, 37.9909),
        "Isiolo" to CountyCoord(0.3546, 37.5822),
        "Meru" to CountyCoord(0.0515, 37.6456),
        "Tharaka Nithi" to CountyCoord(-0.3031, 37.7238),
        "Embu" to CountyCoord(-0.5388, 37.4596),
        "Kitui" to CountyCoord(-1.3670, 38.0106),
        "Machakos" to CountyCoord(-1.5177, 37.2634),
        "Makueni" to CountyCoord(-1.8039, 37.6240),
        "Nyandarua" to CountyCoord(-0.1804, 36.5230),
        "Nyeri" to CountyCoord(-0.4167, 36.9500),
        "Kirinyaga" to CountyCoord(-0.6591, 37.3827),
        "Murang'a" to CountyCoord(-0.7839, 37.0400),
        "Kiambu" to CountyCoord(-1.1714, 36.8356),
        "Turkana" to CountyCoord(3.1191, 35.5973),
        "West Pokot" to CountyCoord(1.2389, 35.1119),
        "Samburu" to CountyCoord(1.1000, 36.7000),
        "Trans Nzoia" to CountyCoord(1.0191, 35.0023),
        "Uasin Gishu" to CountyCoord(0.5143, 35.2698),
        "Elgeyo Marakwet" to CountyCoord(0.6746, 35.5082),
        "Nandi" to CountyCoord(0.2000, 35.1000),
        "Baringo" to CountyCoord(0.4919, 35.7430),
        "Laikipia" to CountyCoord(0.0167, 37.0722),
        "Nakuru" to CountyCoord(-0.3031, 36.0800),
        "Narok" to CountyCoord(-1.0875, 35.8771),
        "Kajiado" to CountyCoord(-1.8524, 36.7768),
        "Kericho" to CountyCoord(-0.3689, 35.2863),
        "Bomet" to CountyCoord(-0.7813, 35.3416),
        "Kakamega" to CountyCoord(0.2827, 34.7519),
        "Vihiga" to CountyCoord(0.0768, 34.7223),
        "Bungoma" to CountyCoord(0.5635, 34.5606),
        "Busia" to CountyCoord(0.4608, 34.1115),
        "Siaya" to CountyCoord(0.0612, 34.2881),
        "Kisumu" to CountyCoord(-0.0917, 34.7680),
        "Homa Bay" to CountyCoord(-0.5273, 34.4571),
        "Migori" to CountyCoord(-1.0634, 34.4731),
        "Kisii" to CountyCoord(-0.6773, 34.7796),
        "Nyamira" to CountyCoord(-0.5633, 34.9358),
        "Nairobi" to CountyCoord(-1.2921, 36.8219),
    )

    private val KG_PATTERN = Regex("""(\d+(?:\.\d+)?)\s*kg""", RegexOption.IGNORE_CASE)

    fun estimateDistanceKm(originCounty: String?, destinationCounty: String?): Double {
        val origin = originCounty?.trim().orEmpty().ifBlank { "Nairobi" }
        val dest = destinationCounty?.trim().orEmpty().ifBlank { "Nairobi" }
        if (origin.equals(dest, ignoreCase = true)) {
            return 12.0 // Realistic average intra-county delivery trip
        }
        val a = findCoord(origin) ?: COUNTY_COORDS.getValue("Nairobi")
        val b = findCoord(dest) ?: COUNTY_COORDS.getValue("Nairobi")
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLng = Math.toRadians(b.lng - a.lng)
        val sinLat = sin(dLat / 2)
        val sinLng = sin(dLng / 2)
        val h = sinLat * sinLat +
            cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) *
            sinLng * sinLng
        val c = 2 * atan2(sqrt(h), sqrt(1 - h))
        val roadKm = earthRadiusKm * c * 1.25
        return max(12.0, ((roadKm * 10.0).roundToLong() / 10.0))
    }

    private fun findCoord(name: String): CountyCoord? =
        COUNTY_COORDS.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    fun estimateUnitWeightKg(unit: String): Double {
        val lower = unit.trim().lowercase()
        val match = KG_PATTERN.find(lower)
        if (match != null) {
            val parsed = match.groupValues[1].toDoubleOrNull()
            if (parsed != null && parsed > 0.0) return parsed
        }
        return when {
            "tonne" in lower || lower == "ton" || "metric ton" in lower -> 1000.0
            "crate" in lower -> 20.0
            "bale" in lower -> 12.0
            "tray" in lower -> 2.0
            "bag" in lower || "sack" in lower -> 50.0
            "bunch" in lower -> 10.0
            "bucket" in lower || "debe" in lower -> 18.0
            "litre" in lower || lower == "l" || "liter" in lower -> 1.0
            else -> 1.0
        }
    }

    fun estimateWeightKg(unit: String, quantity: Double): Double =
        (estimateUnitWeightKg(unit) * quantity.coerceAtLeast(0.0))

    /**
     * Core tariff:
     * - <= 15 km: at least KSh 100 for every <= 2.5 km block (for <= 90 kg)
     * - 15–100 km: KSh 600 + KSh 18/km beyond 15 km
     * - > 100 km: KSh 600 + KSh 1,530 + KSh 8/km beyond 100 km
     * - Additional 90 kg load units add 35% of base distance tariff (shared transport)
     * - Bulk discount: 5% off per additional 90 kg load unit, capped at 35% off
     */
    fun calculateFee(
        distanceKm: Double,
        totalWeightKg: Double,
        farmerCoversDelivery: Boolean,
    ): Triple<Long, Int, Int> { // (buyerFeeKsh, loadUnits, bulkDiscountPercent)
        val safeDist = max(0.5, distanceKm)
        val safeWeight = max(0.1, totalWeightKg)
        val loadUnits = max(1, ceil(safeWeight / 90.0).toInt())

        val baseSingleLoadKsh = when {
            safeDist <= 15.0 -> max(100.0, ceil(safeDist / 2.5) * 100.0)
            safeDist <= 100.0 -> 600.0 + (safeDist - 15.0) * 18.0
            else -> 600.0 + (85.0 * 18.0) + (safeDist - 100.0) * 8.0
        }

        val weightAdjusted = baseSingleLoadKsh * (1.0 + (loadUnits - 1) * 0.35)
        val discountPercent = min(35, (loadUnits - 1) * 5)
        val rawFee = (ceil((weightAdjusted * (1.0 - discountPercent / 100.0)) / 10.0) * 10.0)
            .roundToLong()
            .coerceAtLeast(100L)

        val buyerFee = if (farmerCoversDelivery) 0L else rawFee
        return Triple(buyerFee, loadUnits, discountPercent)
    }

    fun calculateCommissionKsh(grossItemTotalKsh: Long): Long =
        (grossItemTotalKsh.coerceAtLeast(0L) * PLATFORM_COMMISSION_RATE).roundToLong()

    fun calculateCartDelivery(
        cartItems: List<CartItem>,
        destinationCounty: String,
    ): CartDeliverySummary {
        if (cartItems.isEmpty()) {
            return CartDeliverySummary(emptyList(), 0L, 0L, 0L, 0L)
        }
        val grouped = cartItems.groupBy { item ->
            item.listing.farmerUid?.takeIf { it.isNotBlank() } ?: "agriconnect_hub"
        }

        val breakdowns = grouped.entries.map { (key, items) ->
            val first = items.first().listing
            val originCounty = first.farmerCounty?.takeIf { it.isNotBlank() } ?: "Nairobi"
            val farmerCovers = items.all { it.listing.farmerCoversDelivery }
            val distanceKm = estimateDistanceKm(originCounty, destinationCounty)
            val totalWeightKg = items.sumOf { estimateWeightKg(it.listing.unit, it.quantity.toDouble()) }
            val (buyerFee, loadUnits, discountPct) = calculateFee(distanceKm, totalWeightKg, farmerCovers)
            val (rawFee, _, _) = calculateFee(distanceKm, totalWeightKg, false)
            val subtotal = items.sumOf { it.listing.approvedPriceKsh.toLong() * it.quantity.toLong() }
            val commission = calculateCommissionKsh(subtotal)
            val netPayout = (subtotal - commission).coerceAtLeast(0L)

            FarmerDeliveryBreakdown(
                farmerKey = key,
                farmerUid = first.farmerUid?.takeIf { it.isNotBlank() },
                farmName = first.farmName?.takeIf { it.isNotBlank() } ?: "AgriConnect Kenya Hub",
                originCounty = originCounty,
                destinationCounty = destinationCounty,
                distanceKm = distanceKm,
                totalWeightKg = ((totalWeightKg * 10.0).roundToLong() / 10.0),
                loadUnits = loadUnits,
                bulkDiscountPercent = discountPct,
                farmerCoversDelivery = farmerCovers,
                rawFeeKsh = rawFee,
                buyerDeliveryFeeKsh = buyerFee,
                itemsSubtotalKsh = subtotal,
                commissionKsh = commission,
                netFarmerPayoutKsh = netPayout,
                items = items,
            )
        }

        val itemsSubtotal = breakdowns.sumOf { it.itemsSubtotalKsh }
        val totalDelivery = breakdowns.sumOf { it.buyerDeliveryFeeKsh }
        val totalCommission = breakdowns.sumOf { it.commissionKsh }
        return CartDeliverySummary(
            groups = breakdowns,
            itemsSubtotalKsh = itemsSubtotal,
            totalBuyerDeliveryFeeKsh = totalDelivery,
            totalCommissionKsh = totalCommission,
            grandTotalKsh = itemsSubtotal + totalDelivery,
        )
    }
}
