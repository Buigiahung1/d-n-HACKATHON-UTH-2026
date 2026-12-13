package uth.antiscam.core.model

fun interface Analyzer {
    /** Receives the same masked text that will be stored with the evidence. */
    suspend fun analyze(evidenceId: String, canonicalText: String, source: Source): AnalysisResult

    /** Raw normalized input is transient; implementations must only return masked evidence. */
    suspend fun analyzeRaw(evidenceId: String, raw: String, canonicalText: String, source: Source): AnalysisResult =
        analyze(evidenceId, canonicalText, source)
}

interface TextPreprocessor {
    /** Normalizes line endings, Unicode NFC and leading/trailing whitespace. */
    fun normalize(text: String): String

    /** Masks private values while preserving context needed for analysis. */
    fun mask(normalizedText: String): String

    fun mask(normalizedText: String, source: Source): String = mask(normalizedText)
}
