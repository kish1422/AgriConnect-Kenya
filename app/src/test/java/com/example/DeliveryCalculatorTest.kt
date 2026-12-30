package com.example

import com.example.data.firestore.CartItem
import com.example.data.firestore.extractMpesaCodeFromMessage
import com.example.domain.delivery.DeliveryCalculator
import com.example.domain.delivery.PLATFORM_COMMISSION_RATE
import com.example.domain.model.ProduceCategory
import com.example.domain.model.ProduceGrade
import com.example.domain.model.PublicProductListing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeliveryCalculatorTest {

    @Test
    fun deliveryFeeIsAlwaysZeroForAllDistancesAndWeights() {
        val (feeShort, loadsShort, discountShort) = DeliveryCalculator.calculateFee(2.5, 50.0, false)
        assertEquals(0L, feeShort)
        assertEquals(1, loadsShort)
        assertEquals(0, discountShort)

        val (feeLong, _, _) = DeliveryCalculator.calculateFee(480.0, 1200.0, false)
        assertEquals(0L, feeLong)

        val (feeCovered, _, _) = DeliveryCalculator.calculateFee(180.0, 120.0, true)
        assertEquals(0L, feeCovered)
    }

    @Test
    fun deliveryCoverageLabelReflectsScopeAndDestinations() {
        val base = PublicProductListing(
            id = "p1",
            name = "Tomatoes",
            category = ProduceCategory.VEGETABLES,
            grade = ProduceGrade.A,
            unit = "crate",
            approvedPriceKsh = 1000,
            availableQuantity = 10.0,
            shortDescription = "Fresh",
        )
        assertEquals("Delivers Countrywide", base.copy(deliveryScope = "COUNTRYWIDE").deliveryCoverageLabel())
        assertEquals(
            "Delivers to: Nairobi, Kiambu",
            base.copy(deliveryScope = "SPECIFIC_DESTINATIONS", deliveryDestinations = "Nairobi, Kiambu").deliveryCoverageLabel(),
        )
        assertEquals("Farm Pickup Only", base.copy(deliveryScope = "PICKUP_ONLY").deliveryCoverageLabel())
    }

    @Test
    fun multiFarmerCartGroupsSeparatelyWithZeroDeliveryFeeAnd5PercentCommission() {
        val farmerAProduct = PublicProductListing(
            id = "tomatoes_a",
            name = "Tomatoes",
            category = ProduceCategory.VEGETABLES,
            grade = ProduceGrade.A,
            unit = "20 kg crate",
            approvedPriceKsh = 1000,
            availableQuantity = 50.0,
            shortDescription = "Fresh tomatoes",
            farmerUid = "farmer_a",
            farmName = "Mwea Farm",
            farmerCounty = "Kirinyaga",
            farmerCoversDelivery = false,
            deliveryScope = "PICKUP_ONLY",
            farmerListing = true,
        )
        val farmerBProduct = PublicProductListing(
            id = "maize_b",
            name = "Dry Maize",
            category = ProduceCategory.CEREALS_AND_GRAINS,
            grade = ProduceGrade.A,
            unit = "90 kg bag",
            approvedPriceKsh = 4000,
            availableQuantity = 20.0,
            shortDescription = "Dry white maize",
            farmerUid = "farmer_b",
            farmName = "Eldoret Grain Farm",
            farmerCounty = "Uasin Gishu",
            farmerCoversDelivery = true,
            deliveryScope = "COUNTRYWIDE",
            farmerListing = true,
        )

        val summary = DeliveryCalculator.calculateCartDelivery(
            cartItems = listOf(
                CartItem(farmerAProduct, 2), // 2,000
                CartItem(farmerBProduct, 1), // 4,000
            ),
            destinationCounty = "Nairobi",
        )

        assertEquals(2, summary.groups.size)
        assertEquals(6000L, summary.itemsSubtotalKsh)
        assertEquals(0L, summary.totalBuyerDeliveryFeeKsh)
        assertEquals(6000L, summary.grandTotalKsh)
        assertEquals((6000L * PLATFORM_COMMISSION_RATE).toLong(), summary.totalCommissionKsh)
        assertEquals(300L, summary.totalCommissionKsh)

        val groupA = summary.groups.first { it.farmerUid == "farmer_a" }
        val groupB = summary.groups.first { it.farmerUid == "farmer_b" }
        assertEquals(0L, groupA.buyerDeliveryFeeKsh)
        assertEquals(0L, groupB.buyerDeliveryFeeKsh)
        assertEquals(100L, groupA.commissionKsh)
        assertEquals(1900L, groupA.netFarmerPayoutKsh)
        assertEquals(200L, groupB.commissionKsh)
        assertEquals(3800L, groupB.netFarmerPayoutKsh)
    }

    @Test
    fun extractsMpesaConfirmationCodeFromForwardedSms() {
        val sample = "QWE45RTY67 Confirmed. Ksh2,500.00 sent to AGRICONNECT KENYA LTD on 30/12/26 at 10:15 AM."
        assertEquals("QWE45RTY67", extractMpesaCodeFromMessage(sample))
        assertNull(extractMpesaCodeFromMessage("no code here"))
    }
}
