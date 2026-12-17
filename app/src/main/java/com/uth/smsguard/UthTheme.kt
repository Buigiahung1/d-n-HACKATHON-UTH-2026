package com.uth.smsguard

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val ink = Color(0xFF10213E)
private val blue = Color(0xFF2465E8)
private val paper = Color(0xFFF7F7FC)
private val colors = lightColorScheme(
    primary = blue, onPrimary = Color.White, background = paper, onBackground = ink,
    surface = Color.White, onSurface = ink, surfaceVariant = Color.White,
    onSurfaceVariant = Color(0xFF526889), outline = Color(0xFFD6D9E2),
    secondaryContainer = Color(0xFFE1EFFA), onSecondaryContainer = Color(0xFF123B78)
)

@Composable
internal fun UthTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, shapes = Shapes(
        small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(18.dp)
    )) { Surface(Modifier.fillMaxSize(), color = paper, contentColor = ink) { content() } }
}

@Composable
private fun Shield(size: Int) {
    val resources = LocalContext.current.resources
    val mark = remember(resources) {
        val original = BitmapFactory.decodeResource(resources, R.drawable.uth_splash_reference)
        Bitmap.createBitmap(original, 155, 325, 85, 85).asImageBitmap()
    }
    Image(mark, null, Modifier.size(size.dp))
}

@Composable
internal fun Brand() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Shield(34); Spacer(Modifier.width(8.dp))
        Text("AntiScam", fontWeight = FontWeight.Bold, color = ink)
        Text(" UTH", fontWeight = FontWeight.Bold, color = blue)
    }
}

@Composable
internal fun PrimaryAction(label: String, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = blue),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)) {
        Text(label, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun Welcome(onEnter: (Boolean) -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Brand()
        Hero("BẮT ĐẦU", "Kiểm tra trước\nkhi tin", "")
        Panel {
            SectionTitle("Kiểm tra trên điện thoại")
            Text("Tin nhắn, đường dẫn và mã QR. Không cần đăng nhập.", color = UthMuted)
            PrimaryAction("Bắt đầu kiểm tra") { onEnter(false) }
        }
        Panel {
            SectionTitle("Phân tích nâng cao")
            Text("Phát hiện Deepfake, kiểm tra hội thoại, hình ảnh và tệp qua máy chủ AI.", color = UthMuted)
            SecondaryAction("Đăng nhập dịch vụ") { onEnter(true) }
        }
    }
}
