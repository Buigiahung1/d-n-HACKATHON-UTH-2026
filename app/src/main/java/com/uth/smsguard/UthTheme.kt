package com.uth.smsguard

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private val ink = Color(0xFF10213E)
private val blue = Color(0xFF2465E8)
private val paper = Color(0xFFF7F7FC)
private val colors = lightColorScheme(
    primary = blue, onPrimary = Color.White, background = paper, onBackground = ink,
    surface = Color.White, onSurface = ink, surfaceVariant = Color.White,
    onSurfaceVariant = Color(0xFF687389), outline = Color(0xFFD6D9E2)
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
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = blue),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)) {
        Text(label, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun Welcome(onEnter: () -> Unit) {
    var screen by rememberSaveable { mutableStateOf("splash") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var repeat by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    var registered by rememberSaveable { mutableStateOf(false) }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var repeatVisible by rememberSaveable { mutableStateOf(false) }
    val register = screen == "register"
    BackHandler(enabled = register) { screen = "login" }
    if (screen == "splash") {
        LaunchedEffect(Unit) { delay(1200); screen = "login" }
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Shield(82); Spacer(Modifier.height(16.dp))
            Text("AntiScam UTH", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }
        return
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState())
        .padding(horizontal = 22.dp, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Brand(); Spacer(Modifier.height(12.dp))
        Text(if (register) "Đăng ký" else "Đăng nhập", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Tài khoản mẫu · Chỉ dùng thông tin thử.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (registered && !register) Text("Đăng ký mẫu thành công. Hãy nhập lại mật khẩu để đăng nhập.",
            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        FormLabel("Email")
        OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), placeholder = { Text("Nhập địa chỉ email") },
            singleLine = true, shape = RoundedCornerShape(12.dp), colors = formColors())
        FormLabel("Mật khẩu")
        OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), placeholder = { Text("••••••••") },
            singleLine = true, visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = { VisibilityToggle(passwordVisible) { passwordVisible = !passwordVisible } },
            shape = RoundedCornerShape(12.dp), colors = formColors())
        if (register) {
            FormLabel("Xác nhận mật khẩu")
            OutlinedTextField(repeat, { repeat = it }, Modifier.fillMaxWidth(), placeholder = { Text("••••••••") },
                singleLine = true, visualTransformation = if (repeatVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = { VisibilityToggle(repeatVisible) { repeatVisible = !repeatVisible } },
                shape = RoundedCornerShape(12.dp), colors = formColors())
        }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(2.dp))
        PrimaryAction(if (register) "Đăng ký" else "Đăng nhập") {
            when {
                !android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches() -> error = "Nhập địa chỉ email hợp lệ."
                password.isBlank() -> error = "Nhập mật khẩu."
                register && password != repeat -> error = "Hai mật khẩu chưa khớp."
                register -> { password = ""; repeat = ""; error = ""; registered = true; screen = "login" }
                else -> onEnter()
            }
        }
        OutlinedButton({ screen = if (register) "login" else "register" }, Modifier.fillMaxWidth().height(44.dp),
            shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = blue)) {
            Text(if (register) "Đã có tài khoản? Đăng nhập" else "Tạo tài khoản")
        }
    }
}

@Composable private fun FormLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
}

@Composable private fun VisibilityToggle(visible: Boolean, onClick: () -> Unit) {
    TextButton(onClick, contentPadding = PaddingValues(horizontal = 8.dp)) {
        Text(if (visible) "Ẩn" else "Hiện", color = Color(0xFF4A8C87), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable private fun formColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = blue, unfocusedBorderColor = Color(0xFFD6D9E2),
    focusedContainerColor = Color.White, unfocusedContainerColor = Color.White
)
