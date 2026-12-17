package com.uth.smsguard.kim

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.uth.smsguard.SmsGuardApplication
import com.uth.smsguard.ProtectionTrace.Companion.sms
import com.uth.smsguard.ProtectionTrace.Step
import java.util.UUID
import kotlinx.coroutines.runBlocking
import uth.antiscam.core.model.CaseFile
import uth.antiscam.core.model.Evidence
import uth.antiscam.core.model.Risk
import uth.antiscam.core.model.Source

class SmsAnalysisWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val eventKey = inputData.getString(EVENT_KEY) ?: return Result.failure()
        val services = (applicationContext as SmsGuardApplication).kimServices
        val job = services.jobs.claim(eventKey)
            ?: return if (services.jobs.isPending(eventKey)) Result.retry() else Result.success()

        try {
            val evidenceId = UUID.randomUUID().toString()
            val analysis = runBlocking {
                services.analyzer.analyze(evidenceId, job.payloadMasked, Source.SMS)
            }
            require(analysis.summary.isNotBlank() && analysis.engineVersion.isNotBlank())
            sms.hit(if (analysis.engineVersion.startsWith("group_cv_v1:")) Step.MODEL else Step.RULES)
            sms.hit(Step.FUSED)
            require(analysis.verificationSteps.isNotEmpty())
            require(analysis.signals.all {
                it.evidenceId == evidenceId && it.excerptMasked.isNotBlank() &&
                    job.payloadMasked.contains(it.excerptMasked)
            })
            val now = System.currentTimeMillis()
            val caseId = UUID.randomUUID().toString()
            val evidence = Evidence(
                evidenceId, Source.SMS, job.payloadMasked, eventKey, now, analysis,
            )
            val caseFile = CaseFile(
                caseId, 1L, analysis.risk, analysis.summary, listOf(evidence),
                analysis.verificationSteps, now, now,
            )
            if (services.repository.commitSmsCase(eventKey, job.claimToken, caseFile) &&
                analysis.risk == Risk.HIGH
            ) {
                sms.hit(Step.HIGH)
                services.postPendingNotifications()
            }
            return Result.success()
        } catch (_: Exception) {
            sms.hit(Step.ERROR)
            return try {
                if (services.jobs.fail(job, permanent = false)) Result.retry() else Result.failure()
            } catch (_: Exception) {
                Result.retry()
            }
        }
    }

    companion object { const val EVENT_KEY = "sms_event_key" }
}
