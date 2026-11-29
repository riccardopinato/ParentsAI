package com.example

import com.example.data.GeminiClient
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSafetyTest {
    @Test
    fun aiIsDisabledWithoutExplicitConsentAndBackend() = runTest {
        assertFalse(GeminiClient.enabled)

        val result = GeminiClient.generateContent(
            prompt = "Il bambino piange da due ore",
            imageBase64 = "fake-image-data",
            imageMimeType = "image/jpeg"
        )

        assertEquals("non_disponibile", result.confidenza)
        assertTrue(result.analisi.contains("Non è stata eseguita alcuna analisi"))
        assertTrue(result.analisi.contains("nessuna foto o informazione"))
        assertTrue(result.raccomandazioni.isEmpty())
        assertEquals(null, result.alert)
        assertTrue(result.condivisibile.isEmpty())
        assertEquals("", GeminiClient.generateRawContent("Routine di oggi"))
    }
}
