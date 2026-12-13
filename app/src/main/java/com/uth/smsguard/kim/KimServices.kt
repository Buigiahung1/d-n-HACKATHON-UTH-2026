package com.uth.smsguard.kim

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.uth.smsguard.analysis.OnDeviceSmsModel
import com.uth.smsguard.analysis.UrlAnalyzer
import org.json.JSONObject
import uth.antiscam.core.model.AnalysisResult
import uth.antiscam.core.model.Risk
import uth.antiscam.domain.CaseRiskAggregator
import com.uth.smsguard.platform.notification.NotificationHelper
import com.uth.smsguard.platform.sms.SmsIngestion
import com.uth.smsguard.qr.QrChecks
import com.uth.smsguard.qr.QrPayload
import java.util.concurrent.TimeUnit
import java.util.concurrent.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import uth.antiscam.core.model.Analyzer
import uth.antiscam.core.model.CaseFile
import uth.antiscam.core.model.Source
import uth.antiscam.core.model.TextPreprocessor
import uth.antiscam.domain.AnalysisCoordinator

/** Composition root for Kim's persistence, analysis and SMS queue. */
class KimServices(context: Context, private val notifications: NotificationHelper) : SmsIngestion {
    private val app = context.applicationContext
    private val database = CaseDatabase(app)
    private val changes = DatabaseChanges()
    private val preprocessor = ModelTextPreprocessor()
    private val hmac = AndroidHmac()
    val repository = SqliteCaseRepository(database, changes)
    val jobs = SmsJobStore(database, preprocessor, hmac, changes)
    private val rules = RuleFallbackAnalyzer()
    private val model by lazy {
        try {
            ModelAnalyzer(AndroidSmsScorer(app.assets.open(OnDeviceSmsModel.WEIGHTS_ASSET)))
        } catch (_: Exception) {
            null
        }
    }
    private val textAnalyzer: Analyzer = Analyzer { evidenceId, canonicalText, source ->
        if (source == Source.QR) {
            QrPayload.limitedAnalysis(evidenceId, canonicalText)?.let { return@Analyzer it }
        }
        try {
            if (model != null) model!!.analyze(evidenceId, canonicalText, source)
            else fallback(evidenceId, canonicalText, source)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            fallback(evidenceId, canonicalText, source)
        }
    }
    private suspend fun fallback(id: String, text: String, source: Source): AnalysisResult {
        val result = rules.analyze(id, text, source)
        return result.copy(risk=if(result.risk==Risk.NO_SIGNAL) Risk.INSUFFICIENT else result.risk,
            summary=result.summary+" Model SMS chưa khả dụng; chỉ chạy quy tắc.",
            verificationSteps=result.verificationSteps+"spam_or_scam: model lỗi/chưa chạy; rule-only fallback.")
    }
    private val urlModel by lazy { runCatching {
        UrlAnalyzer(JSONObject(app.assets.open("url_candidate_v1.json").bufferedReader().use { it.readText() }))
    }.getOrNull() }
    private val urls = Regex("(?i)(?:https?://|www\\.)[^\\s<>]+|(?<![\\w@])(?:[a-z0-9-]+\\.)+[a-z]{2,63}(?:/[^\\s<>]*)?")
    val analyzer: Analyzer = object : Analyzer {
        override suspend fun analyze(evidenceId: String, canonicalText: String, source: Source): AnalysisResult {
            val result = textAnalyzer.analyze(evidenceId, canonicalText, source)
            if (source==Source.SMS && urls.containsMatchIn(canonicalText)) return result.copy(
                risk=CaseRiskAggregator.aggregate(listOf(result.risk,Risk.INSUFFICIENT)),
                summary=result.summary+" URL trong SMS nền chưa được kiểm tra đầy đủ.",
                verificationSteps=result.verificationSteps+"phishing_url/malware_url: chưa chạy; hàng chờ chỉ giữ dữ liệu đã che.")
            return result
        }
        override suspend fun analyzeRaw(evidenceId: String, raw: String, canonicalText: String, source: Source): AnalysisResult {
            if(source==Source.QR && raw.startsWith("000201")) return QrPayload.paymentAnalysis(raw)
            if(source==Source.QR && QrPayload.storageText(raw)=="[QR định dạng khác]")
                return requireNotNull(QrPayload.limitedAnalysis(evidenceId,"[QR định dạng khác]"))
            val found=urls.findAll(raw).map { it.value.trimEnd('.',',',';',')') }.distinct().toList()
            val results=mutableListOf<AnalysisResult>()
            if (found.singleOrNull()!=raw.trim()) results+=textAnalyzer.analyze(evidenceId,preprocessor.mask(raw),source)
            for(url in found.take(16)) results+=urlModel?.analyze(url) ?: AnalysisResult(Risk.INSUFFICIENT,
                "Model URL chưa khả dụng.",emptyList(),listOf("phishing_url: lỗi/chưa chạy; malware_url: chưa chạy."),"url-unavailable")
            if(found.size>16) results+=AnalysisResult(Risk.INSUFFICIENT,"Vượt giới hạn URL.",emptyList(),listOf("URL sau vị trí 16 chưa kiểm tra."),"url-limit")
            if(results.isEmpty()) return textAnalyzer.analyze(evidenceId,canonicalText,source)
            val risk=CaseRiskAggregator.aggregate(results.map { it.risk })
            return AnalysisResult(risk,results.joinToString(" ") { it.summary },results.flatMap { it.signals }.filter { canonicalText.contains(it.excerptMasked) },
                results.flatMap { it.verificationSteps },"evidence-v1:"+results.joinToString("+") { it.engineVersion })
        }
    }
    private val interactivePreprocessor = object : TextPreprocessor by preprocessor {
        override fun mask(normalizedText: String, source: Source): String =
            preprocessor.mask(urls.replace(if (source == Source.QR) QrPayload.storageText(normalizedText) else normalizedText) { match ->
                runCatching {
                    val uri=java.net.URI(if(match.value.contains("://")) match.value else "https://${match.value}")
                    "${uri.scheme}://${requireNotNull(uri.host)}"
                }.getOrDefault("[URL]")
            })
    }
    val coordinator = AnalysisCoordinator(repository, analyzer, interactivePreprocessor, hmac::content)
    val qr = QrChecks(app.contentResolver, coordinator)
    private val workManager = WorkManager.getInstance(app)
    // Keep posting and deletion ordered so a deleted case cannot alert afterward.
    private val alertsLock = Any()

    override fun recordJob(event: com.uth.smsguard.platform.sms.SmsEvent) {
        val eventKey = jobs.record(event)
        enqueue(eventKey)
    }

    fun recover() {
        jobs.recoverOrphans()
        maintain()
        workManager.enqueueUniquePeriodicWork(
            "anti-scam-maintenance", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SmsMaintenanceWorker>(15, TimeUnit.MINUTES).build(),
        )
    }

    fun maintain() {
        database.pruneExpired()
        changes.publish()
        jobs.schedulableKeys().forEach(::enqueue)
        postPendingNotifications()
    }

    fun postPendingNotifications() = synchronized(alertsLock) {
        for (caseId in repository.pendingHighRiskCaseIds()) {
            if (notifications.postCommittedHighRiskSms(caseId)) {
                repository.markNotificationPosted(caseId)
            }
        }
    }

    fun observeHistory(): Flow<List<CaseSummary>> = repository.observeHistory()
    fun observeInbox(): Flow<List<InboxEntry>> = repository.observeInbox()
    fun observeCase(caseId: String): Flow<CaseFile?> = repository.observeCase(caseId)
    fun observeJobs(): Flow<List<JobStatus>> = jobs.observeJobs()
    fun observeJob(eventKey: String): Flow<JobStatus?> = jobs.observeJob(eventKey)

    suspend fun markInboxSeen(caseId: String): Boolean = withContext(Dispatchers.IO) {
        repository.markInboxSeen(caseId)
    }

    suspend fun retryFailedJob(eventKey: String): Boolean = withContext(Dispatchers.IO) {
        val retrying = jobs.retryFailed(eventKey)
        if (retrying) enqueue(eventKey)
        retrying
    }

    suspend fun deleteCase(caseId: String): Boolean = withContext(Dispatchers.IO) {
        synchronized(alertsLock) {
            val removed = repository.deleteCase(caseId)
            if (removed) notifications.cancel(caseId)
            removed
        }
    }

    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        synchronized(alertsLock) {
            repository.deleteAll()
            notifications.cancelAllSmsAlerts()
        }
    }

    private fun enqueue(eventKey: String) {
        val request = OneTimeWorkRequestBuilder<SmsAnalysisWorker>()
            .setInputData(Data.Builder().putString(SmsAnalysisWorker.EVENT_KEY, eventKey).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork("sms:$eventKey", ExistingWorkPolicy.KEEP, request)
    }
}
