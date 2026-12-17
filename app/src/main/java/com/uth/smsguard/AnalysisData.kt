package com.uth.smsguard

import android.content.ContentResolver
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import java.security.MessageDigest

internal class SharedMedia(val uri: Uri, val mime: String)
internal data class Submission(val uri: Uri, val channel: String, val declared: String? = null)

internal fun sendMedia(resolver: ContentResolver, api: DemoTransport, session: String,
                       file: Submission, conversation: String): DemoTransport.Response {
    val uri = file.uri
    require(uri.scheme == "content")
    val mime = resolver.getType(uri).orEmpty()
    val route = file.channel
    val limit = when (route) {
        "file" -> 12 * 1024 * 1024
        "video" -> 24 * 1024 * 1024
        else -> ShareMedia.MAX_BYTES
    }
    val fields = JSONObject()
    if (route == "file") {
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }.orEmpty()
        val ext = name.substringAfterLast('.', "").lowercase()
        fields.put("filename", if (file.declared != null) ".apk" else if (ext.matches(Regex("[a-z0-9]{1,12}"))) ".$ext" else "")
    } else if (route == "video") fields.put("filename", ".mp4")
    else fields.put("conversationId", conversation)

    // Count with a hard limit instead of trusting provider metadata. Never stage private content.
    var count = 0
    val header = ByteArray(12)
    resolver.openInputStream(uri)!!.use { input ->
        val buf = ByteArray(16384)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            require(n > 0 && count+n <= limit)
            if (count < 12) buf.copyInto(header,count,0,minOf(n,12-count))
            count += n
        }
    }
    require(count > 0)
    when (route) {
        "image","audio" -> require(mime.startsWith("$route/") && ShareMedia.matches(file.declared ?: mime,mime,header))
        "video" -> require(mime=="video/mp4" && String(header,4,4,Charsets.US_ASCII)=="ftyp")
        "file" -> if (file.declared != null) require(mime == file.declared)
        else -> error("Unknown channel")
    }
    return resolver.openInputStream(uri)!!.use { api.upload(route,fields.toString(),session,it,count) }
}

internal fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

internal fun riskLabel(code: String) = when(code) {
    "HIGH_RISK" -> "Nguy cơ cao"
    "REVIEW" -> "Cần kiểm tra lại"
    "LOW_RISK" -> "Chưa thấy dấu hiệu rõ"
    "SPOOF_SIGNAL" -> "Có dấu hiệu tổng hợp"
    "NO_SPOOF_SIGNAL" -> "Chưa thấy dấu hiệu tổng hợp"
    else -> "Chưa đủ dữ liệu"
}

private val signs = mapOf(
    "OTP_REQUEST" to "Yêu cầu mã OTP", "LINK_UNVERIFIED" to "Liên kết chưa xác minh",
    "SPAM_SIGNAL" to "Có dấu hiệu tin rác", "WARNING" to "Nội dung nhắc bảo mật",
    "MODEL_ERROR" to "Chưa chạy được mô hình", "RECEIPT" to "Thông báo giao dịch",
    "CALLBACK_MISMATCH" to "Bạn báo không khớp khi gọi lại", "CALLBACK_MATCH" to "Bạn báo cuộc gọi khớp",
    "CALLBACK_UNREACHABLE" to "Bạn chưa liên lạc được", "AUTHORITY_CLAIM" to "Tự nhận là đại diện cơ quan",
    "COERCION" to "Đe dọa", "REMOTE_ACCESS" to "Đề nghị cấp quyền điều khiển",
    "PRIZE_CLAIM" to "Thông báo trúng thưởng", "ADVANCE_FEE" to "Yêu cầu nộp phí trước",
    "VIDEO_SIGNAL" to "Dấu hiệu thay mặt", "VIDEO_DISAGREEMENT" to "Khung hình không đồng nhất",
    "CLIPPED_AUDIO" to "Âm thanh bị vỡ", "LOW_DYNAMIC_RANGE" to "Âm lượng ít thay đổi",
    "LFCC_UNAVAILABLE" to "Mô hình giọng chưa sẵn sàng", "AUX_UNAVAILABLE" to "Thiếu mô hình đối chiếu",
    "SPOOF_SIGNAL" to "Nghi giọng tổng hợp", "SENSITIVE_PERMISSIONS" to "Quyền nhạy cảm",
    "APK_UNVERIFIED" to "Chưa đọc được thông tin APK", "TYPE_MISMATCH" to "Đuôi tệp không khớp nội dung", "TRANSFER" to "Chuyển tiền", "URGENCY" to "Thúc giục",
    "NEW_PAYEE" to "Đổi người nhận tiền", "CONTACT_CHANGE" to "Đổi liên lạc",
    "AVOID_VERIFY" to "Né xác minh", "SECRECY" to "Yêu cầu giữ bí mật",
    "AUDIO_TEMPORAL_CONFLICT" to "Các đoạn cho dấu hiệu trái ngược",
    "AUDIO_PARTIAL_SIGNAL" to "Có đoạn nghi tổng hợp", "NO_TRANSCRIPT" to "Chưa đọc được lời nói",
    "MODEL_DISAGREEMENT" to "Mô hình không đồng thuận", "SHORT_AUDIO" to "Âm thanh quá ngắn",
    "QUIET_AUDIO" to "Âm thanh quá nhỏ", "VIDEO_QUALITY" to "Thiếu khung hình rõ",
    "VIDEO_UNAVAILABLE" to "Thiếu mô hình video", "SCAN_INCOMPLETE" to "Chưa quét đủ",
    "QR_CONTENT" to "Đã đọc QR", "OCR_TEXT" to "Đã đọc chữ trên ảnh"
)
internal fun sign(code: String) = signs[code] ?: code.replace('_',' ')

internal fun explain(data: JSONObject) = buildString {
    appendLine(riskLabel(data.optString("risk")))
    appendLine(data.optString("action"))
    data.optJSONArray("evidence")?.let { a ->
        if (a.length()>0) appendLine((0 until a.length()).joinToString(" · ") { sign(a.getString(it)) })
    }
    data.optJSONObject("audio")?.let { audio ->
        appendLine("Lời nói · "+riskLabel(data.optString("contentRisk")))
        appendLine("Giọng · "+riskLabel(data.optString("voiceAssessment")))
        audio.optJSONArray("windows")?.objects()?.forEach {
            appendLine("${it.getInt("startMs")/1000.0}–${it.getInt("endMs")/1000.0} s · "+riskLabel(it.optString("assessment")))
        }
        appendLine("Đoạn cuối có thể chồng lấn. Chưa xác minh danh tính.")
    }
    data.optJSONObject("video")?.let { v ->
        appendLine(v.optString("assessment"))
        appendLine(when (v.optString("liveness")) {
            "STATIC" -> "Ảnh khuôn mặt lặp lại. Hãy gọi lại qua số đã lưu và yêu cầu một hành động bất ngờ."
            "INSUFFICIENT" -> "Không đủ ảnh mặt để kiểm tra chuyển động."
            else -> "Video có sẵn không xác nhận được người thật đang trực tiếp trò chuyện."
        })
        appendLine("Đã phân tích ${v.optInt("framesAnalyzed")}/${v.optInt("framesSampled")} khung hình mẫu.")
        val skip=v.optJSONObject("rejected")
        for ((key,label) in mapOf("NO_FACE" to "Không thấy mặt","MULTIPLE" to "Nhiều mặt","BLUR" to "Mờ","LIGHT" to "Ánh sáng kém")) {
            val count=skip?.optInt(key) ?: 0
            if (count>0) appendLine("$label · $count")
        }
    }
    data.optJSONObject("file")?.let { f ->
        appendLine(f.optString("kind")+" · "+f.optLong("sizeBytes")+" byte")
        f.optJSONObject("engines")?.let { engines ->
            for (key in engines.keys()) appendLine(key+" · "+when (engines.optString(key)) {
                "match" -> "Khớp dấu hiệu"
                "no_match" -> "Không khớp dấu hiệu đã biết"
                else -> "Chưa quét đầy đủ"
            })
        }
        f.optJSONArray("permissions")?.let { if(it.length()>0) appendLine("Quyền · "+it.join(", ")) }
        appendLine("SHA-256 · "+f.optString("sha256"))
    }
}.trim()

internal fun integrity(data: JSONObject): String {
    val raw=android.util.Base64.decode(data.getString("base64"),android.util.Base64.DEFAULT)
    val hash=MessageDigest.getInstance("SHA-256").digest(raw).joinToString("") { "%02x".format(it) }
    check(hash==data.getString("sha256"))
    return "Đã đối chiếu SHA-256 · $hash"
}

// Export a bounded, redacted snapshot. No message, account, case ID or original file.
internal fun report(rows: List<JSONObject>, output: OutputStream) {
    val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize=12f }
    val pdf=PdfDocument()
    try {
        rows.chunked(15).forEachIndexed { index, group ->
            val page=pdf.startPage(PdfDocument.PageInfo.Builder(595,842,index+1).create())
            val canvas=page.canvas
            paint.textSize=19f
            canvas.drawText("AntiScam UTH  /  Báo cáo sự cố",34f,50f,paint)
            paint.textSize=12f
            canvas.drawText("Tối đa 100 hồ sơ gần nhất · Đã ẩn nội dung · Trang ${index+1}",34f,76f,paint)
            group.forEachIndexed { i,r ->
                val y=112f+45*i
                val source=r.optString("source").filter { it.isLetter() || it==':' }.take(20)
                val time=java.time.Instant.ofEpochSecond(r.optLong("created")).toString()
                canvas.drawText("$time   $source   "+riskLabel(r.optString("risk"))+"   "+r.optString("status"),34f,y,paint)
                val codes=r.optString("codes").split(',').filter { it in signs }.joinToString(" · ") { sign(it) }
                canvas.drawText(codes.take(68),34f,y+17f,paint)
            }
            pdf.finishPage(page)
        }
        pdf.writeTo(output)
    } finally { pdf.close() }
}
