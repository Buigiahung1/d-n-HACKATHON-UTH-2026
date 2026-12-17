package com.uth.smsguard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun SmsSummary(receiving: Boolean, notify: Boolean, open: () -> Unit) {
    Surface(onClick = open, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.background(Brush.linearGradient(listOf(Color(0xFF0A1930), Color(0xFF163D7A), Color(0xFF128597))))
            .padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Glyph(R.drawable.uth_shield, Color(0xFF80F0E5), 32)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (receiving) "Đang bảo vệ SMS" else "Bật bảo vệ SMS",
                    color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(smsNotice(receiving, notify), color = Color(0xFFE0EEFF),
                    style = MaterialTheme.typography.bodySmall)
            }
            Text("›", color = Color.White, style = MaterialTheme.typography.headlineSmall)
        }
    }
}

@Composable
private fun RowScope.ToolTile(icon: Int, label: String, detail: String, open: () -> Unit) {
    Surface(onClick = open, modifier = Modifier.weight(1f).fillMaxHeight(),
        shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, UthLine), color = Color.White) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).background(Color(0xFFE8EEFF), RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center) { Glyph(icon, UthBlue, 21) }
                Text("›", color = UthBlue, style = MaterialTheme.typography.titleLarge)
            }
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = UthMuted)
        }
    }
}

@Composable
internal fun DeepfakeTools(open: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Kiểm tra Deepfake")
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToolTile(R.drawable.uth_voice, "Giọng nói", "Ghi âm hoặc tải tệp") { open("audio") }
            ToolTile(R.drawable.uth_video, "Video", "Chọn video MP4") { open("video") }
        }
    }
}

@Composable
internal fun OtherTools(open: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle("Công cụ khác")
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToolTile(R.drawable.uth_message, "Hội thoại", "Xem nhiều tin nhắn") { open("sms") }
            ToolTile(R.drawable.uth_qr, "Ảnh và QR", "Đọc chữ trong ảnh") { open("image") }
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToolTile(R.drawable.uth_file, "Quét tệp và APK", "Tìm dấu hiệu mã độc") { open("file") }
            ToolTile(R.drawable.uth_link, "Bảo vệ Zalo", "Lọc thông báo mới") { open("zalo") }
        }
    }
}
