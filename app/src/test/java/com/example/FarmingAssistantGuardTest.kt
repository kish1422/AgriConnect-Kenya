package com.example

import com.example.domain.hub.FarmingSafetyGuard
import com.example.domain.hub.KnowledgeHubData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FarmingAssistantGuardTest {

    @Test
    fun chemicalAndSeriousDiseaseQuestionsEscalateToExtensionOfficer() {
        val chem = FarmingSafetyGuard.inspectQuery("What pesticide dosage should I mix with water for tomatoes?")
        assertTrue(chem.shouldEscalate)

        val disease = FarmingSafetyGuard.inspectQuery("My maize has fall armyworm and blight across the whole field")
        assertTrue(disease.shouldEscalate)

        val livestock = FarmingSafetyGuard.inspectQuery("My chicken dying suddenly with bloody stool")
        assertTrue(livestock.shouldEscalate)

        val safe = FarmingSafetyGuard.inspectQuery("How do I sort Grade A tomatoes after harvest?")
        assertFalse(safe.shouldEscalate)
    }

    @Test
    fun liveWeatherAndPriceQuestionsDetected() {
        assertTrue(FarmingSafetyGuard.isLivePriceOrWeatherQuestion("Will it rain tomorrow in Nakuru?"))
        assertTrue(FarmingSafetyGuard.isLivePriceOrWeatherQuestion("What is the market price today for onions?"))
        assertFalse(FarmingSafetyGuard.isLivePriceOrWeatherQuestion("How do I dry maize against aflatoxin?"))
    }

    @Test
    fun paginationSlicesListsPredictably() {
        val items = (1..12).toList()
        assertEquals(listOf(1, 2, 3, 4), KnowledgeHubData.paginate(items, page = 1, pageSize = 4))
        assertEquals((1..8).toList(), KnowledgeHubData.paginate(items, page = 2, pageSize = 4))
        assertEquals(items, KnowledgeHubData.paginate(items, page = 5, pageSize = 4))
    }
}
