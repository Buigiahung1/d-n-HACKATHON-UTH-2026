package com.uth.smsguard

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uth.smsguard.platform.notification.NotificationCaseRoute
import com.uth.smsguard.platform.inbox.ZaloProtection
import com.uth.smsguard.platform.permissions.PermissionController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainActivity : ComponentActivity() {
    lateinit var permissionController: PermissionController
        private set
    private val pendingCaseId = MutableStateFlow<String?>(null)
    private val sharedDraft = MutableStateFlow<String?>(null)
    private val media = MutableStateFlow<SharedMedia?>(null)
    private val showZalo = MutableStateFlow(false)

    private fun receiveShare(source: Intent) {
        if (source.action != Intent.ACTION_SEND) return
        media.value = null
        sharedDraft.value = null
        if (source.type != "text/plain") {
            val mime = source.type.orEmpty()
            val uri = runCatching { IntentCompat.getParcelableExtra(source, Intent.EXTRA_STREAM, Uri::class.java) }.getOrNull()
            val granted = source.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0
            source.clipData = null
            source.removeExtra(Intent.EXTRA_STREAM)
            source.removeExtra(Intent.EXTRA_TEXT)
            if (uri != null && !uri.authority.isNullOrBlank() && (ShareMedia.allowed(uri.scheme, mime, granted) || (granted && uri.scheme == "content" && mime in setOf("video/mp4","application/vnd.android.package-archive"))) &&
                checkUriPermission(uri, android.os.Process.myPid(), android.os.Process.myUid(),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                media.value = SharedMedia(uri, mime)
            } else {
                android.widget.Toast.makeText(this, "Tệp không hỗ trợ hoặc thiếu quyền đọc.", android.widget.Toast.LENGTH_LONG).show()
            }
            return
        }
        sharedDraft.value = source.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.length in 1..16000 }
        source.removeExtra(Intent.EXTRA_TEXT)
    }
    val notificationCaseId = pendingCaseId.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showZalo.value = savedInstanceState == null && intent.action == ZaloProtection.OPEN_ALERT
        receiveShare(intent)
        val app = application as SmsGuardApplication
        permissionController = PermissionController(this, app.protectionSettings)
        pendingCaseId.value = if (savedInstanceState?.containsKey(NOTIFICATION_CASE) == true) {
            savedInstanceState.getString(NOTIFICATION_CASE)
        } else NotificationCaseRoute.read(intent, packageName)
        setContent {
            UthTheme {
                // Navigation is not authorization: advanced access requires a backend session.
                var startAdvanced by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Boolean?>(null) }
                var openedFromNotification by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                val alert by notificationCaseId.collectAsStateWithLifecycle()
                val shared by sharedDraft.collectAsStateWithLifecycle()
                val incoming by media.collectAsStateWithLifecycle()
                val openZalo by showZalo.collectAsStateWithLifecycle()
                LaunchedEffect(openZalo, alert, shared, incoming) {
                    if (startAdvanced == null && (openZalo || alert != null || shared != null || incoming != null))
                        startAdvanced = false
                }
                if (startAdvanced != null) {
                    UthApp(app, permissionController, alert, startAdvanced = startAdvanced == true,
                        openZaloAlert = openZalo, consumeZaloAlert = { showZalo.value = false },
                        sharedText = shared, sharedMedia = incoming, consumeMedia = { media.value = null },
                        consumeShare = { sharedDraft.value = null }, consumeNotification = {
                        openedFromNotification = true
                        consumeNotificationCase(it)
                    }, onLogout = {
                        media.value = null
                        sharedDraft.value = null
                        startAdvanced = null
                    })
                } else Welcome {
                    startAdvanced = it
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        (application as SmsGuardApplication).zaloProtection.recover()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ZaloProtection.OPEN_ALERT) showZalo.value = true
        receiveShare(intent)
        NotificationCaseRoute.read(intent, packageName)?.let { pendingCaseId.value = it }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(NOTIFICATION_CASE, pendingCaseId.value)
        super.onSaveInstanceState(outState)
    }

    fun consumeNotificationCase(caseId: String) {
        pendingCaseId.compareAndSet(caseId, null)
    }

    private companion object {
        const val NOTIFICATION_CASE = "notification_case"
    }
}
