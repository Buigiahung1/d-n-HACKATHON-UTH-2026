package com.uth.smsguard

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.uth.smsguard.kim.JobState
import com.uth.smsguard.kim.JobStatus

@Composable
internal fun DeliveryStatus() {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(NotificationManager::class.java) }
    var quiet by remember { mutableStateOf(false) }
    var restricted by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf(false) }
    LifecycleResumeEffect(context) {
        fun refresh() {
            quiet = manager?.currentInterruptionFilter in listOf(NotificationManager.INTERRUPTION_FILTER_PRIORITY,
                NotificationManager.INTERRUPTION_FILTER_NONE, NotificationManager.INTERRUPTION_FILTER_ALARMS)
            restricted = Build.VERSION.SDK_INT >= 28 &&
                context.getSystemService(ActivityManager::class.java)?.isBackgroundRestricted == true
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) = refresh()
        }
        ContextCompat.registerReceiver(context,receiver,
            IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED),ContextCompat.RECEIVER_NOT_EXPORTED)
        refresh()
        onPauseOrDispose { context.unregisterReceiver(receiver) }
    }
    fun open(intent: Intent) {
        failure = runCatching { context.startActivity(intent) }.isFailure
    }
    if (quiet) MenuRow("Không làm phiền đang bật", "Android có thể tắt tiếng hoặc ẩn cảnh báo. Chạm để xem cài đặt.", R.drawable.uth_bell) {
        open(Intent(Settings.ACTION_SOUND_SETTINGS))
    }
    if (restricted) MenuRow("Android đang hạn chế chạy nền", "Mở thông tin ứng dụng → Pin để kiểm tra.", R.drawable.uth_info) {
        open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
    }
    if (failure) Hint("Không mở được trang này. Vào Cài đặt Android và tìm Không làm phiền hoặc Pin.")
}

@Composable
internal fun SmsJobSummary(jobs: List<JobStatus>) {
    val done = jobs.count { it.state == JobState.DONE }
    val failed = jobs.count { it.state == JobState.FAILED }
    Text("SMS tự động · Đã xử lý: $done · Đang chờ: " + (jobs.size - done - failed) + " · Lỗi: $failed",
        color = UthMuted)
    if (failed > 0) Hint("Vào Cảnh báo → Thử lại để phân tích SMS bị lỗi.")
}

@Composable
internal fun SmsTestButton(app: SmsGuardApplication) {
    var note by remember { mutableStateOf("") }
    SecondaryAction("Thử thông báo SMS") {
        note = if (app.notificationHelper.testDelivery()) "Đã yêu cầu Android hiện thông báo thử trong 15 giây. Không gửi SMS, không tạo hồ sơ."
        else "Chưa gửi được thông báo. Kiểm tra quyền và chế độ yên lặng."
    }
    if (note.isNotEmpty()) Text(note, color = UthMuted)
}
