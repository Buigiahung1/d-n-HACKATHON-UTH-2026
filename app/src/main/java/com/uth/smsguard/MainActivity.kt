package com.uth.smsguard

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uth.smsguard.platform.notification.NotificationCaseRoute
import com.uth.smsguard.platform.permissions.PermissionController
import com.uth.smsguard.platform.permissions.ProtectionMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainActivity : ComponentActivity() {
    lateinit var permissionController: PermissionController
        private set

    private val pendingCaseId = MutableStateFlow<String?>(null)
    val notificationCaseId = pendingCaseId.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as SmsGuardApplication
        permissionController = PermissionController(this, app.protectionSettings)
        pendingCaseId.value = if (savedInstanceState?.containsKey(NOTIFICATION_CASE) == true) {
            savedInstanceState.getString(NOTIFICATION_CASE)
        } else {
            NotificationCaseRoute.read(intent, packageName)
        }
        val smsConnected = app.smsIngestion != null
        setContent {
            MaterialTheme { SmsGuardScreen(smsConnected) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        NotificationCaseRoute.read(intent, packageName)?.let { pendingCaseId.value = it }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(NOTIFICATION_CASE, pendingCaseId.value)
        super.onSaveInstanceState(outState)
    }

    fun consumeNotificationCase(caseId: String) {
        pendingCaseId.compareAndSet(caseId, null)
    }

    @Composable
    private fun SmsGuardScreen(smsConnected: Boolean) {
        val caseId by notificationCaseId.collectAsStateWithLifecycle()

        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("SMS Guard", style = MaterialTheme.typography.headlineMedium)
            Button(onClick = { startActivity(Intent(this@MainActivity, OfficialInboxActivity::class.java)) }) {
                Text("Hộp thư đồng bộ")
            }
            ProtectionCard(smsConnected)
            caseId?.let { id ->
                Text("Mã hồ sơ từ thông báo: $id")
                TextButton(onClick = { consumeNotificationCase(id) }) { Text("Đóng") }
            }
            ManualSmsCheck()
        }
    }

    @Composable
    private fun ProtectionCard(smsConnected: Boolean) {
        val state by permissionController.state.collectAsStateWithLifecycle()
        var showExplanation by rememberSaveable { mutableStateOf(false) }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    when (state.mode) {
                        ProtectionMode.OFF -> "Nhận SMS mới đang tắt."
                        ProtectionMode.SMS_PERMISSION_REQUIRED ->
                            "Cần quyền nhận SMS. Bạn vẫn có thể kiểm tra thủ công."
                        ProtectionMode.NOTIFICATIONS_LIMITED ->
                            "Có thể nhận SMS. Cảnh báo của SMS Guard đang bị hạn chế."
                        ProtectionMode.ACTIVE -> "Đã cấp quyền nhận SMS và thông báo."
                    },
                )
                if (!smsConnected && state.autoEnabled) {
                    Text("Tin khớp tên gửi VNeID hoặc BHXHVN sẽ hiện trong Hộp thư đồng bộ.")
                }
                if (state.autoEnabled) {
                    Button(onClick = {
                        showExplanation = false
                        permissionController.setAutoEnabled(false)
                    }) {
                        Text("Tắt nhận SMS mới")
                    }
                    if (!state.smsGranted) {
                        if (!showExplanation) {
                            TextButton(onClick = { showExplanation = true }) {
                                Text("Cấp quyền nhận SMS")
                            }
                        }
                        TextButton(onClick = permissionController::openAppSettings) {
                            Text("Mở cài đặt ứng dụng")
                        }
                    } else if (!state.canNotify) {
                        if (!state.notificationPermissionGranted) {
                            TextButton(onClick = permissionController::requestNotificationPermission) {
                                Text("Cho phép thông báo")
                            }
                        }
                        TextButton(onClick = permissionController::openNotificationSettings) {
                            Text("Mở cài đặt thông báo")
                        }
                    }
                } else if (!showExplanation) {
                    Button(onClick = { showExplanation = true }) { Text("Bật đồng bộ SMS") }
                }
                if (showExplanation) {
                    Text("SMS Guard cần quyền nhận SMS mới. Hộp thư chỉ giữ tin khớp tên gửi VNeID hoặc BHXHVN.")
                    Button(onClick = {
                        showExplanation = false
                        permissionController.setAutoEnabled(true)
                        permissionController.requestSmsPermission()
                    }) { Text("Tiếp tục") }
                    TextButton(onClick = { showExplanation = false }) { Text("Hủy") }
                }
            }
        }
    }

    private companion object {
        const val NOTIFICATION_CASE = "notification_case"
    }
}
