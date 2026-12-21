package com.uth.smsguard

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uth.smsguard.platform.inbox.ZaloMonitor
import com.uth.smsguard.platform.inbox.Research
import com.uth.smsguard.platform.inbox.ZaloNotice

class MainActivity : ComponentActivity() {
    private var access by mutableStateOf(false)
    private var enabled by mutableStateOf(false)
    private var quiet by mutableStateOf(false)
    private var canPost by mutableStateOf(false)
    private var details by mutableStateOf(false)
    private var tab by mutableStateOf(0)
    private var feedback by mutableStateOf("")

    override fun onResume() {
        super.onResume()
        access = ZaloMonitor.hasAccess(this)
        enabled = ZaloMonitor.enabled(this)
        quiet = ZaloMonitor.quiet(this)
        canPost = ZaloMonitor.canPost(this)
        if (!access) ZaloMonitor.clearSignals()
    }

    private val requestAlerts = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        canPost = ZaloMonitor.canPost(this)
        feedback = if (canPost) "Đã cho phép cảnh báo." else "Kiểm tra quyền thông báo trong Cài đặt."
    }

    private fun enableAlerts() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED &&
            !getSharedPreferences("zalo", MODE_PRIVATE).getBoolean("prompted_notifications", false)) {
            getSharedPreferences("zalo", MODE_PRIVATE).edit().putBoolean("prompted_notifications", true).apply()
            requestAlerts.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            UthTheme {
                val connected by ZaloMonitor.connected.collectAsState()
                val hidden by ZaloMonitor.hidden.collectAsState()
                val history by ZaloMonitor.alerts.collectAsState()
                Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
                    .padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Brand()
                    TabRow(tab) {
                        listOf("Bảo vệ", "Lịch sử", "Cài đặt").forEachIndexed { index, label ->
                            Tab(selected = tab == index, onClick = { tab = index; feedback = "" },
                                modifier = Modifier.heightIn(min = 48.dp), text = { Text(label) })
                        }
                    }
                    when (tab) {
                        0 -> {
                            Text("Bảo vệ Zalo", style = MaterialTheme.typography.headlineSmall)
                            Text(when {
                                !enabled -> "Bảo vệ đang tắt."
                                !access -> "Cấp quyền đọc thông báo để bắt đầu."
                                !canPost -> "Chưa thể phát cảnh báo. Hãy bật thông báo cho ứng dụng và kênh đang dùng."
                                !connected -> "Đang chờ Android kết nối quyền đọc thông báo."
                                else -> "Đang kiểm tra nội dung xem trước nhận được từ Zalo."
                            }, fontSize = 18.sp)
                            if (enabled && access && !canPost) {
                                OutlinedButton(onClick = { enableAlerts() },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                    Text("Cho phép phát cảnh báo")
                                }
                            }
                            val checkByModel by Research.suggestCheck.collectAsState()
                            if (enabled && access && checkByModel) {
                                Text("AI thử · Tin vừa xét có dấu hiệu cần kiểm tra. Hãy xác minh qua kênh quen thuộc trước khi làm theo.", fontSize = 18.sp)
                            }
                            if (hidden) Text("Có thông báo ẩn nội dung nên không thể phân tích.", fontSize = 18.sp)
                            PrimaryAction(when {
                                !enabled -> "Bật bảo vệ"
                                !access -> "Cấp quyền đọc thông báo"
                                else -> "Tắt bảo vệ"
                            }) {
                                if (!enabled) {
                                    ZaloMonitor.setEnabled(this@MainActivity, true)
                                    enabled = true
                                } else if (!access) openAccess() else {
                                    ZaloMonitor.setEnabled(this@MainActivity, false)
                                    enabled = false
                                }
                            }
                            OutlinedButton(onClick = {
                                if (Build.VERSION.SDK_INT >= 33 &&
                                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                    enableAlerts()
                                    feedback = "Sau khi cấp quyền, bấm Thử cảnh báo một lần nữa."
                                } else {
                                    val submitted = ZaloMonitor.post(this@MainActivity, ZaloNotice.SECRET, true)
                                    canPost = ZaloMonitor.canPost(this@MainActivity)
                                    feedback = if (submitted)
                                        "Đã gửi thông báo thử." else "Thông báo đang bị chặn. Kiểm tra Cài đặt."
                                }
                            }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Thử cảnh báo") }
                        }
                        1 -> {
                            if (history.isEmpty()) Text("Chưa có cảnh báo trong phiên này.", fontSize = 18.sp)
                            else {
                                history.forEach { Text(it.advice, fontSize = 18.sp) }
                                PrimaryAction("Xóa lịch sử") { ZaloMonitor.clear(this@MainActivity) }
                                OutlinedButton(onClick = { ZaloMonitor.dismissLatest(); feedback = "Đã bỏ cảnh báo gần nhất khỏi lịch sử phiên." },
                                    modifier = Modifier.heightIn(min = 48.dp)) { Text("Báo nhầm cảnh báo gần nhất") }
                            }
                        }
                        else -> {
                            OutlinedButton(onClick = { details = !details },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                Text(if (details) "Ẩn kiểm tra hoạt động" else "Kiểm tra hoạt động")
                            }
                            if (details) {
                                val labOn by Research.active.collectAsState()
                                val labText by Research.status.collectAsState()
                                Text("AI thử nghiệm · dữ liệu mô phỏng", fontSize = 18.sp)
                                Text("Chạy trên thiết bị. Chỉ xem kết quả ở đây. Cảnh báo khẩn vẫn theo luật.", fontSize = 16.sp)
                                OutlinedButton(onClick = {
                                    if (labOn) Research.stop() else Research.start(this@MainActivity)
                                }, enabled = labOn || (enabled && access && connected),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                    Text(if (labOn) "Tắt AI thử và xóa phiên" else "Bật AI thử")
                                }
                                Text(labText, fontSize = 16.sp)
                                if (!labOn && (!enabled || !access || !connected))
                                    Text("Bật bảo vệ và cấp quyền đọc trước khi thử.", fontSize = 16.sp)
                                val counts by ZaloMonitor.stats.collectAsState()
                                Text(counts.display(), fontSize = 18.sp)
                                Text("Chỉ đếm thông báo Zalo khi bật bảo vệ. Đã gửi cho Android chưa xác nhận có biểu ngữ.", fontSize = 16.sp)
                                OutlinedButton(onClick = { ZaloMonitor.clearStats() },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                    Text("Đặt lại bộ đếm")
                                }
                            }
                            Text("Chỉ đọc nội dung xem trước khi bạn bật bảo vệ. Không lưu tin gốc, tên người gửi hoặc gửi dữ liệu đi.",
                                fontSize = 18.sp)
                            PrimaryAction("Quyền đọc thông báo", ::openAccess)
                            OutlinedButton(onClick = {
                                quiet = !quiet
                                ZaloMonitor.setQuiet(this@MainActivity, quiet)
                                canPost = ZaloMonitor.canPost(this@MainActivity)
                            }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(if (quiet) "Bật âm báo" else "Tắt âm và rung")
                            }
                            OutlinedButton(onClick = { startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) },
                                modifier = Modifier.heightIn(min = 48.dp)) { Text("Quyền thông báo và âm báo") }
                            OutlinedButton(onClick = { startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS)) },
                                modifier = Modifier.heightIn(min = 48.dp)) { Text("Cỡ chữ hệ thống") }
                        }
                    }
                    if (feedback.isNotEmpty()) Text(feedback, fontSize = 18.sp)
                }
            }
        }
    }

    private fun openAccess() { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
}
