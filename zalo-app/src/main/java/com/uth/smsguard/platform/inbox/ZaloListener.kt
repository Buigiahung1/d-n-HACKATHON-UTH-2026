@file:Suppress("DEPRECATION")
package com.uth.smsguard.platform.inbox

import android.app.*
import android.content.*
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.uth.smsguard.MainActivity
import com.uth.smsguard.R
import com.uth.smsguard.displayName
import com.uth.smsguard.tone

internal fun loadH0(c:Context)=LearnedRisk(c.assets.open("uth2_signals.txt"),c.assets.open("uth2_weights.txt"),
    try { c.assets.open("support12.txt").use { it.readBytes() } } catch (_:java.io.IOException){ null },
    try { c.assets.open("intent12.txt").use { it.readBytes() } } catch (_:java.io.IOException){ null })
internal object ZaloMonitor {
    private const val ALERT=21
    private const val NUDGE=23
    private const val CHANNEL="zalo_high_risk"
    private const val QUIET="zalo_high_risk_silent"
    private const val SOFT="zalo_review"
    private const val SINCE="enabled_since"
    private val main=Handler(Looper.getMainLooper())
    private val jobs by lazy { Handler(HandlerThread("OfflineZalo").apply{ start() }.looper) }
    private val deliveries=Delivery()
    // Only accessed by the analysis thread.
    private var engine=Decision(null)
    // Only the newest accepted suggestion needs a topic. Never queue a dictionary
    // lookup on the thread deciding whether a subsequent message needs an alert.
    private val topicRequest=Any()
    private val topicJobs=lazy { Handler(HandlerThread("ZaloTopics",Process.THREAD_PRIORITY_BACKGROUND).apply{ start() }.looper) }
    private var news:NewsTopics?=null
    private var generation=0

    private var offset=0L
    private var running=false
    private var pending=0
    var connected=false
        private set
    var modelState="Chưa bật"
        private set
    var stats=SessionStats()
        private set
    var history=listOf<Outcome>()
        private set
    var sender:String?=null
        private set
    fun hideName(c:Context)=prefs(c).getBoolean("hide_sender",true)
    fun setHidden(c:Context,hide:Boolean){
        prefs(c).edit().putBoolean("hide_sender",hide).apply()
        if(hide)manager(c).apply{cancel(ALERT);cancel(NUDGE)}
    }
    fun reconnect(c:Context){
        if(enabled(c) && hasAccess(c) && !connected)runCatching {
            NotificationListenerService.requestRebind(ComponentName(c,ZaloListener::class.java))
        }
    }
    var last:Outcome?=null
        private set
    var topic:String?=null
        private set
    var review=FieldReview()
        private set
    var field:LiveCheck?=null
        private set
    private val finishCheck=Runnable { field?.timeout(SystemClock.elapsedRealtime());changes() }
    fun startField(){
        if(!running)return
        main.removeCallbacks(finishCheck)
        field=LiveCheck(SystemClock.elapsedRealtime(),System.currentTimeMillis())
        main.postDelayed(finishCheck,120000)
        changes()
    }
    fun clearField(){
        main.removeCallbacks(finishCheck)
        field=null
        changes()
    }
    fun mark(target:Outcome, risky:Boolean):Boolean {
        if(last!==target || review.rated)return false
        review=review.vote(target.post,risky)
        changes()
        return true
    }
    var onChange:(()->Unit)?=null
    private fun changes(){onChange?.invoke()}
    private val expire=Runnable{sender=null;last=null;topic=null;changes()}
    private val clean=object:Runnable{
        override fun run(){
            if(!running)return
            val now=SystemClock.elapsedRealtime()
            deliveries.expire(now)
            jobs.post { engine.expire(SystemClock.elapsedRealtime()) }
            main.postDelayed(this,15000)
        }
    }
    private fun prefs(c:Context)=c.getSharedPreferences("zalo",Context.MODE_PRIVATE)
    fun since(c:Context)=prefs(c).getLong(SINCE,0)
    fun enabled(c:Context)=com.uth.smsguard.Accounts.local(c).active() && since(c)>0
    fun quiet(c:Context)=prefs(c).getBoolean("quiet",false)
    fun setQuiet(c:Context,v:Boolean) { prefs(c).edit().putBoolean("quiet",v).apply() }
    fun hasAccess(c:Context):Boolean {
        val service=ComponentName(c,ZaloListener::class.java)
        return try {
            if(Build.VERSION.SDK_INT>=27) manager(c).isNotificationListenerAccessGranted(service)
            else Settings.Secure.getString(c.contentResolver,"enabled_notification_listeners")
                .orEmpty().split(':').any{ ComponentName.unflattenFromString(it)==service }
        } catch (_:SecurityException){false}
    }
    private fun manager(c:Context)=c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private fun channel(c:Context,soft:Boolean)=if(soft) SOFT else if(quiet(c)) QUIET else CHANNEL
    fun canPost(c:Context,soft:Boolean=false):Boolean {
        val m=manager(c)
        return m.areNotificationsEnabled() &&
            m.getNotificationChannel(channel(c,soft))?.importance!=NotificationManager.IMPORTANCE_NONE
    }
    fun update(c:Context,enabled:Boolean) {
        prefs(c).edit().putLong(SINCE,if(enabled)System.currentTimeMillis() else 0).apply()
        if(!enabled)reset(c) else {reconnect(c);sync(c)}
    }
    fun connected(c:Context,value:Boolean){
        connected=value
        if(!value)reset(c) else sync(c)
        changes()
    }
    fun sync(c:Context) {
        val app=c.applicationContext
        if(!enabled(c)||!hasAccess(c)||!connected){
            if(running)reset(c)
            return
        }
        if(running)return
        running=true
        offset=SystemClock.elapsedRealtime()-System.currentTimeMillis()
        val version=++generation
        modelState="Đang nạp H0"
        main.postDelayed(clean,15000)
        jobs.post {
            val model=try{loadH0(app)}catch(_:Exception){null}
            engine=Decision(model)
            main.post {
                if(version==generation){
                    modelState=if(model==null)"Lỗi H0 · chỉ dùng luật" else "H0 sẵn sàng"
                    changes()
                }
            }
        }
    }
    fun reset(c:Context) {
        generation++
        main.removeCallbacks(clean)
        main.removeCallbacks(expire)
        if(running){
            jobs.removeCallbacksAndMessages(null)
            jobs.post { engine.clear();engine=Decision(null) }
            if(topicJobs.isInitialized()){
                topicJobs.value.removeCallbacksAndMessages(null)
                topicJobs.value.post {news=null}
            }
        }
        main.removeCallbacks(finishCheck)
        field=null
        running=false
        pending=0
        modelState="Chưa hoạt động"
        deliveries.clear()
        stats=SessionStats()
        review=FieldReview()
        sender=null;last=null
        history=emptyList()
        topic=null
        manager(c).apply {cancel(ALERT);cancel(NUDGE)}
        changes()
    }
    fun resetStats(){
        if(topicJobs.isInitialized())topicJobs.value.removeCallbacksAndMessages(topicRequest)
        stats=SessionStats()
        review=FieldReview()
        sender=null;last=null
        topic=null
        clearField()
    }
    fun clearHistory(c:Context){
        if(topicJobs.isInitialized())topicJobs.value.removeCallbacksAndMessages(topicRequest)
        history=emptyList()
        sender=null;last=null
        topic=null
        manager(c).apply{cancel(ALERT);cancel(NUDGE)}
        changes()
    }
    fun count(event:Observation,ms:Long?=null){
        stats=stats.add(event,ms)
        changes()
    }
    fun process(c:Context,key:String,thread:String?,body:String,stamp:Long,received:Long,name:CharSequence?=null){
        val app=c.applicationContext
        if(!running)sync(app)
        if(!running)return
        val now=SystemClock.elapsedRealtime()
        val wall=System.currentTimeMillis()
        if(pending>=32)return count(Observation.CAPPED)
        val dispatch=deliveries.accept(key,thread,body,stamp,since(app),wall,now)
        when(dispatch){
            Dispatch.DUPLICATE->return count(Observation.DUPLICATE)
            Dispatch.LATE->count(Observation.LATE)
            Dispatch.STALE->return count(Observation.SKIPPED)
            else->Unit
        }
        val version=generation
        // Preserve event spacing even when several messages arrived in one update.
        // Use a stable translation for every event in this session. Sampling two
        // clocks per message can reverse two closely spaced timestamps.
        val eventTime=stamp+offset
        // A fresh late message can still contain a direct request. It must never
        // inherit later evidence or mutate context for the next ordered turn.
        val route=thread.takeUnless { dispatch==Dispatch.LATE }
        val shown=displayName(name)
        pending++
        jobs.post {
            val result=try{engine.apply(route,body,eventTime)}catch(_:Exception){ null }
            main.post work@{
                if(version!=generation)return@work
                pending--
                if(!enabled(app)||!hasAccess(app)||!connected){reset(app);return@work}
                if(result==null){count(Observation.ERROR);return@work}
                review=review.next()
                if(topicJobs.isInitialized())topicJobs.value.removeCallbacksAndMessages(topicRequest)
                sender=shown;last=result
                topic=null
                main.removeCallbacks(expire)
                main.postDelayed(expire,120000)
                count(if(route==null)Observation.SINGLE else Observation.ROUTABLE,SystemClock.elapsedRealtime()-received)
                if(result.failed)count(Observation.ERROR)
                if(result.ai!=null)count(Observation.MODEL)
                if((result.ai?.used ?: 0)>1)count(Observation.LINKED)
                if(result.rule==ZaloNotice.REVIEW)count(Observation.REVIEW)
                var sent=false
                if(result.post){
                    history=(listOf(result)+history).take(30)
                    count(if(result.rule.urgent)Observation.HIGH else Observation.NUDGE)
                    if(result.borrow)count(Observation.LOAN)
                    if(post(app,result,shown)){
                        sent=true
                        count(Observation.POSTED,SystemClock.elapsedRealtime()-received)
                        count(if(result.rule.urgent)Observation.HIGH_SENT else Observation.NUDGE_SENT)
                    }else count(Observation.BLOCKED)
                    matchTopic(app,body,result,version)
                }
                field?.let {
                    it.record(received,stamp,route,result.ai?.used,result.rule.urgent,sent)
                    if(it.done)main.removeCallbacks(finishCheck)
                    changes()
                }
            }
        }
    }

    private fun matchTopic(app:Context,body:String,result:Outcome,version:Int) {
        val worker=topicJobs.value
        worker.postAtTime({
            val hit=try {
                val index=news ?: NewsTopics(app.assets.open("topics.bin")).also{news=it}
                index.topic(body)
            }catch(_:Exception){null}
            if(hit!=null)main.post{ if(version==generation && last===result){topic=hit;changes()} }
        },topicRequest,SystemClock.uptimeMillis()+1000L)
    }

    private fun post(c:Context,result:Outcome,shown:String?):Boolean {
        val notice=result.finalNotice
        val soft=!notice.urgent
        return try {
            val m=manager(c)
            val ch=channel(c,soft)
            val hidden=hideName(c)
            val suffix=if(!hidden && shown!=null)" · $shown (chưa xác minh)" else ""
            val title="Zalo · "+result.tone.label+suffix
            val body=result.reason+" "+notice.advice+" Xác minh qua số đã lưu."
            if(!m.areNotificationsEnabled())return false
            val current=m.getNotificationChannel(ch)
            if(current?.importance==NotificationManager.IMPORTANCE_NONE)return false
            if(current==null)m.createNotificationChannel(NotificationChannel(ch,when(ch){
                SOFT->"Gợi ý xác minh";QUIET->"Cảnh báo yên lặng";else->"Cảnh báo khẩn"
            },when(ch){ SOFT->NotificationManager.IMPORTANCE_LOW; QUIET->NotificationManager.IMPORTANCE_DEFAULT
                else->NotificationManager.IMPORTANCE_HIGH }).apply{
                lockscreenVisibility=Notification.VISIBILITY_PRIVATE
                if(ch!=CHANNEL){setSound(null,null);enableVibration(false)}
            })
            if(current==null && m.getNotificationChannel(ch)?.importance==NotificationManager.IMPORTANCE_NONE)return false
            val intent=Intent(c,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val id=if(soft)NUDGE else ALERT
            val pi=PendingIntent.getActivity(c,id,intent.putExtra("history",true),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n=Notification.Builder(c,ch).setSmallIcon(R.drawable.ic_sms_alert)
                .setContentTitle(title).setContentText(body).setStyle(Notification.BigTextStyle().bigText(body))
                .setColor(if(soft)0xffa36200.toInt() else 0xffba2036.toInt())
                .setVisibility(if(hidden)Notification.VISIBILITY_PRIVATE else Notification.VISIBILITY_PUBLIC).setAutoCancel(true)
                .setPublicVersion(Notification.Builder(c,ch).setSmallIcon(R.drawable.ic_sms_alert)
                    .setContentTitle("Zalo · "+result.tone.label).setContentText("Mở ứng dụng để xác minh").build())
                .setContentIntent(pi).setTimeoutAfter(120000L).build()
            m.notify(id,n)
            true
        }catch(_:RuntimeException){false}
    }
}

class ZaloListener: NotificationListenerService(){
    override fun onListenerConnected(){ IngressDiagnostics.record(this,"connected");ZaloMonitor.connected(this,true) }
    override fun onListenerDisconnected(){
        IngressDiagnostics.record(this,"disconnected")
        ZaloMonitor.connected(this,false)
        if(ZaloMonitor.enabled(this) && ZaloMonitor.hasAccess(this)) {
            try { requestRebind(ComponentName(this,ZaloListener::class.java)) } catch(_:RuntimeException){ /* wait for system rebind */ }
        }
    }
    override fun onDestroy(){ ZaloMonitor.connected(this,false);super.onDestroy() }
    private val inbox by lazy {ZaloInbox(this)}
    override fun onNotificationPosted(posted:StatusBarNotification){
        IngressDiagnostics.record(this,"callback")
        inbox.receive(posted)
    }
}

/** Android event boundary. The service and the offline fixture share this exact parser. */
internal class ZaloInbox(private val context:Context) {
    private fun hidden()=ZaloMonitor.count(Observation.HIDDEN)
    private fun skip()=ZaloMonitor.count(Observation.SKIPPED)

    fun receive(posted:StatusBarNotification){
        val received=SystemClock.elapsedRealtime()
        val gate=if(posted.packageName!="com.zing.zalo")IngressGate.OTHER_APP else
            ingressGate(posted.packageName,posted.user==Process.myUserHandle(),
                ZaloMonitor.enabled(context),ZaloMonitor.hasAccess(context))
        IngressDiagnostics.record(context,gate.name)
        if(gate!=IngressGate.ACCEPT)return
        ZaloMonitor.count(Observation.RECEIVED)
        val n=posted.notification
        if(!ZaloContextPolicy.isFresh(ZaloMonitor.since(context),posted.postTime,System.currentTimeMillis()) ||
            n.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT)!=0 ||
            n.category in setOf(Notification.CATEGORY_CALL,Notification.CATEGORY_TRANSPORT,
                Notification.CATEGORY_SERVICE,Notification.CATEGORY_PROGRESS,Notification.CATEGORY_ALARM))return skip()
        try {
            val extras=n.extras ?: return hidden()
            val batch=extras.getParcelableArray(Notification.EXTRA_MESSAGES)
            if(!batch.isNullOrEmpty()){
                if(batch.size>12)ZaloMonitor.count(Observation.CAPPED)
                if(Build.VERSION.SDK_INT>=30){
                    val own=extras.getParcelable<Person>(Notification.EXTRA_MESSAGING_PERSON)
                    val messages=Notification.MessagingStyle.Message.getMessagesFromBundleArray(batch.takeLast(12).toTypedArray())
                    if(messages.isEmpty())return hidden()
                    for(msg in messages.sortedBy{it.timestamp}){
                        val p=msg.senderPerson
                        if(p==null || p==own || (!p.key.isNullOrBlank() && p.key==own?.key) ||
                            (!p.uri.isNullOrBlank() && p.uri==own?.uri)){skip();continue}
                        val body=usablePreview(msg.text,null)
                        if(body==null){hidden();continue}
                        val direct=extras.containsKey(Notification.EXTRA_IS_GROUP_CONVERSATION) &&
                            !extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION,true) &&
                            extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE).isNullOrBlank()
                        val thread=Route.route(n.shortcutId,p.key,p.uri,direct)
                        ZaloMonitor.count(Observation.EXTRACTED)
                        ZaloMonitor.process(context,posted.key,thread,body,msg.timestamp.takeIf{it>0} ?: posted.postTime,received,p.name)
                    }
                }else{
                    readLegacy(posted,n,extras,batch,received)
                }
            }else{
                val body=usablePreview(extras.getCharSequence(Notification.EXTRA_BIG_TEXT),
                    extras.getCharSequence(Notification.EXTRA_TEXT)) ?: return hidden()
                ZaloMonitor.count(Observation.EXTRACTED)
                ZaloMonitor.process(context,posted.key,null,body,n.`when`.takeIf {it>0L} ?: posted.postTime,received,extras.getCharSequence(Notification.EXTRA_TITLE))
            }
        }catch(_:RuntimeException){ZaloMonitor.count(Observation.ERROR)}
    }

    internal fun readLegacy(posted:StatusBarNotification,n:Notification,extras:Bundle,
                            batch:Array<out android.os.Parcelable>,received:Long) {
        // On Android 8–10 Android supplies a Bundle per turn. Never use
        // names or the notification ID to reconstruct conversation identity.
        val valid=batch.takeLast(12).filterIsInstance<Bundle>()
        if(valid.isEmpty())return hidden()
        val own=if(Build.VERSION.SDK_INT>=28)extras.getParcelable<Person>(Notification.EXTRA_MESSAGING_PERSON) else null
        for(b in valid.sortedBy {it.getLong("time")}) {
            try {
                val msgText=usablePreview(b.getCharSequence("text"),null)
                if(msgText==null){hidden();continue}
                val thread=if(Build.VERSION.SDK_INT>=28){
                    val sender=b.getParcelable<Person>("sender_person")
                    if(sender==null && b.getCharSequence("sender").isNullOrBlank() ||
                        sender!=null && (sender==own || (!sender.key.isNullOrBlank() && sender.key==own?.key) ||
                            (!sender.uri.isNullOrBlank() && sender.uri==own?.uri))){skip();continue}
                    val direct=extras.containsKey(Notification.EXTRA_IS_GROUP_CONVERSATION) &&
                        !extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION,true) &&
                        extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE).isNullOrBlank()
                    Route.route(n.shortcutId,sender?.key,sender?.uri,direct)
                }else{
                    if(b.getCharSequence("sender").isNullOrBlank()){skip();continue}
                    null
                }
                ZaloMonitor.count(Observation.EXTRACTED)
                ZaloMonitor.process(context,posted.key,thread,msgText,b.getLong("time").takeIf{it>0} ?: posted.postTime,received,
                    b.getCharSequence("sender") ?: if(Build.VERSION.SDK_INT>=28)b.getParcelable<Person>("sender_person")?.name else null)
            }catch(_:RuntimeException){ZaloMonitor.count(Observation.ERROR)}
        }
    }
}
