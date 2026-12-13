package com.uth.smsguard

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uth.smsguard.platform.notification.NotificationCaseRoute
import com.uth.smsguard.platform.permissions.PermissionController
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
        } else NotificationCaseRoute.read(intent, packageName)
        setContent {
            UthTheme {
                val origin = remember { ZaloDashboardOrigin.forCurrentBuild() }
                val alert by notificationCaseId.collectAsStateWithLifecycle()
                SharedAccountApp(origin, alert, app)
            }
        }
    }

    @Composable
    private fun SharedAccountApp(origin: ZaloDashboardOrigin?, alert: String?, app: SmsGuardApplication) {
        if (origin == null) {
            UthApp(app, permissionController, alert, ::consumeNotificationCase, onLogout = {}, onOpenZalo = null)
            return
        }
        var signedIn by remember { mutableStateOf(false) }
        var showBots by remember { mutableStateOf(false) }
        var showRecovery by remember { mutableStateOf(false) }
        var zaloResults by remember { mutableStateOf<List<ZaloResult>?>(null) }
        var logoutRequest by remember { mutableIntStateOf(0) }
        var logoutFailed by remember { mutableStateOf(false) }
        val nativeState = rememberSaveableStateHolder()
        val visible = !signedIn || showBots || showRecovery
        fun closeDashboard() { showBots = false; showRecovery = false }
        BackHandler(enabled = signedIn && (showBots || showRecovery)) { closeDashboard() }

        Box(Modifier.fillMaxSize()) {
            if (!visible) {
                nativeState.SaveableStateProvider("antiscam") {
                    UthApp(
                        app, permissionController, alert, ::consumeNotificationCase,
                        onLogout = { logoutRequest++ },
                        onOpenZalo = { showBots = true },
                        onOpenRecovery = { showRecovery = true },
                        zaloResults = zaloResults,
                    )
                }
            }
            Column(if (visible) Modifier.fillMaxSize().safeDrawingPadding().imePadding() else Modifier.size(0.dp)) {
                if (visible) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 12.dp)) {
                        if (signedIn) TextButton(onClick = ::closeDashboard) { Text("Quay lại") }
                        Text(
                            if (!signedIn) "Tài khoản AntiScam UTH" else if (showRecovery) "Khôi phục tài khoản" else "Bot Zalo AntiScam UTH",
                            modifier = Modifier.padding(vertical = 12.dp),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
                ZaloDashboardScreen(
                    origin, visible, showBots, showRecovery, logoutRequest,
                    onAccountChanged = { active ->
                        if (!active && signedIn) {
                            closeDashboard()
                            zaloResults = null
                            nativeState.removeState("antiscam")
                        }
                        signedIn = active
                    },
                    onLogoutFailed = { logoutFailed = true },
                    onResults = { if (signedIn) zaloResults = it },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
        if (logoutFailed) {
            AlertDialog(
                onDismissRequest = { logoutFailed = false },
                title = { Text("Chưa đăng xuất được") },
                text = { Text("Hãy kiểm tra kết nối với máy chủ rồi thử lại.") },
                confirmButton = { TextButton(onClick = { logoutFailed = false; logoutRequest++ }) { Text("Thử lại") } },
                dismissButton = { TextButton(onClick = { logoutFailed = false }) { Text("Đóng") } },
            )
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

    private companion object {
        const val NOTIFICATION_CASE = "notification_case"
    }
}
