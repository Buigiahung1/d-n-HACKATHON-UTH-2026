package com.uth.smsguard.platform.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.uth.smsguard.SmsGuardApplication
import com.uth.smsguard.platform.inbox.NoticeChannel
import com.uth.smsguard.platform.inbox.OfficialSources

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val app = context.applicationContext as SmsGuardApplication
        if (!app.protectionSettings.canReceiveSms()) return

        val pending = goAsync()
        try {
            app.smsExecutor.execute {
                try {
                    for (event in decode(intent)) {
                        app.smsIngestion?.recordJob(event)
                        val source = OfficialSources.forSms(event.sender, event.body)
                        if (source != null) {
                            val sim = event.metadata.subscriptionId?.let { "subscription:$it" }
                                ?: event.metadata.simSlotIndex?.let { "slot:$it" }.orEmpty()
                            app.officialInbox.record(
                                source = source,
                                channel = NoticeChannel.SMS,
                                identity = listOf(
                                    sim, event.timestampMillis.toString(),
                                    event.metadata.concatReference?.toString().orEmpty(),
                                    event.metadata.concatReferenceBits?.toString().orEmpty(),
                                    event.body,
                                ),
                                title = "",
                                text = event.body,
                                receivedAt = System.currentTimeMillis(),
                            )
                        }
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
