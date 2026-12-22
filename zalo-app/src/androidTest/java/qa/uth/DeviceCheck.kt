package qa.uth
import android.app.*
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.*
import android.view.*
import android.widget.*
import com.uth.smsguard.Accounts
import com.uth.smsguard.CheckActivity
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
        if (Build.VERSION.SDK_INT >= 33) {
            check(app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
        }
        val inbox=ZaloInbox(app)
        check(!ZaloMonitor.enabled(app))
        runOnMainSync { ZaloMonitor.connected(app,true); ZaloMonitor.update(app,true) }
        try {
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
        }finally{runOnMainSync {ZaloMonitor.update(app,false)}}
    }
    private fun texts(v:View):List<String>{
        if(v is TextView)return listOf(v.text.toString())
        if(v !is ViewGroup)return emptyList()
        return (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
    }
    override fun onStart(){
        val out=Bundle()
        var stage="emulator_guard"
        var fixture: Accounts? = null
        var resultCode = Activity.RESULT_CANCELED
        try{
            check(Build.HARDWARE == "ranchu" || Build.HARDWARE == "goldfish")
            stage="load"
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
            val accounts = Accounts.local(targetContext)
            if (!accounts.active()) {
                // Exercise the normal registration path without bypassing the app's session gate.
                val alias = "qa_" + UUID.randomUUID().toString().take(8)
                check(accounts.submit(alias, UUID.randomUUID().toString(), register = true))
                fixture = accounts
            }
            check(accounts.active())
            val tests=listOf(Intent.ACTION_SEND to "Gửi mã OTP cho mình",
                Intent.ACTION_PROCESS_TEXT to "Hôm nay đi học không?")
            tests.forEachIndexed{ i, (action,text)->
                stage="ui_"+i
                val key=if(i==0)Intent.EXTRA_TEXT else Intent.EXTRA_PROCESS_TEXT
                val intent=Intent(action).setPackage(targetContext.packageName)
                    .setType("text/plain").putExtra(key,text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val resolved = intent.resolveActivity(targetContext.packageManager)
                check(resolved?.className == CheckActivity::class.java.name)
                val activity=startActivitySync(intent.setComponent(resolved))
                val desired=if(i==0)"Dừng lại và xác minh" else "Chưa thấy dấu hiệu rõ"
                var ok=false
                val deadline=SystemClock.elapsedRealtime()+25000L
                try {
                    while(!ok && SystemClock.elapsedRealtime()<deadline){
                        runOnMainSync {
                            check(!activity.isFinishing && !activity.isDestroyed)
                            ok=texts(activity.window.decorView).any{it.startsWith(desired)}
                        }
                        if(!ok)SystemClock.sleep(100)
                    }
                    check(ok)
                } finally {
                    runOnMainSync { activity.finish() }
                }
                out.putString("ui_"+i,"PASS")
                waitForIdleSync()
            }
            if(callbacks){stage="synthetic_inbox";simulate(out)}
            out.putString("result","PASS")
            resultCode = Activity.RESULT_OK
        }catch(e:Throwable){
            out.putString("failure",stage+" / "+e.javaClass.simpleName)
            out.putString("test_stack",e.stackTrace.filter { it.className.startsWith("qa.uth.") }.joinToString("\n"))
        } finally {
            if (fixture?.logout() == false) {
                out.remove("result")
                out.putString("cleanup_failure", "ui_session_logout")
                resultCode = Activity.RESULT_CANCELED
            }
            finish(resultCode,out)
        }
    }
}
