package com.uth.smsguard

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateUtils
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uth.smsguard.platform.inbox.InboxCategory
import com.uth.smsguard.platform.inbox.NoticeChannel
import com.uth.smsguard.platform.inbox.OfficialNotice
import com.uth.smsguard.platform.inbox.OfficialNotificationListener
import com.uth.smsguard.platform.inbox.InboxSyncState
import com.uth.smsguard.platform.permissions.PermissionController
import kotlinx.coroutines.flow.Flow

class OfficialInboxActivity : ComponentActivity() {
    private val smsGuard get() = application as SmsGuardApplication
    private lateinit var smsPermissions: PermissionController
    private var appNoticeSyncEnabled by mutableStateOf(false)
    private var listenerAccessGranted by mutableStateOf(false)
    private var historySyncEnabled by mutableStateOf(false)
    private var importingSms by mutableStateOf(false)
    private var clearingInbox by mutableStateOf(false)
    private var smsImportStatus by mutableStateOf<String?>(null)
    private var savedSyncState by mutableStateOf(InboxSyncState(null, 0, null))
    private var lastSyncFailed by mutableStateOf(false)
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
        setContent { UthTheme { InboxScreen(inbox) } }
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
        savedSyncState = smsGuard.officialInbox.syncState()
        lastSyncFailed = savedSyncState.lastError != null
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun InboxScreen(inbox: Flow<List<OfficialNotice>>) {
        val notices by inbox.collectAsStateWithLifecycle(initialValue = emptyList())
        var showSettings by rememberSaveable { mutableStateOf(false) }
        var confirmClear by rememberSaveable { mutableStateOf(false) }
        var deleteId by rememberSaveable { mutableStateOf<String?>(null) }
        var filter by rememberSaveable { mutableStateOf(InboxFilter.ALL) }
        var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
        val selectedNotice = selectedId?.let { id -> notices.firstOrNull { it.id == id } }
        val visibleNotices = remember(notices, filter) {
            val category = filter.category
            if (category == null) notices else notices.filter { it.category == category }
        }
        BackHandler(enabled = showSettings || selectedId != null) {
            if (selectedId != null) selectedId = null else showSettings = false
        }

        Scaffold(topBar = {
            TopAppBar(
                title = {
                    Text(when {
                        selectedNotice != null -> "Chi tiết tin nhắn"
                        showSettings -> "Cài đặt đồng bộ"
                        else -> "Hộp thư đồng bộ"
                    })
                },
                navigationIcon = {
                    TextButton(onClick = {
                        when {
                            selectedId != null -> selectedId = null
                            showSettings -> showSettings = false
                            else -> finish()
                        }
                    }) {
                        Text("Quay lại")
                    }
                },
                actions = {
                    if (!showSettings && selectedNotice == null) {
                        val label = when {
                            importingSms -> "Đang đồng bộ…"
                            lastSyncFailed -> "Thử lại"
                            savedSyncState.lastSuccessAt != null -> "Đã đồng bộ"
                            else -> "Đồng bộ"
                        }
                        TextButton(
                            enabled = !importingSms && !clearingInbox,
                            onClick = { if (historySyncEnabled) syncSmsHistory() else showSettings = true },
                        ) { Text(label) }
                    }
                },
            )
        }) { innerPadding ->
            val content = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding)
            when {
                selectedNotice != null -> NoticeDetails(selectedNotice, content)
                showSettings -> SyncSettings(
                    content,
                    canClear = notices.isNotEmpty() && !importingSms && !clearingInbox,
                    importing = importingSms,
                    clearing = clearingInbox,
                    status = syncStatusText(),
                ) { confirmClear = true }
                notices.isEmpty() -> Box(content.padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Chưa có tin đồng bộ", style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (importingSms) "Đang đồng bộ…" else smsImportStatus ?: syncStatusText()
                                ?: "Bật đồng bộ để đọc tất cả SMS còn trong hộp thư đến trên điện thoại.",
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!historySyncEnabled) {
                            Button(onClick = ::requestSmsHistory) { Text("Bật đồng bộ SMS cũ") }
                        }
                    }
                }
                else -> Column(content) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        InboxFilter.entries.forEach { option ->
                            FilterChip(selected = filter == option, onClick = { filter = option }, label = { Text(option.label) })
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (visibleNotices.isEmpty()) item { Text("Chưa có tin trong bộ lọc này.") }
                        items(visibleNotices, key = { it.id }) { notice ->
                            Column {
                                NoticeCard(notice) { selectedId = notice.id }
                                TextButton(enabled = !importingSms && !clearingInbox, onClick = { deleteId = notice.id }) {
                                    Text("Xóa tin nhắn")
                                }
                            }
                        }
                    }
                }
            }
        }

        deleteId?.let { id ->
            AlertDialog(
                onDismissRequest = { deleteId = null },
                title = { Text("Xóa tin nhắn vĩnh viễn?") },
                text = { Text("Tin này sẽ bị xóa khỏi hộp thư đồng bộ và không xuất hiện lại khi đồng bộ.") },
                dismissButton = { TextButton(onClick = { deleteId = null }) { Text("Hủy") } },
                confirmButton = {
                    TextButton(onClick = {
                        deleteId = null
                        clearingInbox = true
                        smsGuard.historyExecutor.execute {
                            val error = runCatching { smsGuard.officialInbox.deleteNotice(id) }.exceptionOrNull()
                            runOnUiThread {
                                clearingInbox = false
                                Toast.makeText(this, if (error == null) "Đã xóa tin nhắn" else
                                    "Không thể xóa tin nhắn. Vui lòng thử lại.", Toast.LENGTH_SHORT).show()
                                if (error != null) Log.w(TAG, "notice_delete_failed:${error.javaClass.simpleName}")
                            }
                        }
                    }) { Text("Xóa") }
                },
            )
        }
        if (confirmClear) {
            AlertDialog(
                onDismissRequest = { confirmClear = false },
                title = { Text("Xóa hộp thư đồng bộ") },
                text = { Text("Bạn có chắc muốn xóa hộp thư đồng bộ không?") },
                confirmButton = {
                    TextButton(enabled = !importingSms && !clearingInbox, onClick = {
                        confirmClear = false
                        clearInbox()
                    }) { Text("Xóa") }
                },
                dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Hủy") } },
            )
        }
    }

    @Composable
    private fun SyncSettings(
        modifier: Modifier,
        canClear: Boolean,
        importing: Boolean,
        clearing: Boolean,
        status: String?,
        onClear: () -> Unit,
    ) {
        val smsState by smsPermissions.state.collectAsStateWithLifecycle()
        Column(
            modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Lịch sử SMS đến", style = MaterialTheme.typography.titleMedium)
            Text("Khi mở hộp thư, app đọc toàn bộ SMS đến còn trên máy, gồm tin cũ hơn 30 ngày, tin cá nhân và spam. Android yêu cầu quyền đọc SMS.")
            if (historySyncEnabled) {
                TextButton(onClick = ::disableSmsHistorySync, enabled = !importingSms) { Text("Tắt đồng bộ SMS cũ") }
                if (!canReadSms()) {
                    Button(onClick = ::requestSmsHistory) { Text("Cấp quyền đọc SMS") }
                } else {
                    TextButton(onClick = ::syncSmsHistory, enabled = !importingSms) { Text("Đồng bộ lại lịch sử") }
                }
            } else {
                Button(onClick = ::requestSmsHistory) { Text("Bật đồng bộ SMS cũ") }
            }
            when {
                importing -> Text("Đang đồng bộ…")
                clearing -> Text("Đang xóa hộp thư đồng bộ…")
                smsImportStatus != null -> Text(smsImportStatus!!)
                status != null -> Text(status)
            }
            Text("Quyền nhận SMS cho phép AntiScam UTH phân tích mọi tin mới. Hộp thư đồng bộ chỉ thêm tin mới khớp VNeID hoặc BHXHVN.")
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
            Text("Android cấp quyền truy cập thông báo cho ứng dụng. AntiScam UTH chỉ đưa vào hộp thư thông báo từ VNeID và VssID cài qua Google Play.")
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
            Text("Mã xác thực và một số thông tin nhạy cảm được ẩn. Mỗi bản sao lưu trên thiết bị tối đa 30 ngày tính từ lúc ghi vào AntiScam UTH.")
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

    private fun clearInbox() {
        if (clearingInbox || importingSms) return
        clearingInbox = true
        smsImportStatus = null
        try {
            smsGuard.historyExecutor.execute {
                val error = runCatching {
                    smsGuard.officialInbox.clear()
                    smsGuard.protectionSettings.setSmsHistorySyncEnabled(false)
                }.exceptionOrNull()
                runOnUiThread {
                    if (!isDestroyed) {
                        clearingInbox = false
                        if (error == null) {
                            historySyncEnabled = false
                            smsImportStatus = "Đã xóa hộp thư đồng bộ"
                            savedSyncState = smsGuard.officialInbox.syncState()
                            lastSyncFailed = false
                            Toast.makeText(this, "Đã xóa hộp thư đồng bộ", Toast.LENGTH_SHORT).show()
                        } else {
                            Log.w(TAG, "inbox_clear_failed:${error.javaClass.simpleName}")
                            smsImportStatus = "Không thể xóa hộp thư đồng bộ. Vui lòng thử lại."
                            Toast.makeText(this, smsImportStatus, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            clearingInbox = false
            Log.w(TAG, "inbox_clear_rejected:${error.javaClass.simpleName}")
            smsImportStatus = "Không thể xóa hộp thư đồng bộ. Vui lòng thử lại."
        }
    }

    private fun syncStatusText(): String? {
        val state = savedSyncState
        state.lastError?.let { return it }
        val lastSuccessAt = state.lastSuccessAt ?: return null
        val formatted = DateUtils.formatDateTime(
            this,
            lastSuccessAt,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR,
        )
        return "Đã đồng bộ gần nhất: $formatted (${state.lastSuccessCount} SMS)"
    }

    private fun syncSmsHistory() {
        if (!historySyncEnabled || importingSms) return
        if (!canReadSms()) {
            smsImportStatus = "Android chưa cho phép đọc hộp thư SMS."
            lastSyncFailed = true
            return
        }
        importingSms = true
        lastSyncFailed = false
        smsImportStatus = null
        smsGuard.historyExecutor.execute {
            var failure: String? = null
            val status = try {
                if (smsGuard.protectionSettings.smsHistorySyncEnabled()) {
                    val result = smsGuard.officialInbox.importSmsHistory(contentResolver)
                    "Đã đồng bộ ${result.count} SMS đến."
                } else null
            } catch (_: SecurityException) {
                "Android chưa cho phép đọc hộp thư SMS."
                    .also { failure = it }
            } catch (_: IllegalStateException) {
                "Android không trả về hộp thư SMS. Hãy thử lại."
                    .also { failure = it }
            } catch (_: IllegalArgumentException) {
                "Android không hỗ trợ truy vấn hộp thư SMS trên thiết bị này."
                    .also { failure = it }
            } catch (error: Exception) {
                Log.w(TAG, "sms_history_sync_failed:${error.javaClass.simpleName}")
                "Chưa thể đồng bộ SMS. Hãy thử lại."
                    .also { failure = it }
            }
            failure?.let { message ->
                runCatching { smsGuard.officialInbox.recordSyncFailure(message) }
                    .onFailure { error -> Log.w(TAG, "sync_status_write_failed:${error.javaClass.simpleName}") }
            }
            runOnUiThread {
                if (!isDestroyed) {
                    importingSms = false
                    savedSyncState = smsGuard.officialInbox.syncState()
                    lastSyncFailed = failure != null || savedSyncState.lastError != null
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

    private companion object {
        const val TAG = "OfficialInbox"
    }
}

private enum class InboxFilter(val label: String, val category: InboxCategory?) {
    ALL("Tất cả", null),
    GOVERNMENT("Cơ quan nhà nước", InboxCategory.GOVERNMENT),
    SUSPICIOUS("Nghi spam", InboxCategory.SUSPICIOUS),
}

@Composable
private fun NoticeCard(notice: OfficialNotice, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth(),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, UthLine),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.White)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            NoticeHeading(notice)
            Text(
                notice.text.ifBlank { notice.title.ifBlank { "Tin nhắn trống" } },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NoticeDetails(notice: OfficialNotice, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Panel {
            NoticeHeading(notice)
            androidx.compose.material3.HorizontalDivider(color = UthLine)
            if (notice.title.isNotBlank()) Text(notice.title, style = MaterialTheme.typography.titleSmall)
            Text(notice.text.ifBlank { "Tin nhắn trống" })
        }
    }
}

@Composable
private fun NoticeHeading(notice: OfficialNotice) {
    val context = LocalContext.current
    val sender = if (notice.channel == NoticeChannel.APP) {
        notice.source?.label.orEmpty()
    } else {
        notice.source?.smsSender ?: notice.senderLabel
    }
    val type = if (notice.channel == NoticeChannel.APP) "Thông báo ứng dụng" else "SMS · Chưa xác thực nguồn"
    val category = when (notice.category) {
        InboxCategory.GOVERNMENT -> "Cơ quan nhà nước"
        InboxCategory.SUSPICIOUS -> "Nghi spam"
        InboxCategory.OTHER -> null
    }
    Text(sender.ifBlank { "Người gửi không rõ" }, style = MaterialTheme.typography.titleMedium)
    Text(listOfNotNull(type, category).joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(
        DateUtils.formatDateTime(context, notice.receivedAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
