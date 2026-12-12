package uth.antiscam.ios

import com.uth.smsguard.kim.ModelAnalyzer
import com.uth.smsguard.kim.ModelTextPreprocessor
import com.uth.smsguard.qr.QrDecodeResult
import com.uth.smsguard.qr.QrPayload
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import uth.antiscam.core.model.Analyzer
import uth.antiscam.core.model.CaseFile
import uth.antiscam.core.model.FeatureWeight
import uth.antiscam.core.model.SmsScorer
import uth.antiscam.core.model.Source
import uth.antiscam.core.model.SubmitRequest
import uth.antiscam.core.model.SubmitResult
import uth.antiscam.core.model.TextPreprocessor
import uth.antiscam.domain.AnalysisCoordinator

interface IosPlatform {
    fun normalizeNfc(text: String): String
    fun webOrigin(url: String): String?
    fun fingerprint(text: String): String
    fun saveSnapshot(snapshot: String): Boolean
    fun generateCaseId(): String
    fun nowMillis(): Long
}

class IosQrPreview internal constructor(internal val ready: QrDecodeResult.Ready) {
    val kind: String get() = ready.kind.name
    val text: String get() = ready.previewText
}

class IosCheckResult internal constructor(val caseFile: CaseFile?, val errorCode: String?)

object IosEngineFactory {
    @Throws(Exception::class)
    fun open(weightsJson: String, snapshot: String?, platform: IosPlatform): IosEngine =
        IosEngine(Json.decodeFromString<IosWeights>(weightsJson).toScorer(), snapshot, platform)
}

/** The owner serializes access. Pass the selected preview only after the user confirms it. */
class IosEngine internal constructor(scorer: SmsScorer, snapshot: String?, private val platform: IosPlatform) {
    private val store = IosCaseStore(snapshot, platform::saveSnapshot)
    private val qr = QrPayload(platform::webOrigin)
    private val model = ModelAnalyzer(scorer)
    private val basePreprocessor = ModelTextPreprocessor(platform::normalizeNfc)
    private val preprocessor = object : TextPreprocessor by basePreprocessor {
        override fun mask(normalizedText: String, source: Source): String =
            basePreprocessor.mask(if (source == Source.QR) qr.storageText(normalizedText) else normalizedText)
    }
    private val analyzer = Analyzer { id, text, source ->
        (if (source == Source.QR) qr.limitedAnalysis(id, text) else null) ?: model.analyze(id, text, source)
    }
    private val coordinator = AnalysisCoordinator(
        store, analyzer, preprocessor, platform::generateCaseId, platform::nowMillis, platform::fingerprint,
    )

    init {
        store.prune(platform.nowMillis())
    }

    fun history(): List<CaseFile> = store.history(platform.nowMillis())
    fun delete(caseId: String?): Boolean = store.delete(caseId)
    fun previewQr(text: String): IosQrPreview? = (qr.preview(text) as? QrDecodeResult.Ready)?.let(::IosQrPreview)

    @Throws(Exception::class)
    suspend fun checkText(text: String, caseId: String?, revision: Long): IosCheckResult =
        submit(SubmitRequest(Source.MANUAL, text, caseId, if (caseId == null) null else revision))

    @Throws(Exception::class)
    suspend fun checkQr(preview: IosQrPreview, caseId: String?, revision: Long): IosCheckResult =
        submit(preview.ready.confirmedRequest(caseId, if (caseId == null) null else revision))

    private suspend fun submit(request: SubmitRequest): IosCheckResult {
        store.prune(platform.nowMillis())
        return when (val result = coordinator.submit(request)) {
            is SubmitResult.Completed -> IosCheckResult(store.getCase(result.caseId), null)
            is SubmitResult.Rejected -> IosCheckResult(null, result.error.name)
            is SubmitResult.Queued -> IosCheckResult(null, "INVALID_REQUEST")
        }
    }
}

@Serializable
private data class IosWeights(
    val preprocessing: String,
    val threshold: Double,
    @SerialName("model_sha256") val modelSha256: String,
    @SerialName("min_n") val minN: Int,
    @SerialName("max_n") val maxN: Int,
    val intercept: Double,
    val features: Map<String, List<Double>>,
) {
    fun toScorer(): SmsScorer {
        require(preprocessing == "1.1.0" && features.isNotEmpty() && features.values.all { it.size == 2 })
        return SmsScorer(threshold, modelSha256, minN, maxN, intercept, features::containsKey, { gram ->
            val pair = features.getValue(gram)
            FeatureWeight(pair[0], pair[1])
        })
    }
}
