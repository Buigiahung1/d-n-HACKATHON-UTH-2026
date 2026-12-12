package com.uth.smsguard.platform.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.uth.smsguard.SmsGuardApplication

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val app = context.applicationContext as SmsGuardApplication
        if (!app.protectionSettings.canReceiveSms()) return

        val pending = goAsync()
        try {
            app.smsExecutor.execute {
                try {
                    val ingestion = app.smsIngestion
                    if (ingestion == null) {
                        Log.w(TAG, "sms_ingestion_unavailable")
                        return@execute
                    }
                    for (event in decode(intent)) {
                        ingestion.recordJob(event)
                    }
                } catch (_: Exception) {
                    Log.w(TAG, "sms_ingestion_failed")
                } finally {
                    pending.finish()
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            Log.w(TAG, "sms_ingestion_rejected")
            pending.finish()
        }
    }

    private fun decode(intent: Intent): List<SmsEvent> {
        val format = intent.getStringExtra("format")
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return emptyList()
        val segments = messages.map { message ->
            val body = message?.messageBody ?: return emptyList()
            val header = if (format == "3gpp") GsmConcatHeader.read(message.pdu) else null
            SmsSegment(body, message.originatingAddress, message.timestampMillis, header)
        }
        return SmsAssembler.assemble(
            segments,
            subscriptionId = intent.firstValidIndex("android.telephony.extra.SUBSCRIPTION_INDEX", "subscription"),
            slot = intent.firstValidIndex("android.telephony.extra.SLOT_INDEX", "slot", "phone"),
            format = format,
        )
    }

    private fun Intent.firstValidIndex(vararg keys: String): Int? =
        keys.firstNotNullOfOrNull { getIntExtra(it, -1).takeIf { value -> value >= 0 } }

    private companion object {
        const val TAG = "SmsReceiver"
    }
}
