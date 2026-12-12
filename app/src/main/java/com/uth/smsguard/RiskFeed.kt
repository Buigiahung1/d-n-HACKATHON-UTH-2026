package com.uth.smsguard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.uth.smsguard.kim.InboxEntry
import com.uth.smsguard.kim.JobState
import com.uth.smsguard.kim.JobStatus
import uth.antiscam.core.model.Risk

@Composable
internal fun RiskFeed(tab: GuardTab, feedViewModel: RiskFeedViewModel = viewModel(), onOpenCase: (String) -> Unit) {
    val inbox by feedViewModel.inbox.collectAsStateWithLifecycle()
    val history by feedViewModel.history.collectAsStateWithLifecycle()
    val jobs by feedViewModel.jobs.collectAsStateWithLifecycle()
    val error by feedViewModel.error.collectAsStateWithLifecycle()
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var highOnly by rememberSaveable { mutableStateOf(false) }

    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text("Xóa toàn bộ dữ liệu kiểm tra?") },
            text = { Text("Thao tác này xóa hồ sơ, cảnh báo và tác vụ đang chờ.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteAll = false
                    feedViewModel.deleteAll()
                }) { Text("Xóa toàn bộ") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteAll = false }) { Text("Hủy") }
            },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        error?.let { Text(it) }
        val isInbox = tab == GuardTab.INBOX
        Text(if (isInbox) "Hộp thư cảnh báo" else "Lịch sử hồ sơ", style = MaterialTheme.typography.titleLarge)
        FilterChip(selected = highOnly, onClick = { highOnly = !highOnly }, label = { Text("Chỉ nguy cơ cao") })
        if (isInbox) {
            val entries = inbox.filter { !highOnly || it.risk == Risk.HIGH }
            if (entries.isEmpty()) Text("Chưa có cảnh báo phù hợp.")
            entries.forEach { entry -> InboxCard(entry) { onOpenCase(entry.caseId) } }
        } else {
            val entries = history.filter { !highOnly || it.risk == Risk.HIGH }
            if (entries.isEmpty()) Text("Chưa có hồ sơ phù hợp.")
            entries.forEach { item ->
                Card(onClick = { onOpenCase(item.caseId) }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(item.risk.displayName(), style = MaterialTheme.typography.titleMedium)
                        Text(item.summary)
                        Text("Phiên bản ${item.revision}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        val activeJobs = jobs.filter { it.state != JobState.DONE }
        if (isInbox && activeJobs.isNotEmpty()) {
            Text("Trạng thái xử lý SMS", style = MaterialTheme.typography.titleLarge)
            activeJobs.forEach { job ->
                JobCard(job, onRetry = {
                    feedViewModel.retryFailedJob(job.eventKey)
                })
            }
        }
        if (!isInbox && (history.isNotEmpty() || jobs.isNotEmpty())) {
            TextButton(onClick = { confirmDeleteAll = true }) { Text("Xóa toàn bộ dữ liệu kiểm tra") }
        }
    }
}

@Composable
private fun InboxCard(entry: InboxEntry, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(entry.risk.displayName(), style = MaterialTheme.typography.titleMedium)
            Text(entry.summary)
            Text(if (entry.seen) "Đã xem" else "Chưa xem")
            Button(onClick = onClick) { Text("Xem hồ sơ") }
        }
    }
}

@Composable
private fun JobCard(job: JobStatus, onRetry: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(when (job.state) {
                JobState.QUEUED -> "Đang chờ phân tích"
                JobState.RUNNING -> "Đang phân tích"
                JobState.RETRY -> "Sẽ thử lại"
                JobState.FAILED -> "Không thể xử lý sau ${job.attempts} lượt"
                JobState.DONE -> "Đã xử lý"
            })
            if (job.state == JobState.FAILED) {
                TextButton(onClick = onRetry) { Text("Thử lại") }
            }
        }
    }
}

internal fun Risk.displayName(): String = when (this) {
    Risk.HIGH -> "Nguy cơ cao"
    Risk.CAUTION -> "Cần xem"
    Risk.NO_SIGNAL -> "Chưa phát hiện dấu hiệu lừa đảo"
    Risk.INSUFFICIENT -> "Chưa đủ căn cứ"
}
