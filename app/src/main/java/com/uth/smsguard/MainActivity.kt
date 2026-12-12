package com.uth.smsguard

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uth.smsguard.platform.notification.NotificationCaseRoute
import com.uth.smsguard.platform.permissions.PermissionController
import com.uth.smsguard.platform.permissions.ProtectionMode
import java.util.concurrent.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import uth.antiscam.core.model.CaseFile

internal enum class GuardTab(val label: String) {
    CHECK("Kiểm tra"), INBOX("Cảnh báo"), HISTORY("Lịch sử"), SETTINGS("Cài đặt"),
}

private val GuardColors = lightColorScheme(
    primary = Color(0xFF2058CC),
    secondary = Color(0xFF526584),
    background = Color(0xFFF2F5F9),
    surface = Color(0xFFFCFDFF),
    onBackground = Color(0xFF132543),
    onSurface = Color(0xFF132543),
)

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
            if (isSystemInDarkTheme()) {
                MaterialTheme { SmsGuardScreen(smsConnected) }
            } else {
                MaterialTheme(colorScheme = GuardColors) { SmsGuardScreen(smsConnected) }
            }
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
        val app = application as SmsGuardApplication
        val services = app.kimServices
        var tab by rememberSaveable { mutableStateOf(GuardTab.CHECK) }
        val caseFlow = remember(caseId) {
            caseId?.let { id -> services.observeCase(id).map { true to it } }
                ?: flowOf(false to null)
        }
        val caseState = key(caseId) {
            caseFlow.collectAsStateWithLifecycle(initialValue = false to null).value
        }
        LaunchedEffect(caseId) {
            try {
                caseId?.let { services.markInboxSeen(it) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // The case can still be read if marking it seen fails.
            }
        }
        BackHandler(enabled = caseId != null || tab != GuardTab.CHECK) {
            val id = caseId
            if (id != null) consumeNotificationCase(id) else tab = GuardTab.CHECK
        }
        val scope = rememberCoroutineScope()
        var confirmDeleteCaseId by remember { mutableStateOf<String?>(null) }
        var deleteError by remember { mutableStateOf<String?>(null) }

        confirmDeleteCaseId?.let { id ->
            AlertDialog(
                onDismissRequest = { confirmDeleteCaseId = null },
                title = { Text("Xóa hồ sơ?") },
                text = { Text("Cảnh báo và dữ kiện của hồ sơ này sẽ bị xóa.") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDeleteCaseId = null
                        scope.launch {
                            try {
                                services.deleteCase(id)
                                consumeNotificationCase(id)
                                deleteError = null
                            } catch (error: CancellationException) {
                                throw error
                            } catch (_: Exception) {
                                deleteError = "Không thể xóa hồ sơ."
                            }
                        }
                    }) { Text("Xóa") }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDeleteCaseId = null }) { Text("Hủy") }
                },
            )
        }

        Scaffold { insets ->
            Column(Modifier.fillMaxSize().padding(insets).imePadding()) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.fillMaxWidth()) {
                        Text("AntiScam UTH", Modifier.padding(20.dp), style = MaterialTheme.typography.headlineSmall)
                        if (caseId == null) {
                            TabRow(selectedTabIndex = tab.ordinal) {
                                GuardTab.entries.forEach { destination ->
                                    Tab(
                                        selected = tab == destination,
                                        onClick = { tab = destination },
                                        text = { Text(destination.label) },
                                    )
                                }
                            }
                        }
                    }
                }
                val id = caseId
                key(id, tab) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (id != null) {
                            TextButton(onClick = { consumeNotificationCase(id) }) { Text("Quay lại") }
                            deleteError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            val (loaded, item) = caseState
                            when {
                                item?.caseId == id -> CaseDetail(app, item, onDelete = { confirmDeleteCaseId = id })
                                !loaded || item != null -> Text("Đang mở hồ sơ…")
                                else -> Text("Hồ sơ không còn tồn tại.")
                            }
                        } else when (tab) {
                            GuardTab.CHECK -> ManualSmsCheck(app, onCompleted = { pendingCaseId.value = it.caseId })
                            GuardTab.INBOX, GuardTab.HISTORY -> RiskFeed(tab, onOpenCase = { pendingCaseId.value = it })
                            GuardTab.SETTINGS -> {
                                ProtectionCard(smsConnected)
                                TextButton(onClick = {
                                    startActivity(Intent(this@MainActivity, OfficialInboxActivity::class.java))
                                }) { Text("Hộp thư đồng bộ") }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ProtectionCard(smsConnected: Boolean) {
        val state by permissionController.state.collectAsStateWithLifecycle()
        var showExplanation by rememberSaveable { mutableStateOf(false) }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Bảo vệ SMS", style = MaterialTheme.typography.titleLarge)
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
                    Button(onClick = { showExplanation = true }) { Text("Bật bảo vệ SMS") }
                }
                if (showExplanation) {
                    Text("SMS Guard phân tích mọi SMS mới để cảnh báo lừa đảo. Hộp thư đồng bộ chỉ thêm tin khớp VNeID hoặc BHXHVN; hồ sơ rủi ro lưu dữ kiện đã che.")
                    Button(onClick = {
                        showExplanation = false
                        permissionController.setAutoEnabled(true)
                        permissionController.requestSmsPermission()
                    }) { Text("Cho phép") }
                    TextButton(onClick = { showExplanation = false }) { Text("Không cho phép") }
                }
            }
        }
    }

    private companion object {
        const val NOTIFICATION_CASE = "notification_case"
    }
}
