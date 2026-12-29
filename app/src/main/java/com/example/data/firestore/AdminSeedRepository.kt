package com.example.data.firestore

import com.example.data.FirestoreCollections
import com.example.domain.model.BuyerType
import com.example.domain.model.ProduceCategory
import com.example.domain.model.ProduceGrade
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

data class SeedSyncSummary(
    val productsAdded: Int,
    val farmersAdded: Int,
    val buyersAdded: Int,
)

/**
 * Idempotent CEO/Super Admin sync that populates Firestore with:
 * - 12 LIVE `public_catalog` products matching bundled `prod-*` IDs
 * - 3 verified farmers (`APPROVED`) + 2 unverified farmers (`PENDING`)
 * - 7 verified buyers + 4 unverified buyers
 * - Matching `user_accounts` directory rows and `platform_config/global` (`liveModeEnabled = true`)
 *
 * Security note: Contains ZERO passwords or Firebase Auth credentials.
 * Actual Auth sign-in passwords are created exclusively server-side via `seedProductionData.ts`
 * or the Firebase Console.
 */
class AdminSeedRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private data class SeedFarmer(
        val id: String,
        val email: String,
        val fullName: String,
        val county: String,
        val farmName: String,
        val farmSizeAcres: Double,
        val primaryProduce: String,
        val phoneE164: String,
        val verified: Boolean,
    )

    private data class SeedBuyer(
        val id: String,
        val email: String,
        val fullName: String,
        val organizationName: String?,
        val buyerType: BuyerType,
        val county: String,
        val phoneE164: String,
        val verified: Boolean,
    )

    private data class SeedProduct(
        val id: String,
        val name: String,
        val category: ProduceCategory,
        val grade: ProduceGrade,
        val unit: String,
        val approvedPriceKsh: Long,
        val availableQuantity: Double,
        val shortDescription: String,
    )

    private val farmers = listOf(
        // 3 Verified Farmers
        SeedFarmer("seed_farmer_kamau", "kamau@gmail.com", "Kamau Mwenda", "Kiambu", "Green Valley Ridge Farm", 12.5, "Tomatoes, Red Onions", "+254712000101", true),
        SeedFarmer("seed_farmer_wanjiku", "wanjiku@gmail.com", "Wanjiku Ndirangu", "Murang'a", "Kandara Highland Orchards", 18.0, "Hass Avocados, Mangoes", "+254712000102", true),
        SeedFarmer("seed_farmer_otieno", "otieno@gmail.com", "Otieno Ochieng", "Trans Nzoia", "Kitale Maize Cooperative", 45.0, "Dry White Maize, Red Beans", "+254712000103", true),
        // 2 Unverified Farmers
        SeedFarmer("seed_farmer_mwangi", "mwangi@gmail.com", "Mwangi Kariuki", "Nyandarua", "Ol Kalou Fresh Tubers", 8.0, "Irish Potatoes", "+254712000104", false),
        SeedFarmer("seed_farmer_chebet", "chebet@gmail.com", "Chebet Korir", "Nakuru", "Rift Dairy & Poultry Farm", 6.5, "Cow Milk, Farm Fresh Eggs", "+254712000105", false),
    )

    private val buyers = listOf(
        // 7 Verified Buyers
        SeedBuyer("seed_buyer_njoroge", "njoroge@gmail.com", "Njoroge Gitau", "Thika High School Kitchen", BuyerType.INSTITUTION, "Kiambu", "+254722000201", true),
        SeedBuyer("seed_buyer_akinyi", "akinyi@gmail.com", "Akinyi Omondi", "Fresh Basket Grocers", BuyerType.RETAILER, "Nairobi", "+254722000202", true),
        SeedBuyer("seed_buyer_hassan", "hassan@gmail.com", "Hassan Abdullahi", "Savannah Hotel Group", BuyerType.RESTAURANT, "Mombasa", "+254722000203", true),
        SeedBuyer("seed_buyer_kariuki", "kariuki@gmail.com", "Kariuki Maina", "Ruiru Grain Wholesalers", BuyerType.WHOLESALER, "Kiambu", "+254722000204", true),
        SeedBuyer("seed_buyer_muthoni", "muthoni@gmail.com", "Muthoni Waithera", "Juja Academy Catering", BuyerType.INSTITUTION, "Kiambu", "+254722000205", true),
        SeedBuyer("seed_buyer_barasa", "barasa@gmail.com", "Barasa Wekesa", "Metro Foods Kenya Ltd", BuyerType.COMPANY, "Kisumu", "+254722000206", true),
        SeedBuyer("seed_buyer_zainab", "zainab@gmail.com", "Zainab Mohamed", "Westlands Bistro", BuyerType.RESTAURANT, "Nairobi", "+254722000207", true),
        // 4 Unverified Buyers
        SeedBuyer("seed_buyer_kiprop", "kiprop@gmail.com", "Kiprop Ruto", null, BuyerType.INDIVIDUAL, "Uasin Gishu", "+254722000208", false),
        SeedBuyer("seed_buyer_mercy", "mercy@gmail.com", "Mercy Wambui", "Mercy Quickmart", BuyerType.RETAILER, "Machakos", "+254722000209", false),
        SeedBuyer("seed_buyer_omondi", "omondi@gmail.com", "Omondi Juma", "Lakeside Kitchens", BuyerType.RESTAURANT, "Kisumu", "+254722000210", false),
        SeedBuyer("seed_buyer_salome", "salome@gmail.com", "Salome Njeri", null, BuyerType.INDIVIDUAL, "Nakuru", "+254722000211", false),
    )

    private val products = listOf(
        SeedProduct("prod-veg-tomatoes", "Fresh Plum Tomatoes", ProduceCategory.VEGETABLES, ProduceGrade.A, "kg", 87L, 475.0, "Sorted firm red tomatoes uploaded by verified growers and packed in ventilated crates."),
        SeedProduct("prod-veg-onions", "Dry Red Bulb Onions", ProduceCategory.VEGETABLES, ProduceGrade.A, "kg", 115L, 620.0, "Well-cured red onions verified for even sizing and long shelf life."),
        SeedProduct("prod-fruit-avocado", "Hass Avocados", ProduceCategory.FRUITS, ProduceGrade.A, "kg", 140L, 380.0, "Mature oil-rich Hass avocados sorted for supermarkets and hospitality buyers."),
        SeedProduct("prod-fruit-mango", "Ripe Apple Mangoes", ProduceCategory.FRUITS, ProduceGrade.B, "kg", 95L, 290.0, "Sweet aromatic mangoes verified for juice bars, hotels, and grocers."),
        SeedProduct("prod-grain-maize", "Dry White Maize", ProduceCategory.CEREALS_AND_GRAINS, ProduceGrade.A, "90 kg bag", 4150L, 45.0, "Cleaned, moisture-tested dry maize ready for milling and institutional kitchens."),
        SeedProduct("prod-grain-beans", "Red Kidney Beans (Wairimu)", ProduceCategory.CEREALS_AND_GRAINS, ProduceGrade.A, "kg", 175L, 540.0, "Hand-cleaned dry beans with fast cooking consistency and minimal breakage."),
        SeedProduct("prod-tuber-potatoes", "Shangi Irish Potatoes", ProduceCategory.TUBERS, ProduceGrade.A, "50 kg bag", 2850L, 32.0, "Freshly graded medium-large potatoes brushed clean and bagged in standard 50 kg sacks."),
        SeedProduct("prod-poultry-eggs", "Farm Fresh Eggs", ProduceCategory.POULTRY, ProduceGrade.A, "tray (30 eggs)", 430L, 110.0, "Candled, uniform eggs delivered in sturdy protective trays for bakeries and retailers."),
        SeedProduct("prod-dairy-milk", "Chilled Raw Cow Milk", ProduceCategory.DAIRY, ProduceGrade.STANDARD, "litre", 62L, 850.0, "Quality-tested chilled milk supplied in food-grade cans for processors and caterers."),
        SeedProduct("prod-livestock-goat", "Healthy Meat Goats", ProduceCategory.LIVESTOCK, ProduceGrade.STANDARD, "head", 8200L, 18.0, "Vet-checked livestock verified for licensed butcheries and hospitality orders."),
        SeedProduct("prod-seeds-maize", "Certified Hybrid Maize Seed", ProduceCategory.SEEDS_AND_SEEDLINGS, ProduceGrade.A, "2 kg pack", 680L, 140.0, "High-germination sealed seed packs suited for highland and mid-altitude zones."),
        SeedProduct("prod-inputs-fertilizer", "Organic Compost Manure", ProduceCategory.INPUTS, ProduceGrade.STANDARD, "50 kg bag", 950L, 64.0, "Well-decomposed soil conditioner packed dry to boost moisture retention and yield."),
    )

    suspend fun syncStarterCatalogAndDirectory(): Result<SeedSyncSummary> {
        return try {
            val user = auth.currentUser
                ?: return Result.failure(IllegalStateException("Sign in as CEO / Super Admin first."))
            val adminUid = user.uid
            val adminEmail = user.email.orEmpty()

            // 1. Ensure LIVE mode flag is enabled
            db.collection(FirestoreCollections.PLATFORM_CONFIG).document("global")
                .set(
                    mapOf(
                        "liveModeEnabled" to true,
                        "updatedAtMillis" to System.currentTimeMillis(),
                        "updatedByUid" to adminUid,
                        "updatedByEmail" to adminEmail,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                    SetOptions.merge(),
                )
                .await()

            var productsAdded = 0
            for (item in products) {
                val ref = db.collection(FirestoreCollections.PUBLIC_CATALOG).document(item.id)
                if (!ref.get().await().exists()) {
                    ref.set(
                        mapOf(
                            "name" to item.name,
                            "category" to item.category.name,
                            "grade" to item.grade.name,
                            "unit" to item.unit,
                            "approvedPriceKsh" to item.approvedPriceKsh,
                            "availableQuantity" to item.availableQuantity,
                            "shortDescription" to item.shortDescription,
                            "active" to true,
                            "publishedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                    productsAdded++
                }
            }

            var farmersAdded = 0
            for (farmer in farmers) {
                val accountRef = db.collection(FirestoreCollections.USER_ACCOUNTS).document(farmer.id)
                if (!accountRef.get().await().exists()) {
                    accountRef.set(
                        mapOf(
                            "userId" to farmer.id,
                            "role" to SelectableRole.FARMER.name,
                            "email" to farmer.email,
                            "displayName" to farmer.fullName,
                            "emailVerified" to farmer.verified,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
                val profileRef = db.collection(FirestoreCollections.FARMER_PROFILES).document(farmer.id)
                if (!profileRef.get().await().exists()) {
                    val payload = mutableMapOf<String, Any?>(
                        "userId" to farmer.id,
                        "fullName" to farmer.fullName,
                        "email" to farmer.email,
                        "phoneE164" to farmer.phoneE164,
                        "county" to farmer.county,
                        "farmName" to farmer.farmName,
                        "farmSizeAcres" to farmer.farmSizeAcres,
                        "primaryProduce" to farmer.primaryProduce,
                        "idDocumentStatus" to DocumentUploadStatus.NOT_UPLOADED.name,
                        "farmPhotoStatus" to DocumentUploadStatus.NOT_UPLOADED.name,
                        "emailVerified" to farmer.verified,
                        "phoneVerified" to farmer.verified,
                        "verificationStatus" to if (farmer.verified) {
                            FarmerApprovalStatus.APPROVED.name
                        } else {
                            FarmerApprovalStatus.PENDING.name
                        },
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    if (farmer.verified) {
                        payload["reviewedByAdminUid"] = adminUid
                        payload["reviewedAt"] = FieldValue.serverTimestamp()
                    }
                    profileRef.set(payload.filterValues { it != null }).await()
                    farmersAdded++
                }
            }

            var buyersAdded = 0
            for (buyer in buyers) {
                val accountRef = db.collection(FirestoreCollections.USER_ACCOUNTS).document(buyer.id)
                if (!accountRef.get().await().exists()) {
                    accountRef.set(
                        mapOf(
                            "userId" to buyer.id,
                            "role" to SelectableRole.BUYER.name,
                            "email" to buyer.email,
                            "displayName" to buyer.fullName,
                            "emailVerified" to buyer.verified,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
                val profileRef = db.collection(FirestoreCollections.BUYER_PROFILES).document(buyer.id)
                if (!profileRef.get().await().exists()) {
                    val payload = mutableMapOf<String, Any?>(
                        "userId" to buyer.id,
                        "fullName" to buyer.fullName,
                        "organizationName" to buyer.organizationName,
                        "buyerType" to buyer.buyerType.name,
                        "email" to buyer.email,
                        "phoneE164" to buyer.phoneE164,
                        "county" to buyer.county,
                        "emailVerified" to buyer.verified,
                        "allowPayAfterDelivery" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ).filterValues { it != null }
                    profileRef.set(payload).await()
                    buyersAdded++
                }
            }

            Result.success(
                SeedSyncSummary(
                    productsAdded = productsAdded,
                    farmersAdded = farmersAdded,
                    buyersAdded = buyersAdded,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "seed_sync")
            Result.failure(e)
        }
    }
}
