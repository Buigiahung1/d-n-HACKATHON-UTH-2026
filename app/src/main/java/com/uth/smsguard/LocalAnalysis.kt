package com.uth.smsguard

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private class RequestFailure(val status: Int) : Exception()
private fun DemoTransport.Response.checked(): String {
    if(status !in listOf(200,201,204)) throw RequestFailure(status)
    return json
}

private val formats = mapOf(
    "image" to arrayOf("image/jpeg","image/png"),
    "audio" to arrayOf("audio/wav","audio/x-wav","audio/flac","audio/x-flac"),
    "video" to arrayOf("video/mp4"), "file" to arrayOf("*/*")
)
internal val roleLabels = mapOf("user" to "Cá nhân","judge" to "Giám khảo","owner" to "Quản trị")

internal class MobileSession(val client: DemoTransport?) {
    val usb = BuildConfig.BUILD_TYPE == "debug" && BuildConfig.API_ORIGIN.isBlank()
    var expired by mutableStateOf(false)
    val ticket = mutableStateOf("")
    val role = mutableStateOf("user")
    var generation by mutableIntStateOf(0)
    fun clear(timedOut: Boolean = false) {
        expired = timedOut
        ticket.value=""
        if (!timedOut) role.value="user"
        generation++
    }
}

@Composable
internal fun rememberMobileSession(): MobileSession {
    val state = remember {
        MobileSession(when {
            BuildConfig.API_ORIGIN.isNotBlank() -> DemoTransport(BuildConfig.API_ORIGIN)
            BuildConfig.BUILD_TYPE=="debug" -> DemoTransport(8091)
            else -> null
        })
    }
    val key=state.ticket.value
    LaunchedEffect(key) {
        if(key.isNotEmpty()) {
            delay(30 * 60 * 1000L)
            if(state.ticket.value==key) state.clear(timedOut = true)
        }
    }
    DisposableEffect(key) {
        onDispose {
            if(key.isNotEmpty()) kotlin.concurrent.thread(isDaemon=true) {
                runCatching { state.client?.post("logout","{}",key) }
            }
        }
    }
    return state
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdvancedAnalysis(session: MobileSession, startPage:String, startChannel:String,
                             draft: String, incoming: SharedMedia?, consume: () -> Unit,
                             onDestination: (String, String) -> Unit, openQuick: () -> Unit,
                             scrollToTop: () -> Unit, clearDraft: () -> Unit, callFamily: () -> Unit) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val scope = rememberCoroutineScope()
    val usb = session.usb
    val client = session.client
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    var role by session.role
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var ticket by session.ticket
    var conversation by remember { mutableStateOf(UUID.randomUUID().toString()) }
    var message by remember { mutableStateOf(draft) }
    var turn by remember { mutableIntStateOf(0) }
    var retain by remember { mutableStateOf(false) }
    var route by remember { mutableStateOf(startChannel) }
    var recorded by remember { mutableStateOf<ByteArray?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var callback by remember { mutableStateOf("unknown") }
    var selection by remember { mutableStateOf<Submission?>(null) }
    var page by remember { mutableStateOf(startPage) }
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var pendingDelete by remember { mutableStateOf("") }
    var exportRows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var filter by remember { mutableStateOf(false) }
    var graph by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var proof by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }

    LaunchedEffect(incoming) {
        if(incoming!=null) {
            route=when {
                incoming.mime.startsWith("image/") -> "image"
                incoming.mime.startsWith("audio/") -> "audio"
                incoming.mime=="video/mp4" -> "video"
                else -> "file"
            }
            page="check"
            recorded=null
            selection=Submission(incoming.uri,route,incoming.mime)
            result=""
            consume()
        }
    }

    LaunchedEffect(page, route) { onDestination(page, route) }
    if (page != "zalo" && (page == "health" || ticket.isEmpty())) {
        if (client != null) ServiceConnection(client, usb, details = page == "health",
            showBot = page == "health")
    }
    if (page == "zalo") {
        ZaloControls()
        SectionTitle("Kiểm tra thủ công")
        Panel {
            Text("Dùng khi tin nhắn không hiện trong thông báo.", style = MaterialTheme.typography.titleMedium)
            Text("1. Trong Zalo, nhấn giữ tin đáng ngờ và chọn Sao chép.")
            Text("2. Quay lại đây, mở Kiểm tra nhanh rồi chọn Dán nội dung.")
            Text("3. Xóa thông tin riêng tư và chọn Phân tích ngay.")
            PrimaryAction("Mở Kiểm tra nhanh", openQuick)
        }
        Hint("ZaloBot là kênh riêng do quản trị viên cấu hình. Bạn không cần liên kết Zalo cá nhân để kiểm tra tin.")
        if (usb) Text("Để thử bot riêng: trên máy tính mở phiên Vivo, nhập token của bot thử ở đó, chọn Ghép bot và gửi mã vừa hiện vào chat riêng với bot. Không gửi token qua tin nhắn.", color=UthMuted)
        if (client != null) ServiceConnection(client, usb, details = false, showBot = true)
        if (BuildConfig.ZALO_PAGE.isNotBlank()) SecondaryAction("Mở ZaloBot") {
            try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.ZALO_PAGE))) }
            catch (_: android.content.ActivityNotFoundException) { error="Thiết bị không mở được Zalo." }
        }
        if (error.isNotEmpty()) Hint(error)
        return
    }
    if(client==null){
        Hint("Bản cài này chỉ hỗ trợ kiểm tra trên thiết bị. Nhóm vận hành cần cấu hình máy chủ HTTPS để bật phân tích nâng cao.")
        return
    }

    fun reset() {
        ticket=""; recorded=null; callback="unknown"; password=""; rows=emptyList(); result=""; proof=""; retain=false; message=""
        turn=0; conversation=UUID.randomUUID().toString(); selection=null
        pendingDelete=""; exportRows=emptyList();graph=emptyList()
        filter=false; creating=false; username=""; error=""; capturing=false
    }
    fun work(block: suspend () -> Unit){
        if(busy || capturing) return
        error=""; busy=true
        scope.launch {
            try { block() }
            catch(e:CancellationException){ throw e }
            catch(e:RequestFailure){
                error=when(e.status){
                    403 -> if(ticket.isEmpty()) "Tài khoản hoặc mật khẩu không đúng." else {
                        reset(); clearDraft(); "Phiên đã hết hạn hoặc không có quyền. Hãy đăng nhập lại."
                    }
                    400 -> "Thông tin không hợp lệ. Kiểm tra lại dữ liệu đã nhập."
                    409 -> "Tên tài khoản đã được sử dụng."
                    413 -> "Tệp quá lớn."
                    422 -> "Không lưu được nội dung nhạy cảm. Bỏ chọn lưu bằng chứng."
                    429 -> "Dịch vụ đang bận. Vui lòng thử lại sau."
                    503,504 -> "Mô hình chưa sẵn sàng hoặc hết thời gian. Chưa thể kết luận."
                    else -> "Không xử lý được yêu cầu (${e.status}). Kiểm tra định dạng và thử lại."
                }
            } catch(_:IllegalArgumentException){error="Kiểm tra định dạng, dung lượng và thời lượng của tệp."}
            catch(_:Exception){error="Không thể hoàn tất. Kiểm tra kết nối, quyền đọc tệp hoặc dịch vụ."}
            finally {
                busy=false
                if(error.isNotBlank() || result.isNotBlank() || proof.isNotBlank()) scrollToTop()
            }
        }
    }
    suspend fun request(name:String, data:JSONObject=JSONObject()): String {
        val auth=ticket.takeIf { it.isNotEmpty() }
        return withContext(Dispatchers.IO){ client.post(name,data.toString(),auth).checked() }
    }
    suspend fun refresh() { graph=emptyList();rows=JSONArray(request("events")).objects() }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){ uri ->
        if(uri!=null && ticket.isNotBlank() && route in formats) {recorded=null;selection=Submission(uri,route);result=""}
    }
    val savePdf=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")){ uri ->
        val snapshot=exportRows
        exportRows=emptyList()
        if(uri!=null && snapshot.isNotEmpty() && ticket.isNotEmpty()) work {
            proof=withContext(Dispatchers.IO){ writeVerifiedPdf(resolver,uri,snapshot) }
        }
    }

    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if(error.isNotEmpty()) Hint(error)
    if(page=="health") return
    LaunchedEffect(ticket) {
        if(ticket.isNotBlank() && page=="cases") work { refresh() }
    }
    if(ticket.isEmpty()){
        if(session.expired) Hint("Phiên 30 phút đã hết. Đăng nhập lại để tiếp tục.")
        if(selection!=null) Hint("Đã nhận tệp. Chỉ gửi khi bạn xác nhận sau khi đăng nhập.")
        Panel {
            Text("Đăng nhập để tiếp tục", style=MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                roleLabels.forEach { (key,name) ->
                    FilterChip(selected=role==key,onClick={role=key;password="";error=""},enabled=!busy,label={Text(name)})
                }
            }
            val accountName = loginName(role, username)
            if (role != "user") Text("Tài khoản: $accountName", style=MaterialTheme.typography.titleMedium)
            Text(roleHelp(role, usb), color=UthMuted, style=MaterialTheme.typography.bodyMedium)
            if(role=="user") OutlinedTextField(username,{username=it.take(40)},singleLine=true,
                label={Text("Tên tài khoản")},enabled=!busy)
            OutlinedTextField(password,{password=it.take(128)},singleLine=true,enabled=!busy,
                visualTransformation=PasswordVisualTransformation(),label={Text("Mật khẩu")})
            Button(enabled=!busy && password.isNotBlank() && accountName.isNotBlank(),onClick={
                val data=JSONObject().put("account",role).put("username",accountName).put("password",password)
                password=""
                work {
                    val reply=JSONObject(request("login",data))
                    check(reply.getString("account")==role)
                    session.expired=false
                    ticket=reply.getString("session")
                    scrollToTop()
                }
            },modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text("Đăng nhập dịch vụ")}
        }
        return
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        TextButton(enabled=!busy,onClick={page="check"; proof="";error=""}){Text("Phân tích")}
        TextButton(enabled=!busy && !capturing,onClick={
            page="cases"; proof=""; rows=emptyList(); work { refresh() }
        }){Text(if(role=="user") "Hồ sơ" else "Mini SOC")}
        TextButton(enabled=!busy && !capturing,onClick={clearDraft();reset();session.clear()}){Text("Đăng xuất")}
    }
    Text("Phiên ${roleLabels[role]} · Tối đa 30 phút", color=UthMuted, style=MaterialTheme.typography.bodySmall)
    if (role=="owner" && (page=="cases" || page=="account")) {
        Panel {
            TextButton(enabled=!busy,onClick={ creating=true; proof=""; error="" }) { Text("Cấp tài khoản cá nhân") }
            AccountStatusV11(client,ticket)
        }
        if (creating) CreatePersonalAccount({creating=false}) { alias, secret ->
            creating=false
            work {
                request("accounts/create",JSONObject().put("username",alias).put("password",secret))
                proof="Đã tạo tài khoản cá nhân. Hãy chuyển thông tin đăng nhập qua kênh riêng."
            }
        }
    }
    if(page=="account") {
        if(proof.isNotEmpty()) Hint(proof)
        Hint(when(role) {
            "owner" -> "Quản trị viên quản lý tài khoản và bằng chứng trong kho quản trị."
            "judge" -> "Giám khảo chỉ thao tác trên kho trình diễn riêng."
            else -> "Chỉ bạn xem và xóa hồ sơ của tài khoản cá nhân này."
        })
        return
    }
    if(page=="check"){
        if(result.isNotEmpty()) Panel {
            val verdict = result.substringBefore('\n')
            val detail = result.substringAfter('\n', "")
            val tint = when (verdict) {
                riskLabel("HIGH_RISK") -> Color(0xFFBA1B26)
                riskLabel("REVIEW") -> Color(0xFF925100)
                riskLabel("LOW_RISK") -> Color(0xFF087561)
                else -> UthMuted
            }
            Text("Kết quả · " + analysisChannels[route], style=MaterialTheme.typography.labelLarge, color=UthMuted)
            Text(verdict, style=MaterialTheme.typography.titleLarge, color=tint)
            if (detail.isNotBlank()) Text(detail, style=MaterialTheme.typography.bodyMedium)
            if (route=="audio" || route=="video") {
                Hint("Kết quả không xác minh danh tính. Nếu có yêu cầu chuyển tiền, hãy gọi lại bằng số đã lưu.")
            }
            TextButton(onClick=callFamily){Text("Gọi lại qua danh bạ")}
            TextButton(onClick={
                val share=Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT,"AntiScam UTH · "+result.lineSequence().first()+
                        ". Hãy kiểm tra lại qua số đã lưu trước khi chuyển tiền hoặc chia sẻ thông tin.")
                try {context.startActivity(Intent.createChooser(share,"Chia sẻ cảnh báo đã ẩn nội dung"))}
                catch(_:android.content.ActivityNotFoundException){error="Không có ứng dụng nhận chia sẻ."}
            }) { Text("Nhắc người thân") }
        }
        Panel {
            if (turn > 0) {
                Text("Đã phân tích $turn lượt. Bắt đầu vụ việc mới khi đổi người trao đổi.", color=UthMuted)
                TextButton(enabled=!busy && !capturing,onClick={ work {
                    request("clear",JSONObject().put("conversationId",conversation))
                    conversation=UUID.randomUUID().toString(); turn=0; message=""; selection=null; recorded=null; callback="unknown"; result="";retain=false
                }}){Text("Bắt đầu vụ việc mới")}
            }
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                analysisChannels.forEach { (key,name) ->
                    FilterChip(selected=route==key,enabled=!busy && !capturing,onClick={
                        if(route!=key){route=key;selection=null;recorded=null;result="";error="";retain=false}
                    },label={Text(name)})
                }
            }
            if(route=="sms"){
                OutlinedTextField(message,{message=it.take(16000)},Modifier.fillMaxWidth(),minLines=2,
                    enabled=!busy,label={Text("Tin nhắn hoặc đường dẫn")})
                Text("Kết quả bạn tự gọi lại (nếu có)")
                mapOf("unknown" to "Chưa gọi","match" to "Khớp","mismatch" to "Không khớp","unreachable" to "Không liên hệ được").entries.chunked(2).forEach { pair ->
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        pair.forEach { (key,label) -> FilterChip(callback==key,{callback=key},label={Text(label)},enabled=!busy) }
                    }
                }
                if(role=="owner") Row {
                    Checkbox(checked=retain,onCheckedChange={retain=it},enabled=!busy)
                    Text("Lưu bằng chứng văn bản đã mã hóa trong 24 giờ")
                }
            }else{
                Text(when(route){
                    "video" -> "Chọn video có một khuôn mặt rõ. Chỉ kiểm tra hình ảnh, không kiểm tra tiếng.\nMP4 · tối đa 30 giây và 24 MiB"
                    "file" -> "Tệp hoặc APK · tối đa 12 MiB · Không mở hay cài đặt"
                    "audio" -> "Ghi âm hoặc chọn một đoạn giọng nói rõ. Không kiểm tra cuộc gọi trực tiếp.\nWAV hoặc FLAC · 0,5–30 giây · tối đa 4,4 MB"
                    else -> "PNG hoặc JPEG · tối đa 4,4 MB · đọc QR và văn bản"
                })
                if(route=="audio" && selection==null && recorded==null) VoiceCapture(!busy,{recorded=it},{capturing=it})
                if(recorded!=null) TextButton(enabled=!busy,onClick={recorded=null}) { Text("Bỏ bản ghi chưa gửi") }
                OutlinedButton(enabled=!busy && !capturing,onClick={picker.launch(formats.getValue(route))}){
                    Text(if(selection!=null) "Đổi tệp đã chọn" else when(route) {
                        "audio" -> "Chọn tệp âm thanh"
                        "video" -> "Chọn video MP4"
                        "image" -> "Chọn ảnh"
                        else -> "Chọn tệp hoặc APK"
                    })
                }
                if(selection!=null) TextButton(enabled=!busy,onClick={selection=null}) { Text("Bỏ tệp") }
            }
            Text("Chỉ gửi nội dung bạn được phép chia sẻ. Không gửi OTP hoặc mật khẩu. Máy chủ lưu mã cảnh báo trong 24 giờ.",
                style=MaterialTheme.typography.bodySmall, color=UthMuted)
            Button(enabled=!busy && (if(route=="sms") message.isNotBlank() else selection?.channel==route || (route=="audio" && recorded!=null)),onClick={
                val captured=recorded
                val item=selection
                val source=route
                val auth=ticket
                val id=conversation
                result=""
                work {
                    val raw=if(source=="sms") request("sms",JSONObject().put("body",message)
                        .put("conversationId",id).put("retain",retain).put("callback",callback))
                    else if(source=="audio" && captured!=null) withContext(Dispatchers.IO){
                        client.upload("audio",JSONObject().put("conversationId",id).toString(),auth,captured.inputStream(),captured.size).checked()
                    }
                    else withContext(Dispatchers.IO){sendMedia(resolver,client,auth,requireNotNull(item),id).checked()}
                    result=explain(JSONObject(raw))
                    if(source in listOf("sms","audio","image")) turn++
                    if(source=="sms") {message="";clearDraft()}
                    if(item==selection) selection=null
                    recorded=null; callback="unknown"
                    retain=false
                }
            },modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text(if(busy) "Đang phân tích…" else "Đồng ý gửi và phân tích")}
        }
    } else {
        val visible=if(filter) rows.filter { it.optString("risk")=="HIGH_RISK" } else rows
        Panel {
            Text("${rows.size} hồ sơ · ${rows.count{it.optString("risk")=="HIGH_RISK"}} nguy cơ cao")
            if(role=="judge") Hint("Kho trình diễn riêng. Việc xử lý tại đây không thay đổi hồ sơ của quản trị viên.")
            FilterChip(filter,{filter=!filter},label={Text("Chỉ nguy cơ cao")},enabled=!busy)
            TextButton(enabled=!busy,onClick={work {val response=JSONObject(request("graph"))
                graph=response.getJSONArray("links").objects()
                proof="Đồng xuất hiện trong ${response.getInt("incidents")} hồ sơ. Không xác định danh tính."+
                    if(graph.isEmpty()) " Chưa có cặp dấu hiệu lặp lại." else ""}}){Text("Liên kết dấu hiệu")}
            if(role!="user") TextButton(enabled=!busy,onClick={work {
                graph=emptyList()
                val m=JSONObject(request("metrics"))
                proof=m.keys().asSequence().joinToString("\n"){ name ->
                    val v=m.getJSONObject(name)
                    "$name · ${v.getInt("n")} lượt · P95 ${v.getDouble("p95Ms")} ms · ${v.getInt("errors")} lỗi"
                }.ifEmpty{"Chưa có phép đo."}
            }}){ Text("Hiệu năng máy chủ") }
            OutlinedButton(enabled=!busy && visible.isNotEmpty(),onClick={
                exportRows=visible;savePdf.launch("AntiScam-UTH.pdf")
            }) {Text("Xuất PDF ẩn nội dung")}
        }
        if(proof.isNotEmpty()) Panel {Text(proof)}
        if(graph.isNotEmpty()) Panel {
            Text("Liên kết dấu hiệu · tất cả mức", style=MaterialTheme.typography.titleMedium)
            val max=graph.maxOf { it.getInt("support") }.coerceAtLeast(1)
            graph.forEach { edge ->
                val count=edge.getInt("support")
                Text(sign(edge.getString("left"))+" ↔ "+sign(edge.getString("right"))+" · "+count)
                LinearProgressIndicator(progress={count.toFloat()/max},modifier=Modifier.fillMaxWidth())
            }
        }
        visible.forEach { row ->
            val id=row.getString("id")
            Panel {
                Text(row.optString("source")+" · "+riskLabel(row.optString("risk")),color=UthBlue)
                Text(java.time.Instant.ofEpochSecond(row.optLong("created")).toString()+" · "+row.optString("status"))
                Text(row.optString("codes").split(',').joinToString(" · "){sign(it)})
                if(role=="owner" || role=="judge"){
                    TextButton(enabled=!busy,onClick={work{
                        proof=JSONArray(request(MobilePolicy.caseRoute(role,"history"),JSONObject().put("id",id))).objects().joinToString("\n"){
                            java.time.Instant.ofEpochSecond(it.optLong("time")).toString()+" · "+it.optString("operation")
                        }
                    }}) { Text("Nhật ký xử lý") }
                    if(role=="owner" && row.optInt("saved")==1) TextButton(enabled=!busy,onClick={work {
                        proof=integrity(JSONObject(request("evidence",JSONObject().put("id",id))))
                    }}){Text("Đối chiếu bằng chứng")}
                    if(row.optString("status") in listOf("OPEN","INVESTIGATING")){
                        mapOf("INVESTIGATING" to "Điều tra","RESOLVED" to "Đã xử lý","DISMISSED" to "Bỏ qua").forEach { (state,name) ->
                            if(row.optString("status")!=state) TextButton(enabled=!busy,onClick={work{
                                request(MobilePolicy.caseRoute(role,"resolve"),JSONObject().put("id",id).put("status",state))
                                proof="";refresh()
                            }}){Text(name)}
                        }
                    }
                }
                if(role=="user") TextButton(enabled=!busy,onClick={pendingDelete=id}){Text("Xóa hồ sơ")}
            }
        }
        if(pendingDelete.isNotEmpty()) AlertDialog(onDismissRequest={pendingDelete=""},
            title={Text("Xóa hồ sơ này?")},text={Text("Không thể khôi phục. Nhật ký kiểm toán giữ mã sự kiện.")},
            confirmButton={TextButton(onClick={
                val id=pendingDelete; pendingDelete=""
                work {request("forget",JSONObject().put("id",id));proof="";refresh()}
            }){Text("Xóa")}},dismissButton={TextButton(onClick={pendingDelete=""}){Text("Hủy")}})
    }
}

@Composable
private fun CreatePersonalAccount(dismiss: () -> Unit, submit: (String,String) -> Unit) {
    var alias by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest=dismiss, title={Text("Cấp tài khoản cá nhân")}, text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Dùng bí danh 3–40 ký tự a–z, 0–9, _ hoặc -. Không dùng thông tin cá nhân.")
            OutlinedTextField(alias,{alias=it},singleLine=true,label={Text("Bí danh")},
                isError=alias.isNotEmpty() && !MobilePolicy.validAlias(alias))
            OutlinedTextField(secret,{secret=it},singleLine=true,label={Text("Mật khẩu 12–128 ký tự")},
                visualTransformation=PasswordVisualTransformation())
            OutlinedTextField(repeat,{repeat=it},singleLine=true,label={Text("Nhập lại mật khẩu")},
                isError=repeat.isNotEmpty() && secret!=repeat,visualTransformation=PasswordVisualTransformation())
        }
    }, confirmButton={
        Button(enabled=MobilePolicy.validAlias(alias) && secret.isNotBlank() &&
            secret.length in 12..128 && secret==repeat,onClick={submit(alias,secret)}) {Text("Tạo tài khoản")}
    }, dismissButton={TextButton(onClick=dismiss) {Text("Hủy")}})
}

@Composable
internal fun LocalPdf(rows:List<JSONObject>) {
    val resolver=LocalContext.current.contentResolver
    val scope=rememberCoroutineScope()
    var notice by remember { mutableStateOf("") }
    var snapshot by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")){ uri ->
        val data=snapshot
        snapshot=emptyList()
        if(uri!=null && data.isNotEmpty()) scope.launch {
            try {
                notice=withContext(Dispatchers.IO){ writeVerifiedPdf(resolver,uri,data) }
            }catch(e:CancellationException){throw e}
            catch(_:Exception){notice="Không lưu được báo cáo."}
        }
    }
    TextButton(onClick={snapshot=rows;save.launch("UTH-Offline.pdf")}){Text("Xuất PDF ẩn nội dung · ${rows.size} hồ sơ")}
    if(notice.isNotEmpty()) Text(notice)
}
