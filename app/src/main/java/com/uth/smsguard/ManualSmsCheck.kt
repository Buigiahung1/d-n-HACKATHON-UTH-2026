package com.uth.smsguard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.uth.smsguard.analysis.AnalysisResult
import com.uth.smsguard.analysis.ModelSmsAnalyzer
import com.uth.smsguard.analysis.SmsInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ManualSmsCheck() {
    // Keep pasted content in memory rather than saving it in the Android instance-state bundle.
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<AnalysisResult?>(null) }
    var busy by remember { mutableStateOf(false) }
    val context = LocalContext.current.applicationContext
    val analyzer = remember(context) { ModelSmsAnalyzer(context) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Dán tin nhắn để kiểm tra", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 5,
            label = { Text("Nội dung SMS") },
        )
        Button(
            onClick = {
                val input = SmsInput(text)
                busy = true
                scope.launch {
                    try {
                        result = withContext(Dispatchers.Default) { analyzer.analyze(input) }
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = text.isNotBlank() && !busy,
        ) { Text(if (busy) "Đang phân tích" else "Phân tích") }
        result?.let { AnalysisCard(it) }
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
