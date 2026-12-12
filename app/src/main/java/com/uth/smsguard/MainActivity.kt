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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uth.smsguard.analysis.AnalysisResult
import com.uth.smsguard.analysis.RuleBasedSmsAnalyzer
import com.uth.smsguard.analysis.SmsInput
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
        // Keep pasted content in memory rather than saving it in the Android instance-state bundle.
        var text by remember { mutableStateOf("") }
        var result by remember { mutableStateOf<AnalysisResult?>(null) }
        val analyzer = remember { RuleBasedSmsAnalyzer() }
        val caseId by notificationCaseId.collectAsStateWithLifecycle()

        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("SMS Guard", style = MaterialTheme.typography.headlineMedium)
            ProtectionCard(smsConnected)
            caseId?.let { id ->
                Text("Mã hồ sơ từ thông báo: $id")
                TextButton(onClick = { consumeNotificationCase(id) }) { Text("Đóng") }
            }
            Text("Dán tin nhắn để kiểm tra", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 5,
                label = { Text("Nội dung SMS") },
            )
            Button(
                onClick = { result = analyzer.analyze(SmsInput(text)) },
                enabled = text.isNotBlank(),
            ) { Text("Phân tích") }
            result?.let { AnalysisCard(it) }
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
                        ProtectionMode.OFF -> "Kiểm tra SMS tự động đang tắt."
                        ProtectionMode.SMS_PERMISSION_REQUIRED ->
                            "Cần quyền nhận SMS. Bạn vẫn có thể kiểm tra thủ công."
                        ProtectionMode.NOTIFICATIONS_LIMITED ->
                            "Thông báo bị hạn chế. Hãy mở ứng dụng để xem cảnh báo."
                        ProtectionMode.ACTIVE -> "Đã cấp quyền nhận SMS và thông báo."
                    },
                )
                if (!smsConnected) Text("Bản này đang chờ kết nối bộ điều phối SMS.")
                if (state.autoEnabled) {
                    Button(onClick = {
                        showExplanation = false
                        permissionController.setAutoEnabled(false)
                    }) {
                        Text("Tắt kiểm tra tự động")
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
                    Button(onClick = { showExplanation = true }) { Text("Bật kiểm tra tự động") }
                }
                if (showExplanation) {
                    Text("SMS Guard cần quyền nhận tin nhắn mới để kiểm tra trên thiết bị. Bạn có thể tắt chế độ này bất cứ lúc nào.")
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

    @Composable
    private fun AnalysisCard(result: AnalysisResult) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(result.riskLevel.label, style = MaterialTheme.typography.titleLarge)
                result.reasons.forEach { Text("• $it") }
                Text(result.recommendedAction)
            }
        }
    }

    private companion object {
        const val NOTIFICATION_CASE = "notification_case"
    }
}
