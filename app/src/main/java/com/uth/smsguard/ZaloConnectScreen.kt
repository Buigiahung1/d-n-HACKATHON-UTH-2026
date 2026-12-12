package com.uth.smsguard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun ZaloConnectScreen(
    onOpenZalo: () -> Unit,
    onBackClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Kết nối Zalo thử nghiệm", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10213E))
        Column(
            modifier = Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(20.dp))
                .border(1.dp, UthLine, RoundedCornerShape(20.dp)).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Đăng nhập bằng QR", fontWeight = FontWeight.SemiBold, color = Color(0xFF10213E))
            Text("1. Khởi chạy bot AntiScam trên máy tính để hiện mã QR đăng nhập Zalo.")
            Text("2. Chủ tài khoản mở ứng dụng Zalo trên điện thoại, chọn biểu tượng quét QR và quét mã trên máy tính.")
            Text("3. Xác nhận đăng nhập trong Zalo. Kiểm tra trạng thái kết nối ở cửa sổ bot trên máy tính.")
            Text(
                "Mã QR hồ sơ cá nhân chỉ dùng để chia sẻ liên hệ; quét mã đó không cấp quyền đọc tin nhắn. " +
                    "Bot hiện chỉ xử lý cuộc trò chuyện thử nghiệm được chủ tài khoản cho phép.",
                color = UthMuted,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Button(
            onClick = onOpenZalo,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = UthBlue)
        ) {
            Text("Mở Zalo để quét QR", fontWeight = FontWeight.Medium)
        }
        OutlinedButton(
            onClick = onBackClick,
            modifier = Modifier.fillMaxWidth().height(44.dp),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            Text("Quay lại Cài đặt")
        }
    }
}
