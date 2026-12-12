package com.uth.smsguard

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.uth.smsguard.platform.notification.NotificationCaseRoute
import com.uth.smsguard.platform.permissions.PermissionController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
                val accountStore = remember(app) { LocalAccountStore(this@MainActivity) }
                var sessionReady by remember { mutableStateOf(false) }
                var authenticated by remember { mutableStateOf(false) }
                LaunchedEffect(accountStore) {
                    authenticated = withContext(Dispatchers.IO) {
                        accountStore.restoreSessionEmail() != null
                    }
                    sessionReady = true
                }
                var openedFromNotification by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                val alert by notificationCaseId.collectAsStateWithLifecycle()
                if (!sessionReady) {
                    SessionLoading()
                } else if (authenticated || alert != null || openedFromNotification) {
                    UthApp(app, permissionController, alert, consumeNotification = {
                        openedFromNotification = true
                        consumeNotificationCase(it)
                    }, onLogout = {
                        accountStore.clearSession()
                        openedFromNotification = false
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

@Composable
private fun SessionLoading() {
    Column(Modifier.fillMaxSize().background(Color(0xFFF7F7FC)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Image(painterResource(R.drawable.uth_brand_mark), contentDescription = null, modifier = Modifier.size(72.dp))
        Spacer(Modifier.height(12.dp))
        Text("AntiScam UTH", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10213E))
    }
}
