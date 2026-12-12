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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.uth.smsguard.analysis.AnalysisResult
import com.uth.smsguard.analysis.RuleBasedSmsAnalyzer
import com.uth.smsguard.analysis.SmsInput

@Composable
internal fun ManualSmsCheck() {
    // Keep pasted content in memory rather than saving it in the Android instance-state bundle.
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<AnalysisResult?>(null) }
    val analyzer = remember { RuleBasedSmsAnalyzer() }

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
            onClick = { result = analyzer.analyze(SmsInput(text)) },
            enabled = text.isNotBlank(),
        ) { Text("Phân tích") }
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
