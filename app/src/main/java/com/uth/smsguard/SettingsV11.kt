package com.uth.smsguard

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import android.content.ContentResolver
import android.net.Uri
import java.io.InputStream
import java.io.IOException
import java.security.DigestOutputStream
import java.security.MessageDigest

internal fun verifiedSha256(expected: ByteArray, input: InputStream): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(8192)
    var count = 0L
    while (true) {
        val size = input.read(buffer)
        if (size < 0) break
        count += size
        if (size == 0 || count > 16L * 1024 * 1024) throw IOException("Invalid PDF stream")
        digest.update(buffer, 0, size)
    }
    val actual = digest.digest()
    if (count == 0L || !MessageDigest.isEqual(expected, actual)) throw IOException("PDF checksum mismatch")
    return actual.joinToString("") { "%02x".format(it) }
}

internal fun writeVerifiedPdf(resolver: ContentResolver, uri: Uri, rows: List<JSONObject>): String {
    require(rows.isNotEmpty())
    val digest = MessageDigest.getInstance("SHA-256")
    val output = resolver.openOutputStream(uri, "wt") ?: throw IOException("PDF destination unavailable")
    DigestOutputStream(output, digest).use { report(rows.take(100), it) }
    val expected = digest.digest()
    val input = resolver.openInputStream(uri) ?: throw IOException("PDF readback unavailable")
    val checked = input.use { verifiedSha256(expected, it) }
    return "Đã lưu và đọc lại PDF · SHA-256 khớp: $checked"
}

private fun moduleState(key: String) = when (key) {
    "ready" -> "Sẵn sàng"
    "verified" -> "Đã kiểm tệp"
    "warming" -> "Đang nạp"
    "disabled" -> "Không có trong bản này"
    "unavailable" -> "Chưa khả dụng"
    else -> "Chưa xác định"
}

@Composable
internal fun ServiceConnection(client: DemoTransport, usb: Boolean, details: Boolean, showBot: Boolean,
                               openZalo: (() -> Unit)? = null) {
    var attempt by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf<ConnectionText?>(null) }
    var modules by remember { mutableStateOf<JSONObject?>(null) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(client, attempt, lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            for (waitMs in listOf(0L, 2500L, 8000L)) {
                if (waitMs > 0) kotlinx.coroutines.delay(waitMs)
                loading = true
                try {
                    val data = withContext(Dispatchers.IO) {
                        val response = client.capabilities()
                        check(response.status == 200)
                        JSONObject(response.json)
                    }
                    status = connectionText(data.optString("profile"), data.optString("zalo"))
                    modules = data.optJSONObject("modules")
                    break
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) {
                    status = connectionText(null, null)
                    modules = null
                } finally { loading = false }
            }
        }
    }
    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Glyph(R.drawable.uth_shield)
            Column(Modifier.weight(1f)) {
                Text(if (usb) "Máy chủ AI · USB" else "Máy chủ AI · HTTPS", style = MaterialTheme.typography.titleSmall)
                Text(status?.server ?: "Đang kiểm tra…", style = MaterialTheme.typography.bodySmall, color = UthMuted)
            }
            if (!loading) TextButton(onClick = { attempt++ }) { Text(if (modules == null) "Thử lại" else "Làm mới") }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (!loading && modules == null) Text(if (usb)
            "Giữ dây USB, mở máy chủ AntiScam trên máy tính rồi thử lại. Kiểm tra nhanh vẫn dùng được."
            else "Kiểm tra mạng và thử lại. Kiểm tra nhanh vẫn dùng được.", color = UthMuted)
        if (showBot) {
            HorizontalDivider(color = UthLine)
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Glyph(R.drawable.uth_message)
                Column(Modifier.weight(1f)) {
                    Text("ZaloBot", style = MaterialTheme.typography.titleSmall)
                    Text(status?.bot ?: "Đang kiểm tra…", style = MaterialTheme.typography.bodySmall, color = UthMuted)
                }
                if (openZalo != null) TextButton(onClick = openZalo) { Text("Cách dùng") }
            }
        }
        if (details) modules?.let { states ->
            HorizontalDivider(color = UthLine)
            val labels = listOf("sms" to "SMS và hội thoại", "qr" to "Đọc QR", "ocr" to "Đọc chữ từ ảnh",
                "audio" to "Deepfake giọng nói", "asr" to "Chuyển giọng thành chữ", "video" to "Deepfake video",
                "yara" to "YARA", "clamav" to "ClamAV")
            for ((key, label) in labels) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(moduleState(states.optString(key)), style = MaterialTheme.typography.bodyMedium, color = UthMuted)
            }
            Text("Đã kiểm tệp nghĩa là có dữ liệu mô hình, chưa phải kết quả phân tích.",
                color = UthMuted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun SettingsV11(session: MobileSession, openAccount: () -> Unit, openPrivacy: () -> Unit,
                         openHealth: () -> Unit, openZalo: () -> Unit) {
    val signedIn = session.ticket.value.isNotEmpty()
    val role = session.role.value
    val account = listOfNotNull(roleLabels[role], loginName(role).takeIf { it.isNotBlank() }).joinToString(" · ")
    MenuRow("Tài khoản và phân quyền",
        if (signedIn) "Đã đăng nhập · $account" else "Chưa đăng nhập · Dùng tài khoản được cấp",
        R.drawable.uth_settings, openAccount)
    ZaloEntry(openZalo)
    if (session.client != null) {
        ServiceConnection(session.client, session.usb, details = false, showBot = true, openZalo = openZalo)
        MenuRow("Trạng thái AI", "Xem từng công cụ phân tích", R.drawable.uth_shield, openHealth)
    } else {
        Hint("Chưa cấu hình máy chủ. Bạn vẫn có thể kiểm tra trên điện thoại.")
    }
    MenuRow("Quyền riêng tư", "Dữ liệu trên thiết bị và nội dung chia sẻ", R.drawable.uth_shield, openPrivacy)
}

@Composable
internal fun AccountStatusV11(client: DemoTransport, session: String) {
    val scope = rememberCoroutineScope()
    var alias by remember(session) { mutableStateOf("") }
    var desired by remember(session) { mutableStateOf<Boolean?>(null) }
    var updating by remember(session) { mutableStateOf(false) }
    var feedback by remember(session) { mutableStateOf("") }
    var probing by remember(session) { mutableStateOf(false) }
    var botState by remember(session) { mutableStateOf("") }
    Panel {
        Text("Kết nối ZaloBot", style = MaterialTheme.typography.titleMedium)
        Text("Chỉ kiểm tra tài khoản bot và cấu hình nhận tin tại máy chủ. Không gửi tin nhắn.")
        OutlinedButton(enabled = !probing && session.isNotBlank(), onClick = {
            probing = true
            botState = ""
            scope.launch {
                try {
                    val reply = withContext(Dispatchers.IO) { client.post("botcheck", "{}", session) }
                    botState = when (reply.status) {
                        403 -> "Cần đăng nhập lại bằng tài khoản Quản trị."
                        429 -> "Hãy chờ một phút rồi thử lại."
                        200 -> when (JSONObject(reply.json).optString("diagnostic")) {
                            "unconfigured" -> "Chưa cấu hình bot trên máy chủ. Phân tích khác vẫn hoạt động."
                            "disabled" -> "Core dự phòng không kết nối bot."
                            "webhook" -> "Đã xác minh bot. Zalo có cấu hình webhook; chưa xác nhận nhận tin."
                            "no_webhook" -> "Đã xác minh bot. Chưa đặt webhook; kiểm tra trạng thái nhận tin."
                            else -> "Không xác minh được bot. Kiểm tra cấu hình máy chủ."
                        }
                        else -> "Máy chủ chưa hỗ trợ chẩn đoán hoặc đang bận."
                    }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    botState = "Kết nối bị gián đoạn. Chưa xác minh được bot."
                } finally { probing = false }
            }
        }) { Text(if (probing) "Đang xác minh…" else "Xác minh kết nối bot") }
        if (botState.isNotBlank()) Text(botState)
    }
    Panel {
        Text("Quyền truy cập cá nhân", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(alias, { alias = it.take(40); feedback = "" },
            label = { Text("Bí danh tài khoản") }, singleLine = true, enabled = !updating,
            modifier = Modifier.fillMaxWidth())
        val valid = MobilePolicy.validAlias(alias) && !updating && session.isNotBlank()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { desired = false }, enabled = valid, modifier = Modifier.weight(1f)) { Text("Tạm khóa") }
            OutlinedButton(onClick = { desired = true }, enabled = valid, modifier = Modifier.weight(1f)) { Text("Mở lại") }
        }
        if (updating) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (feedback.isNotBlank()) Text(feedback)
    }
    desired?.let { enable ->
        AlertDialog(onDismissRequest = { desired = null },
            title = { Text(if (enable) "Mở lại tài khoản?" else "Tạm khóa tài khoản?") },
            text = { Text(if (enable) "Cho phép $alias đăng nhập lại. Phiên cũ không được khôi phục."
                else "Thu hồi phiên của $alias và chặn lần đăng nhập tiếp theo. Không xóa hồ sơ.") },
            dismissButton = { TextButton({ desired = null }) { Text("Hủy") } },
            confirmButton = { TextButton({
                val body = JSONObject().put("username", alias).put("enabled", enable).toString()
                desired = null
                updating = true
                scope.launch {
                    try {
                        val code = withContext(Dispatchers.IO) { client.post("accounts/status", body, session).status }
                        feedback = when (code) {
                            204 -> if (enable) "Đã mở lại tài khoản." else "Đã tạm khóa và thu hồi phiên."
                            403 -> "Phiên không có quyền. Hãy đăng nhập lại."
                            404 -> "Không tìm thấy bí danh."
                            429 -> "Đã thao tác quá nhanh. Vui lòng thử lại sau."
                            else -> "Máy chủ chưa xác nhận thay đổi."
                        }
                        if (code == 204) alias = ""
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        feedback = "Mất kết nối. Chưa xác nhận thay đổi."
                    } finally { updating = false }
                }
            }) { Text("Xác nhận") } })
    }
}
