package com.uth.smsguard.platform.inbox

import android.app.Notification
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.Person

/** Platform notification fixtures only; never impersonate the Zalo package or grant access. */
internal fun verifyPreviews(context: Context): Int {
    fun builder() = NotificationCompat.Builder(context, "preview-test").setSmallIcon(android.R.drawable.ic_dialog_info)
    val now = System.currentTimeMillis()
    fun preview(n: Notification) = incomingPreview(n, fresh = { it in (now - 2000)..(now + 2000) })
    val self = Person.Builder().setName("Self").build()
    val other = Person.Builder().setName("Other").build()
    fun message(sender: Person?, at: Long) = builder().setStyle(NotificationCompat.MessagingStyle(self)
        .addMessage("Old", now - 5000, other)
        .addMessage("Latest", at, sender)).build()
    check(preview(message(other, now)) == "Latest")
    check(preview(message(null, now)) == null)
    check(preview(message(other, now - 10000)) == null)
    check(preview(builder().setContentText("Tin nhắn mới").build()) == null)
    check(preview(builder().setContentText("Short").setStyle(NotificationCompat.BigTextStyle().bigText("Long")).build()) == "Long")
    check(preview(builder().setContentText("Gửi OTP").setWhen(now - 60000).build()) == null)
    check(preview(builder().setContentText("Gửi OTP").setGroup("g").setGroupSummary(true).build()) == null)
    return 7
}
