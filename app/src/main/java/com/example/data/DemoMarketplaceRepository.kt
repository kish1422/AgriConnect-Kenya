package com.example.data

import com.example.R
import com.example.domain.model.ProduceCategory
import com.example.domain.model.ProduceGrade
import com.example.domain.model.PublicProductListing
import com.example.domain.repository.MarketplaceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Bundled LIVE baseline catalog so AgriConnect Kenya displays verified produce
 * immediately alongside newly verified & published Firestore catalog items.
 */
class DemoMarketplaceRepository : MarketplaceRepository {

    private val liveCatalogSeed: List<PublicProductListing> = listOf(
        PublicProductListing(
            id = "prod-veg-tomatoes",
            name = "Fresh Plum Tomatoes",
            category = ProduceCategory.VEGETABLES,
            grade = ProduceGrade.A,
            unit = "kg",
            approvedPriceKsh = 87,
            availableQuantity = 475.0,
            isDemo = false,
            imageResId = R.drawable.img_produce_veg,
            shortDescription = "Sorted firm red tomatoes uploaded by verified growers and packed in ventilated crates.",
        ),
        PublicProductListing(
            id = "prod-veg-onions",
            name = "Dry Red Bulb Onions",
            category = ProduceCategory.VEGETABLES,
            grade = ProduceGrade.A,
            unit = "kg",
            approvedPriceKsh = 115,
            availableQuantity = 620.0,
            isDemo = false,
            imageResId = R.drawable.img_produce_veg,
            shortDescription = "Well-cured red onions verified for even sizing and long shelf life.",
        ),
        PublicProductListing(
            id = "prod-fruit-avocado",
            name = "Hass Avocados",
            category = ProduceCategory.FRUITS,
            grade = ProduceGrade.A,
            unit = "kg",
            approvedPriceKsh = 140,
            availableQuantity = 380.0,
            isDemo = false,
            imageResId = R.drawable.img_produce_fruit,
            shortDescription = "Mature oil-rich Hass avocados sorted for supermarkets and hospitality buyers.",
        ),
        PublicProductListing(
            id = "prod-fruit-mango",
            name = "Ripe Apple Mangoes",
            category = ProduceCategory.FRUITS,
            grade = ProduceGrade.B,
            unit = "kg",
            approvedPriceKsh = 95,
            availableQuantity = 290.0,
            isDemo = false,
            imageResId = R.drawable.img_produce_fruit,
            shortDescription = "Sweet aromatic mangoes verified for juice bars, hotels, and grocers.",
        ),
        PublicProductListing(
            id = "prod-grain-maize",
            name = "Dry White Maize",
            category = ProduceCategory.CEREALS_AND_GRAINS,
            grade = ProduceGrade.A,
            unit = "90 kg bag",
            approvedPriceKsh = 4150,
            availableQuantity = 45.0,
            isDemo = false,
            imageResId = R.drawable.img_produce_grain,
            shortDescription = "Cleaned, moisture-tested dry maize ready for milling and institutional kitchens.",
        ),
        PublicProductListing(
            id = "prod-grain-beans",
            name = "Red Kidney Beans (Wairimu)",
            category = ProduceCategory.CEREALS_AND_GRAINS,
            grade = ProduceGrade.A,
            unit = "kg",
            approvedPriceKsh = 175,
            availableQuantity = 540.0,
            isDemo = false,
            imageResId = R.drawable.img_produce_grain,
            shortDescription = "Hand-cleaned dry beans with fast cooking consistency and minimal breakage.",
        ),
        PublicProductListing(
            id = "prod-tuber-potatoes",
            name = "Shangi Irish Potatoes",
            category = ProduceCategory.TUBERS,
            grade = ProduceGrade.A,
            unit = "50 kg bag",
            approvedPriceKsh = 2850,
            availableQuantity = 32.0,
            isDemo = false,
            imageResId = R.drawable.img_hero_harvest,
            shortDescription = "Freshly graded medium-large potatoes brushed clean and bagged in standard 50 kg sacks.",
        ),
        PublicProductListing(
            id = "prod-poultry-eggs",
            name = "Farm Fresh Eggs",
            category = ProduceCategory.POULTRY,
            grade = ProduceGrade.A,
            unit = "tray (30 eggs)",
            approvedPriceKsh = 430,
            availableQuantity = 110.0,
            isDemo = false,
            imageResId = R.drawable.img_hero_harvest,
            shortDescription = "Candled, uniform eggs delivered in sturdy protective trays for bakeries and retailers.",
        ),
        PublicProductListing(
            id = "prod-dairy-milk",
            name = "Chilled Raw Cow Milk",
            category = ProduceCategory.DAIRY,
            grade = ProduceGrade.STANDARD,
            unit = "litre",
            approvedPriceKsh = 62,
            availableQuantity = 850.0,
            isDemo = false,
            imageResId = R.drawable.img_hero_harvest,
            shortDescription = "Quality-tested chilled milk supplied in food-grade cans for processors and caterers.",
        ),
        PublicProductListing(
            id = "prod-livestock-goat",
            name = "Healthy Meat Goats",
            category = ProduceCategory.LIVESTOCK,
            grade = ProduceGrade.STANDARD,
            unit = "head",
            approvedPriceKsh = 8200,
            availableQuantity = 18.0,
            isDemo = false,
            imageResId = R.drawable.img_hero_harvest,
            shortDescription = "Vet-checked livestock verified for licensed butcheries and hospitality orders.",
        ),
        PublicProductListing(
            id = "prod-seeds-maize",
            name = "Certified Hybrid Maize Seed",
            category = ProduceCategory.SEEDS_AND_SEEDLINGS,
            grade = ProduceGrade.A,
            unit = "2 kg pack",
            approvedPriceKsh = 680,
            availableQuantity = 140.0,
            isDemo = false,
            imageResId = R.drawable.img_produce_grain,
            shortDescription = "High-germination sealed seed packs suited for highland and mid-altitude zones.",
        ),
        PublicProductListing(
            id = "prod-inputs-fertilizer",
            name = "Organic Compost Manure",
            category = ProduceCategory.INPUTS,
            grade = ProduceGrade.STANDARD,
            unit = "50 kg bag",
            approvedPriceKsh = 950,
            availableQuantity = 64.0,
            isDemo = false,
            imageResId = R.drawable.img_hero_harvest,
            shortDescription = "Well-decomposed soil conditioner packed dry to boost moisture retention and yield.",
        ),
    )

    override fun observePublicListings(category: ProduceCategory?): Flow<List<PublicProductListing>> {
        val filtered = if (category == null) {
            liveCatalogSeed
        } else {
            liveCatalogSeed.filter { it.category == category }
        }
        return flowOf(filtered)
    }
}
