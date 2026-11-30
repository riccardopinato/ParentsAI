package com.example.data

import com.squareup.moshi.JsonClass

/**
 * This is a safe, explicitly disabled adapter for the AI features planned
 * in ParentsAI. A future backend implementation must require an explicit
 * caregiver opt-in and must never embed a server API key in the APK.
 */
@JsonClass(generateAdapter = true)
data class GenitoriAiResult(
    val analisi: String,
    val confidenza: String,
    val raccomandazioni: List<String>,
    val alert: String?,
    val condivisibile: String
)

object GeminiClient {
    const val enabled: Boolean = false

    private const val UNAVAILABLE =
        "Il Copilota AI non è ancora attivo in questa versione. " +
        "Non è stata eseguita alcuna analisi e nessuna foto o informazione " +
        "del bambino è stata inviata a un servizio esterno. " +
        "Per dubbi sulla salute, rivolgiti al pediatra."

    @Suppress("UNUSED_PARAMETER")
    suspend fun generateContent(
        prompt: String,
        systemInstruction: String? = null,
        imageBase64: String? = null,
        imageMimeType: String? = null
    ): GenitoriAiResult = GenitoriAiResult(
        analisi = UNAVAILABLE,
        confidenza = "non_disponibile",
        raccomandazioni = emptyList(),
        alert = null,
        condivisibile = ""
    )

    @Suppress("UNUSED_PARAMETER")
    suspend fun generateRawContent(
        prompt: String,
        systemInstruction: String? = null
    ): String = ""
}
