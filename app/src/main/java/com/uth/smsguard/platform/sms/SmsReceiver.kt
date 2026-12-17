package com.uth.smsguard.platform.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.uth.smsguard.SmsGuardApplication
import com.uth.smsguard.ProtectionTrace.Companion.sms
import com.uth.smsguard.ProtectionTrace.Step
import com.uth.smsguard.platform.inbox.OfficialSources

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val app = context.applicationContext as SmsGuardApplication
        if (!app.protectionSettings.canReceiveSms()) return
        sms.hit(Step.RECEIVED)

        val pending = goAsync()
        try {
            app.smsExecutor.execute {
                try {
                    val events = decode(intent)
                    if (events.isEmpty()) sms.hit(Step.HIDDEN)
                    for (event in events) {
                        sms.hit(Step.EXTRACTED)
                        app.smsIngestion?.recordJob(event)
                        sms.hit(Step.QUEUED)
                        val source = OfficialSources.forSms(event.sender, event.body)
                        if (source != null) {
                            app.officialInbox.recordSms(
                                source = source,
                                body = event.body,
                                sentAt = event.timestampMillis,
                                receivedAt = System.currentTimeMillis(),
                            )
                        }
                    }
                } catch (_: Exception) {
                    Log.w(TAG, "sms_ingestion_failed")
                    sms.hit(Step.ERROR)
                } finally {
                    pending.finish()
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            Log.w(TAG, "sms_ingestion_rejected")
            sms.hit(Step.ERROR)
            pending.finish()
        }
    }

    private fun decode(intent: Intent): List<SmsEvent> {
        val format = intent.getStringExtra("format")
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return emptyList()
        val segments = messages.mapNotNull { message ->
            val sender = message?.originatingAddress ?: return@mapNotNull null
            val body = message.messageBody ?: return@mapNotNull null
            val header = if (format == "3gpp") GsmConcatHeader.read(message.pdu) else null
            SmsSegment(body, sender, message.timestampMillis, header)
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
