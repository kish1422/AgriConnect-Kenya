package com.example.data.ai

import com.example.domain.model.PublicProductListing
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import org.json.JSONObject

data class BotMatchedItem(
    val listing: PublicProductListing,
    val quantity: Int,
)

data class BotOrderReply(
    val message: String,
    val matchedItems: List<BotMatchedItem>,
    val detectedCounty: String?,
    val readyToCheckout: Boolean,
)

/**
 * Gemini AI Ordering Bot powered by Firebase AI Logic (`Firebase.ai` — zero API keys on device).
 * Uses `gemini-4-hydrogen` (`ThinkingLevel.LOW`) with `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`) failover.
 */
class OrderAiAssistant {
    private val responseSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "reply" to Schema.string("Friendly concise response to the buyer in plain English or Kiswahili."),
                "detectedCounty" to Schema.string("Detected Kenyan delivery county if mentioned, otherwise empty string."),
                "readyToCheckout" to Schema.boolean("True when at least one valid product and quantity were matched."),
                "items" to Schema.array(
                    Schema.obj(
                        properties = mapOf(
                            "listingId" to Schema.string("Exact id from the available catalog."),
                            "quantity" to Schema.integer("Positive integer quantity requested."),
                        )
                    )
                ),
            ),
            optionalProperties = listOf("detectedCounty"),
        )
    }

    private val primaryModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = this@OrderAiAssistant.responseSchema
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
            systemInstruction = content {
                text(
                    """
                    You are the AgriConnect Kenya AI Ordering Assistant.
                    Help buyers find produce from the provided live catalog, pick exact quantities,
                    and prepare their cart for automated delivery calculation across Kenya's 47 counties.
                    RULES:
                    1. Only return listingId values that exist EXACTLY in the catalog list given.
                    2. Never invent prices or products not in the catalog.
                    3. Mention our automated delivery fee (at least KSh 100 per <=2.5km/<=90kg, 5% bulk discount) or free farmer delivery if applicable.
                    4. Be warm, concise, and practical.
                    """.trimIndent()
                )
            },
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = this@OrderAiAssistant.responseSchema
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
            systemInstruction = content {
                text("You are the AgriConnect Kenya AI Ordering Assistant. Match only exact listingId values from the catalog and return concise JSON.")
            },
        )
    }

    suspend fun parseOrderRequest(
        userPrompt: String,
        listings: List<PublicProductListing>,
    ): Result<BotOrderReply> = runCatching {
        val catalogText = listings.take(40).joinToString("\n") { l ->
            "- id=${l.id} | name=${l.name} | price=KSh ${l.approvedPriceKsh}/${l.unit} | grade=${l.grade.label} | farm=${l.farmName ?: "AgriConnect Hub"} (${l.farmerCounty ?: "Nairobi"}) | farmerCoversDelivery=${l.farmerCoversDelivery} | stock=${l.availableQuantity}"
        }
        val fullPrompt = "LIVE CATALOG:\n$catalogText\n\nBUYER MESSAGE: $userPrompt"

        val response = runCatching {
            primaryModel.generateContent(fullPrompt)
        }.getOrElse {
            fallbackModel.generateContent(fullPrompt)
        }

        val jsonText = response.text?.trim().orEmpty()
        val obj = JSONObject(jsonText)
        val reply = obj.optString("reply").ifBlank { "I checked our live catalog for your order." }
        val county = obj.optString("detectedCounty").trim().takeIf { it.isNotBlank() }
        val ready = obj.optBoolean("readyToCheckout", false)
        val byId = listings.associateBy { it.id }
        val arr = obj.optJSONArray("items")
        val matched = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONObject(i) ?: continue
                    val id = row.optString("listingId")
                    val qty = row.optInt("quantity", 1).coerceAtLeast(1)
                    val listing = byId[id] ?: continue
                    add(BotMatchedItem(listing, qty))
                }
            }
        }
        BotOrderReply(
            message = reply,
            matchedItems = matched,
            detectedCounty = county,
            readyToCheckout = ready && matched.isNotEmpty(),
        )
    }
}
