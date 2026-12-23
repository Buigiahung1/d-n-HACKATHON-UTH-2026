package qa.uth
import android.app.*
import android.content.Intent
import android.os.*
import android.view.*
import android.widget.*
import com.uth.smsguard.CheckActivity
import com.uth.smsguard.Accounts
import com.uth.smsguard.platform.inbox.*
import java.util.UUID

// Test-only instrumentation, packaged separately. Runs the target's own code and assets.
class DeviceCheck: Instrumentation(){
    private var callbacks=false
    override fun onCreate(arguments:Bundle?) {
        super.onCreate(arguments)
        callbacks=arguments?.getString("synthetic")=="true"
        start()
    }
    @Suppress("DEPRECATION")
    private fun simulate(out:Bundle) {
        val app=targetContext
        check(ZaloMonitor.hasAccess(app))
        android.database.MatrixCursor(arrayOf("date","body")).use { sms ->
            listOf("Khuyen mai","Goi cuoc di dong","Dich vu cong","Gửi mã OTP cho mình 123456","Chào bạn").forEach {
                sms.addRow(arrayOf<Any>(0L,it))
            }
            val rows=com.uth.smsguard.classifyInbox(sms,CancellationSignal())
            check(rows.map { it.second.name }==listOf("STATE","SERVICE","SPAM","RISK","UNKNOWN"))
            check(rows.none { it.first.contains("123456") })
            out.putString("sms_cursor","PASS")
        }
        val inbox=ZaloInbox(app)
        val wasEnabled=ZaloMonitor.enabled(app)
        if(wasEnabled)runOnMainSync { ZaloMonitor.update(app,false) }
        check(!ZaloMonitor.enabled(app))
        val acceptedBefore=IngressDiagnostics.snapshot(app)["ACCEPT"] ?: 0L
        runOnMainSync { ZaloMonitor.connected(app,true); ZaloMonitor.update(app,true) }
        try {
            val waiting=startActivitySync(Intent(app,com.uth.smsguard.MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            val initial=mutableListOf<String>()
            runOnMainSync {
                initial.addAll(texts(waiting.window.decorView))
                waiting.finish()
            }
            waitForIdleSync()
            check(initial.contains("Đã nhận 0 · Đọc được 0 · Đã xét 0"))
            check(initial.contains("Dán hoặc nhập tin để kiểm tra"))
            check(initial.none { it=="Đang bảo vệ Zalo" })
            out.putString("no_event_fallback","PASS")
            val texts=listOf("Gửi OTP cho mình","Đừng gửi mã xác nhận cho ai","Chiều đi học không","Gửi mật khẩu đăng nhập cho mình")
            val n=20
            repeat(n){ i->
                SystemClock.sleep(140)
                runOnMainSync{
                    val t=System.currentTimeMillis()
                    val style=Notification.MessagingStyle("Test owner")
                    val index=i%texts.size
                    style.addMessage(texts[index],t,"Demo")
                    val msg=Notification.Builder(app,"sim").setStyle(style).setSmallIcon(android.R.drawable.ic_dialog_alert).build()
                    val p="com.zing.zalo"
                    val posted=android.service.notification.StatusBarNotification(p,p,i,null,1000,0,0,msg,android.os.Process.myUserHandle(),t)
                    inbox.receive(posted)
                    inbox.receive(posted)
                }
                val deadline=SystemClock.elapsedRealtime()+20000
                var ready=false
                while(!ready && SystemClock.elapsedRealtime()<deadline){
                    SystemClock.sleep(30)
                    runOnMainSync{ready=ZaloMonitor.stats.classified==i+1}
                }
                check(ready)
            }
            runOnMainSync{
                val stats=ZaloMonitor.stats
                out.putInt("app_n",stats.decisionCount)
                out.putLong("app_p50_ms",stats.decisionPercentile(50)?:-1)
                out.putLong("app_p95_ms",stats.decisionPercentile(95)?:-1)
                out.putInt("posted",stats.sampleCount)
                out.putLong("notify_p50_ms",stats.percentile(50)?:-1)
                out.putLong("notify_p95_ms",stats.percentile(95)?:-1)
                out.putInt("duplicate",stats[Observation.DUPLICATE])
                out.putInt("error",stats[Observation.ERROR])
                val alerts=app.getSystemService(NotificationManager::class.java)!!.activeNotifications
                out.putInt("active",alerts.size)
                check(ZaloMonitor.sender=="Demo")
                val alert=alerts.first { it.id==21 }.notification
                check(!alert.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("Demo"))
                check(alert.visibility==Notification.VISIBILITY_PRIVATE)
                check(!alert.publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("Demo"))
                out.putString("private_sender","PASS")
            }
            check(out.getInt("app_n")==20 && out.getInt("posted")==10 && out.getInt("duplicate")==20 && out.getInt("error")==0)
            check((IngressDiagnostics.snapshot(app)["ACCEPT"] ?: 0L)-acceptedBefore==40L)
            runOnMainSync {
                val t=System.currentTimeMillis()
                val msg=Notification.Builder(app,"sim").setContentText("Gửi mã OTP cho mình")
                    .setSmallIcon(android.R.drawable.ic_dialog_alert).build()
                msg.extras.putParcelableArray(Notification.EXTRA_MESSAGES,emptyArray<Bundle>())
                val p="com.zing.zalo"
                inbox.receive(android.service.notification.StatusBarNotification(p,p,88,null,1000,0,0,msg,android.os.Process.myUserHandle(),t))
                out.putInt("preview_extracted",ZaloMonitor.stats[Observation.EXTRACTED])
            }
            check(out.getInt("preview_extracted")==41)
            val limit=SystemClock.elapsedRealtime()+20000
            var classified=false
            while(!classified && SystemClock.elapsedRealtime()<limit){
                SystemClock.sleep(40)
                runOnMainSync { classified=ZaloMonitor.stats.classified==21 && ZaloMonitor.last?.rule?.urgent==true }
            }
            check(classified)
            out.putString("empty_batch_preview","PASS")
            compareSources(inbox,out)
            var nudgesBefore=0
            runOnMainSync {
                nudgesBefore=ZaloMonitor.stats[Observation.NUDGE_SENT]
                val msg=Notification.Builder(app,"sim").setSmallIcon(android.R.drawable.ic_dialog_alert)
                    .setContentText("Nhấp vào mã dưới đây để lấy tiền").build()
                val pkg="com.zing.zalo"
                inbox.receive(android.service.notification.StatusBarNotification(pkg,pkg,90,null,1000,0,0,
                    msg,android.os.Process.myUserHandle(),System.currentTimeMillis()))
            }
            val end=SystemClock.elapsedRealtime()+20000
            var nudged=false
            while(!nudged && SystemClock.elapsedRealtime()<end){
                SystemClock.sleep(40)
                runOnMainSync {
                    nudged=ZaloMonitor.stats[Observation.NUDGE_SENT]==nudgesBefore+1 &&
                        ZaloMonitor.last?.finalNotice==ZaloNotice.CODE_OFFER && ZaloMonitor.sender==null
                }
            }
            check(nudged)
            out.putString("code_offer_no_name","PASS")
        }finally{runOnMainSync {ZaloMonitor.update(app,wasEnabled)}}
    }
    // Synthetic parser input only. Neither posts to Zalo nor exercises OEM delivery.
    @Suppress("DEPRECATION")
    private fun compareSources(inbox:ZaloInbox,out:Bundle){
        val app=targetContext
        val preview=Notification.Builder(app,"sim").setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Khách thử").setContentText("Gửi mã OTP cho mình").build()
        val t=System.currentTimeMillis()
        fun event(pkg:String)=android.service.notification.StatusBarNotification(
            pkg,pkg,89,null,1000,0,0,preview,android.os.Process.myUserHandle(),t)
        lateinit var before:SessionStats
        lateinit var rejected:SessionStats
        val start=IngressDiagnostics.snapshot(app)
        runOnMainSync {
            before=ZaloMonitor.stats
            inbox.receive(event("com.example.other"))
            rejected=ZaloMonitor.stats
        }
        val filtered=IngressDiagnostics.snapshot(app)
        check(filtered.getValue("OTHER_APP")>start.getValue("OTHER_APP"))
        check(filtered.getValue("ACCEPT")==start.getValue("ACCEPT") && rejected==before)
        out.putString("other_source_ignored","PASS")
        runOnMainSync { inbox.receive(event("com.zing.zalo")) }
        val deadline=SystemClock.elapsedRealtime()+20000
        var sent=false
        while(!sent && SystemClock.elapsedRealtime()<deadline){
            SystemClock.sleep(40)
            runOnMainSync {
                val stats=ZaloMonitor.stats
                sent=stats[Observation.RECEIVED]==before[Observation.RECEIVED]+1 &&
                    stats.classified==before.classified+1 &&
                    stats[Observation.HIGH_SENT]==before[Observation.HIGH_SENT]+1
            }
        }
        check(sent && IngressDiagnostics.snapshot(app).getValue("ACCEPT")==start.getValue("ACCEPT")+1)
        val home=startActivitySync(Intent(app,com.uth.smsguard.MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val visible=mutableListOf<String>()
        runOnMainSync {
            visible.addAll(texts(home.window.decorView))
            home.finish()
        }
        check(visible.any{it=="Tên hiển thị: Khách thử · Chưa xác minh"})
        check(visible.any{it=="Đỏ · Dừng lại và xác minh"})
        out.putString("zalo_source_alert_name","PASS")
    }
    private fun texts(v:View):List<String>{
        if(v is TextView)return listOf(v.text.toString())
        if(v !is ViewGroup)return emptyList()
        return (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
    }
    private fun input(v:View):EditText?=when(v){
        is EditText->v
        is ViewGroup->(0 until v.childCount).firstNotNullOfOrNull { input(v.getChildAt(it)) }
        else->null
    }
    // Inject a synthetic text block, never read or replace the OS clipboard.
    private fun smsRiskCheck(out:Bundle){
        val home=startActivitySync(Intent(targetContext,com.uth.smsguard.MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val root=home.window.decorView
        fun tap(label:String){
            val found=arrayListOf<View>()
            root.findViewsWithText(found,label,View.FIND_VIEWS_WITH_TEXT)
            found.filterIsInstance<Button>().firstOrNull{it.text.toString()==label}?.performClick()
        }
        try {
            runOnMainSync { tap("SMS") }
            for((sample,expected) in listOf("Gửi mã OTP cho mình 123456" to "Đỏ · Dừng lại và xác minh",
                "Chiều đi học không?" to "Xanh · Chưa thấy dấu hiệu rõ")){
                var masked=false
                runOnMainSync {
                    val field=input(root)
                    field?.setText(sample)
                    masked=field?.text.toString()==com.uth.smsguard.maskSms(sample) &&
                        texts(root).none{it=="Phân loại" || it=="Sửa phân loại" || it.startsWith("Đỏ ·")}
                    tap("Kiểm tra nguy cơ")
                }
                check(masked)
                val limit=SystemClock.elapsedRealtime()+20000
                var ok=false
                while(!ok && SystemClock.elapsedRealtime()<limit){
                    SystemClock.sleep(50)
                    runOnMainSync{
                        val visible=texts(root)
                        ok=expected in visible && visible.none{it.contains("123456")} &&
                            (!expected.startsWith("Đỏ") || visible.any{it.contains("Không gửi mã OTP")})
                    }
                }
                check(ok)
            }
            out.putString("sms_risk_check","PASS")
        }finally{runOnMainSync{home.finish()};waitForIdleSync()}
    }
    private fun manualCheck(out:Bundle){
        val page=startActivitySync(Intent(targetContext,CheckActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            val root=page.window.decorView
            for((sample,expected) in listOf(
                "Nhấp vào mã này để nhận tiền" to "Kiểm tra trước khi mở mã hoặc liên kết",
                "Gửi mã OTP giúp tôi 123456" to "Dừng lại và xác minh"
            )){
                runOnMainSync {
                    input(root)?.apply { text.clear();text.append(sample) }
                }
                val limit=SystemClock.elapsedRealtime()+20000
                var ok=false
                while(!ok && SystemClock.elapsedRealtime()<limit){
                    SystemClock.sleep(50)
                    runOnMainSync{
                        val visible=texts(root)
                        ok=visible.any { it.startsWith(expected) } && visible.none { it.contains("123456") }
                    }
                }
                check(ok)
            }
            out.putString("manual_block_check","PASS")
        }finally{runOnMainSync { page.finish() }}
    }
    override fun onStart(){
        val out=Bundle()
        var stage="emulator_guard"
        var fixture:Accounts?=null
        var resultCode=Activity.RESULT_CANCELED
        try{
            // Guard before opening any session or UI, even without synthetic inbox tests.
            check(Build.HARDWARE=="ranchu" || Build.HARDWARE=="goldfish")
            stage="load"
            out.putBoolean("session_active",Accounts.local(targetContext).active())
            val model=Decision(loadH0(targetContext))
            val rows=listOf("Mình đổi tài khoản rồi","Chuyển khoản giúp mình","Đừng gọi lại",
                "Đừng đưa OTP cho ai","Gửi mã OTP cho chị","Chiều đi học không?")
            val clock=mutableListOf<Long>()
            stage="decision"
            repeat(12){ j->
                model.clear()
                for((i,text) in rows.withIndex()){
                    val start=System.nanoTime()
                    val o=model.apply(if(i<3)"session" else null,text,i*2000L)
                    val duration=System.nanoTime()-start
                    check(o.ai!=null && !o.failed)
                    check(o.rule.urgent==(i==2 || i==4))
                    if(j>=2)clock.add(duration)
                }
            }
            clock.sort()
            out.putInt("n",clock.size)
            out.putLong("p50_us",clock[29]/1000)
            out.putLong("p95_us",clock[56]/1000)
            sendStatus(1,out)
            stage="ui_session"
            val accounts=Accounts.local(targetContext)
            if(!accounts.active()){
                val alias="qa_"+UUID.randomUUID().toString().take(8)
                check(accounts.submit(alias,UUID.randomUUID().toString(),register=true))
                fixture=accounts
            }
            check(accounts.active())
            val tests=listOf(Intent.ACTION_SEND to "Gửi mã OTP cho mình",
                Intent.ACTION_PROCESS_TEXT to "Hôm nay đi học không?",
                Intent.ACTION_SEND to "Gửi mã OTP cho mình 123456",
                Intent.ACTION_PROCESS_TEXT to "Gửi mã OTP cho mình 123456")
            tests.forEachIndexed{ i, (action,text)->
                stage="ui_"+i
                val key=if(action==Intent.ACTION_SEND)Intent.EXTRA_TEXT else Intent.EXTRA_PROCESS_TEXT
                val intent=Intent(targetContext,CheckActivity::class.java).setAction(action)
                    .setType("text/plain").putExtra(key,text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val activity=startActivitySync(intent)
                val desired=if(i==1)"Chưa thấy dấu hiệu rõ" else "Dừng lại và xác minh"
                var ok=false
                val deadline=SystemClock.elapsedRealtime()+25000L
                while(!ok && SystemClock.elapsedRealtime()<deadline){
                    runOnMainSync { ok=texts(activity.window.decorView).any{it.startsWith(desired)} }
                    if(!ok)SystemClock.sleep(100)
                }
                var masked = true
                runOnMainSync {
                    if(i>=2) {
                        val visible=texts(activity.window.decorView)
                        masked=visible.any{it=="Gửi mã OTP cho mình ••••••"} &&
                            visible.none{it.contains("123456")}
                    }
                    activity.finish()
                }
                if(i>=2){
                    out.putBoolean("ui_${i}_masked",masked)
                    out.putBoolean("ui_${i}_classification",ok)
                }
                check(masked) { "Shared input was not masked" }
                check(ok) { "Expected classification was not shown" }
                out.putString("ui_"+i,"PASS")
                waitForIdleSync()
            }
            stage="manual_block"
            manualCheck(out)
            stage="sms_risk"
            smsRiskCheck(out)
            if(callbacks){stage="synthetic_inbox";simulate(out)}
            out.putString("result","PASS")
            resultCode=Activity.RESULT_OK
        }catch(e:Throwable){
            out.putString("failure",stage+" / "+e.javaClass.simpleName)
            out.putString("test_stack",e.stackTrace.filter { it.className.startsWith("qa.uth.") }.joinToString("\n"))
        }finally{
            if(fixture?.logout()==false){
                out.remove("result")
                out.putString("cleanup_failure","ui_session_logout")
                resultCode=Activity.RESULT_CANCELED
            }
            finish(resultCode,out)
        }
    }
}
