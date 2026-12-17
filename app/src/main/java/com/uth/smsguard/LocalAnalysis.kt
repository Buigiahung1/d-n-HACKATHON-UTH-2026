package com.uth.smsguard

import android.content.ContentResolver
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.SocketTimeoutException

private fun request(route: String, body: JSONObject, session: String? = null): Pair<Int, JSONObject?> {
    val response = DemoTransport(8091).post(route, body.toString(), session)
    return response.status to if (response.status == 200) JSONObject(response.json) else null
}

internal class SharedMedia(val uri: Uri, val mime: String)

@Composable
internal fun MediaConfirmation(item: SharedMedia, dismiss: () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) dismiss() },
        title = { Text("Tệp được chia sẻ") },
        text = {
            androidx.compose.foundation.layout.Column {
                Text("Định dạng khai báo: ${item.mime} · Tối đa 4,4 MB")
                if (result.isNotEmpty()) Text(result)
                else if (busy) Text("Đang kiểm tra…")
                else {
                    Text("Chưa gửi tệp. Chỉ xác nhận nếu bạn được phép chia sẻ với máy demo USB. Không gửi thông tin cá nhân hoặc OTP.")
                    OutlinedTextField(password, { password = it }, singleLine = true,
                        label = { Text("Mật khẩu giám khảo") }, visualTransformation = PasswordVisualTransformation())
                }
            }
        },
        dismissButton = {
            TextButton(onClick = dismiss, enabled = !busy) { Text(if (result.isEmpty()) "Hủy" else "Đóng") }
        },
        confirmButton = {
            if (result.isEmpty()) TextButton(enabled = !busy && password.isNotBlank(), onClick = {
                val credential = password
                password = ""
                busy = true
                scope.launch {
                    try {
                        result = withContext(Dispatchers.IO) { remoteCheck(resolver, item.uri, "", credential, item.mime) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        result = "Tệp không hợp lệ, quá lớn hoặc máy demo không phản hồi. Chưa xác minh được."
                    } finally { busy = false }
                }
            }) { Text("Đồng ý gửi qua USB") }
        }
    )
}

private fun remoteCheck(resolver: ContentResolver, uri: Uri?, text: String, password: String, declared: String? = null): String {
    val body = JSONObject()
    val source = if (uri == null) {
        require(text.isNotBlank() && text.length <= 16000)
        body.put("body", text)
        "sms"
    } else {
        require(uri.scheme == ContentResolver.SCHEME_CONTENT)
        val mime = resolver.getType(uri)
        val type = when (mime) {
            "image/png", "image/jpeg" -> "image"
            "audio/wav", "audio/x-wav", "audio/flac", "audio/x-flac" -> "audio"
            else -> return "Chỉ nhận PNG, JPEG, WAV hoặc FLAC."
        }
        val out = ByteArrayOutputStream()
        requireNotNull(resolver.openInputStream(uri)).use { stream ->
            val buffer = ByteArray(16384)
            while (true) {
                val size = stream.read(buffer)
                if (size < 0) break
                require(size > 0 && out.size() + size <= ShareMedia.MAX_BYTES)
                out.write(buffer, 0, size)
            }
        }
        val bytes = out.toByteArray()
        require(ShareMedia.matches(declared ?: mime, mime, bytes))
        body.put("base64", Base64.encodeToString(bytes, Base64.NO_WRAP))
        type
    }
    val (status, login) = request("login", JSONObject().put("account", "judge").put("password", password))
    if (status == 429) return "Đăng nhập quá nhiều lần. Thử lại sau."
    val session = login?.getString("session") ?: return "Không thể đăng nhập giám khảo."
    try {
        val (code, response) = request(source, body, session)
        return when (code) {
            200 -> {
                val data = requireNotNull(response)
                listOf(data.getString("risk"), data.getString("action"), data.optString("voiceAssessment"),
                    data.optString("contentRisk"), data.optJSONArray("evidence")?.join(", ").orEmpty())
                    .filter { it.isNotBlank() }.joinToString(" · ")
            }
            403 -> "Không có quyền phân tích."
            429 -> "Đã đạt giới hạn. Thử lại sau."
            else -> "Không đủ dữ liệu hoặc dịch vụ chưa sẵn sàng."
        }
    } finally {
        runCatching { request("logout", JSONObject(), session) }
    }
}

@Composable
internal fun LocalAnalysis(text: String) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun check(uri: Uri?) {
        if (busy || password.isBlank()) return
        busy = true
        val credential = password
        password = ""
        result = ""
        scope.launch {
            try {
                result = withContext(Dispatchers.IO) { remoteCheck(resolver, uri, text, credential) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: SocketTimeoutException) {
                result = "Hết thời gian chờ. Chưa xác minh được."
            } catch (_: Exception) {
                result = "Không thể đọc dữ liệu hoặc kết nối máy demo. Chưa xác minh được."
            } finally { busy = false }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && open) check(uri)
    }
    TextButton(enabled = !busy, onClick = { open = !open; password = ""; result = "" }) {
        Text("Phân tích trên máy demo qua USB")
    }
    if (open) {
        Text("Chỉ gửi nội dung được phép sang máy đã kết nối. Không gửi OTP. Nhật ký giữ mã dấu hiệu 24 giờ.")
        OutlinedTextField(password, { password = it }, singleLine = true, enabled = !busy,
            label = { Text("Mật khẩu giám khảo") }, visualTransformation = PasswordVisualTransformation())
        TextButton(enabled = !busy && password.isNotBlank() && text.isNotBlank(), onClick = { check(null) }) {
            Text("Gửi văn bản đang nhập")
        }
        TextButton(enabled = !busy && password.isNotBlank(), onClick = {
            picker.launch(arrayOf("image/png", "image/jpeg", "audio/wav", "audio/x-wav", "audio/flac"))
        }) { Text("Chọn và gửi ảnh QR, ảnh SMS hoặc audio") }
        if (busy) Text("Đang kiểm tra…")
        if (result.isNotBlank()) Text(result)
    }
}
