@file:Suppress("DEPRECATION")
package com.uth.smsguard

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.provider.Settings
import android.text.InputFilter
import android.text.InputType
import android.view.*
import android.widget.*
import com.uth.smsguard.platform.inbox.*
import com.uth.smsguard.platform.inbox.ZaloMonitor as monitor
import org.json.JSONObject

class MainActivity: Activity() {
    private val ink=Color.rgb(16,33,62)
    private val muted=Color.rgb(64,83,111)
    private val blue=Color.rgb(27,83,186)
    private val paper=Color.rgb(243,246,251)
    private val green=Color.rgb(0,102,78)
    private val amber=Color.rgb(136,76,3)
    private val red=Color.rgb(159,39,32)
    private val full=ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap=ViewGroup.LayoutParams.WRAP_CONTENT
    private var page=0
    private var info=false
    private lateinit var scroll:ScrollView
    private lateinit var body:LinearLayout
    private lateinit var tabs:LinearLayout
    private val handler=Handler(Looper.getMainLooper())
    private var redrawPending=false
    private val repaint=Runnable{ redrawPending=false;draw() }
    private var pendingExport:String?=null
    private fun dp(value:Int)=(value*resources.displayMetrics.density+.5f).toInt()
    private fun stack(row:Boolean=false)=LinearLayout(this).apply {
        orientation=if(row)LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        if(row)gravity=Gravity.CENTER_VERTICAL
    }
    private fun round(bg:Int,border:Int=bg)=GradientDrawable().apply{
        cornerRadius=dp(16).toFloat(); setColor(bg);setStroke(dp(1),border)
    }
    private fun LinearLayout.attach(v:View,top:Int=0,pad:Int=0):View {
        addView(v,LinearLayout.LayoutParams(full,wrap).apply{topMargin=dp(top);leftMargin=dp(pad);rightMargin=dp(pad)})
        return v
    }
    private fun LinearLayout.line(value:String,size:Int=16,col:Int=muted,bold:Boolean=false,top:Int=6) {
        attach(TextView(this@MainActivity).apply{
            text=value;textSize=size.toFloat();setTextColor(col);includeFontPadding=true
            setLineSpacing(dp(2).toFloat(),1f)
            if(bold)typeface=Typeface.DEFAULT_BOLD
        },top)
    }
    private fun LinearLayout.card(color:Int=Color.WHITE, block:LinearLayout.()->Unit) {
        val c=stack().apply{ setPadding(dp(17),dp(12),dp(17),dp(18)); background=round(color) }
        c.block()
        attach(c,12)
    }
    private fun LinearLayout.action(label:String,primary:Boolean=false,act:()->Unit) {
        attach(Button(this@MainActivity).apply {
            stateListAnimator=null;isAllCaps=false;text=label;textSize=16f;typeface=Typeface.DEFAULT_BOLD
            setTextColor(if(primary)Color.WHITE else ink)
            background=round(if(primary) blue else Color.WHITE,if(primary) blue else Color.rgb(203,215,236))
            minimumHeight=dp(52);setPadding(dp(12),dp(10),dp(12),dp(10))
            foreground=android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x2186aaff),null,round(Color.WHITE))
            setOnClickListener{act()}
        },12)
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.decorView.systemUiVisibility=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        window.statusBarColor=paper
        window.navigationBarColor=Color.WHITE
        page=if(intent.getBooleanExtra("history",false))1 else state?.getInt("page") ?: 0
        val root=stack().apply{setBackgroundColor(paper)}
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener{v,i->
            val ins=i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            v.setPadding(ins.left,ins.top,ins.right,ins.bottom);i
        }
        val header=stack(true)
        header.setPadding(dp(18),dp(14),dp(18),dp(8))
        header.addView(ImageView(this).apply{setImageResource(R.drawable.uth_launcher)},dp(34),dp(34))
        header.addView(TextView(this).apply{text="  AntiScam UTH";setTextColor(ink);textSize=19f;typeface=Typeface.DEFAULT_BOLD},
            LinearLayout.LayoutParams(0,wrap,1f))
        root.attach(header)
        body=stack().apply{setPadding(dp(16),dp(4),dp(16),dp(22))}
        scroll=ScrollView(this).apply{addView(body,full,wrap)}
        root.addView(scroll,LinearLayout.LayoutParams(full,0,1f))
        tabs=stack(true).apply{setBackgroundColor(Color.WHITE);setPadding(dp(8),dp(6),dp(8),dp(6))}
        root.attach(tabs)
        setContentView(root)
    }
    override fun onNewIntent(intent:Intent){super.onNewIntent(intent);setIntent(intent);go(if(intent.getBooleanExtra("history",false))1 else 0)}
    override fun onSaveInstanceState(b:Bundle){b.putInt("page",page);super.onSaveInstanceState(b)}
    override fun onResume(){
        super.onResume()
        if(!accounts.active()){draw();return}
        monitor.reconnect(this)
        monitor.sync(this)
        monitor.onChange={if(page!=2 && !redrawPending){redrawPending=true;handler.postDelayed(repaint,100)}}
        draw()
    }
    private val inboxSync by lazy { InboxSync(this) }
    private val smsWorker=java.util.concurrent.Executors.newSingleThreadExecutor()
    private var smsJob:java.util.concurrent.Future<*>?=null
    private var smsVersion=0
    private fun cancelSmsCheck(){
        smsVersion++
        smsJob?.cancel(true)
        smsJob=null
    }
    override fun onDestroy(){smsWorker.shutdownNow();super.onDestroy()}
    override fun onPause(){cancelSmsCheck();inboxSync.stop();monitor.onChange=null;redrawPending=false;handler.removeCallbacks(repaint);if(page==2 && ::body.isInitialized)body.removeAllViews();super.onPause()}
    private fun go(n:Int){page=n;scroll.scrollTo(0,0);draw()}
    private val accounts by lazy { Accounts.local(this) }
    private var busy=false

    private fun accountPage(register:Boolean=false):Unit = with(body) {
        removeAllViews()
        val title=if(register) "Đăng ký" else "Đăng nhập"
        line(title,26,ink,true,24)
        line("Chỉ trên máy này · Không dùng mật khẩu Zalo.")
        card {
            val container=this
            fun field(label:String,secret:Boolean):EditText {
                line(label,15,ink,true,12)
                return EditText(this@MainActivity).apply {
                    inputType=InputType.TYPE_CLASS_TEXT or (if(secret) InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
                    contentDescription=label
                    imeOptions=android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                    isSaveEnabled=false
                    isSingleLine=true
                    minimumHeight=dp(52)
                    filters=arrayOf(InputFilter.LengthFilter(if(secret)128 else 32))
                    importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO
                    container.attach(this)
                }
            }
            val name=field(if(register)"Bí danh (3–32 chữ không dấu, số, _)" else "Bí danh",false)
            val pass=field(if(register)"Mật khẩu (8–128 ký tự)" else "Mật khẩu",true)
            val message=TextView(this@MainActivity).apply{setTextColor(red)}
            attach(message,8)
            action(title,true){
                if(!busy){
                    busy=true
                    val alias=name.text.toString().trim()
                    val password=pass.text.toString()
                    pass.text.clear()
                    message.text="Đang kiểm tra…"
                    Thread {
                        val ok=runCatching{accounts.submit(alias,password,register)}.getOrDefault(false)
                        runOnUiThread {
                            busy=false
                            if(!isDestroyed && !isFinishing){
                                if(ok) recreate()
                                else message.text=if(register) "Kiểm tra định dạng hoặc chọn bí danh khác." else "Bí danh hoặc mật khẩu không đúng."
                            }
                        }
                    }.start()
                }
            }
            action(if(register)"Đã có tài khoản · Đăng nhập" else "Đăng ký"){if(!busy)accountPage(!register)}
        }
    }
    private fun draw(){
        cancelSmsCheck()
        handler.removeCallbacks(repaint);redrawPending=false
        tabs.removeAllViews()
        if(!accounts.active()){accountPage();return}
        listOf("Zalo","Lịch sử","SMS","Tin mới","Cài đặt").forEachIndexed{j,s->
            tabs.addView(Button(this).apply {
                text=s;isAllCaps=false;textSize=12f;isSelected=j==page
                val icon=getDrawable(intArrayOf(R.drawable.r4_tab0,R.drawable.r4_tab1,R.drawable.r4_tab2,R.drawable.r4_tab3,R.drawable.r4_tab4)[j])!!.mutate()
                icon.setTint(if(isSelected)blue else muted)
                setCompoundDrawablesWithIntrinsicBounds(null,icon,null,null)
                compoundDrawablePadding=dp(4)
                stateListAnimator=null
                if(isSelected)typeface=Typeface.DEFAULT_BOLD
                setTextColor(if(j==page)blue else muted);minimumHeight=dp(48);setPadding(0,dp(6),0,dp(6))
                background=round(if(j==page)Color.rgb(225,236,255) else Color.WHITE)
                setOnClickListener{go(j)}
            },LinearLayout.LayoutParams(0,wrap,1f))
        }
        body.removeAllViews()
        when(page){0->home();1->historyPage();2->smsPage();3->newsPage();else->settingsPage()}
    }
    private val zaloPackage="com.zing.zalo"
    private fun installed():Boolean = try {
        packageManager.getApplicationInfo(zaloPackage,0).enabled
    }catch(_:PackageManager.NameNotFoundException){false}
    private fun home()=with(body){
        val c=this@MainActivity
        val on=monitor.enabled(c)
        val access=monitor.hasAccess(c)
        val can=monitor.canPost(c)
        val connected=monitor.connected
        val hasZalo=installed()
        val ready=on && access && can && connected
        val stats=monitor.stats
        val state=readState(stats)
        card(if(ready && hasZalo && stats.classified>0) Color.rgb(222,246,239) else Color.rgb(227,237,255)){
            line(when{
                !on->"Bảo vệ đang tắt"
                !access->"Cần quyền đọc"
                !can->"Cảnh báo đang bị chặn"
                !connected->"Chờ kết nối"
                !hasZalo->"Chưa thấy ứng dụng Zalo"
                else->state.text
            },23,if(ready && hasZalo && stats.classified>0)green else ink,true)
            line(when{
                !on->"Kiểm tra thông báo Zalo trên máy. Không gửi tin nhắn đi."
                !access->"Chọn AntiScam UTH 1.4 • Bảo vệ Zalo trong phần quyền đọc thông báo."
                !can->"Cho phép AntiScam phát thông báo để nhận cảnh báo khẩn."
                !connected->"Kiểm tra lại quyền đọc cho AntiScam UTH."
                !hasZalo->"Kiểm tra Zalo có được cài và bật trong cùng hồ sơ Android. Bạn vẫn có thể tự chọn văn bản."
                state==ReadState.WAIT->"Chỉ xét nội dung hiện trong thông báo."
                state==ReadState.GAP->"Thử dán tin để kiểm tra."
                else->"Xác minh qua số đã lưu."
            },16,ink)
            if(ready)line("Đã nhận ${stats[Observation.RECEIVED]} · Đọc được ${stats[Observation.EXTRACTED]} · Đã xét ${stats.classified}",14,muted)
            if(!ready) action(when{
                !on->"Bật bảo vệ";!access->"Mở quyền đọc";!can->"Cho phép cảnh báo";else->"Kết nối lại"
            },true){
                when{!on->consent();!access->accessSettings();!can->alerts();else->{monitor.reconnect(c);toast("Đang kết nối lại…")}}
            }
        }
        if(on && access){
            val result=monitor.last
            if(result!=null){
                card {
                    line("LƯỢT GẦN NHẤT",13,muted,true)
                    monitor.sender?.let{line("Tên hiển thị: "+it+" · Chưa xác minh",15)}
                    showResult(result)
                    if(monitor.review.rated) line("Đã ghi nhận đánh giá của bạn.",14,green)
                    else action("Đánh giá lượt này"){rate(result)}
                }
            }
            if(stats[Observation.HIDDEN]>0)line("Xám · Có thông báo ẩn nội dung, chưa thể đánh giá.",15,muted)
            if(ready && !monitor.canPost(c,true))line("Kênh gợi ý xác minh đang tắt.",15,amber)
            if(stats[Observation.BLOCKED]+stats[Observation.ERROR]+stats[Observation.CAPPED]>0)
                line("Có lượt bị gián đoạn. Xem Cài đặt để kiểm tra.",15,amber)
        }
        action(if(ready && stats.classified==0)"Dán hoặc nhập tin để kiểm tra" else "Kiểm tra tin nhắn",ready){
            startActivity(Intent(c,CheckActivity::class.java))
        }
        if(ready && hasZalo)action("Không nhận được tin?"){
            AlertDialog.Builder(c).setTitle("Kiểm tra thông báo Zalo")
                .setMessage("Bật Báo tin nhắn mới, kiểm tra chuông cuộc trò chuyện và để Zalo ở nền. Nếu thông báo không có nội dung, hãy dán hoặc chia sẻ văn bản vào AntiScam.")
                .setPositiveButton("Mở Zalo"){_,_->zaloPreferences()}
                .setNeutralButton("Kênh Android"){_,_->notificationSettings(zaloPackage)}
                .setNegativeButton("Đóng",null).show()
        }
        if(on)action("Tắt bảo vệ"){monitor.update(c,false);draw()}
    }
    private fun rate(v:Outcome) {
        val target=v
        AlertDialog.Builder(this).setTitle("Lượt này có cần cảnh báo?")
            .setMessage("Chỉ ghi số đếm trong phiên. Nếu bạn chưa xác minh, hãy bỏ qua.")
            .setPositiveButton("Cần"){_,_->if(!monitor.mark(target,true))toast("Lượt đã thay đổi. Vui lòng xem lại.")}
            .setNegativeButton("Không cần"){_,_->if(!monitor.mark(target,false))toast("Lượt đã thay đổi. Vui lòng xem lại.")}
            .setNeutralButton("Bỏ qua",null).show()
    }
    private fun LinearLayout.showResult(v:Outcome) {
        val shade=when(v.tone){Tone.RED->red;Tone.YELLOW->amber;Tone.GREEN->green;Tone.GRAY->muted}
        line(v.tone.label+" · "+if(v.failed && !v.post)"Chưa đủ dữ liệu" else v.label,19,shade,true)
        if(v.tone==Tone.GREEN)line("Không đảm bảo an toàn. Hãy gọi lại số đã lưu để xác minh.",15)
        if(v.reason.isNotBlank())line(v.reason,15)
        line(v.detail,16,ink)
    }
    private fun historyPage()=with(body) {
        line("Cảnh báo trong phiên",22,ink,true)
        if(monitor.history.isEmpty())line("Chưa có cảnh báo.")
        else{
            action("Xóa lịch sử phiên"){monitor.clearHistory(this@MainActivity)}
            monitor.history.forEachIndexed{j,v->card {
                if(j==0)line("GẦN NHẤT",13,blue,true)
                showResult(v)
            }}
        }
    }
    private fun LinearLayout.checkOnPhone(){
        val c=this@MainActivity
        val live=monitor.field
        live?.timeout(SystemClock.elapsedRealtime())
        if(live==null){
            action("Kiểm tra Zalo trực tiếp"){
                if(!monitor.enabled(c) || !monitor.hasAccess(c) || !monitor.connected || !monitor.canPost(c) || !installed()){
                    go(0)
                    toast("Cần cài Zalo, bật bảo vệ và cho phép cảnh báo.")
                }else{
                    AlertDialog.Builder(c).setTitle("Thử với một người bạn")
                        .setMessage("Chọn một cuộc chat đã im hơn 2 phút. Sau khi bấm Bắt đầu, nhờ người ấy gửi 3 tin mẫu hiển thị trên máy bạn. Để Zalo ở nền. Không gửi thông tin riêng tư.")
                        .setNegativeButton("Để sau",null)
                        .setPositiveButton("Bắt đầu"){_,_->monitor.startField();draw()}.show()
                }
            }
            return
        }
        card {
            line("Kiểm tra Zalo trực tiếp",19,ink,true)
            if(!live.done){
                line("Gửi từ máy khác, cùng một tài khoản, cách nhau khoảng 5 giây.",15)
                line("1. Mình đổi số rồi\n2. Chuyển khoản giúp mình\n3. Đừng gọi lại",17,ink,true)
            }
            line(live.summary(),16,if(live.seenBanner==true)green else ink,true)
            if(live.outcome=="SUBMITTED" && live.seenBanner==null){
                action("Đã thấy cảnh báo",true){live.confirm(true);draw()}
                action("Chưa thấy"){live.confirm(false);draw()}
            }
            line("Chỉ quan sát số lượt, mã ghép tạm và kết quả. Không đối chiếu câu chữ mẫu.",14)
            action(if(live.done)"Đóng kết quả" else "Dừng kiểm tra"){monitor.clearField()}
        }
    }
    private fun smsPage()=with(body){
        val c=this@MainActivity
        line("Kiểm tra SMS",25,ink,true)
        line("Che chữ số · Không nhập mã thật")
        card {
            val edit=EditText(c).apply {
                hint="Dán tin nhắn nghi lừa đảo…"
                gravity=Gravity.TOP
                background=round(paper)
                setPadding(dp(14),dp(14),dp(14),dp(14))
                setTextColor(ink);setHintTextColor(muted);textSize=16f
                minLines=3
                maxLines=6
                isSaveEnabled=false
                importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO
                inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                imeOptions=android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                filters=arrayOf(InputFilter.LengthFilter(LocalCheck.MAX_CHARS),InputFilter { src,a,b,_,_,_ ->
                    maskSms(src.subSequence(a,b).toString())
                })
            }
            attach(edit)
            val output=stack()
            edit.addTextChangedListener(object:android.text.TextWatcher{
                override fun afterTextChanged(t:android.text.Editable?){cancelSmsCheck();output.removeAllViews()}
                override fun beforeTextChanged(s:CharSequence?,a:Int,b:Int,n:Int){}
                override fun onTextChanged(s:CharSequence?,a:Int,b:Int,n:Int){}
            })
            action("Kiểm tra nguy cơ",true){
                val message=edit.text.toString()
                if(message.isBlank()){toast("Hãy nhập một tin SMS.");return@action}
                cancelSmsCheck()
                val version=smsVersion
                output.removeAllViews()
                output.line("Đang kiểm tra trên máy…")
                val ctx=c.applicationContext
                smsJob=smsWorker.submit {
                    val model=try{loadH0(ctx)}catch(_:Exception){null}
                    val risk=try{LocalCheck.evaluate(message,false,Decision(model)).single()}catch(_:Exception){null}
                    handler.post {
                        if(version!=smsVersion || !output.isAttachedToWindow)return@post
                        output.removeAllViews()
                        if(risk==null)output.line("Không kiểm tra được. Hãy xác minh qua kênh chính thức.",16,amber)
                        else {
                            if(model==null || risk.failed)output.line("AI chưa sẵn sàng. Chỉ xét theo quy tắc.",14,amber)
                            output.showResult(risk)
                        }
                    }
                }
            }
            attach(output)
            action("Xóa tin"){edit.text.clear()}
        }
        if(inboxSync.available)card {
            line("Hộp thư SMS",19,ink,true)
            line("Phân nhóm trên máy · Cần quyền SMS",14)
            action("Đồng bộ SMS đến"){
                AlertDialog.Builder(c).setTitle("Đồng bộ SMS đến?")
                    .setMessage("Đọc tin đến để phân nhóm trên máy. Chỉ hiện giờ và nhãn. Không lưu nội dung. Nhãn sửa mất khi đóng. Spam không đồng nghĩa với lừa đảo. Nếu vừa cấp quyền, bấm đồng bộ lại.")
                    .setPositiveButton("Đồng bộ"){_,_->inboxSync.start()}
                    .setNegativeButton("Hủy",null).show()
            }
        }
    }
    private fun newsPage()=with(body){
        val c=this@MainActivity
        val prefs=Bulletins.prefs(c)
        val on=Bulletins.enabled(c)
        val stamp=prefs.getLong("updated",0)
        line("Thủ đoạn mới",23,ink,true)
        line("Bộ Công an · bocongan.gov.vn",15,blue,true)
        line(if(stamp==0L)"Bản lưu trên máy" else "Cập nhật: "+java.text.DateFormat.getDateTimeInstance().format(java.util.Date(stamp)))
        if(!Bulletins.network(c))line("Ngoại tuyến",15,amber)
        prefs.getString("status","")?.takeIf{it.isNotBlank()}?.let{line(it,15,red)}
        fun refresh(){
            toast("Đang kiểm tra nguồn tin…")
            Bulletins.refresh(applicationContext){
                runOnUiThread{if(!isDestroyed && !isFinishing && page==3)draw()}
            }
        }
        line("Tải tin khoảng 12 giờ/lần · Không gửi tin nhắn.",14)
        action(if(on)"Tắt cập nhật định kỳ" else "Đồng ý cập nhật định kỳ",!on){
            Bulletins.consent(c,!on)
            draw()
            if(!on && Bulletins.enabled(c))refresh()
        }
        if(on)action("Cập nhật ngay"){refresh()}
        Bulletins.items(c).forEach { article ->
            card {
                line(article.date,14)
                line(article.title,18,ink,true)
                action("Mở bài gốc ↗"){
                    open(Intent(Intent.ACTION_VIEW,android.net.Uri.parse(ORIGIN+article.path)))
                }
            }
        }
    }
    private fun endSession(remove:Boolean) {
        val ok=if(remove)accounts.deleteCurrent() else accounts.logout()
        Bulletins.consent(this,false)
        monitor.update(this,false)
        getSharedPreferences("zalo",MODE_PRIVATE).edit().clear().apply()
        getSystemService(NotificationManager::class.java).cancelAll()
        pendingExport=null
        page=0
        if(!ok)toast("Không lưu được thay đổi. Kiểm tra bộ nhớ và thử lại.")
        recreate()
    }

    private fun settingsPage()=with(body){
        val c=this@MainActivity
        line("Cài đặt",25,ink,true)
        action("Android & chạy nền"){
            AlertDialog.Builder(c).setTitle("Android 8.0 trở lên").setMessage(
                "Không giới hạn hãng máy. Chưa kiểm chứng mọi điện thoại, máy tính bảng hoặc kích thước màn hình.\n\n"+
                "Cấp quyền đọc thông báo để kiểm tra Zalo. Android 13 trở lên cần thêm quyền phát thông báo; kiểm tra từng kênh cảnh báo và chế độ Không làm phiền.\n\n"+
                "Tin bị ẩn hoặc Zalo không phát thông báo có thể không được kiểm tra. Màn hình khóa có thể ẩn cảnh báo.\n\n"+
                "Sau khởi động lại, hãy mở khóa máy, mở app và kiểm tra trạng thái bảo vệ. Giới hạn pin của Android hoặc hãng máy có thể trì hoãn hoạt động nền và tải tin. Nếu gặp lỗi, xem mục Pin trong thông tin ứng dụng; chỉ điều chỉnh cho app khi cần, không tắt toàn bộ bảo vệ pin."
            ).setPositiveButton("Đóng",null).setNeutralButton("Thông tin ứng dụng"){_,_->
                open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:$packageName")))
            }.show()
        }

        action("Quyền riêng tư"){
            AlertDialog.Builder(c).setTitle("Dữ liệu trên thiết bị").setMessage(
                "Bí danh và mật khẩu lưu dạng băm. Phiên duy trì đến khi đăng xuất. Không đồng bộ tài khoản.\n\n"+
                "Khi bật bảo vệ, Android cho phép đọc thông báo kể cả ở nền. Chỉ xử lý bản xem trước Zalo cùng hồ sơ. Tên hiển thị chỉ dùng tạm, không xác minh danh tính. Tắt bảo vệ để dừng, thu hồi quyền trong Android.\n\n"+
                "Không gửi tin hoặc mật khẩu ra ngoài. Trang Bộ Công an có thể nhận địa chỉ IP khi tải tin. Đăng xuất tắt lịch và bảo vệ. Bài công khai lưu chung trên máy. Tệp số đếm bạn xuất do bạn quản lý."
            ).setPositiveButton("Đóng",null).show()
        }
        line("Kiểm tra hoạt động",22,ink,true)
        val hidden=monitor.hideName(c)
        action(if(hidden)"Tên trên màn hình khóa: Đang ẩn" else "Tên trên màn hình khóa: Cho phép hiện"){
            monitor.setHidden(c,!hidden);draw()
        }
        card {
            action(if(info)"Thu gọn" else "Chi tiết"){info=!info;draw()}
            if(info){
                checkOnPhone()
                line(monitor.modelState,18,ink,true)
                line("H0 xét tối đa 4 lượt. Kiểm tra thủ công: tối đa 4.096 ký tự, 8 lượt.")

                line(monitor.stats.display(),15,ink)
                val ingress=IngressDiagnostics.snapshot(c)
                line("Kỹ thuật (từ khi cài): kết nối ${ingress["connected"]} · ngắt ${ingress["disconnected"]} · callback ${ingress["callback"]} · Zalo hợp lệ ${ingress["ACCEPT"]}",14)
                line("Lọc trước Đã nhận: app khác ${ingress["OTHER_APP"]} · hồ sơ khác ${ingress["OTHER_PROFILE"]} · bảo vệ tắt ${ingress["PROTECTION_OFF"]} · thiếu quyền ${ingress["ACCESS_MISSING"]}. Không chứa tin/tên. Bộ đếm phiên có thể reset.",14)
                val r=monitor.review
                line("Bạn đã đánh giá "+r.total+" lượt. Báo nhầm "+r.fp+" · Bỏ sót "+r.fn,15,ink)
                line("Bản nghiên cứu phi thương mại. H0 xét ngữ cảnh, AI bổ sung xét tin đơn. Dữ liệu mô phỏng, không tự học từ tin của bạn.",14)
                line("Dữ liệu huấn luyện đã xử lý từ VNPhish của Phạm Thế Minh (CC BY-NC 4.0). Mẫu thống kê từ adamtc/scam_dialogues (Apache 2.0).",14)
                monitor.topic?.let{line("Chủ đề cảnh báo liên quan · "+it,14)}
                line("Đo từ khi Android chuyển tin cho ứng dụng. Chưa đo thời gian hiện biểu ngữ.",14)
                action("Lưu số đếm ẩn danh"){exportCounts()}
                action("Xóa số đếm và đánh giá"){monitor.resetStats()}
            }
        }
        action(if(monitor.quiet(c))"Dùng kênh có âm báo" else "Dùng kênh yên lặng"){
            monitor.setQuiet(c,!monitor.quiet(c));draw()
        }
        action("Quyền đọc thông báo"){accessSettings()}
        action("Thông báo của AntiScam"){notificationSettings()}
        if(installed()){
            action("Tùy chọn trong Zalo"){zaloPreferences()}
            action("Kênh Zalo trên Android"){notificationSettings(zaloPackage)}
        }
        line("Tài khoản",18,ink,true,20)
        action("Đăng xuất"){endSession(false)}
        action("Xóa tài khoản trên máy"){
            AlertDialog.Builder(c).setTitle("Xóa tài khoản đang dùng?")
                .setMessage("Xóa thông tin đăng nhập và phiên của tài khoản này, tắt bảo vệ và lịch cập nhật. Không thể hoàn tác. Không ảnh hưởng tài khoản khác.")
                .setNegativeButton("Hủy",null).setPositiveButton("Xóa tài khoản"){_,_->endSession(true)}.show()
        }

    }
    private fun consent(){
        AlertDialog.Builder(this).setTitle("Cho phép kiểm tra Zalo?").setMessage(
            "Android cấp quyền đọc thông báo từ nhiều ứng dụng, kể cả khi chạy nền. AntiScam chỉ xét tên hiển thị và nội dung xem trước Zalo trong hồ sơ này để cảnh báo trên máy. Không lưu văn bản hay gửi tin ra ngoài. Ngữ cảnh hết hạn sau 2 phút không hoạt động. Bạn có thể tắt bảo vệ và thu hồi quyền bất kỳ lúc nào.")
            .setNegativeButton("Để sau",null).setPositiveButton("Đồng ý"){_,_->
                monitor.update(this,true);draw()
                if(!monitor.hasAccess(this))accessSettings() else if(!monitor.canPost(this))alerts()
            }.show()
    }
    private fun open(i:Intent) { try{startActivity(i)}catch(_:RuntimeException){toast("Hãy mở Cài đặt Android để cấp quyền.")} }
    private fun accessSettings()=open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    private fun notificationSettings(pkg:String=packageName)=open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,pkg))
    private fun zaloPreferences(){
        // Resolve the published preferences category, not an internal activity name.
        val prefs=Intent(Intent.ACTION_MAIN).addCategory(Notification.INTENT_CATEGORY_NOTIFICATION_PREFERENCES)
            .setPackage(zaloPackage)
        val target=packageManager.queryIntentActivities(prefs,0).mapNotNull { it.activityInfo }
            .firstOrNull { it.exported && it.packageName==zaloPackage }
        if(target!=null)try {
            startActivity(prefs.setClassName(zaloPackage,target.name))
            return
        }catch(_:ActivityNotFoundException){}catch(_:SecurityException){}
        toast("Trong Zalo: Cá nhân → Cài đặt → Thông báo.")
        notificationSettings(zaloPackage)
    }
    private fun alerts(){
        val p=getSharedPreferences("zalo",MODE_PRIVATE)
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED && !p.getBoolean("asked",false)){
            p.edit().putBoolean("asked",true).apply()
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),102)
        }else notificationSettings()
    }
    private fun toast(s:String){Toast.makeText(this,s,Toast.LENGTH_SHORT).show()}
    private fun exportCounts() {
        val s=monitor.stats
        val o=JSONObject().put("app",packageName).put("scope","session_counts_only")
            .put("connected",monitor.connected).put("enabled",monitor.enabled(this))
            .put("listenerAllowed",monitor.hasAccess(this)).put("urgentAllowed",monitor.canPost(this))
            .put("reviewAllowed",monitor.canPost(this,true)).put("latencyBasis","callback_to_notify_ms")
            .put("decisionSamples",s.decisionCount).put("decisionP50",s.decisionPercentile(50)?:JSONObject.NULL)
            .put("decisionP95",s.decisionPercentile(95)?:JSONObject.NULL)
            .put("samples",s.sampleCount).put("p50",s.percentile(50)?:JSONObject.NULL).put("p95",s.percentile(95)?:JSONObject.NULL)
        Observation.values().forEach{o.put(it.name,s[it])}
        o.put("ingressTechnicalTotals",JSONObject(IngressDiagnostics.snapshot(this)))
        val r=monitor.review
        o.put("feedback",JSONObject().put("alert_needed",r.tp).put("alert_unneeded",r.fp)
            .put("no_alert_needed",r.fn).put("no_alert_unneeded",r.tn))
        monitor.field?.let{
            it.timeout(SystemClock.elapsedRealtime())
            o.put("field",JSONObject().put("state",it.outcome).put("count",it.count)
                .put("seen",it.seenBanner ?: JSONObject.NULL))
        }
        pendingExport=o.toString(2)
        try {
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json")
                .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"AntiScam-SoDem.json"),100)
        }catch(_:RuntimeException){pendingExport=null;toast("Không thể mở trình lưu tệp.")}
    }
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode!=100)return
        val payload=pendingExport
        pendingExport=null
        val uri=data?.data
        if(resultCode!=RESULT_OK||uri==null)return
        if(payload==null){toast("Chọn lưu lại để tạo bản mới.");return}
        try{
            requireNotNull(contentResolver.openOutputStream(uri)).bufferedWriter().use{it.write(payload)}
            toast("Đã lưu số đếm")
        }catch(_:Exception){toast("Chưa lưu được số đếm")}
    }
}
