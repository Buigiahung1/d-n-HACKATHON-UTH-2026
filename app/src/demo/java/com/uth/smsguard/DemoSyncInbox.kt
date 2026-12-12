package com.uth.smsguard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.uth.smsguard.platform.inbox.OfficialSources

private data class SampleSms(val sender: String, val body: String, val arrival: String)

internal enum class DemoSyncStep { OFF, HISTORY, INCOMING }

private val history = listOf(
    SampleSms("BHXHVN", "Thông báo tiếp nhận hồ sơ bảo hiểm mẫu.", "SMS cũ"),
    SampleSms("QUANGCAO", "Tin quảng cáo mẫu.", "SMS cũ"),
)

private val incoming = listOf(
    SampleSms("VNeID", "Thông báo cập nhật trạng thái hồ sơ mẫu.", "SMS mới"),
    SampleSms("QUANGCAO", "Tin quảng cáo mẫu mới.", "SMS mới"),
)

@Composable
internal fun DemoSyncInbox(modifier: Modifier, step: DemoSyncStep, onStep: (DemoSyncStep) -> Unit) {
    val samples = when (step) {
        DemoSyncStep.OFF -> emptyList()
        DemoSyncStep.HISTORY -> history
        DemoSyncStep.INCOMING -> incoming + history
    }
    val filtered = samples.filter { OfficialSources.forSms(it.sender, it.body) != null }

    LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("Mô phỏng bằng tin mẫu", style = MaterialTheme.typography.titleMedium)
            Text("Bản Demo dùng dữ liệu mẫu có sẵn trong ứng dụng.")
        }
        item {
            when (step) {
                DemoSyncStep.OFF -> Button(onClick = { onStep(DemoSyncStep.HISTORY) }) { Text("Bật đồng bộ mẫu") }
                DemoSyncStep.HISTORY -> Button(onClick = { onStep(DemoSyncStep.INCOMING) }) { Text("Giả lập tin mới") }
                DemoSyncStep.INCOMING -> TextButton(onClick = { onStep(DemoSyncStep.OFF) }) { Text("Đặt lại mô phỏng") }
            }
        }
        item {
            Text(
                if (step != DemoSyncStep.OFF) "Đã đồng bộ ${filtered.size} tin mẫu, loại ${samples.size - filtered.size} tin ngoài bộ lọc."
                else "Chưa đồng bộ tin mẫu.",
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        items(filtered) { sms ->
            ListItem(
                headlineContent = { Text(sms.sender) },
                overlineContent = { Text(sms.arrival) },
                supportingContent = { Text(sms.body) },
            )
        }
    }
}
