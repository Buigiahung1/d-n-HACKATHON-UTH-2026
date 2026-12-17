package com.uth.smsguard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.uth.smsguard.kim.InboxEntry
import com.uth.smsguard.kim.JobState
import com.uth.smsguard.kim.JobStatus
import uth.antiscam.core.model.Risk

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AlertsTabV11(
    inbox: List<InboxEntry>,
    jobs: List<JobStatus>,
    onOpenCase: (String) -> Unit,
    onRetry: (String) -> Unit,
    onNews: () -> Unit,
    onHistory: () -> Unit,
    onNotifications: () -> Unit,
    onFamily: (() -> Unit)? = null,
    onZalo: (() -> Unit)? = null,
) {
    var filter by rememberSaveable { mutableStateOf(AlertFilterV11.ALL) }
    var limit by rememberSaveable { mutableStateOf(5) }
    val board = alertBoardV11(inbox, filter)
    PageTitle("Cảnh báo", "Xem tin cần kiểm tra và cách xác minh.")
    if (onZalo != null) ZaloEntry(onZalo)
    DeliveryStatus()
    SmsJobSummary(jobs)
    SectionTitle("Hồ sơ trên điện thoại")
    if (inbox.isEmpty()) {
        Hint("Chưa có cảnh báo được lưu. Bạn vẫn có thể xem hướng dẫn phòng tránh bên dưới.")
    } else {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((choice, label) in listOf(
                AlertFilterV11.ALL to "Tất cả · ${inbox.size}",
                AlertFilterV11.UNREAD to "Chưa xem · ${board.unread}",
                AlertFilterV11.HIGH to "Nguy cơ cao · ${board.high}",
            )) {
                FilterChip(selected = filter == choice, onClick = { filter = choice; limit = 5 },
                    label = { Text(label) })
            }
        }
        if (board.rows.isEmpty()) {
            Hint("Không có cảnh báo khớp bộ lọc này.")
        }
        board.rows.take(limit).forEach { item ->
            val advice = when (item.risk) {
                Risk.HIGH -> "Tạm dừng yêu cầu và kiểm tra lại"
                Risk.CAUTION -> "Xem các dấu hiệu cần xác minh"
                Risk.INSUFFICIENT -> "Chưa đủ dữ kiện để nhận định"
                Risk.NO_SIGNAL -> "Chưa thấy dấu hiệu nổi bật"
            }
            CaseTile(item.risk, advice, item.time, !item.seen) { onOpenCase(item.caseId) }
        }
        if (board.rows.size > limit) {
            SecondaryAction("Xem thêm · còn ${board.rows.size - limit}") { limit += 5 }
        }
    }
    jobs.filter { it.state != JobState.DONE }.forEach { job ->
        Panel {
            Text("Xử lý SMS · " + when (job.state) {
                JobState.FAILED -> "Cần thử lại"
                JobState.RUNNING -> "Đang phân tích"
                JobState.RETRY -> "Đang chờ thử lại"
                else -> "Đang chờ"
            })
            if (job.state == JobState.FAILED) {
                TextButton(onClick = { onRetry(job.eventKey) }) { Text("Thử lại") }
            }
        }
    }
    PublicNews(compact = true, onMore = onNews)
    SectionTitle("Hướng dẫn phòng tránh")
    Text("Hướng dẫn ngoại tuyến do nhóm biên soạn, không phải tin cập nhật trực tiếp.",
        color = UthMuted, style = MaterialTheme.typography.bodySmall)
    Panel {
        SectionTitle("Người thân đổi số, nhờ chuyển tiền")
        Text("Dừng chuyển tiền. Gọi lại số đã lưu từ trước và hỏi rõ người nhận. Không gọi số mới trong tin nhắn.", color = UthMuted)
        if (onFamily != null) SecondaryAction("Xem trước lời nhắc người thân", onFamily)
    }
    Panel {
        SectionTitle("Tin nhắn xin mã xác thực")
        Text("Không gửi OTP hoặc mở liên kết lạ. Tự mở ứng dụng ngân hàng hoặc gọi số in trên thẻ để xác minh.", color = UthMuted)
    }
    MenuRow("Lịch sử kiểm tra", "Xem hồ sơ trên thiết bị và quản lý dữ liệu đã lưu", R.drawable.uth_clock, onHistory)
    MenuRow("Thông báo SMS", "Khi tắt thông báo, cảnh báo đã lưu vẫn hiện ở đây.", R.drawable.uth_bell, onNotifications)
}
