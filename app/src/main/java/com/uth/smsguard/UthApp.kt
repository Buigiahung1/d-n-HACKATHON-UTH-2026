package com.uth.smsguard

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Camera
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.core.content.ContextCompat
import com.uth.smsguard.platform.permissions.PermissionController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uth.antiscam.core.model.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val SHARE_TEXT = "Cẩn thận với yêu cầu xác thực qua tin nhắn. Đừng gửi mã OTP hay mở liên kết lạ. Hãy tự mở ứng dụng ngân hàng hoặc gọi số in trên thẻ để xác minh."

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun UthApp(app: SmsGuardApplication, permissions: PermissionController,
    notificationId: String?, consumeNotification: (String) -> Unit,
    onLogout: () -> Unit,
    startAdvanced: Boolean = false,
    openZaloAlert: Boolean = false, consumeZaloAlert: () -> Unit = {},
    sharedMedia: SharedMedia? = null, consumeMedia: () -> Unit = {},
    sharedText: String? = null,
    consumeShare: () -> Unit = {},
    feed: RiskFeedViewModel = viewModel()) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val services = app.kimServices
    val serviceSession = rememberMobileSession()
    var advancedPage by rememberSaveable { mutableStateOf("check") }
    var advancedChannel by rememberSaveable { mutableStateOf("sms") }
    val protection by permissions.state.collectAsStateWithLifecycle()
    val inbox by feed.inbox.collectAsStateWithLifecycle()
    val history by feed.history.collectAsStateWithLifecycle()
    val jobs by feed.jobs.collectAsStateWithLifecycle()
    val feedError by feed.error.collectAsStateWithLifecycle()
    var route by rememberSaveable { mutableStateOf(if (startAdvanced) "advanced" else "check") }
    var root by rememberSaveable { mutableStateOf("check") }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf(sharedText.orEmpty()) }
    var revealQuickCheck by remember { mutableStateOf(false) }
    LaunchedEffect(sharedText) {
        if (sharedText != null) {
            draft = sharedText
            route = if (startAdvanced) "advanced" else "check"
            root = "check"
            consumeShare()
        }
    }
    var appendId by rememberSaveable { mutableStateOf<String?>(null) }
    var appendRevision by rememberSaveable { mutableStateOf<Long?>(null) }
    var highOnly by rememberSaveable { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != android.app.Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val contact = result.data?.data
        if (contact?.scheme != "content" || contact.authority != ContactsContract.AUTHORITY) {
            error = "Không đọc được liên hệ. Hãy mở bàn phím gọi và tự chọn số đã lưu."
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val number = withContext(Dispatchers.IO) {
                try {
                    val column = ContactsContract.CommonDataKinds.Phone.NUMBER
                    context.contentResolver.query(contact, arrayOf(column), null, null, null)?.use {
                        if (it.moveToFirst()) trustedDialNumber(it.getString(0)) else null
                    }
                } catch (_: RuntimeException) {
                    null
                }
            }
            if (route != "case" && route != "advanced") return@launch
            if (number == null) {
                error = "Không đọc được số thông thường. Hãy tự chọn số trong danh bạ."
                return@launch
            }
            try {
                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
            } catch (_: android.content.ActivityNotFoundException) {
                error = "Hãy dùng thiết bị khác gọi số người thân đã lưu."
            }
        }
    }
    var cameraReady by rememberSaveable { mutableStateOf(false) }
    var capture by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun decodeQr(read: () -> String) {
        if (running) return
        running = true
        scope.launch {
            try {
                val value = withContext(Dispatchers.IO) { read() }
                if (route !in setOf("qr_camera", "gallery_picker", "qr_sources")) return@launch
                require(value.isNotBlank() && value.length <= 4096)
                appendId = null
                appendRevision = null
                draft = value
                root = "check"
                route = "check"
                error = "Đã giải mã QR. Kiểm tra nội dung trước khi phân tích; không mở liên kết lạ."
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (route in setOf("qr_camera", "gallery_picker", "qr_sources")) {
                    route = "qr_sources"
                    error = "Chưa đọc được QR. Chọn ảnh rõ hơn."
                }
            } finally { running = false }
        }
    }
    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) decodeQr { readQrImage(context.contentResolver, uri) }
        else route = "qr_sources"
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) cameraReady = true
        else error = "Ứng dụng cần quyền camera để quét mã QR. Hãy bật quyền trong Cài đặt Android."
    }
    fun openCamera() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            if (route == "qr_camera" && cameraReady) {
                capture?.invoke() ?: run { error = "Camera chưa sẵn sàng." }
            } else { cameraReady = true; route = "qr_camera" }
        } else cameraPermission.launch(Manifest.permission.CAMERA)
    }
    fun openCameraSettings() {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")))
    }
    LaunchedEffect(route) {
        if (route == "qr_camera") {
            cameraReady = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            if (!cameraReady) cameraPermission.launch(Manifest.permission.CAMERA)
        }
        if (route == "gallery_picker") galleryPicker.launch("image/*")
    }
    var deleteTarget by remember { mutableStateOf<String?>(null) }
    var darkPreview by rememberSaveable { mutableStateOf(false) }
    val flow = remember(selectedId) { selectedId?.let(services::observeCase) ?: flowOf<CaseFile?>(null) }
    val case by flow.collectAsStateWithLifecycle(initialValue=null)
    fun go(destination: String) {
        route = when (destination) {
            "qr" -> "qr_camera"
            "qr_sources" -> "gallery_picker"
            else -> destination
        }
        error = null
    }
    fun advanced(page: String = "check", channel: String = "sms") {
        advancedPage=page
        advancedChannel=channel
        go("advanced")
    }
    fun openCase(id: String) { selectedId=id; feed.markSeen(id); go("case") }
    fun openHistory() { root="history"; go("history") }
    fun openQuickCheck(text: String = draft) {
        appendId = null
        appendRevision = null
        draft = text
        revealQuickCheck = true
        root = "check"
        go("check")
    }
    fun analyze() {
        if(draft.isBlank() || running) return
        val payload = draft
        val target = appendId
        val revision = appendRevision
        running=true
        error=null
        scope.launch {
            try {
                val result=withContext(Dispatchers.IO) {
                    services.coordinator.submit(SubmitRequest(Source.MANUAL,payload,target,revision))
                }
                when(result) {
                    is SubmitResult.Completed -> {
                        selectedId=result.caseId
                        appendId=null
                        appendRevision=null
                        go("case")
                    }
                    is SubmitResult.Queued -> error="Đã lưu vào hàng chờ phân tích."
                    is SubmitResult.Rejected -> error=when(result.error) {
                        SubmitError.REVISION_CONFLICT -> "Hồ sơ vừa thay đổi. Mở lại hồ sơ để bổ sung."
                        SubmitError.EMPTY_PAYLOAD -> "Hãy nhập nội dung cần kiểm tra."
                        else -> "Chưa thể phân tích hoặc lưu hồ sơ. Vui lòng thử lại."
                    }
                }
            } catch(e: CancellationException) { throw e }
            catch(_: Exception) { error="Không thể phân tích lúc này. Nội dung nhập vẫn được giữ." }
            finally { running=false }
        }
    }
    LaunchedEffect(notificationId) {
        notificationId?.let { openCase(it); consumeNotification(it) }
    }
    LaunchedEffect(sharedMedia) {
        if (sharedMedia != null) { root="check"; advanced() }
    }
    LaunchedEffect(openZaloAlert) {
        if (openZaloAlert) {
            root = "alerts"
            advanced("zalo")
            consumeZaloAlert()
        }
    }
    val roots=listOf("check","alerts","history","settings")
    fun back() {
        if(route=="advanced") consumeMedia()
        if(route=="share" && root=="alerts" && selectedId==null) go("alerts")
        else if(route=="share" || route=="append") go("case")
        else if(route=="case") go(root)
        else go(root)
    }
    BackHandler(enabled=route !in roots) { if(!running) back() }
    val titles=mapOf("advanced" to taskTitle(advancedPage, advancedChannel),"case" to "Kết quả phân tích","share" to "Xem trước cảnh báo",
        "protect" to "Bảo vệ SMS","permission" to "Quyền truy cập","notify" to "Thông báo",
        "assistant" to "Trợ lý chống lừa đảo",
        "samples" to "Chọn mẫu kiểm tra","qr" to "Kiểm tra ảnh QR","append" to "Bổ sung dữ kiện",
        "help" to "Cách sử dụng","privacy" to "Quyền riêng tư","appearance" to "Giao diện",
        "news" to "Bản tin phòng tránh","about" to "AntiScam UTH")
    val navLabels=listOf("Kiểm tra","Cảnh báo","Lịch sử","Cài đặt")
    val navIcons=listOf(R.drawable.uth_home,R.drawable.uth_bell,R.drawable.uth_clock,R.drawable.uth_settings)
    Scaffold(containerColor=MaterialTheme.colorScheme.background,
        topBar={
            if(route !in roots) CenterAlignedTopAppBar(title={Text(if(route=="qr_result") "Kết quả QR" else titles[route] ?: "",fontSize=18.sp,fontWeight=FontWeight.SemiBold)},
                navigationIcon={IconButton(onClick={if(!running) back()}) { Glyph(R.drawable.uth_arrow) }},
                colors=TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor=MaterialTheme.colorScheme.background))
        },
        bottomBar={
            if(route in roots) Surface(Modifier.navigationBarsPadding().padding(horizontal=12.dp,vertical=6.dp),
                shape=RoundedCornerShape(32.dp),color=Color.White,shadowElevation=4.dp) {
                NavigationBar(containerColor=Color.Transparent,tonalElevation=0.dp,windowInsets=WindowInsets(0,0,0,0)) {
                    roots.forEachIndexed { i,destination ->
                        NavigationBarItem(selected=route==destination,onClick={root=destination;go(destination)},
                            icon={Glyph(navIcons[i],if(route==destination) UthBlue else UthMuted)},
                            label={Text(navLabels[i],fontSize=11.sp,maxLines=1)},
                            colors=NavigationBarItemDefaults.colors(indicatorColor=Color(0xFFE1EFFA)))
                    }
                }
            }
        }) { padding ->
        key(route) {
            val scroll=rememberScrollState()
            Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
                .imePadding().verticalScroll(scroll).padding(horizontal=20.dp,vertical=12.dp),
                verticalArrangement=Arrangement.spacedBy(16.dp)) {
                error?.let { Hint(it) }
                feedError?.let { Hint(it) }
                when(route) {
                    "check" -> {
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                            horizontalArrangement=Arrangement.SpaceBetween) {
                            Brand()
                            IconButton(onClick={go("about")}) { Glyph(R.drawable.uth_info) }
                        }
                        SmsSummary(protection.canReceiveSms, protection.canNotify) { go("protect") }
                        ZaloEntry { advanced("zalo") }
                        DeliveryStatus()
                        MenuRow("Hỏi trợ lý trên máy", "Phân tích từng tin, không cần mạng", R.drawable.uth_message) { go("assistant") }
                        DeepfakeTools { advanced(channel=it) }
                        val quickCheck = remember { BringIntoViewRequester() }
                        LaunchedEffect(revealQuickCheck) {
                            if (revealQuickCheck) {
                                withFrameNanos { }
                                quickCheck.bringIntoView()
                                revealQuickCheck = false
                            }
                        }
                        Column(Modifier.fillMaxWidth().bringIntoViewRequester(quickCheck),
                            verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            SectionTitle("Kiểm tra nhanh")
                            Panel {
                                var pasteFailed by remember(draft) { mutableStateOf(false) }
                                OutlinedTextField(draft,{draft=it},Modifier.fillMaxWidth(),minLines=3,
                                    placeholder={Text("Nhập tin nhắn, đường dẫn hoặc số điện thoại cần kiểm tra…")},
                                    enabled=!running,colors=OutlinedTextFieldDefaults.colors(
                                        unfocusedBorderColor=Color.Transparent,focusedBorderColor=Color.Transparent))
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                                    TextButton(onClick={
                                        val text = clipboard.getText()?.text
                                        pasteFailed = text.isNullOrBlank()
                                        if (!text.isNullOrBlank()) draft = text
                                    },enabled=!running) { Text("Dán nội dung") }
                                    if(draft.isBlank()) TextButton(onClick={go("qr")}) { Glyph(R.drawable.uth_qr,UthBlue); Text(" Ảnh QR") }
                                    else TextButton(onClick={draft=""},enabled=!running) { Text("Xóa nội dung") }
                                }
                                if (pasteFailed) Text("Chưa có văn bản để dán. Hãy sao chép tin nhắn trước.", color=UthMuted)
                            }
                            if(draft.isBlank()) PrimaryAction("Chọn mẫu kiểm tra") { go("samples") }
                            else PrimaryAction(if(running) "Đang phân tích…" else "Phân tích ngay") { analyze() }
                        }
                        val advice = remember(draft) { OfflineAdvice.review(draft) }
                        if (advice.isNotEmpty()) Panel {
                            SectionTitle("Lưu ý ngoại tuyến")
                            Text(advice, fontSize = 20.sp, lineHeight = 28.sp)
                            SecondaryAction("Mở danh bạ để xác minh") {
                                try { context.startActivity(Intent(Intent.ACTION_VIEW, android.provider.ContactsContract.Contacts.CONTENT_URI)) }
                                catch (_: android.content.ActivityNotFoundException) { error = "Hãy gọi số cũ trên máy khác." }
                            }
                        }
                        Row(Modifier.align(Alignment.CenterHorizontally),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            Glyph(R.drawable.uth_shield,Color(0xFF087561),16)
                            Text("Kiểm tra nhanh xử lý trên thiết bị",fontSize=12.sp,color=UthMuted)
                        }
                        OtherTools { if (it == "zalo") advanced("zalo") else advanced(channel=it) }
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,
                            verticalAlignment=Alignment.CenterVertically) {
                            SectionTitle("Cảnh báo gần đây")
                            TextButton(onClick={root="alerts";go("alerts")}) { Text("Xem tất cả  ›") }
                        }
                        if(inbox.isEmpty()) Hint("Chưa có cảnh báo. Kiểm tra một nội dung hoặc bật bảo vệ SMS.")
                        inbox.take(2).forEach { entry ->
                            CaseTile(entry.risk,entry.summary,entry.updatedAtMillis,!entry.seen) { openCase(entry.caseId) }
                        }
                    }
                    "alerts" -> AlertsTabV11(inbox, jobs, { openCase(it) }, { feed.retryFailedJob(it) },
                        { go("news") }, { openHistory() }, { go("notify") }, { selectedId=null;go("share") },
                        onZalo = { advanced("zalo") })
                    "history" -> {
                        PageTitle("Lịch sử","Tách riêng hồ sơ trên máy và hồ sơ theo tài khoản.")
                        MenuRow("Mini SOC · Kho bằng chứng","Dòng thời gian, trạng thái, liên kết, SHA-256 và PDF",R.drawable.uth_clock) { advanced("cases") }
                        SectionTitle("Trên thiết bị")
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            FilterChip(!highOnly,{highOnly=false},label={Text("Tất cả")})
                            FilterChip(highOnly,{highOnly=true},label={Text("Nguy cơ cao")})
                        }
                        val visible=if(highOnly) history.filter{it.risk==Risk.HIGH} else history
                        if(visible.isNotEmpty()) LocalPdf(visible.take(100).map { row ->
                            org.json.JSONObject().put("source","Offline").put("created",row.updatedAtMillis/1000)
                                .put("status","").put("risk",when(row.risk){
                                    Risk.HIGH -> "HIGH_RISK"
                                    Risk.CAUTION -> "REVIEW"
                                    Risk.NO_SIGNAL -> "LOW_RISK"
                                    else -> "INSUFFICIENT_DATA"
                                })
                        })
                        if(visible.isEmpty()) Hint("Chưa có hồ sơ trong danh sách này.")
                        visible.forEach { CaseTile(it.risk,it.summary,it.updatedAtMillis,false) {openCase(it.caseId)} }
                        MenuRow("Hộp thư đồng bộ","SMS cũ và thông báo ứng dụng",R.drawable.uth_message) {
                            context.startActivity(Intent(context,OfficialInboxActivity::class.java))
                        }
                        if(history.isNotEmpty()) TextButton(onClick={deleteTarget="all"}) { Text("Xóa dữ liệu kiểm tra",color=MaterialTheme.colorScheme.error) }
                    }
                    "advanced" -> key(serviceSession.generation) {
                        AdvancedAnalysis(serviceSession, advancedPage, advancedChannel, draft, sharedMedia, consumeMedia,
                            { page, channel -> advancedPage=page; advancedChannel=channel },
                            { openQuickCheck() },
                            { scope.launch { scroll.scrollTo(0) } }, { draft="" }) {
                        try {
                            contactPicker.launch(Intent(Intent.ACTION_PICK).apply { type=ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE })
                        } catch (_:android.content.ActivityNotFoundException) { error="Hãy mở danh bạ để gọi lại." }
                        }
                    }
                    "settings" -> {
                        PageTitle("Cài đặt","Bạn quyết định nội dung được kiểm tra.")
                        SettingsV11(serviceSession, {advanced("account")}, {go("privacy")}, {advanced("health")}, {advanced("zalo")})
                        SectionTitle("BẢO VỆ SMS")
                        MenuRow("Bảo vệ tự động",if(protection.canReceiveSms) "Đang bật · Quản lý quyền" else "Đang tắt · Nhấn để thiết lập",R.drawable.uth_shield) {go("protect")}
                        MenuRow("Cách nhận cảnh báo", smsNotice(protection.canReceiveSms, protection.canNotify), R.drawable.uth_bell) { go("notify") }
                        MenuRow("Hộp thư đồng bộ","Đọc lịch sử SMS và quản lý nguồn",R.drawable.uth_message) {
                            context.startActivity(Intent(context,OfficialInboxActivity::class.java))
                        }
                        MenuRow("Hồ sơ phân tích và Mini SOC","Lịch sử, bằng chứng, báo cáo PDF theo tài khoản",R.drawable.uth_clock) {advanced("cases")}
                        SectionTitle("TÌM HIỂU THÊM")
                        MenuRow("Cách kiểm tra","SMS, Zalo, Deepfake và kiểm tra tệp",R.drawable.uth_info) {go("help")}
                        MenuRow("Bản tin phòng tránh","Tin mới và bài đã lưu",R.drawable.uth_link) {go("news")}
                        MenuRow("Giới thiệu AntiScam UTH","PhanTom UTH",R.drawable.uth_home) {go("about")}
                        OutlinedButton({go("appearance")},Modifier.fillMaxWidth()) {Text("Giao diện")}
                        Spacer(Modifier.height(6.dp))
                        SecondaryAction("Đăng xuất") { onLogout() }
                    }
                    "case" -> {
                        val current=case
                        if(current==null) Hint("Đang tải hồ sơ. Nếu hồ sơ đã bị xóa, hãy trở lại lịch sử.")
                        else {
                            Surface(color=current.risk.tint().copy(alpha=.07f),shape=RoundedCornerShape(18.dp),
                                border=androidx.compose.foundation.BorderStroke(1.dp,current.risk.tint().copy(alpha=.2f))) {
                                Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                                    RiskBadge(current.risk)
                                    Text(current.summary,color=current.risk.tint(),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                                    current.evidence.lastOrNull()?.let {
                                        val preview = it.contentMasked.replace("⟦Liên kết: ", "Liên kết: ").replace("⟧", "")
                                        if (!it.contentMasked.startsWith("⟦Liên kết: ") || !it.contentMasked.endsWith("⟧"))
                                            Text(preview,color=UthMuted)
                                    }
                                }
                            }
                            SectionTitle("Vì sao có kết quả này?")
                            Panel {
                                val signals=current.evidence.flatMap{it.analysis.signals}
                                if(signals.isEmpty()) Text("Kết quả chỉ dựa trên nội dung đã cung cấp.",color=UthMuted)
                                signals.forEachIndexed { index,signal ->
                                    if(index>0) HorizontalDivider(color=UthLine)
                                    Text(if (signal.kind.startsWith("link_")) signal.excerptMasked.replaceFirstChar { it.uppercase() }
                                        else signal.excerptMasked, fontWeight=FontWeight.SemiBold)
                                    Text(signal.reason,color=UthMuted)
                                }
                            }
                            SectionTitle("Bạn nên làm gì?")
                            current.verificationSteps.forEach { Text(it,color=UthMuted) }
                            key(current.caseId, current.revision, serviceSession.generation) {
                                VerificationReview(serviceSession, current.evidence.flatMap { item ->
                                    item.analysis.signals.map { it.kind }
                                })
                            }
                            if(current.evidence.size>1) Panel {
                                SectionTitle("Dữ kiện trong hồ sơ")
                                current.evidence.forEach { Text(it.contentMasked); RiskBadge(it.analysis.risk) }
                            }
                            Spacer(Modifier.height(12.dp))
                            PrimaryAction("Chia sẻ cảnh báo") {go("share")}
                            SecondaryAction("Bổ sung dữ kiện") {appendId=current.caseId;appendRevision=current.revision;draft="";go("append")}
                            SecondaryAction("Xác minh qua số đã lưu") {
                                error = null
                                try {
                                    contactPicker.launch(Intent(Intent.ACTION_PICK).apply {
                                        type = ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE
                                    })
                                } catch (_: android.content.ActivityNotFoundException) {
                                    error = "Không có bộ chọn liên hệ. Hãy tự mở bàn phím gọi."
                                }
                            }
                            Hint("Chọn số bạn đã lưu từ trước, không dùng số trong tin nhắn. Bạn quyết định có gọi hay không.")
                            SecondaryAction("Mở bàn phím gọi") {
                                try { context.startActivity(Intent(Intent.ACTION_DIAL)) }
                                catch (_: android.content.ActivityNotFoundException) {
                                    error = "Hãy dùng thiết bị khác gọi số người thân đã lưu."
                                }
                            }
                            TextButton(onClick={deleteTarget=current.caseId}) {Text("Xóa hồ sơ",color=MaterialTheme.colorScheme.error)}
                        }
                    }
                    "append" -> {
                        PageTitle("Cùng một sự việc?","Chỉ ghép dữ kiện thuộc cùng một cuộc trao đổi.")
                        Panel {
                            Text("DỮ KIỆN ĐÃ CÓ",fontSize=11.sp,color=UthMuted)
                            Text(case?.summary.orEmpty())
                        }
                        OutlinedTextField(draft,{draft=it},Modifier.fillMaxWidth(),minLines=5,
                            label={Text("Nội dung bổ sung")},enabled=!running)
                        Hint("Kết quả mới sẽ cập nhật hồ sơ đang mở. Dữ kiện cũ vẫn được giữ lại.")
                        PrimaryAction(if(running) "Đang phân tích…" else "Ghép và kiểm tra lại") {analyze()}
                        SecondaryAction("Hủy") {if(!running) {appendId=null;appendRevision=null;go("case")}}
                    }
                    "share" -> {
                        PageTitle("Nhắc người thân","Xem lại lời nhắn trước khi chia sẻ.")
                        Panel { Brand(); SectionTitle("Cẩn thận với tin nhắn giả mạo"); Text(SHARE_TEXT,color=UthMuted) }
                        Hint("Chỉ chia sẻ lời nhắc chung. Bạn sẽ chọn người nhận và xác nhận gửi trong ứng dụng tiếp theo.",true)
                        PrimaryAction("Chọn ứng dụng chia sẻ") {
                            try {
                                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                                    type="text/plain";putExtra(Intent.EXTRA_TEXT,SHARE_TEXT)
                                },"Chia sẻ cảnh báo"))
                            } catch(_: android.content.ActivityNotFoundException) {error="Chưa có ứng dụng hỗ trợ chia sẻ."}
                        }
                        SecondaryAction("Hủy") {back()}
                    }
                    "assistant" -> ProtectionAssistant(services)
                    "protect" -> {
                        DeliveryStatus()
                        Hero(if(protection.canReceiveSms) "ĐÃ BẬT KIỂM TRA SMS" else "KIỂM TRA TỰ ĐỘNG",
                            if(protection.canReceiveSms) {if(protection.canNotify) "Đang bảo vệ" else "Chỉ xem trong ứng dụng"} else "Nhận SMS mới",
                            smsNotice(protection.canReceiveSms, protection.canNotify))
                        if (!protection.autoEnabled || !protection.smsGranted) {
                            PrimaryAction(if (!protection.autoEnabled) "Bật bảo vệ SMS" else "Cấp quyền nhận SMS") {
                                permissions.setAutoEnabled(true)
                                if (!protection.smsGranted) permissions.requestSmsPermission()
                            }
                        } else if (!protection.canNotify) {
                            PrimaryAction(if (protection.inAppOnly) "Tắt yên lặng và bật thông báo" else "Bật thông báo") {
                                permissions.requestNotificationPermission()
                            }
                        } else SmsTestButton(app)
                        SmsJobSummary(jobs)
                        if (protection.canReceiveSms) ProtectionTrace.sms.Status("SMS")
                        SectionTitle("Khi bạn bật bảo vệ")
                        MenuRow("Nhận tin mới qua Android","Cần quyền nhận SMS trên thiết bị.",R.drawable.uth_message) {go("permission")}
                        MenuRow("Phân tích trên điện thoại","Dữ liệu nhạy cảm được che trước khi lưu.",R.drawable.uth_shield) {go("privacy")}
                        MenuRow("Xem cảnh báo","SMS nguy cơ cao được báo khi có quyền thông báo.",R.drawable.uth_bell) {go("notify")}
                        if(protection.autoEnabled) {
                            Hint("Quyền SMS: "+(if(protection.smsGranted) "Đã cho phép" else "Chưa cấp")+
                                "\nThông báo: "+(if(protection.canNotify) "Đã cho phép" else "Đang hạn chế"))
                            SecondaryAction("Tắt bảo vệ SMS") {permissions.setAutoEnabled(false)}
                            if(!protection.smsGranted) TextButton(onClick=permissions::openAppSettings) { Text("Mở quyền Android nếu đã từ chối") }
                        }
                        SecondaryAction("Quay lại") {go(root)}
                    }
                    "permission" -> {
                        Panel {
                            Box(Modifier.align(Alignment.CenterHorizontally).padding(10.dp)) {Glyph(R.drawable.uth_message,UthBlue,38)}
                            PageTitle("Cho phép AntiScam UTH nhận SMS mới?","SMS mới sẽ được kiểm tra trên máy khi bật bảo vệ.")
                            HorizontalDivider(color=UthLine)
                            PrimaryAction(if(protection.smsGranted) "Đã cấp quyền · Tiếp tục" else "Cho phép") {
                                permissions.setAutoEnabled(true)
                                if(protection.smsGranted) go("notify") else permissions.requestSmsPermission()
                            }
                            SecondaryAction("Không cho phép") {go("protect")}
                        }
                        TextButton(onClick=permissions::openAppSettings) {Text("Mở cài đặt quyền Android")}
                        Hint("Đồng bộ tin cũ được bật riêng trong Hộp thư đồng bộ.")
                    }
                    "notify" -> {
                        PageTitle("Nhận cảnh báo theo cách nào?", "Tin nhắn bình thường không tạo thông báo. SMS cần xem lại nằm ở tab Cảnh báo.")
                        DeliveryStatus()
                        Hint(smsNotice(protection.canReceiveSms, protection.canNotify), protection.canPostSmsAlert)
                        Panel {
                            SectionTitle("Chỉ xem trong ứng dụng")
                            Text("Không hiện thông báo bên ngoài, kể cả với SMS nguy cơ cao. Bạn cần tự mở tab Cảnh báo.", color=UthMuted)
                            if (protection.inAppOnly) {
                                Hint("Đang dùng chế độ yên lặng", true)
                                SecondaryAction("Tắt chế độ yên lặng") { permissions.setInAppOnly(false) }
                            }
                            else SecondaryAction("Bật chế độ yên lặng") {
                                permissions.setInAppOnly(true)
                            }
                        }
                        Panel {
                            SectionTitle("Báo khi có nguy cơ cao")
                            Text("Tin nhắn từ số quen vẫn được kiểm tra. Ứng dụng có thể cảnh báo nhầm.", color=UthMuted)
                            if (!protection.canPostSmsAlert) PrimaryAction(if(protection.canReceiveSms) "Bật thông báo" else "Thiết lập bảo vệ SMS") {
                                if(protection.canReceiveSms) permissions.requestNotificationPermission()
                                else go("permission")
                            }
                        }
                        TextButton(onClick=permissions::openNotificationSettings) {Text("Cài đặt thông báo Android")}
                    }
                    "samples" -> {
                        PageTitle("Bạn muốn thử gì?","Chọn một tình huống mẫu để đưa vào ô kiểm tra.")
                        listOf("Tin nhắn xin mã OTP" to "Tài khoản sẽ bị khóa trong 5 phút. Gửi mã OTP ngay để xác minh danh tính.",
                            "Liên kết lạ" to "Xác thực ngay để tránh khóa tài khoản tại https://xac-minh.example/kiem-tra",
                            "Số điện thoại" to "09xx xxx xxx",
                            "Tin nhắn thông thường" to "Chiều nay nhóm mình học ở thư viện lúc 3 giờ nhé.").forEach { (title,value) ->
                            MenuRow(title,value,R.drawable.uth_message) {openQuickCheck(value)}
                        }
                        MenuRow("Ảnh QR chuyển khoản","Đối chiếu khoản đặt cọc · Mẫu",R.drawable.uth_qr) {go("qr")}
                        SecondaryAction("Hủy") {go("check")}
                    }
                    "gallery_picker" -> {
                        PageTitle("Thêm ảnh QR", "Chọn một ảnh QR từ thư viện trên điện thoại.")
                        Hint("Android sẽ mở trình chọn ảnh hệ thống. Ứng dụng không cần quyền camera cho thao tác này.")
                        SecondaryAction("Quay lại màn quét") { go("qr_camera") }
                    }
                    "qr_sources" -> {
                        PageTitle("Thêm ảnh QR", "Dùng ảnh có sẵn hoặc camera để quét mã QR.")
                        Panel {
                            Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Glyph(R.drawable.uth_qr, UthBlue, 46)
                                Spacer(Modifier.height(12.dp))
                                Text("Thêm ảnh QR từ điện thoại", fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(6.dp))
                                Hint("Ảnh sẽ được đọc để xác nhận thông tin trước khi kiểm tra.")
                            }
                        }
                        PrimaryAction("Chọn ảnh QR") { galleryPicker.launch("image/*") }
                        SecondaryAction("Mở camera quét QR") { openCamera() }
                    }
                    "qr_camera" -> {
                        if (!cameraReady) PrimaryAction("Cấp quyền camera") { openCamera() }
                        PageTitle("Quét QR bằng camera", "Đưa điện thoại ổn định để mã nằm trọn trong khung.")
                        Box(Modifier.size(224.dp).align(Alignment.CenterHorizontally).background(Color(0xFF071827), RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
                            if (cameraReady) EmbeddedCameraPreview(Modifier.fillMaxSize(),
                                { capture = it }, { bytes, w, h -> decodeQr { readQrFrame(bytes, w, h) } })
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Glyph(R.drawable.uth_camera, Color(0xFF36B5FF), 48)
                                Spacer(Modifier.height(10.dp))
                                Box(Modifier.size(210.dp).background(Color.Transparent, RoundedCornerShape(18.dp)).border(2.dp, Color(0xFF36B5FF), RoundedCornerShape(18.dp)))
                                Spacer(Modifier.height(14.dp))
                                Text("Hướng camera vào mã QR", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Hint("Mã QR chỉ được phân tích sau khi bạn xác nhận.")
                        PrimaryAction("Quét mã QR") { openCamera() }
                        SecondaryAction("Thêm từ ảnh") { go("qr_sources") }
                    }
                    "qr" -> {
                        Image(
                            painter = painterResource(R.drawable.uth_qr_sample),
                            contentDescription = "Mã QR chuyển khoản mẫu",
                            modifier = Modifier.fillMaxWidth().height(220.dp)
                        )
                        PageTitle("Xác nhận thông tin","Mẫu QR chuyển khoản để xem luồng kiểm tra.")
                        Panel {
                            SectionTitle("QR chuyển khoản")
                            Text("Người nhận · NGUYEN V. A.")
                            Text("Tài khoản · •••• 2684")
                            Text("Số tiền · 500.000 đ")
                            Text("Nội dung · Đặt cọc")
                        }
                        Hint("Bản này hiển thị thông tin QR mẫu. Chức năng đọc ảnh QR từ thư viện chưa được tích hợp.")
                        PrimaryAction("Kiểm tra thông tin mẫu") {
                            draft="Yêu cầu chuyển khoản 500.000 đ để đặt cọc cho NGUYEN V. A. Cần đối chiếu thông tin người nhận."
                            appendId=null;appendRevision=null;go("check");root="check"
                        }
                        SecondaryAction("Hủy") {go("check")}
                    }
                    "help" -> {
                        PageTitle("Bạn muốn kiểm tra gì?","Chọn cách phù hợp với nội dung bạn nhận được.")
                        MenuRow("Tin nhắn hoặc đường dẫn","Sao chép nội dung rồi chọn Dán nội dung.",R.drawable.uth_message) {openQuickCheck()}
                        MenuRow("Số điện thoại","Bổ sung nội dung trao đổi để có thêm dữ kiện.",R.drawable.uth_info) {openQuickCheck()}
                        MenuRow("Quét mã QR","Dùng camera hoặc chọn ảnh có sẵn.",R.drawable.uth_qr) {go("qr")}
                        DeepfakeTools { advanced(channel=it) }
                        Hint("Chọn Giám khảo nếu đang dùng phiên thử. App chỉ kiểm tra tệp hoặc đoạn ghi âm bạn chọn, không nghe lén cuộc gọi.")
                        OtherTools { if(it=="zalo") advanced("zalo") else advanced(channel=it) }
                        Hint("Hãy kiểm tra qua kênh chính thức trước khi hành động.",true)
                        PrimaryAction("Thử với tin nhắn mẫu") {go("samples")}
                    }
                    "privacy" -> {
                        PageTitle("Bạn quyết định chia sẻ gì","Kiểm tra thủ công chỉ xử lý nội dung bạn nhập.")
                        Hero("KIỂM TRA THỦ CÔNG","Chọn nội dung","Dữ liệu được phân tích trên thiết bị.")
                        Hint("Phân tích nâng cao chỉ gửi dữ liệu tới máy chủ khi bạn xác nhận. Mã cảnh báo được giữ tối đa 24 giờ trong danh sách sự cố.")
                        MenuRow("Quyền nhận SMS","Áp dụng cho SMS mới khi bật bảo vệ.",R.drawable.uth_message) {go("permission")}
                        MenuRow("Bảo vệ Zalo","Chỉ lọc phần xem trước của thông báo mới nếu bạn bật.",R.drawable.uth_message) {advanced("zalo")}
                        Hint("Bộ lọc tự động chạy trên máy. Nếu bạn chọn hỏi Gemini, ứng dụng chỉ gửi loại dấu hiệu đã liệt kê, không gửi nội dung, tên miền hay người nhắn.")
                        Hint("Hộp thư đồng bộ đọc SMS cũ sau khi bạn cấp quyền đọc SMS. Dữ kiện trong hồ sơ được che thông tin nhạy cảm.")
                        Hint("Bạn có thể xóa các hồ sơ đã lưu trong mục Lịch sử.",true)
                        SecondaryAction("Xem cách kiểm tra") {go("help")}
                    }
                    "appearance" -> {
                        PageTitle("Xem thử giao diện","So sánh độ tương phản của thẻ cảnh báo.")
                        Surface(color=if(darkPreview) Color(0xFF10213E) else Color.White,shape=RoundedCornerShape(20.dp)) {
                            Column(Modifier.fillMaxWidth().padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                                Text("AntiScam UTH",color=if(darkPreview) Color.White else Color(0xFF10213E),fontWeight=FontWeight.Bold)
                                RiskBadge(Risk.HIGH)
                                Text("Không gửi mã OTP",color=if(darkPreview) Color.White else Color(0xFF10213E),fontWeight=FontWeight.Bold)
                                Text("Có người yêu cầu cung cấp mã xác thực qua tin nhắn.",color=if(darkPreview) Color(0xFFC6D6EC) else UthMuted)
                            }
                        }
                        Hint("Thay đổi áp dụng cho khung xem thử trên màn hình này.")
                        PrimaryAction(if(darkPreview) "Xem nền sáng" else "Xem nền tối") {darkPreview=!darkPreview}
                        SecondaryAction("Về cài đặt") {go("settings");root="settings"}
                    }
                    "news" -> {
                        PublicNews(compact = false)
                        MenuRow("Bộ Công an","Mở cổng thông tin chính thức",R.drawable.uth_link) {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://bocongan.gov.vn")))
                            } catch(_: android.content.ActivityNotFoundException) {
                                error="Thiết bị chưa có ứng dụng mở trang web."
                            }
                        }
                    }
                    "about" -> {
                        Hero("PHANTOM UTH","AntiScam UTH","Kiểm tra trước khi tin.")
                        PageTitle("Kiểm tra trước khi tin.","Dán nội dung để xem dấu hiệu đáng ngờ và cách xác minh.")
                        Hint("Dùng ngay không cần tài khoản. Cấp quyền SMS khi bạn muốn kiểm tra tự động.",true)
                        PrimaryAction("Bắt đầu kiểm tra") {openQuickCheck("")}
                        SecondaryAction("Xem cách sử dụng") {go("help")}
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
    deleteTarget?.let { target ->
        AlertDialog(onDismissRequest={deleteTarget=null},title={Text("Xóa dữ liệu kiểm tra?")},
            text={Text(if(target=="all") "Xóa các hồ sơ, cảnh báo và tác vụ đã lưu." else "Xóa hồ sơ này cùng cảnh báo liên quan.")},
            confirmButton={TextButton(onClick={
                deleteTarget=null
                scope.launch {
                    try {
                        if(target=="all") services.deleteAll() else services.deleteCase(target)
                        selectedId=null
                        openHistory()
                    } catch(e:CancellationException) {throw e}
                    catch(_:Exception) {error="Không thể xóa dữ liệu. Vui lòng thử lại."}
                }
            }) {Text("Xóa")}},dismissButton={TextButton(onClick={deleteTarget=null}) {Text("Hủy")}})
    }
}

@Composable
private fun EmbeddedCameraPreview(modifier: Modifier, bind: ((() -> Unit)?) -> Unit,
                                  frame: (ByteArray, Int, Int) -> Unit) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            SurfaceView(context).also { view ->
                view.holder.addCallback(object : SurfaceHolder.Callback {
                    private var camera: Camera? = null
                    override fun surfaceCreated(holder: SurfaceHolder) {
                        try {
                            camera = Camera.open()
                            camera?.setDisplayOrientation(90)
                            camera?.setPreviewDisplay(holder)
                            camera?.startPreview()
                            bind {
                                camera?.setOneShotPreviewCallback { bytes, cam ->
                                    val size = cam.parameters.previewSize
                                    if (bytes != null) frame(bytes.copyOf(), size.width, size.height)
                                }
                            }
                        } catch (_: Exception) {
                            camera?.release()
                            camera = null
                        }
                    }
                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                        bind(null)
                        camera?.stopPreview()
                        camera?.release()
                        camera = null
                    }
                })
            }
        }
    )
}

@Composable
internal fun SectionTitle(text: String) {
    Text(text,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
}

@Composable
internal fun PageTitle(title: String, subtitle: String) {
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Text(title,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
        Text(subtitle,color=UthMuted,style=MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun CaseTile(risk: Risk,summary: String,time: Long,unseen: Boolean,onClick: () -> Unit) {
    Surface(onClick=onClick,modifier=Modifier.fillMaxWidth(),color=Color.White,shape=RoundedCornerShape(18.dp),
        border=androidx.compose.foundation.BorderStroke(1.dp,UthLine)) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                RiskBadge(risk)
                if(unseen) Text("Chưa xem",color=UthBlue,fontSize=11.sp)
            }
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(summary,Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
                Text(" ›",color=UthMuted,fontSize=22.sp)
            }
            Text(SimpleDateFormat("dd/MM/yyyy · HH:mm",Locale("vi","VN")).format(Date(time)),color=UthMuted,fontSize=12.sp)
        }
    }
}

