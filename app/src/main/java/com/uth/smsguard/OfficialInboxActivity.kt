package com.uth.smsguard

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteException
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uth.smsguard.platform.inbox.NoticeChannel
import com.uth.smsguard.platform.inbox.OfficialNotice
import com.uth.smsguard.platform.inbox.OfficialNotificationListener
import com.uth.smsguard.platform.permissions.PermissionController
import kotlinx.coroutines.flow.Flow

class OfficialInboxActivity : ComponentActivity() {
    private val smsGuard get() = application as SmsGuardApplication
    private lateinit var smsPermissions: PermissionController
    private var appNoticeSyncEnabled by mutableStateOf(false)
    private var listenerAccessGranted by mutableStateOf(false)
    private var historySyncEnabled by mutableStateOf(false)
    private var importingSms by mutableStateOf(false)
    private var smsImportStatus by mutableStateOf<String?>(null)
    private val readSmsPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            enableSmsHistorySync()
        } else {
            smsImportStatus = "Chưa có quyền đọc SMS. Android hoặc nguồn cài đặt có thể giới hạn quyền này."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        smsPermissions = PermissionController(this, smsGuard.protectionSettings)
        val inbox = smsGuard.officialInbox.observe()
        setContent { MaterialTheme { InboxScreen(inbox) } }
    }

    override fun onResume() {
        super.onResume()
        appNoticeSyncEnabled = smsGuard.protectionSettings.appNoticeSyncEnabled()
        historySyncEnabled = smsGuard.protectionSettings.smsHistorySyncEnabled()
        listenerAccessGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val notifications = getSystemService(NotificationManager::class.java)
            notifications?.isNotificationListenerAccessGranted(
                ComponentName(this, OfficialNotificationListener::class.java),
            ) == true
        } else {
            packageName in NotificationManagerCompat.getEnabledListenerPackages(this)
        }
        smsGuard.officialInbox.refresh()
        syncSmsHistory()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun InboxScreen(inbox: Flow<List<OfficialNotice>>) {
        val notices by inbox.collectAsStateWithLifecycle(initialValue = emptyList())
        var showSettings by rememberSaveable { mutableStateOf(false) }
        var confirmClear by rememberSaveable { mutableStateOf(false) }
        BackHandler(enabled = showSettings) { showSettings = false }

        Scaffold(topBar = {
            TopAppBar(
                title = { Text(if (showSettings) "Cài đặt đồng bộ" else "Hộp thư đồng bộ") },
                navigationIcon = {
                    TextButton(onClick = { if (showSettings) showSettings = false else finish() }) {
                        Text("Quay lại")
                    }
                },
                actions = {
                    if (!showSettings) {
                        TextButton(onClick = { showSettings = true }) { Text("Đồng bộ") }
                    }
                },
            )
        }) { innerPadding ->
            val content = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding)
            when {
                showSettings -> SyncSettings(content, canClear = notices.isNotEmpty()) { confirmClear = true }
                notices.isEmpty() -> Box(content.padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Chưa có tin đồng bộ", style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (importingSms) "Đang đọc hộp thư trên thiết bị…" else smsImportStatus
                                ?: "Tự đồng bộ SMS từ VNeID và BHXHVN trong 30 ngày qua. Dữ liệu lưu trên điện thoại.",
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!historySyncEnabled) {
                            Button(onClick = ::requestSmsHistory) { Text("Bật đồng bộ SMS cũ") }
                        }
                    }
                }
                else -> LazyColumn(
                    modifier = content,
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(notices, key = { it.id }) { NoticeCard(it) }
                }
            }
        }

        if (confirmClear) {
            AlertDialog(
                onDismissRequest = { confirmClear = false },
                title = { Text("Xóa hộp thư đồng bộ?") },
                text = { Text("SMS Guard sẽ xóa các bản sao và tắt đồng bộ SMS cũ. Tin gốc vẫn nằm ở ứng dụng nguồn.") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmClear = false
                        disableSmsHistorySync()
                        smsGuard.historyExecutor.execute { smsGuard.officialInbox.clear() }
                    }) { Text("Xóa") }
                },
                dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Hủy") } },
            )
        }
    }

    @Composable
    private fun SyncSettings(modifier: Modifier, canClear: Boolean, onClear: () -> Unit) {
        val smsState by smsPermissions.state.collectAsStateWithLifecycle()
        Column(
            modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("SMS từ VNeID và BHXHVN", style = MaterialTheme.typography.titleMedium)
            Text("Mỗi lần mở hộp thư, app đọc SMS phù hợp trong 30 ngày qua trên điện thoại. Android yêu cầu quyền đọc SMS.")
            if (historySyncEnabled) {
                TextButton(onClick = ::disableSmsHistorySync, enabled = !importingSms) { Text("Tắt đồng bộ SMS cũ") }
                if (!canReadSms()) {
                    Button(onClick = ::requestSmsHistory) { Text("Cấp quyền đọc SMS") }
                }
            } else {
                Button(onClick = ::requestSmsHistory) { Text("Bật đồng bộ SMS cũ") }
            }
            if (importingSms) {
                Text("Đang đọc hộp thư trên thiết bị…")
            } else {
                smsImportStatus?.let { Text(it) }
            }
            Text("Android cần quyền nhận SMS mới. Hộp thư đối chiếu tên gửi và ghi rõ khi SMS chưa xác thực nguồn.")
            if (smsState.autoEnabled && smsState.smsGranted) {
                TextButton(onClick = { smsPermissions.setAutoEnabled(false) }) { Text("Tắt nhận SMS") }
            } else {
                Button(onClick = {
                    smsPermissions.setAutoEnabled(true)
                    smsPermissions.requestSmsPermission()
                }) { Text("Cho phép nhận SMS") }
                if (smsState.autoEnabled) {
                    TextButton(onClick = smsPermissions::openAppSettings) { Text("Mở cài đặt ứng dụng") }
                }
            }

            Text("Thông báo ứng dụng", style = MaterialTheme.typography.titleMedium)
            Text("Android cấp quyền truy cập thông báo cho ứng dụng. SMS Guard chỉ đưa vào hộp thư thông báo từ VNeID và VssID cài qua Google Play.")
            if (appNoticeSyncEnabled && listenerAccessGranted) {
                TextButton(onClick = { setAppNoticeSync(false) }) { Text("Tắt nhận thông báo") }
            } else {
                Button(onClick = {
                    setAppNoticeSync(true)
                    openNotificationAccess()
                }) { Text("Mở cài đặt quyền thông báo") }
                if (appNoticeSyncEnabled) {
                    TextButton(onClick = { setAppNoticeSync(false) }) { Text("Tắt nhận thông báo") }
                }
            }
            Text("Mã xác thực và một số thông tin nhạy cảm được ẩn. Hộp thư lưu trên thiết bị tối đa 30 ngày.")
            TextButton(onClick = onClear, enabled = canClear) { Text("Xóa hộp thư đồng bộ") }
        }
    }

    private fun requestSmsHistory() {
        if (canReadSms()) {
            enableSmsHistorySync()
        } else {
            readSmsPermission.launch(Manifest.permission.READ_SMS)
        }
    }

    private fun canReadSms(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    private fun enableSmsHistorySync() {
        smsGuard.protectionSettings.setSmsHistorySyncEnabled(true)
        historySyncEnabled = true
        syncSmsHistory()
    }

    private fun disableSmsHistorySync() {
        smsGuard.protectionSettings.setSmsHistorySyncEnabled(false)
        historySyncEnabled = false
        smsImportStatus = null
    }

    private fun syncSmsHistory() {
        if (!historySyncEnabled || importingSms) return
        if (!canReadSms()) {
            smsImportStatus = "Android chưa cho phép đọc hộp thư SMS."
            return
        }
        importingSms = true
        smsGuard.historyExecutor.execute {
            val status = try {
                if (smsGuard.protectionSettings.smsHistorySyncEnabled()) {
                    val matched = smsGuard.officialInbox.importSmsHistory(contentResolver)
                    if (matched == 0) {
                        "Không tìm thấy SMS phù hợp từ VNeID hoặc BHXHVN trong 30 ngày qua."
                    } else {
                        "Đã đồng bộ SMS cũ trên điện thoại."
                    }
                } else null
            } catch (_: SecurityException) {
                "Android chưa cho phép đọc hộp thư SMS."
            } catch (_: IllegalStateException) {
                "Android không trả về hộp thư SMS. Hãy thử lại."
            } catch (_: IllegalArgumentException) {
                "Android không hỗ trợ truy vấn hộp thư SMS trên thiết bị này."
            } catch (_: SQLiteException) {
                "Chưa thể đồng bộ SMS. Hãy mở lại hộp thư để thử lại."
            }
            runOnUiThread {
                if (!isDestroyed) {
                    importingSms = false
                    if (historySyncEnabled) smsImportStatus = status
                }
            }
        }
    }

    private fun setAppNoticeSync(enabled: Boolean) {
        smsGuard.protectionSettings.setAppNoticeSyncEnabled(enabled)
        appNoticeSyncEnabled = enabled
    }

    private fun openNotificationAccess() {
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Thiết bị không có màn hình cấp quyền này.", Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
private fun NoticeCard(notice: OfficialNotice) {
    val context = LocalContext.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                if (notice.channel == NoticeChannel.APP) notice.source.label else notice.source.smsSender,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                if (notice.channel == NoticeChannel.APP) "Thông báo ứng dụng" else "SMS · Chưa xác thực nguồn",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (notice.title.isNotBlank()) Text(notice.title, style = MaterialTheme.typography.titleSmall)
            if (notice.text.isNotBlank()) Text(notice.text)
            Text(
                DateUtils.formatDateTime(context, notice.receivedAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
