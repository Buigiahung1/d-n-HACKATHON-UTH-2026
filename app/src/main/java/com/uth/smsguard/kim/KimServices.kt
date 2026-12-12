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
import com.uth.smsguard.platform.notification.NotificationHelper
import com.uth.smsguard.platform.sms.SmsIngestion
import com.uth.smsguard.qr.QrChecks
import com.uth.smsguard.qr.androidQrPayload
import java.util.UUID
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
    private val preprocessor = jvmModelTextPreprocessor()
    private val hmac = AndroidHmac()
    val repository = SqliteCaseRepository(database, changes)
    val jobs = SmsJobStore(database, preprocessor, hmac, changes)
    private val rules = RuleFallbackAnalyzer()
    private val model by lazy {
        try {
            ModelAnalyzer(AndroidSmsScorer(app.assets.open(OnDeviceSmsModel.WEIGHTS_ASSET)).scorer)
        } catch (_: Exception) {
            null
        }
    }
    val analyzer: Analyzer = Analyzer { evidenceId, canonicalText, source ->
        if (source == Source.QR) {
            androidQrPayload.limitedAnalysis(evidenceId, canonicalText)?.let { return@Analyzer it }
        }
        try {
            (model ?: rules).analyze(evidenceId, canonicalText, source)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            rules.analyze(evidenceId, canonicalText, source)
        }
    }
    private val interactivePreprocessor = object : TextPreprocessor by preprocessor {
        override fun mask(normalizedText: String, source: Source): String =
            preprocessor.mask(if (source == Source.QR) androidQrPayload.storageText(normalizedText) else normalizedText)
    }
    val coordinator = AnalysisCoordinator(
        repository, analyzer, interactivePreprocessor,
        { UUID.randomUUID().toString() }, System::currentTimeMillis, hmac::content,
    )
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
