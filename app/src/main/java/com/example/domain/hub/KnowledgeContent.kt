package com.example.domain.hub

enum class KnowledgeCategory(val label: String) {
    ALL("All"),
    SOIL_NUTRITION("Soil & Fertilizer"),
    PEST_DISEASE("Pests & Safety"),
    POST_HARVEST("Post-Harvest"),
    QUALITY_GRADING("Grading"),
    FARM_BUSINESS("Farm Records"),
}

data class KnowledgeArticle(
    val id: String,
    val category: KnowledgeCategory,
    val title: String,
    val readTimeMinutes: Int,
    val summary: String,
    val keyPoints: List<String>,
    val safetyNote: String? = null,
)

object KnowledgeHubData {
    val articles: List<KnowledgeArticle> = listOf(
        KnowledgeArticle(
            id = "kh_soil_test",
            category = KnowledgeCategory.SOIL_NUTRITION,
            title = "Why Soil Testing Comes Before Fertilizer",
            readTimeMinutes = 3,
            summary = "Testing soil pH and nutrients prevents wasted spending on the wrong fertilizer and protects yields over time.",
            keyPoints = listOf(
                "Sample soil from 5–8 spots across the plot in a zig-zag pattern (15–20 cm deep).",
                "Mix samples in a clean bucket, remove stones/roots, and air-dry before sending to a certified lab or county extension office.",
                "Apply lime only when pH results confirm acidic soil.",
            ),
        ),
        KnowledgeArticle(
            id = "kh_post_harvest",
            category = KnowledgeCategory.POST_HARVEST,
            title = "Cutting Post-Harvest Spoilage by Sorting Early",
            readTimeMinutes = 4,
            summary = "Simple shade, clean crates, and early sorting help produce stay fresh longer from farm gate to aggregation center.",
            keyPoints = listOf(
                "Harvest during cool morning or late afternoon hours to reduce field heat.",
                "Move produce into shade immediately and keep it off bare soil.",
                "Separate damaged or bruised items from Grade A stock so spoilage does not spread.",
                "Use ventilated crates instead of tightly packed sacks for tomatoes, mangoes, and avocados.",
            ),
        ),
        KnowledgeArticle(
            id = "kh_grading",
            category = KnowledgeCategory.QUALITY_GRADING,
            title = "Understanding Produce Grades (A, B, Standard)",
            readTimeMinutes = 3,
            summary = "Consistent grading ensures AgriConnect combines matching lots fairly and protects buyer trust.",
            keyPoints = listOf(
                "Grade A: Uniform size, mature, firm, clean, free from bruises or pest damage.",
                "Grade B: Good eating quality with minor size variation or light surface marks.",
                "Standard: Healthy bulk produce suitable for cooking, processing, or local retail.",
            ),
        ),
        KnowledgeArticle(
            id = "kh_ipm_safety",
            category = KnowledgeCategory.PEST_DISEASE,
            title = "Safe Pest & Disease Checks (When to Call an Officer)",
            readTimeMinutes = 4,
            summary = "Start with scouting and hygiene. Serious outbreaks or chemical decisions must go to a certified extension officer.",
            keyPoints = listOf(
                "Walk rows twice a week to check undersides of leaves, stems, and fruit.",
                "Remove heavily infected crop debris and rotate crop families across seasons.",
                "Never guess pesticide dosages or mix unapproved chemicals.",
            ),
            safetyNote = "If you suspect bacterial wilt, late blight, fall armyworm outbreaks, livestock illness, or chemical exposure, escalate immediately to a county agricultural extension officer.",
        ),
        KnowledgeArticle(
            id = "kh_records",
            category = KnowledgeCategory.FARM_BUSINESS,
            title = "Simple Farm Record Keeping for Better Pricing",
            readTimeMinutes = 3,
            summary = "Tracking seed, labour, transport, and harvest weights shows your real profit per season.",
            keyPoints = listOf(
                "Write down input costs (seed, fertilizer, labour, irrigation) on the day you spend.",
                "Weigh harvested produce accurately before submitting to AgriConnect.",
                "Keep your receipts and M-Pesa confirmation codes for at least 7 years.",
            ),
        ),
        KnowledgeArticle(
            id = "kh_rotation",
            category = KnowledgeCategory.SOIL_NUTRITION,
            title = "Practical Crop Rotation for Kenyan Smallholders",
            readTimeMinutes = 3,
            summary = "Rotating legumes with cereals or vegetables rebuilds nitrogen and breaks pest cycles.",
            keyPoints = listOf(
                "Follow heavy feeders (maize, tomatoes, cabbage) with legumes (beans, cowpeas, green grams).",
                "Avoid planting the same crop family (e.g., tomato, potato, capsicum) on the same plot back-to-back.",
            ),
        ),
        KnowledgeArticle(
            id = "kh_drying_grains",
            category = KnowledgeCategory.POST_HARVEST,
            title = "Drying & Storing Maize Safely Against Aflatoxin",
            readTimeMinutes = 4,
            summary = "Thorough drying and clean off-the-floor storage keep cereals safe and market-ready.",
            keyPoints = listOf(
                "Dry grains on clean tarpaulins or raised racks — never on bare earth.",
                "Check moisture with a meter where possible before sealing hermetic bags.",
                "Stack bags on wooden pallets away from damp walls.",
            ),
        ),
        KnowledgeArticle(
            id = "kh_chemical_ppe",
            category = KnowledgeCategory.PEST_DISEASE,
            title = "Chemical Storage & Personal Safety Basics",
            readTimeMinutes = 3,
            summary = "Always follow the manufacturer label, store products locked away, and observe pre-harvest intervals.",
            keyPoints = listOf(
                "Keep crop protection products in their original labelled containers, locked away from children, food, and livestock.",
                "Observe the exact pre-harvest interval (PHI) printed on the label before harvesting to sell.",
                "Wear appropriate protective gear and wash hands thoroughly after handling.",
            ),
            safetyNote = "Do not apply banned or unlabelled chemicals. For product selection and exact rates, consult a registered agro-vet or county extension officer.",
        ),
    )

    fun <T> paginate(items: List<T>, page: Int, pageSize: Int): List<T> {
        val safePage = page.coerceAtLeast(1)
        val safeSize = pageSize.coerceAtLeast(1)
        return items.take(safePage * safeSize)
    }
}

data class EscalationCheck(
    val shouldEscalate: Boolean,
    val matchedTopic: String? = null,
    val reason: String? = null,
)

object FarmingSafetyGuard {
    private val diseaseKeywords = listOf(
        "blight", "wilt", "rot", "rust", "virus", "mosaic", "canker", "fungus", "mold",
        "armyworm", "locust", "aphid outbreak", "stem borer", "tuta absoluta", "dieback",
        "anthracnose", "aflatoxin", "foot and mouth", "anthrax", "brucellosis", "east coast fever",
        "livestock died", "cattle sick", "goat sick", "chicken dying", "poultry dying", "newcastle",
        "abortion", "bloody stool", "severe yellowing", "crop dying", "whole field",
    )
    private val chemicalKeywords = listOf(
        "pesticide", "herbicide", "fungicide", "insecticide", "chemical", "spray dose",
        "dosage", "how much ml", "mix with", "tank mix", "poison", "toxic", "swallowed",
        "spilled", "overdose", "paraquat", "glyphosate", "banned", "withdrawal period",
        "pre-harvest interval", "phi", "fumigate", "vet drug", "antibiotic",
    )

    fun inspectQuery(query: String): EscalationCheck {
        val q = query.lowercase()
        val matchedChem = chemicalKeywords.firstOrNull { it in q }
        if (matchedChem != null) {
            return EscalationCheck(
                shouldEscalate = true,
                matchedTopic = matchedChem,
                reason = "Questions about chemicals, dosages, pesticides, or safety require a certified extension officer or registered agro-vet.",
            )
        }
        val matchedDisease = diseaseKeywords.firstOrNull { it in q }
        if (matchedDisease != null) {
            return EscalationCheck(
                shouldEscalate = true,
                matchedTopic = matchedDisease,
                reason = "Serious crop or livestock disease symptoms cannot be safely diagnosed by AI. Please escalate to a certified extension officer.",
            )
        }
        return EscalationCheck(shouldEscalate = false)
    }

    fun isLivePriceOrWeatherQuestion(query: String): Boolean {
        val q = query.lowercase()
        return listOf("rain tomorrow", "weather today", "forecast", "price today", "market price", "how much per kg today", "will it rain").any { it in q }
    }
}
