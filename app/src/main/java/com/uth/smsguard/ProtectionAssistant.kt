package com.uth.smsguard

import android.os.SystemClock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxWidth
import com.uth.smsguard.kim.KimServices
import com.uth.smsguard.kim.LinkInspector
import com.uth.smsguard.kim.ModelTextPreprocessor
import com.uth.smsguard.platform.inbox.ConversationSignals
import com.uth.smsguard.platform.inbox.ZaloNotice
import com.uth.smsguard.platform.inbox.ZaloNoticePolicy
import kotlinx.coroutines.*
import uth.antiscam.core.model.Risk
import uth.antiscam.core.model.Source

@Composable
internal fun ProtectionAssistant(services: KimServices) {
    val turns = remember { ConversationSignals() }
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf("") }
    var replies by remember { mutableStateOf(listOf<String>()) }
    var busy by remember { mutableStateOf(false) }
    var count by remember { mutableIntStateOf(0) }
    PageTitle("Trợ lý trên máy", "Dán từng tin của cùng một cuộc trò chuyện. Không nhập mã thật. Khi đổi người nhắn, hãy bắt đầu lại.")
    Panel {
        OutlinedTextField(value = draft, onValueChange = { draft = it.take(4096) },
            modifier = Modifier.fillMaxWidth(), enabled = !busy, minLines = 2, maxLines = 5,
            label = { Text(if (count == 0) "Tin bạn nhận được" else "Tin tiếp theo") })
        Button(enabled = !busy && draft.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
            val input = draft
            draft = ""
            busy = true
            scope.launch {
                try {
                    val response = withContext(Dispatchers.Default) {
                        val result = services.analyzer.analyze("assistant", ModelTextPreprocessor().mask(input), Source.MANUAL)
                        val direct = ZaloNoticePolicy.classify(input, LinkInspector.rawRisk(input))
                        val combined = turns.accept("current", input, SystemClock.elapsedRealtime())
                        when {
                            direct.urgent -> "Dừng lại · " + direct.advice
                            combined -> "Nhiều tin có dấu hiệu thúc ép và đổi cách nhận tiền. " + ZaloNotice.PAYMENT.advice
                            direct == ZaloNotice.SPAM -> direct.advice
                            result.risk == Risk.CAUTION || result.risk == Risk.HIGH ->
                                result.summary + " " + result.verificationSteps.first()
                            result.risk == Risk.INSUFFICIENT -> "Chưa đủ thông tin. Họ có yêu cầu chuyển tiền, mở link hoặc cung cấp mã không?"
                            else -> "Chưa thấy dấu hiệu rõ. Đây không phải xác nhận an toàn. Hãy gửi tiếp nếu có yêu cầu mới."
                        }
                    }
                    count++
                    replies = (listOf("Lượt $count · $response") + replies).take(4)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    replies = listOf("Chưa phân tích được tin này. Hãy thử lại với đoạn ngắn hơn.") + replies.take(3)
                } finally { busy = false }
            }
        }) { Text(if (busy) "Đang phân tích…" else "Hỏi trợ lý") }
        if (!busy && (replies.isNotEmpty() || draft.isNotEmpty())) TextButton(onClick = {
            turns.clear(); replies = emptyList(); draft = ""; count = 0
        }) { Text("Bắt đầu cuộc trò chuyện mới") }
    }
    replies.forEach { Hint(it) }
    Text("Mô hình SMS và quy tắc trên điện thoại, không phải chatbot đa năng. Chỉ ghép dấu hiệu chuyển tiền trong 2 phút. Không lưu nội dung vào lịch sử.", color = UthMuted)
}
