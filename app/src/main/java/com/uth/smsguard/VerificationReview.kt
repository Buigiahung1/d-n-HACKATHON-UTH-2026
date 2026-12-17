package com.uth.smsguard

import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun VerificationReview(session: MobileSession, kinds: List<String>) {
    val client = session.client ?: return
    val ticket by session.ticket
    if (ticket.isBlank() || session.role.value !in setOf("owner", "judge")) return
    val codes = reviewCodes(kinds)
    if (codes.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var available by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(emptyList<String>()) }
    val scope = rememberCoroutineScope()
    fun request(consent: Boolean) {
        if (loading) return
        loading = true
        notice = ""
        val credential = ticket
        scope.launch {
            try {
                val data = JSONObject()
                if (consent) data.put("consent", true).put("signals", JSONArray(codes))
                val response = withContext(Dispatchers.IO) { client.post("review", data.toString(), credential) }
                if (credential != session.ticket.value) return@launch
                when (response.status) {
                    200 -> {
                        val result = JSONObject(response.json)
                        if (consent) {
                            val ids = result.getJSONArray("priority")
                            require(ids.length() in 1..2)
                            selected = List(ids.length()) { ids.getString(it).also { id -> require(id in codes) } }.distinct()
                        } else {
                            available = result.optBoolean("enabled")
                            if (!available) notice = "Máy chủ chưa bật Gemini miễn phí. Kết quả trên máy vẫn dùng được."
                        }
                    }
                    403 -> notice = "Phiên không hợp lệ hoặc chưa có quyền. Hãy đăng nhập lại."
                    429 -> notice = "Dịch vụ đang bận. Hãy dùng hướng dẫn trên máy trước."
                    else -> notice = "Gemini chưa khả dụng. Kết quả trên máy không thay đổi."
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { notice = "Không nhận được gợi ý. Hãy dùng kết quả trên máy." }
            finally { loading = false }
        }
    }
    if (!expanded) {
        SecondaryAction("Xem tùy chọn Gemini") { expanded = true; request(false) }
        return
    }
    Panel {
        SectionTitle("Ưu tiên xác minh · Gemini")
        when {
            loading -> Text("Đang kiểm tra…")
            selected.isNotEmpty() -> {
                selected.forEachIndexed { i, id -> Text("${i+1}. ${reviewSteps.getValue(id)}") }
                Text("Gemini chọn thứ tự kiểm tra, không xác minh trang đích hoặc thay đổi mức cảnh báo.", color = UthMuted)
            }
            available -> {
                Text("Chỉ gửi các loại dấu hiệu sau tới Google, không gửi tin nhắn, người gửi hay địa chỉ web:")
                codes.forEach { Text("• " + reviewLabels.getValue(it)) }
                Text("Google có thể dùng dữ liệu của gói miễn phí để cải thiện dịch vụ. Chỉ dùng cho người đánh giá từ 18 tuổi.", color = UthMuted)
                PrimaryAction("Tôi đủ 18 tuổi và đồng ý gửi") { request(true) }
            }
        }
        if (notice.isNotEmpty()) Text(notice, color = UthMuted)
        if (!loading) TextButton(onClick = { expanded = false }) { Text("Đóng") }
    }
}

private val reviewLabels = mapOf(
    "otp" to "Yêu cầu mã xác thực", "money" to "Yêu cầu thanh toán",
    "link_shortener" to "Liên kết rút gọn", "link_ip" to "Địa chỉ IP",
    "link_userinfo" to "Dấu @ trong địa chỉ", "link_lookalike" to "Tên miền dễ nhầm",
    "link_sensitive" to "Đăng nhập hoặc tham số nhạy cảm", "link_file" to "Tệp cài đặt",
    "link_http" to "Kết nối không mã hóa"
)
