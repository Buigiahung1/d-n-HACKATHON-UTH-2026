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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uth.antiscam.core.model.CaseFile
import uth.antiscam.core.model.Source
import uth.antiscam.core.model.SubmitRequest
import uth.antiscam.core.model.SubmitResult

@Composable
internal fun ManualSmsCheck(app: SmsGuardApplication) {
    var text by remember { mutableStateOf("") }
    var caseFile by remember { mutableStateOf<CaseFile?>(null) }
    var appendTo by remember { mutableStateOf<CaseFile?>(null) }
    var preview by remember { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var error by remember { mutableStateOf<String?>(null) }
    var running by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(if (appendTo == null) "Dán tin nhắn để kiểm tra" else "Bổ sung dữ kiện", style = MaterialTheme.typography.titleLarge)
        appendTo?.let {
            Text("Hồ sơ ${it.caseId} · Phiên bản ${it.revision}")
            androidx.compose.material3.TextButton(onClick = { appendTo = null }, enabled = !running) { Text("Hủy bổ sung") }
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 5,
            label = { Text("Nội dung SMS") },
        )
        Button(
            onClick = {
                running = true
                error = null
                scope.launch {
                    try {
                        val result = withContext(Dispatchers.IO) {
                            val submitted = app.kimServices.coordinator.submit(SubmitRequest(Source.MANUAL, text, appendTo?.caseId, appendTo?.revision))
                            submitted to if (submitted is SubmitResult.Completed) {
                                app.kimServices.repository.getCase(submitted.caseId)
                            } else null
                        }
                        if (result.second != null) {
                            caseFile = result.second
                            appendTo = null
                        }
                        error = when (val submitted = result.first) {
                            is SubmitResult.Rejected -> "Không thể kiểm tra: ${submitted.error}"
                            is SubmitResult.Completed -> null
                            is SubmitResult.Queued -> "Đã đưa vào hàng chờ"
                        }
                    } catch (_: Exception) {
                        error = "Không thể lưu hoặc phân tích dữ kiện."
                    } finally {
                        running = false
                    }
                }
            },
            enabled = text.isNotBlank() && !running,
        ) { Text(if (running) "Đang kiểm tra" else "Phân tích") }
        error?.let { Text(it) }
        caseFile?.let { result ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(result.risk.displayName(), style = MaterialTheme.typography.titleLarge)
                    Text(result.summary)
                    result.evidence.flatMap { it.analysis.signals }.forEach { signal ->
                        Text("• ${signal.excerptMasked}: ${signal.reason}")
                    }
                    result.verificationSteps.forEach { Text(it) }
                    androidx.compose.material3.TextButton(onClick = { appendTo = result; text = "" }, enabled = !running) { Text("Bổ sung vào hồ sơ") }
                    androidx.compose.material3.TextButton(onClick = { preview = result.risk.displayName() + "\n" + result.summary }) { Text("Xem trước cảnh báo") }
                }
            }
        }
    }
    preview?.let { message ->
        androidx.compose.material3.AlertDialog(onDismissRequest = { preview = null },
            title = { Text("Xem trước cảnh báo") }, text = { Text(message) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_TEXT, message)
                    }
                    context.startActivity(android.content.Intent.createChooser(share, "Chọn ứng dụng"))
                    preview = null
                }) { Text("Chọn ứng dụng") }
            }, dismissButton = {
                androidx.compose.material3.TextButton(onClick = { preview = null }) { Text("Quay lại") }
            })
    }
}
