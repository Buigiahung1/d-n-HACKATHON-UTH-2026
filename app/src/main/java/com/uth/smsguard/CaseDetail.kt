package com.uth.smsguard

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import uth.antiscam.core.model.CaseFile

@Composable
internal fun CaseDetail(app: SmsGuardApplication, case: CaseFile, onDelete: () -> Unit) {
    var addingEvidence by remember(case.caseId) { mutableStateOf(false) }
    var sharePreview by remember(case.caseId, case.revision) { mutableStateOf(false) }
    val context = LocalContext.current
    val shareText = "AntiScam UTH · ${case.risk.displayName()}. " +
        "Hãy xác minh qua kênh chính thức trước khi mở liên kết, gửi mã OTP hoặc chuyển tiền."

    if (sharePreview) {
        AlertDialog(
            onDismissRequest = { sharePreview = false },
            title = { Text("Xem trước cảnh báo") },
            text = { Text(shareText) },
            confirmButton = {
                TextButton(onClick = {
                    sharePreview = false
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }, "Chia sẻ cảnh báo"))
                }) { Text("Chọn ứng dụng") }
            },
            dismissButton = { TextButton(onClick = { sharePreview = false }) { Text("Hủy") } },
        )
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(case.risk.displayName(), style = MaterialTheme.typography.headlineSmall)
            Text(case.summary)
            Text("Phiên bản ${case.revision} · ${case.evidence.size} dữ kiện",
                style = MaterialTheme.typography.bodySmall)
            case.evidence.flatMap { it.analysis.signals }.forEach { signal ->
                Text("${signal.excerptMasked} · ${signal.reason}")
            }
            if (case.verificationSteps.isNotEmpty()) {
                Text("Cách xác minh", style = MaterialTheme.typography.titleMedium)
                case.verificationSteps.forEach { Text(it) }
            }
        }
    }
    if (addingEvidence) {
        ManualCaseEvidence(app, caseFile = case, onCompleted = { addingEvidence = false })
        TextButton(onClick = { addingEvidence = false }) { Text("Hủy bổ sung") }
    } else {
        TextButton(onClick = { addingEvidence = true }) { Text("Bổ sung dữ kiện") }
    }
    TextButton(onClick = { sharePreview = true }) { Text("Xem trước chia sẻ") }
    TextButton(onClick = onDelete) { Text("Xóa hồ sơ") }
}
