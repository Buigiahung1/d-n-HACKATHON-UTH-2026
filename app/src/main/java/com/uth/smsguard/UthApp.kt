package com.uth.smsguard

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.core.content.ContextCompat
import com.uth.smsguard.kim.JobState
import com.uth.smsguard.platform.permissions.PermissionController
import com.uth.smsguard.qr.QrDecodeResult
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UthApp(app: SmsGuardApplication, permissions: PermissionController,
    notificationId: String?, consumeNotification: (String) -> Unit,
    onLogout: () -> Unit,
    feed: RiskFeedViewModel = viewModel()) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val services = app.kimServices
    val protection by permissions.state.collectAsStateWithLifecycle()
    val inbox by feed.inbox.collectAsStateWithLifecycle()
    val history by feed.history.collectAsStateWithLifecycle()
    val jobs by feed.jobs.collectAsStateWithLifecycle()
    val feedError by feed.error.collectAsStateWithLifecycle()
    var route by rememberSaveable { mutableStateOf("check") }
    var root by rememberSaveable { mutableStateOf("check") }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var draft by rememberSaveable { mutableStateOf("") }
    var appendId by rememberSaveable { mutableStateOf<String?>(null) }
    var appendRevision by rememberSaveable { mutableStateOf<Long?>(null) }
    var highOnly by rememberSaveable { mutableStateOf(false) }
    var running by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var cameraReady by rememberSaveable { mutableStateOf(false) }
    var qrPreview by remember { mutableStateOf<QrDecodeResult.Ready?>(null) }
    var qrSource by rememberSaveable { mutableStateOf("") }
    var readingQr by remember { mutableStateOf(false) }
    fun receiveQr(result: QrDecodeResult, source: String) {
        when (result) {
            is QrDecodeResult.Ready -> {
                qrPreview = result
                qrSource = source
                route = "qr_result"
                error = null
            }
            QrDecodeResult.Error.MULTIPLE_CODES -> error = "Hãy chọn ảnh chỉ chứa một mã QR."
            QrDecodeResult.Error.QR_NOT_FOUND -> error = "Không tìm thấy mã QR đọc được trong ảnh."
            else -> error = "Không đọc được nội dung QR. Hãy thử lại."
        }
    }
    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            qrPreview = null
            error = null
            readingQr = true
            scope.launch {
                try {
                    val result = services.qr.decode(uri)
                    if (route == "gallery_picker") {
                        receiveQr(result, "Ảnh đã chọn")
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { error = "Không đọc được ảnh. Hãy chọn lại ảnh khác." }
                finally { readingQr = false }
            }
        }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        cameraReady = granted
        if (granted) route = "qr_camera"
        if (!granted) error = "Ứng dụng cần quyền camera để quét mã QR. Hãy bật quyền trong Cài đặt Android."
    }
    fun openCamera() {
        qrPreview = null
        error = null
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            cameraReady = true
            route = "qr_camera"
        } else cameraPermission.launch(Manifest.permission.CAMERA)
    }
    var deleteTarget by remember { mutableStateOf<String?>(null) }
    var darkPreview by rememberSaveable { mutableStateOf(false) }
    val flow = remember(selectedId) { selectedId?.let(services::observeCase) ?: flowOf<CaseFile?>(null) }
    val case by flow.collectAsStateWithLifecycle(initialValue=null)
    fun go(destination: String) {
        route = destination
        error = null
    }
    fun openCase(id: String) { selectedId=id; feed.markSeen(id); go("case") }
    fun openHistory() { root="history"; go("history") }
    fun resetInput() { appendId=null; appendRevision=null; draft=""; root="check"; go("check") }
    fun analyze(qr: QrDecodeResult.Ready? = null) {
        if ((qr == null && draft.isBlank()) || running) return
        val payload = draft
        val target = appendId
        val revision = appendRevision
        running=true
        error=null
        scope.launch {
            try {
                val result=withContext(Dispatchers.IO) {
                    if (qr != null) services.qr.submitConfirmed(qr, target, revision)
                    else services.coordinator.submit(SubmitRequest(Source.MANUAL,payload,target,revision))
                }
                when(result) {
                    is SubmitResult.Completed -> {
                        selectedId=result.caseId
                        qrPreview=null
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
    val roots=listOf("check","alerts","history","settings")
    fun back() {
        if(route=="qr_result") { qrPreview=null; go("qr") }
        else if(route in listOf("qr", "qr_sources", "qr_camera", "gallery_picker") && appendId!=null) go("append")
        else if(route=="share" || route=="append") go("case")
        else if(route=="case") go(root)
        else go(root)
    }
    BackHandler(enabled=route !in roots) { if(!running) back() }
    val titles=mapOf("case" to "Kết quả phân tích","share" to "Xem trước cảnh báo",
        "protect" to "Bảo vệ SMS","permission" to "Quyền truy cập","notify" to "Thông báo",
        "samples" to "Bạn muốn check thông tin gì?","qr" to "Kiểm tra ảnh QR","append" to "Bổ sung dữ kiện",
        "qr_result" to "Xác nhận mã QR", "qr_camera" to "Quét QR", "gallery_picker" to "Chọn ảnh QR",
        "help" to "Hướng dẫn sử dụng","privacy" to "Quyền riêng tư","appearance" to "Giao diện",
        "news" to "Bản tin phòng tránh","about" to "AntiScam UTH",
        "zalo_connect" to "Kết nối với Zalo")
    val navLabels=listOf("Kiểm tra","Cảnh báo","Lịch sử","Cài đặt")
    val navIcons=listOf(R.drawable.uth_home,R.drawable.uth_bell,R.drawable.uth_clock,R.drawable.uth_settings)
    Scaffold(containerColor=MaterialTheme.colorScheme.background,
        topBar={
            if(route !in roots) CenterAlignedTopAppBar(title={Text(titles[route] ?: "",fontSize=18.sp,fontWeight=FontWeight.SemiBold)},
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
            Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
                .imePadding().verticalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=12.dp),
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
                        Hero(if(protection.canReceiveSms) "BẢO VỆ SMS ĐANG BẬT" else "BẢO VỆ SMS ĐANG TẮT",
                            if(protection.canReceiveSms) "Tự động kiểm tra" else "","",
                            if(protection.canReceiveSms) "Quản lý bảo vệ  ›" else "Bật bảo vệ SMS  ›") { go("protect") }
                        SectionTitle("Kiểm tra nhanh")
                        Panel {
                            OutlinedTextField(draft,{draft=it},Modifier.fillMaxWidth(),minLines=3,
                                placeholder={Text("Nhập hoặc Dán Url vào đây để kiểm tra..")},
                                enabled=!running,colors=OutlinedTextFieldDefaults.colors(
                                    unfocusedBorderColor=Color.Transparent,focusedBorderColor=Color.Transparent))
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                                TextButton(onClick={draft=clipboard.getText()?.text.orEmpty()},enabled=!running) { Text("Dán") }
                                if(draft.isBlank()) TextButton(onClick={go("qr")}) { Glyph(R.drawable.uth_qr,UthBlue); Text(" Ảnh QR") }
                                else TextButton(onClick={draft=""},enabled=!running) { Text("Xóa nội dung") }
                            }
                        }
                        if(draft.isBlank()) PrimaryAction("Bạn muốn check thông tin gì?") { go("samples") }
                        else PrimaryAction(if(running) "Đang phân tích…" else "Phân tích ngay") { analyze() }
                        Row(Modifier.align(Alignment.CenterHorizontally),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            Glyph(R.drawable.uth_shield,Color(0xFF087561),16)
                            Text("Nội dung được xử lý trên thiết bị",fontSize=12.sp,color=UthMuted)
                        }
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
                    "alerts" -> {
                        PageTitle("Cảnh báo","Xem những SMS có dấu hiệu đáng ngờ.")
                        if(inbox.isEmpty()) Hint("Chưa có cảnh báo được lưu.")
                        if(inbox.any{!it.seen}) SectionTitle("CẦN XEM TRƯỚC")
                        inbox.filter{!it.seen}.forEach { CaseTile(it.risk,it.summary,it.updatedAtMillis,true) {openCase(it.caseId)} }
                        if(inbox.any{it.seen}) SectionTitle("TRƯỚC ĐÓ")
                        inbox.filter{it.seen}.forEach { CaseTile(it.risk,it.summary,it.updatedAtMillis,false) {openCase(it.caseId)} }
                        Hint("Khi tắt thông báo Android, bạn vẫn có thể xem cảnh báo đã lưu tại đây.")
                        jobs.filter{it.state!=JobState.DONE}.forEach { job ->
                            Panel {
                                Text("Xử lý SMS · "+when(job.state) {
                                    JobState.FAILED -> "Cần thử lại"
                                    JobState.RUNNING -> "Đang phân tích"
                                    else -> "Đang chờ"
                                })
                                if(job.state==JobState.FAILED) TextButton(onClick={feed.retryFailedJob(job.eventKey)}) {Text("Thử lại")}
                            }
                        }
                    }
                    "history" -> {
                        PageTitle("Lịch sử","Hồ sơ đã kiểm tra trên thiết bị này.")
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            FilterChip(!highOnly,{highOnly=false},label={Text("Tất cả")})
                            FilterChip(highOnly,{highOnly=true},label={Text("Nguy cơ cao")})
                        }
                        val visible=if(highOnly) history.filter{it.risk==Risk.HIGH} else history
                        if(visible.isEmpty()) Hint("Chưa có hồ sơ trong danh sách này.")
                        visible.forEach { CaseTile(it.risk,it.summary,it.updatedAtMillis,false) {openCase(it.caseId)} }
                        MenuRow("Hộp thư đồng bộ","SMS cũ và thông báo ứng dụng",R.drawable.uth_message) {
                            context.startActivity(Intent(context,OfficialInboxActivity::class.java))
                        }
                        if(history.isNotEmpty()) TextButton(onClick={deleteTarget="all"}) { Text("Xóa dữ liệu kiểm tra",color=MaterialTheme.colorScheme.error) }
                    }
                    "settings" -> {
                        PageTitle("Cài đặt")
                        MenuRow("Bảo vệ tự động",if(protection.canReceiveSms) "Đang bật · Quản lý quyền" else "Đang tắt · Nhấn để thiết lập",R.drawable.uth_shield) {go("protect")}
                        MenuRow("Kết nối với Zalo","Mở Zalo để quét mã đăng nhập của bot trên máy tính",R.drawable.uth_link) {go("zalo_connect")}
                        MenuRow("Hộp thư đồng bộ","Đọc lịch sử SMS và quản lý nguồn",R.drawable.uth_message) {
                            context.startActivity(Intent(context,OfficialInboxActivity::class.java))
                        }
                        SectionTitle("TÌM HIỂU THÊM")
                        MenuRow("Hướng dẫn sử dụng","Cách dùng các tính năng của ứng dụng",R.drawable.uth_info) {go("help")}
                        MenuRow("Bản tin phòng tránh","Nguồn chính thức",R.drawable.uth_link) {go("news")}
                        MenuRow("Giới thiệu AntiScam UTH","PhanTom UTH",R.drawable.uth_home) {go("about")}
                        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            OutlinedButton({go("appearance")},Modifier.weight(1f)) {Text("Giao diện")}
                            OutlinedButton({go("privacy")},Modifier.weight(1f)) {Text("Quyền riêng tư")}
                        }
                        Spacer(Modifier.height(6.dp))
                        SecondaryAction("Đăng xuất") { onLogout() }
                    }
                    "zalo_connect" -> ZaloConnectScreen(
                        onOpenZalo = {
                            val zalo = context.packageManager.getLaunchIntentForPackage("com.zing.zalo")
                            if (zalo == null) error = "Không tìm thấy ứng dụng Zalo trên điện thoại. Hãy cài Zalo rồi thử lại."
                            else try { context.startActivity(zalo) }
                            catch (_: Exception) { error = "Không mở được Zalo. Hãy mở Zalo thủ công để quét mã đăng nhập." }
                        },
                        onBackClick = { go("settings") }
                    )
                    "case" -> {
                        val current=case
                        if(current==null) Hint("Đang tải hồ sơ. Nếu hồ sơ đã bị xóa, hãy trở lại lịch sử.")
                        else {
                            Surface(color=current.risk.tint().copy(alpha=.07f),shape=RoundedCornerShape(18.dp),
                                border=androidx.compose.foundation.BorderStroke(1.dp,current.risk.tint().copy(alpha=.2f))) {
                                Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                                    RiskBadge(current.risk)
                                    Text(current.summary,color=current.risk.tint(),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                                    current.evidence.lastOrNull()?.let { Text(it.contentMasked,color=UthMuted) }
                                }
                            }
                            SectionTitle("Vì sao có kết quả này?")
                            Panel {
                                val signals=current.evidence.flatMap{it.analysis.signals}
                                if(signals.isEmpty()) Text("Kết quả chỉ dựa trên nội dung đã cung cấp.",color=UthMuted)
                                signals.forEachIndexed { index,signal ->
                                    if(index>0) HorizontalDivider(color=UthLine)
                                    Text(signal.excerptMasked,fontWeight=FontWeight.SemiBold)
                                    Text(signal.reason,color=UthMuted)
                                }
                            }
                            SectionTitle("Bạn nên làm gì?")
                            current.verificationSteps.forEach { Text(it,color=UthMuted) }
                            if(current.evidence.size>1) Panel {
                                SectionTitle("Dữ kiện trong hồ sơ")
                                current.evidence.forEach { Text(it.contentMasked); RiskBadge(it.analysis.risk) }
                            }
                            Spacer(Modifier.height(12.dp))
                            PrimaryAction("Chia sẻ cảnh báo") {go("share")}
                            SecondaryAction("Bổ sung dữ kiện") {appendId=current.caseId;appendRevision=current.revision;draft="";go("append")}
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
                        SecondaryAction("Hủy") {go("case")}
                    }
                    "protect" -> {
                        Hero(if(protection.canReceiveSms) "ĐÃ BẬT KIỂM TRA SMS" else "KIỂM TRA TỰ ĐỘNG",
                            if(protection.canReceiveSms) {if(protection.canNotify) "Đang bảo vệ" else "Bảo vệ hạn chế"} else "Nhận SMS mới",
                            if(protection.canReceiveSms && !protection.canNotify) "Cảnh báo được lưu trong ứng dụng." else "Có thể tắt bất cứ lúc nào.")
                        SectionTitle("Khi bạn bật bảo vệ")
                        MenuRow("Nhận tin mới qua Android","Cần quyền nhận SMS trên thiết bị.",R.drawable.uth_message) {go("permission")}
                        MenuRow("Quyền nhận SMS","Áp dụng cho SMS mới khi bật bảo vệ.",R.drawable.uth_message) {go("permission")}
                        MenuRow("Xem cảnh báo","SMS nguy cơ cao được báo khi có quyền thông báo.",R.drawable.uth_bell) {go("notify")}
                        if(protection.autoEnabled) {
                            Hint("Quyền SMS: "+(if(protection.smsGranted) "Đã cho phép" else "Chưa cấp")+
                                "\nThông báo: "+(if(protection.canNotify) "Đã cho phép" else "Đang hạn chế"))
                            if(!protection.smsGranted) PrimaryAction("Cấp quyền nhận SMS") {go("permission")}
                            if(protection.smsGranted && !protection.canNotify) PrimaryAction("Bật thông báo") {go("notify")}
                            SecondaryAction("Tắt bảo vệ SMS") {permissions.setAutoEnabled(false)}
                        } else PrimaryAction("Tiếp tục cấp quyền") {go("permission")}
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
                        PageTitle("Nhận thông báo khi có SMS nguy cơ cao?","Bạn vẫn xem được cảnh báo đã lưu trong ứng dụng.")
                        PrimaryAction("Cho phép thông báo") {
                            if(protection.canReceiveSms) permissions.requestNotificationPermission()
                            else {route="permission";error="Cần bật bảo vệ và cấp quyền SMS trước."}
                        }
                        Hint(if(protection.canNotify) "Đã cho phép thông báo." else "Thông báo đang tắt hoặc bị hạn chế.",protection.canNotify)
                        SecondaryAction("Chỉ xem trong ứng dụng") {go("protect")}
                        TextButton(onClick=permissions::openNotificationSettings) {Text("Cài đặt thông báo Android")}
                    }
                    "samples" -> {
                        listOf(
                            "Tin nhắn xin mã OTP" to "Tài khoản sẽ bị khóa trong 5 phút. Gửi mã OTP ngay để xác minh danh tính.",
                            "Liên kết lạ" to "Xác thực ngay để tránh khóa tài khoản tại https://xac-minh.example/kiem-tra",
                            "Số điện thoại" to "0900000381",
                            "Tin nhắn thông thường" to "Chiều nay nhóm mình học ở thư viện lúc 3 giờ nhé.",
                        ).forEach { (title, value) ->
                            MenuRow(title, R.drawable.uth_message) {
                                draft = value
                                appendId = null
                                appendRevision = null
                                go("check")
                                root = "check"
                            }
                        }
                        MenuRow("Ảnh QR chuyển khoản",R.drawable.uth_qr) {go("qr")}
                        SecondaryAction("Hủy") {go("check")}
                    }
                    "gallery_picker" -> {
                        PageTitle("Thêm ảnh QR", "Chọn một ảnh QR từ thư viện trên điện thoại.")
                        Hint("Android sẽ mở trình chọn ảnh hệ thống. Ứng dụng không cần quyền camera cho thao tác này.")
                        if (readingQr) CircularProgressIndicator()
                        else PrimaryAction("Chọn ảnh QR") { galleryPicker.launch("image/*") }
                        SecondaryAction("Quay lại màn quét") { go("qr_camera") }
                    }
                    "qr", "qr_sources" -> {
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
                        PrimaryAction("Chọn ảnh QR") { go("gallery_picker") }
                        SecondaryAction("Mở camera quét QR") { openCamera() }
                    }
                    "qr_camera" -> {
                        if (!cameraReady) PrimaryAction("Cấp quyền camera") { openCamera() }
                        PageTitle("Quét QR bằng camera", "Đưa điện thoại ổn định để mã nằm trọn trong khung.")
                        Box(Modifier.size(224.dp).align(Alignment.CenterHorizontally).background(Color(0xFF071827), RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
                            if (cameraReady) EmbeddedCameraPreview(Modifier.fillMaxSize(),
                                onDecoded = { content ->
                                    receiveQr(services.qr.preview(content), "Camera")
                                }, onError = { error = "Không mở được camera. Hãy thử lại hoặc chọn ảnh." })
                        }
                        Hint("Camera tự đọc khi mã QR rõ nét. Nội dung không được tự mở hoặc thực hiện giao dịch.")
                        PrimaryAction("Quét mã QR") { openCamera() }
                        SecondaryAction("Thêm từ ảnh") { go("qr_sources") }
                    }
                    "qr_result" -> {
                        Surface(Modifier.fillMaxWidth(), color = Color(0xFFFFF7E5), shape = RoundedCornerShape(18.dp)) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Chưa đủ thông tin", color = Color(0xFF7D4A0A), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("Chưa có nguồn dữ liệu tố cáo để đối chiếu mã QR này. Không thể kết luận an toàn hoặc đã bị tố cáo.", color = Color(0xFF735F43))
                            }
                        }
                        SectionTitle("Nội dung QR đã đọc")
                        Panel {
                            Text(qrPreview?.previewText ?: "Hãy chọn lại mã QR", fontWeight = FontWeight.SemiBold)
                            Text(qrSource, color = UthMuted, fontSize = 13.sp)
                        }
                        Hint("Nội dung trên được đọc trực tiếp từ mã QR, chưa được xác thực. Hãy xác minh người nhận qua kênh chính thức trước khi giao dịch.")
                        val ready = qrPreview
                        if (running) CircularProgressIndicator()
                        else if (ready != null) PrimaryAction("Xác nhận kiểm tra") { analyze(ready) }
                        SecondaryAction("Quét mã khác") { qrPreview = null; go("qr_camera") }
                        SecondaryAction("Về kiểm tra") { resetInput() }
                    }
                    "help" -> {
                        PageTitle("Hướng dẫn sử dụng","Chọn tính năng bạn cần và làm theo các bước bên dưới.")
                        listOf(
                            "1. Kiểm tra nội dung" to "Ở mục Kiểm tra, nhập nội dung hoặc sao chép rồi nhấn Dán. Nhấn nút kiểm tra để xem kết quả và hướng dẫn xử lý.",
                            "2. Đọc mã QR" to "Nhấn Ảnh QR, chọn ảnh trong thư viện hoặc mở camera. Nếu dùng camera, hãy cấp quyền và đặt mã trong khung. App đọc nội dung QR; bạn cần xác minh người nhận trước khi chuyển tiền.",
                            "3. Hiểu kết quả" to "Đọc mức cảnh báo, lý do và các bước đề xuất. Khi chưa đủ thông tin, hãy kiểm tra thêm qua kênh chính thức. Kết quả không bảo đảm một nội dung an toàn.",
                            "4. Thử tình huống mẫu" to "Nhấn Bạn muốn check thông tin gì?, chọn Tin nhắn xin mã OTP hoặc Liên kết lạ để điền nội dung thử. Bạn cũng có thể chọn Ảnh QR chuyển khoản.",
                            "5. Bật bảo vệ SMS" to "Vào Cài đặt → Bảo vệ tự động, chủ động bật và cấp quyền nhận SMS. Kiểm tra trạng thái đang bật hoặc đang tắt. Cấp thêm quyền thông báo nếu muốn nhận cảnh báo trên điện thoại.",
                            "6. Xem cảnh báo và lịch sử" to "Mở Cảnh báo để xem các trường hợp cần chú ý. Mở Lịch sử để xem lại hồ sơ, lọc nguy cơ cao hoặc mở chi tiết. Bạn có thể bổ sung dữ kiện và xóa hồ sơ không cần giữ.",
                            "7. Đồng bộ hộp thư" to "Vào Cài đặt → Hộp thư đồng bộ, nhấn Đồng bộ và cấp quyền đọc SMS nếu được hỏi. Trong Cài đặt đồng bộ, bạn có thể quản lý SMS cũ và quyền nhận thông báo từ VNeID, VssID.",
                            "8. Xóa tin đã đồng bộ" to "Nhấn Xóa tin nhắn dưới tin cần bỏ, rồi xác nhận Xóa. Tin bị xóa khỏi hộp thư đồng bộ và được ghi nhớ để không nhập lại. Xóa hộp thư đồng bộ sẽ xóa toàn bộ bản sao; SMS gốc trên điện thoại vẫn còn.",
                            "9. Đọc tin phòng tránh" to "Vuốt ngang các thẻ trong Tin Tức, Cảnh Giác ở màn hình đăng nhập. Nhấn một thẻ để mở bài báo gốc. Mục Bản tin phòng tránh trong Cài đặt cung cấp thêm thông tin.",
                            "10. Tài khoản" to "Dùng Tạo tài khoản để đăng ký, rồi đăng nhập. Nếu quên mật khẩu, chọn Quên mật khẩu? và làm theo biểu mẫu. Phiên đăng nhập được giữ khi đóng app; chọn Đăng xuất trong Cài đặt khi cần thoát tài khoản.",
                            "11. Kết nối với Zalo" to "Chạy bot trên máy tính để hiện mã QR đăng nhập. Chủ tài khoản mở Zalo trên điện thoại, quét mã đó và xác nhận đăng nhập. Kiểm tra trạng thái tại cửa sổ bot. Mã QR hồ sơ cá nhân không cấp quyền đọc tin nhắn.",
                            "12. Các mục cài đặt khác" to "Giới thiệu hiển thị thông tin đơn vị phát triển. Quyền riêng tư giải thích việc xử lý dữ liệu. Giao diện cho phép xem thử cách hiển thị thẻ cảnh báo."
                        ).forEach { (title, body) ->
                            Panel {
                                Text(title, fontWeight=FontWeight.Bold)
                                Text(body, style=MaterialTheme.typography.bodyMedium)
                            }
                        }
                        Hint("Khi nghi ngờ lừa đảo: dừng chuyển tiền, không cung cấp mật khẩu hoặc mã OTP và liên hệ đơn vị liên quan qua kênh chính thức.",true)
                    }
                    "privacy" -> {
                        PageTitle("Bạn quyết định chia sẻ gì","Kiểm tra thủ công chỉ xử lý nội dung bạn nhập.")
                        Hero("KIỂM TRA THỦ CÔNG","Chọn nội dung","Dữ liệu được phân tích trên thiết bị.")
                        MenuRow("Quyền nhận SMS","Áp dụng cho SMS mới khi bật bảo vệ.",R.drawable.uth_message) {go("permission")}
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
                        Hero("NGUỒN CHÍNH THỨC","Thủ đoạn cần lưu ý","Tra cứu bản tin từ cơ quan chức năng.")
                        Hint("Ứng dụng mở trang nguồn bằng trình duyệt. Ngày và nội dung cập nhật nằm trên trang nguồn.")
                        MenuRow("Bộ Công an","Mở cổng thông tin chính thức",R.drawable.uth_link) {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://bocongan.gov.vn")))
                            } catch(_: android.content.ActivityNotFoundException) {
                                error="Thiết bị chưa có ứng dụng mở trang web."
                            }
                        }
                    }
                    "about" -> {
                        PageTitle("Giới thiệu")
                        PartnerSection("Đơn vị phát triển , Vận hành") {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Text("PhanTom",fontSize=20.sp,fontWeight=FontWeight.Bold,color=Color(0xFF10213E))
                                Text("UTH",fontSize=20.sp,fontWeight=FontWeight.Bold,color=Color(0xFF087561))
                            }
                        }
                        PartnerSection("Đơn vị cung cấp dữ liệu") {
                            Image(painterResource(R.drawable.logo_bo_cong_an),contentDescription="Logo Bộ Công an",
                                modifier=Modifier.size(64.dp),contentScale=ContentScale.Fit)
                            Text("BỘ CÔNG AN",fontWeight=FontWeight.Bold,color=Color(0xFF10213E))
                        }
                        PartnerSection("Đối tác công nghệ") {
                            Image(painterResource(R.drawable.logo_zalo),contentDescription="Logo Zalo",
                                modifier=Modifier.fillMaxWidth(.72f).height(52.dp),contentScale=ContentScale.Fit)
                        }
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
private fun SectionTitle(text: String) {
    Text(text,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
}

@Composable
private fun PageTitle(title: String, subtitle: String? = null) {
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Text(title,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
        if (!subtitle.isNullOrBlank()) Text(subtitle,color=UthMuted,style=MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PartnerSection(title: String, logo: @Composable () -> Unit) {
    Surface(modifier=Modifier.fillMaxWidth(),color=Color.White,shape=RoundedCornerShape(18.dp),
        border=androidx.compose.foundation.BorderStroke(1.dp,UthLine)) {
        Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(9.dp),
            horizontalAlignment=Alignment.CenterHorizontally) {
            Text(title,modifier=Modifier.fillMaxWidth(),fontWeight=FontWeight.SemiBold,color=Color(0xFF10213E))
            logo()
        }
    }
}

@Composable
private fun CaseTile(risk: Risk,summary: String,time: Long,unseen: Boolean,onClick: () -> Unit) {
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
