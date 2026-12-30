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
import org.junit.Assert.assertTrue
import org.junit.Test

class DeliveryCalculatorTest {

    @Test
    fun sameCountyDistanceIsRealisticMinimum() {
        assertEquals(12.0, DeliveryCalculator.estimateDistanceKm("Nairobi", "Nairobi"), 0.01)
        assertEquals(12.0, DeliveryCalculator.estimateDistanceKm("kiambu", "Kiambu"), 0.01)
    }

    @Test
    fun shortDistanceSmallLoadChargesAtLeast100Per2Point5Km() {
        val (fee2_5, loads1, discount1) = DeliveryCalculator.calculateFee(2.5, 50.0, false)
        assertEquals(100L, fee2_5)
        assertEquals(1, loads1)
        assertEquals(0, discount1)

        val (fee5, _, _) = DeliveryCalculator.calculateFee(5.0, 90.0, false)
        assertEquals(200L, fee5)

        val (fee12, _, _) = DeliveryCalculator.calculateFee(12.0, 40.0, false)
        assertTrue("12 km fee ($fee12) should be >= KSh 500", fee12 >= 500L)
    }

    @Test
    fun farmerCoversDeliverySetsBuyerFeeToZero() {
        val (fee, _, _) = DeliveryCalculator.calculateFee(180.0, 120.0, true)
        assertEquals(0L, fee)
    }

    @Test
    fun bulkLoadsApply5PercentDiscountPerExtraLoadCappedAt35Percent() {
        val (_, loads2, discount2) = DeliveryCalculator.calculateFee(20.0, 180.0, false)
        assertEquals(2, loads2)
        assertEquals(5, discount2)

        val (_, loads12, discount12) = DeliveryCalculator.calculateFee(20.0, 1200.0, false)
        assertTrue(loads12 >= 12)
        assertEquals(35, discount12)
    }

    @Test
    fun interCountyTaperIsReasonableAndHigherThanIntraCounty() {
        val intra = DeliveryCalculator.estimateDistanceKm("Nairobi", "Nairobi")
        val mombasa = DeliveryCalculator.estimateDistanceKm("Nairobi", "Mombasa")
        assertTrue("Mombasa distance ($mombasa) should be > 450 km", mombasa > 450.0)

        val (intraFee, _, _) = DeliveryCalculator.calculateFee(intra, 90.0, false)
        val (mombasaFee, _, _) = DeliveryCalculator.calculateFee(mombasa, 90.0, false)
        assertTrue(mombasaFee > intraFee)
        assertTrue("Long haul single load ($mombasaFee) should be reasonable (< 10,000)", mombasaFee < 10_000L)
    }

    @Test
    fun multiFarmerCartGroupsSeparatelyAndComputes5PercentCommission() {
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
            farmerListing = true,
        )

        val summary = DeliveryCalculator.calculateCartDelivery(
            cartItems = listOf(
                CartItem(farmerAProduct, 2), // 2,000
                CartItem(farmerBProduct, 1), // 4,000 (free delivery)
            ),
            destinationCounty = "Nairobi",
        )

        assertEquals(2, summary.groups.size)
        assertEquals(6000L, summary.itemsSubtotalKsh)
        assertEquals((6000L * PLATFORM_COMMISSION_RATE).toLong(), summary.totalCommissionKsh)
        assertEquals(300L, summary.totalCommissionKsh)

        val groupA = summary.groups.first { it.farmerUid == "farmer_a" }
        val groupB = summary.groups.first { it.farmerUid == "farmer_b" }
        assertTrue(groupA.buyerDeliveryFeeKsh > 0L)
        assertEquals(0L, groupB.buyerDeliveryFeeKsh)
        assertEquals(100L, groupA.commissionKsh)
        assertEquals(1900L, groupA.netFarmerPayoutKsh)
        assertEquals(200L, groupB.commissionKsh)
        assertEquals(3800L, groupB.netFarmerPayoutKsh)
        assertEquals(summary.itemsSubtotalKsh + summary.totalBuyerDeliveryFeeKsh, summary.grandTotalKsh)
    }

    @Test
    fun extractsMpesaConfirmationCodeFromForwardedSms() {
        val sample = "QWE45RTY67 Confirmed. Ksh2,500.00 sent to AGRICONNECT KENYA LTD on 30/12/26 at 10:15 AM."
        assertEquals("QWE45RTY67", extractMpesaCodeFromMessage(sample))
        assertNull(extractMpesaCodeFromMessage("no code here"))
    }
}
