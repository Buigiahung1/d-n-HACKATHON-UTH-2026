package com.uth.smsguard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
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
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uth.antiscam.core.model.CaseFile
import uth.antiscam.core.model.Source
import uth.antiscam.core.model.SubmitError
import uth.antiscam.core.model.SubmitRequest
import uth.antiscam.core.model.SubmitResult

@Composable
internal fun ManualCaseEvidence(
    app: SmsGuardApplication,
    onCompleted: (SubmitResult.Completed) -> Unit,
    caseFile: CaseFile? = null,
) {
    var text by remember(caseFile?.caseId) { mutableStateOf("") }
    var error by remember(caseFile?.caseId) { mutableStateOf<String?>(null) }
    var running by remember(caseFile?.caseId) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            if (caseFile == null) "Kiểm tra nội dung đáng ngờ" else "Bổ sung dữ kiện",
            style = MaterialTheme.typography.titleLarge,
        )
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
            enabled = !running,
            label = { Text("Tin nhắn, số điện thoại hoặc liên kết") },
        )
        Button(
            onClick = {
                running = true
                error = null
                val request = SubmitRequest(Source.MANUAL, text, caseFile?.caseId, caseFile?.revision)
                scope.launch {
                    try {
                        when (val result = withContext(Dispatchers.IO) {
                            app.kimServices.coordinator.submit(request)
                        }) {
                            is SubmitResult.Rejected -> error = when (result.error) {
                                SubmitError.CASE_NOT_FOUND -> "Hồ sơ không còn tồn tại."
                                SubmitError.REVISION_CONFLICT -> "Hồ sơ đã thay đổi. Hãy thử lại."
                                else -> "Không thể kiểm tra nội dung. Hãy thử lại."
                            }
                            is SubmitResult.Completed -> {
                                text = ""
                                onCompleted(result)
                            }
                            is SubmitResult.Queued -> error = "Đã đưa vào hàng chờ."
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        error = "Không thể lưu hoặc phân tích dữ kiện."
                    } finally {
                        running = false
                    }
                }
            },
            enabled = text.isNotBlank() && !running,
        ) { Text(if (running) "Đang kiểm tra" else if (caseFile == null) "Phân tích" else "Lưu dữ kiện") }
        error?.let { Text(it) }
    }
}
