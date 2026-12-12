package com.uth.smsguard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.draw.clip
import android.util.Log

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
    Image(
        painter = painterResource(R.drawable.uth_brand_mark),
        contentDescription = "Logo UTH",
        modifier = Modifier.size(size.dp)
    )
}

@Composable
internal fun Brand() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Shield(47); Spacer(Modifier.width(11.dp))
        Text("AntiScam", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = ink)
        Text(" UTH", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = blue)
    }
}

private val newsBanners = intArrayOf(
    R.drawable.news_banner_01, R.drawable.news_banner_02, R.drawable.news_banner_03,
    R.drawable.news_banner_04, R.drawable.news_banner_05, R.drawable.news_banner_06,
    R.drawable.news_banner_07, R.drawable.news_banner_08, R.drawable.news_banner_09,
    R.drawable.news_banner_10
)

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
    val context = LocalContext.current
    val accountStore = remember(context) { LocalAccountStore(context) }
    val scope = rememberCoroutineScope()
    var screen by rememberSaveable { mutableStateOf("splash") }
    var email by rememberSaveable { mutableStateOf("") }
    var resetEmail by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    var registered by rememberSaveable { mutableStateOf(false) }
    var resetSuccess by rememberSaveable { mutableStateOf(false) }
    var emailError by rememberSaveable { mutableStateOf("") }
    var newPasswordError by rememberSaveable { mutableStateOf("") }
    var confirmPasswordError by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var repeatVisible by rememberSaveable { mutableStateOf(false) }
    val register = screen == "register"
    val reset = screen == "reset"
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var scamNews by remember { mutableStateOf<List<ScamNews>>(emptyList()) }
    var newsLoading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        try { scamNews = withContext(Dispatchers.IO) { ScamNewsRepository.latest() } }
        catch (e: Exception) { Log.e("ScamNews", "RSS load failed", e); scamNews = emptyList() }
        newsLoading = false
    }
    BackHandler(enabled = register || reset) { screen = "login"; error = "" }
    if (screen == "splash") {
        LaunchedEffect(Unit) { delay(1200); screen = "login" }
        Column(Modifier.fillMaxSize().background(Color(0xFFF5F7FA)), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Shield(96); Spacer(Modifier.height(18.dp))
            Text("AntiScam UTH", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F1F38))
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
    val compact = maxHeight < 760.dp
    Column(Modifier.fillMaxSize()
        .then(if (imeVisible) Modifier.verticalScroll(rememberScrollState()) else Modifier)
        .padding(horizontal = if (compact) 18.dp else 22.dp, vertical = if (compact) 12.dp else 18.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp)) {
        Brand(); Spacer(Modifier.height(if (compact) 2.dp else 6.dp))
        Text(if (register) "Đăng ký" else if (reset) "Tạo lại mật khẩu" else "Đăng nhập", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        if (registered && !register && !reset) Text("Tạo tài khoản thành công. Hãy đăng nhập bằng mật khẩu mới tạo.",
            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        if (resetSuccess && !reset) Text("Tạo lại mật khẩu thành công", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        FormLabel("Email")
        OutlinedTextField(if (reset) resetEmail else email, { if (reset) resetEmail = it else email = it }, Modifier.fillMaxWidth(), placeholder = { Text("Nhập địa chỉ email") },
            singleLine = true, shape = RoundedCornerShape(12.dp), colors = formColors())
        if (emailError.isNotBlank()) Text(emailError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        FormLabel(if (reset) "Mật khẩu mới" else "Mật khẩu")
        OutlinedTextField(password, {
            password = it
            error = ""
            newPasswordError = ""
        }, Modifier.fillMaxWidth(), placeholder = { Text(if (reset) "Nhập mật khẩu mới" else "Hãy nhập mật khẩu") },
            singleLine = true, visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = { VisibilityToggle(passwordVisible) { passwordVisible = !passwordVisible } },
            shape = RoundedCornerShape(12.dp), colors = formColors())
        if (reset && newPasswordError.isNotBlank()) Text(newPasswordError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        if (register || reset) {
            FormLabel(if (reset) "Xác nhận mật khẩu mới" else "Xác nhận mật khẩu")
            OutlinedTextField(repeat, { repeat = it; confirmPasswordError = "" }, Modifier.fillMaxWidth(), placeholder = { Text("••••••••") },
                singleLine = true, visualTransformation = if (repeatVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = { VisibilityToggle(repeatVisible) { repeatVisible = !repeatVisible } },
                shape = RoundedCornerShape(12.dp), colors = formColors())
            if (reset && confirmPasswordError.isNotBlank()) Text(confirmPasswordError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        if (!register && !reset) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {
                    resetEmail = email
                    password = ""; repeat = ""; error = ""; emailError = ""; newPasswordError = ""; confirmPasswordError = ""
                    resetSuccess = false; registered = false
                    screen = "reset"
                }) { Text("Quên mật khẩu?", color = blue) }
            }
        }
        Spacer(Modifier.height(2.dp))
        PrimaryAction(if (register) "Đăng ký" else if (reset) "Tạo lại mật khẩu" else "Đăng nhập") {
            error = ""; emailError = ""; newPasswordError = ""; confirmPasswordError = ""
            val targetEmail = if (reset) resetEmail.trim() else email.trim()
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(targetEmail).matches()) {
                emailError = "Nhập email hợp lệ."
            } else if (password.isBlank()) {
                if (reset) newPasswordError = "Nhập mật khẩu mới." else error = "Nhập mật khẩu."
            } else if ((register || reset) && password != repeat) {
                confirmPasswordError = if (reset) "Mật khẩu xác nhận chưa trùng khớp." else "Hai mật khẩu chưa khớp."
            } else if (register || reset) {
                scope.launch {
                    val success = withContext(Dispatchers.IO) {
                        if (register) accountStore.create(targetEmail, password)
                        else accountStore.reset(targetEmail, password)
                    }
                    if (success) {
                        if (reset) email = targetEmail
                        password = ""; repeat = ""; error = ""; registered = register; resetSuccess = reset
                        screen = "login"
                    } else if (register) error = "Email này đã có tài khoản."
                    else emailError = "Không tìm thấy tài khoản với email này."
                }
            } else {
                scope.launch {
                    val valid = withContext(Dispatchers.IO) {
                        accountStore.verify(targetEmail, password) && accountStore.saveSession(targetEmail)
                    }
                    if (valid) { resetSuccess = false; onEnter() }
                    else {
                        password = ""
                        error = "Email hoặc mật khẩu không đúng. Hãy nhập lại mật khẩu."
                    }
                }
            }
        }
        if (reset) {
            OutlinedButton({ screen = "login"; error = ""; password = ""; repeat = "" }, Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = blue)) {
                Text("Quay lại đăng nhập")
            }
        } else OutlinedButton({ screen = if (register) "login" else "register"; error = "" }, Modifier.fillMaxWidth().height(44.dp),
            shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = blue)) {
            Text(if (register) "Đã có tài khoản? Đăng nhập" else "Tạo tài khoản")
        }
        if (!register && !reset) {
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Tin Tức, Cảnh Giác", fontWeight = FontWeight.Bold, color = ink)
                Text("Vuốt để xem tin", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (newsLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if (scamNews.isEmpty()) Text("Không thể tải tin cảnh báo", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                scamNews.forEachIndexed { index, article ->
                    Surface(Modifier.width(248.dp).clickable {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(article.url))) }
                    }, color = Color.White, shape = RoundedCornerShape(16.dp), shadowElevation = 2.dp) {
                        Column {
                            Image(
                                painter = painterResource(newsBanners[index]),
                                contentDescription = null,
                                modifier = Modifier.fillMaxWidth().height(if (compact) 76.dp else 92.dp)
                                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Column(Modifier.padding(if (compact) 10.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(article.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("${article.source} · ${article.date}", color = blue, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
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
