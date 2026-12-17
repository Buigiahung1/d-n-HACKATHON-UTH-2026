package com.uth.smsguard

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
private fun rememberZaloRefresh(): Int {
    var revision by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        revision++
        onPauseOrDispose { }
    }
    return revision
}

@Composable
internal fun ZaloEntry(open: () -> Unit) {
    val guard = (LocalContext.current.applicationContext as SmsGuardApplication).zaloProtection
    val counts by guard.state.collectAsStateWithLifecycle()
    val connected by guard.connected.collectAsStateWithLifecycle()
    val status = remember(rememberZaloRefresh(), counts, connected) {
        if (!guard.enabled() || !guard.hasAccess() || !connected || !guard.canNotify() || !guard.hasPlayInstall())
            zaloStatus(guard.enabled(), guard.hasAccess(), guard.canNotify(), guard.hasPlayInstall(), connected)
        else if (counts.high > 0 || counts.suspicious > 0 || counts.spam > 0)
            "Nguy cơ cao: ${counts.high} · Xem lại: ${counts.suspicious} · Quảng cáo: ${counts.spam}"
        else if (counts.hidden > 0) "Không đọc được nội dung · Xem cách khắc phục"
        else if (counts.checked > 0) "Đã kiểm tra ${counts.checked} · Chưa có cảnh báo"
        else zaloStatus(guard.enabled(), guard.hasAccess(), guard.canNotify(), guard.hasPlayInstall(), connected)
    }
    MenuRow("Bảo vệ Zalo", status, R.drawable.uth_message, open)
}

@Composable
internal fun ZaloControls() {
    val context = LocalContext.current
    val app = context.applicationContext as SmsGuardApplication
    val guard = app.zaloProtection
    val summary by guard.state.collectAsStateWithLifecycle()
    val connected by guard.connected.collectAsStateWithLifecycle()
    var revision by remember { mutableIntStateOf(0) }
    val refresh = rememberZaloRefresh() + revision
    val enabled = remember(refresh) { guard.enabled() }
    val installed = remember(refresh) { guard.hasPlayInstall() }
    val access = remember(refresh) { guard.hasAccess() }
    val notify = remember(refresh) { guard.canNotify() }
    val settings = remember(refresh) { app.protectionSettings.read() }
    var failure by remember { mutableStateOf(false) }
    var testNote by remember(enabled) { mutableStateOf("") }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { revision++ }
    fun open(intent: Intent) {
        failure = runCatching { context.startActivity(intent) }.isFailure
    }
    SectionTitle("Lọc thông báo Zalo")
    DeliveryStatus()
    Panel {
        Text(zaloStatus(enabled, access, notify, installed, connected), style = MaterialTheme.typography.titleMedium)
        if (enabled && installed && access) {
            if (!connected) SecondaryAction("Kết nối lại bộ lọc") {
                testNote = if (runCatching { guard.reconnect() }.isSuccess) "Đã yêu cầu Android nối lại. Nếu vẫn chờ, hãy mở lại quyền đọc thông báo."
                    else "Hãy mở lại quyền đọc thông báo trong Android."
            }
            Text("Đã kiểm tra: ${summary.checked} · Không đọc được: ${summary.hidden}")
            Text("Nguy cơ cao: ${summary.high} · Cần xem lại: ${summary.suspicious} · Quảng cáo: ${summary.spam}")
            if (summary.advice.isNotEmpty()) Hint(summary.advice)
            if (summary.hidden > 0) Text("Có thông báo thiếu nội dung. Kiểm tra tùy chọn xem trước tin nhắn trong Zalo.", color = UthMuted)
            if (connected && summary.checked == 0) Text("Chưa thấy tin mới có nội dung. Thử rời Zalo rồi nhờ bạn gửi một tin. Tin thường chỉ tăng bộ đếm.", color = UthMuted)
            Text("Chỉ đếm trong phiên này, không lưu tin nhắn.", color = UthMuted)
            ProtectionTrace.zalo.Status("Zalo")
            if (notify) SecondaryAction("Thử cảnh báo trên máy") {
                testNote = if (guard.testAlert()) "Đã yêu cầu Android hiện thông báo thử. Không gửi tin Zalo và không cộng vào thống kê."
                    else "Android chưa cho phép hiển thị. Hãy kiểm tra chế độ yên lặng và quyền thông báo."
            }
            if (testNote.isNotEmpty()) Text(testNote, color = UthMuted)
            if (summary.checked + summary.hidden > 0) TextButton(onClick = { guard.clear() }) { Text("Xóa thống kê") }
        }
        Text("Chỉ xem phần chữ trong thông báo mới của Zalo cài từ Google Play. Không đọc lịch sử, không gửi tin lên máy chủ.", color = UthMuted)
        if (!enabled) {
            Text("Android cấp quyền xem thông báo của nhiều ứng dụng. Bộ lọc này chỉ xử lý Zalo. Bạn có thể tắt bất cứ lúc nào.")
            PrimaryAction("Bật lọc Zalo trên máy") { guard.setEnabled(true); revision++ }
        } else {
            if (!installed) {
                Text("Bộ lọc chưa hoạt động. Hãy dùng Zalo cài từ Google Play hoặc dán tin vào Kiểm tra nhanh.")
            } else if (!access) {
                Text("Chọn AntiScam UTH trong danh sách, cho phép truy cập thông báo rồi quay lại đây.")
                PrimaryAction("Mở quyền đọc thông báo") { open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            } else if (!notify) {
                when {
                    settings.inAppOnly -> SecondaryAction("Tắt yên lặng cho SMS và Zalo") {
                        app.protectionSettings.setInAppOnly(false)
                        (context as? MainActivity)?.permissionController?.refresh()
                        revision++
                    }
                    Build.VERSION.SDK_INT >= 33 && !settings.notificationPermissionGranted ->
                        SecondaryAction("Cho phép báo nguy cơ cao") { request.launch(Manifest.permission.POST_NOTIFICATIONS) }
                    else -> SecondaryAction("Mở cài đặt thông báo") {
                        val screen = if (settings.appNotificationsEnabled) Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
                            else Settings.ACTION_APP_NOTIFICATION_SETTINGS
                        open(Intent(screen).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .putExtra(Settings.EXTRA_CHANNEL_ID, com.uth.smsguard.platform.inbox.ZaloProtection.CHANNEL))
                    }
                }
            }
            SecondaryAction("Tắt lọc và xóa thống kê") { guard.setEnabled(false); revision++ }
        }
        if (access) TextButton(onClick = { open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
            Text("Quản lý quyền đọc thông báo")
        }
        if (failure) Text("Không mở được cài đặt. Tìm “Truy cập thông báo” trong Cài đặt Android.")
    }
    SectionTitle("Khi nào bạn được cảnh báo?")
    Panel {
        Text("Tin trò chuyện và lịch hẹn: không làm phiền. Quảng cáo không đồng nghĩa với lừa đảo.")
        Text("Xin mã OTP, thúc chuyển tiền sang tài khoản mới hoặc dẫn tới trang đăng nhập đáng ngờ: dừng lại và xác minh qua số đã lưu.")
        Text("Không bỏ qua người quen vì tài khoản có thể bị chiếm. Tin bị ẩn, tắt thông báo hoặc đang mở trong Zalo có thể không được lọc.", color = UthMuted)
    }
}
