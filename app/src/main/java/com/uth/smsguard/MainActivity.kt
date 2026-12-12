package com.uth.smsguard

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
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
                // Keep the prototype session in memory so every fresh launch shows
                // the account entry point instead of silently skipping it.
                var authenticated by remember { mutableStateOf(false) }
                var openedFromNotification by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                val alert by notificationCaseId.collectAsStateWithLifecycle()
                if (authenticated) {
                    UthApp(app, permissionController, alert, consumeNotification = {
                        openedFromNotification = true
                        consumeNotificationCase(it)
                    }, onLogout = {
                        authenticated = false
                    })
                } else Welcome {
                    authenticated = true
                }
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

    private companion object {
        const val NOTIFICATION_CASE = "notification_case"
    }
}
