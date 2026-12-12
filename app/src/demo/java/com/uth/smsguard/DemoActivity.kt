package com.uth.smsguard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.uth.smsguard.analysis.AnalysisResult
import com.uth.smsguard.analysis.RuleBasedSmsAnalyzer
import com.uth.smsguard.analysis.SmsInput

private val demoColors = lightColorScheme(
    primary = Color(0xFF145B4E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDECE1),
    onPrimaryContainer = Color(0xFF14382F),
    secondaryContainer = Color(0xFFE8EFEC),
    onSecondaryContainer = Color(0xFF1E322B),
    surface = Color(0xFFFAFCFB),
    onSurface = Color(0xFF192C26),
    onSurfaceVariant = Color(0xFF465D54),
)

class DemoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = demoColors) { DemoInbox() }
        }
    }
}

internal data class CheckedSms(val text: String, val analysis: AnalysisResult)

internal class DemoMessagesModel : ViewModel() {
    private val analyzer = RuleBasedSmsAnalyzer()
    private val entries = mutableStateListOf<CheckedSms>()
    val checks: List<CheckedSms> get() = entries

    // Keep message content in memory for the current session, including screen rotation.
    var draft by mutableStateOf("")

    fun checkDraft() {
        val text = draft.trim()
        if (text.isEmpty()) return
        entries.add(CheckedSms(text, analyzer.analyze(SmsInput(text))))
        draft = ""
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DemoInbox(model: DemoMessagesModel = viewModel()) {
    var page by rememberSaveable { mutableStateOf(DemoPage.INBOX) }
    var syncStep by rememberSaveable { mutableStateOf(DemoSyncStep.OFF) }
    BackHandler(enabled = page != DemoPage.INBOX) { page = DemoPage.INBOX }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = { Text(page.title) },
                navigationIcon = {
                    if (page != DemoPage.INBOX) {
                        IconButton(onClick = { page = DemoPage.INBOX }) {
                            Icon(painterResource(R.drawable.ic_demo_back), contentDescription = "Về hộp thư")
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (page == DemoPage.CHECK) {
                DemoMessageInput(
                    draft = model.draft,
                    onDraftChange = { model.draft = it },
                    onCheck = model::checkDraft,
                )
            }
        },
        floatingActionButton = {
            if (page == DemoPage.INBOX) {
                ExtendedFloatingActionButton(
                    onClick = { page = DemoPage.CHECK },
                    icon = { Icon(painterResource(R.drawable.ic_demo_edit), contentDescription = null) },
                    text = { Text("Kiểm tra tin nhắn") },
                )
            }
        },
    ) { innerPadding ->
        val content = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding)
        when (page) {
            DemoPage.CHECK -> DemoConversation(checks = model.checks, modifier = content)
            DemoPage.SYNC -> DemoSyncInbox(content, syncStep) { syncStep = it }
            DemoPage.INBOX -> Column(content) {
                ListItem(
                    headlineContent = { Text("Hộp thư đồng bộ") },
                    supportingContent = { Text("Mô phỏng SMS cũ và tin mới từ VNeID, BHXHVN") },
                    leadingContent = { DemoInboxIcon() },
                    modifier = Modifier.clickable { page = DemoPage.SYNC },
                )
                ListItem(
                    headlineContent = { Text("SMS Guard") },
                    supportingContent = {
                        val last = model.checks.lastOrNull()
                        Text(last?.let { "Kết quả gần nhất: ${it.analysis.riskLevel.label}" }
                            ?: "Nhập hoặc dán tin nhắn để kiểm tra")
                    },
                    leadingContent = { DemoInboxIcon() },
                    modifier = Modifier.clickable { page = DemoPage.CHECK },
                )
            }
        }
    }
}

private enum class DemoPage(val title: String) {
    INBOX("Tin nhắn"),
    CHECK("Kiểm tra tin nhắn"),
    SYNC("Hộp thư đồng bộ"),
}

@Composable
private fun DemoInboxIcon() {
    Surface(
        modifier = Modifier.size(44.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_sms_alert), contentDescription = null)
        }
    }
}
