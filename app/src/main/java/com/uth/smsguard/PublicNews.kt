package com.uth.smsguard

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

private fun stamp(time: Long, dayOnly: Boolean = false): String =
    SimpleDateFormat(if (dayOnly) "dd/MM/yyyy" else "HH:mm · dd/MM/yyyy", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh") }.format(Date(time))

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PublicNews(compact: Boolean, onMore: () -> Unit = {}) {
    val context = LocalContext.current
    val store = remember { NewsStore(context.applicationContext) }
    var state by remember { mutableStateOf(NewsSnapshot(emptyList(), emptyList(), emptyList(), 0)) }
    var request by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var savedOnly by rememberSaveable { mutableStateOf(false) }
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    var limit by rememberSaveable { mutableIntStateOf(4) }
    var error by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(request) {
        loading = true
        error = ""
        try {
            state = withContext(Dispatchers.IO) { store.snapshot() }
            PublicNewsWorker.schedule(context.applicationContext)
            state = withContext(Dispatchers.IO) { store.refresh(request > 0) }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = "Chưa thể cập nhật. Vui lòng thử lại." }
        finally { loading = false }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text("Tin cảnh báo", style = MaterialTheme.typography.titleMedium)
        TextButton(enabled = !loading, onClick = { request++ }) {
            Text(if (loading) "Đang tải…" else "Cập nhật")
        }
    }
    if (state.updated > 0) Text("Lần nhận tin gần nhất: " + stamp(state.updated),
        style = MaterialTheme.typography.bodySmall, color = UthMuted)
    if (!loading && state.failures.isNotEmpty()) {
        Hint("Chưa cập nhật được: " + state.failures.joinToString { it.label } +
            ". Tin đã tải vẫn đọc được.")
    }
    if (error.isNotBlank()) Hint(error)
    if (compact) {
        SecondaryAction("Tất cả nguồn và tin đã lưu", onMore)
    } else {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!savedOnly && source == null, { savedOnly = false; source = null; limit = 4 },
                label = { Text("Mới nhất") })
            FilterChip(savedOnly, { savedOnly = true; source = null; limit = 4 },
                label = { Text("Đã lưu · " + state.saved.size) })
            NewsSource.values().forEach { outlet ->
                FilterChip(source == outlet.name, { source = outlet.name; savedOnly = false; limit = 4 },
                    label = { Text(outlet.label) })
            }
        }
        Text("Lưu tiêu đề và tóm tắt để đọc khi mất mạng. Bài đầy đủ mở trên trang báo.",
            style = MaterialTheme.typography.bodySmall, color = UthMuted)
    }
    val shown = when {
        savedOnly -> state.saved
        compact -> {
            val warnings = state.articles.filter { it.source == NewsSource.BCA }
            val others = state.articles.filter { it.source != NewsSource.BCA }
            (warnings.take(1) + others + warnings.drop(1)).take(2)
        }
        else -> state.articles.filter { source == null || it.source.name == source }
    }
    if (!loading && shown.isEmpty()) Hint(if (savedOnly) "Chưa lưu bản tin nào." else "Chưa có bản tin phù hợp.")
    shown.take(if (compact) 2 else limit).forEach { article ->
        key(article.link) {
            val saved = state.saved.any { it.link == article.link }
            var image by remember(article.image) { mutableStateOf<android.graphics.Bitmap?>(null) }
            LaunchedEffect(article.image, state.updated) {
                image = withContext(Dispatchers.IO) {
                    try { store.thumbnail(article) } catch (_: Exception) { null }
                }
            }
            Panel {
                Text(article.source.label + "  ·  " + stamp(article.published, article.source == NewsSource.BCA),
                    color = UthMuted, style = MaterialTheme.typography.bodySmall)
                image?.let {
                    Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(146.dp).clip(RoundedCornerShape(12.dp)))
                }
                Text(article.category, color = UthBlue, style = MaterialTheme.typography.labelLarge)
                Text(article.title, style = MaterialTheme.typography.titleMedium)
                if (article.summary.isNotBlank()) Text(article.summary, color = UthMuted,
                    style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        if (article.source.accepts(article.link)) {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(article.link))
                                    .addCategory(Intent.CATEGORY_BROWSABLE))
                            } catch (_: ActivityNotFoundException) { error = "Chưa có trình duyệt để mở bài." }
                            catch (_: SecurityException) { error = "Không thể mở trang báo trên thiết bị này." }
                        }
                    }) { Text("Đọc bài gốc") }
                    OutlinedButton(enabled = !saving, onClick = {
                        saving = true
                        scope.launch {
                            try {
                                val ok = withContext(Dispatchers.IO) { store.toggle(article) }
                                error = if (ok) "" else "Không lưu được. Kiểm tra bộ nhớ hoặc bỏ bớt tin (tối đa 50)."
                                state = withContext(Dispatchers.IO) { store.snapshot() }
                            } finally { saving = false }
                        }
                    }) { Text(if (saved) "Bỏ lưu" else "Lưu đọc sau") }
                }
            }
        }
    }
    if (!compact && shown.size > limit) SecondaryAction("Xem thêm tin") { limit += 4 }
}
