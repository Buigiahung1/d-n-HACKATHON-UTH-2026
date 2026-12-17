package com.uth.smsguard.kim

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.uth.smsguard.SmsGuardApplication

class SmsMaintenanceWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result = try {
        (applicationContext as SmsGuardApplication).kimServices.maintain()
        Result.success()
    } catch (_: Exception) {
        Result.retry()
    }
}
