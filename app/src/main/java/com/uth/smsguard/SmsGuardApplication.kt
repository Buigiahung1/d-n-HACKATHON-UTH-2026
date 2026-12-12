package com.uth.smsguard

import android.app.Application
import com.uth.smsguard.platform.inbox.OfficialInboxStore
import com.uth.smsguard.platform.notification.NotificationHelper
import com.uth.smsguard.platform.permissions.ProtectionSettings
import com.uth.smsguard.platform.sms.SmsIngestion
import java.util.concurrent.Executors

open class SmsGuardApplication : Application() {
    val protectionSettings by lazy { ProtectionSettings(this) }
    val notificationHelper by lazy { NotificationHelper(this, protectionSettings) }

    internal val smsExecutor by lazy { Executors.newSingleThreadExecutor() }
    internal val smsIngestion by lazy { createSmsIngestion() }
    internal val officialInbox by lazy { OfficialInboxStore(this) }

    /** Override in the application composition root when Kim's coordinator is available. */
    protected open fun createSmsIngestion(): SmsIngestion? = null

    override fun onCreate() {
        super.onCreate()
        notificationHelper.ensureChannel()
    }
}
