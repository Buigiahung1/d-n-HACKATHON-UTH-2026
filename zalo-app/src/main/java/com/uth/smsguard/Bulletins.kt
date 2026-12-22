package com.uth.smsguard

import android.app.job.*
import android.content.*
import android.net.*
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONArray

internal object Bulletins {
    private const val JOB=4401
    private val loading=AtomicBoolean()
    private var epoch=0
    fun prefs(c:Context)=c.getSharedPreferences("bulletins",Context.MODE_PRIVATE)
    fun enabled(c:Context)=prefs(c).getBoolean("consent",false) && Accounts.local(c).active()
    fun network(c:Context):Boolean {
        val cm=c.getSystemService(ConnectivityManager::class.java)
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)==true
    }
    @Synchronized fun consent(c:Context,on:Boolean) {
        epoch++
        val jobs=c.getSystemService(JobScheduler::class.java)
        jobs.cancel(JOB)
        val scheduled=on && runCatching {
            jobs.schedule(JobInfo.Builder(JOB,ComponentName(c,BulletinJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true)
                .setPeriodic(12*60*60*1000L).build())==JobScheduler.RESULT_SUCCESS
        }.getOrDefault(false)
        prefs(c).edit().putBoolean("consent",scheduled)
            .putString("status",if(on && !scheduled)"Không thể lên lịch cập nhật." else "").apply()
    }
    fun items(c:Context):List<Article> {
        val rows=runCatching { JSONArray(prefs(c).getString("rows","[]")) }.getOrDefault(JSONArray())
        return (0 until minOf(rows.length(),10)).mapNotNull { index ->
            val row=rows.optJSONArray(index) ?: return@mapNotNull null
            val path=row.optString(0)
            if(articlePath.matches(path) && row.length()==3) Article(path,row.optString(1),row.optString(2)) else null
        }.ifEmpty { listOf(Article("/bai-viet/nang-cao-canh-giac-truoc-25-kich-ban-lua-dao-tren-khong-gian-mang-nam-2026-1788865614",
            "Nâng cao cảnh giác trước 25 kịch bản lừa đảo trên không gian mạng năm 2026","08/09/2026")) }
    }
    @Synchronized fun refresh(c:Context, done:()->Unit) {
        if(!enabled(c) || !loading.compareAndSet(false,true)){done();return}
        val version=epoch
        val app=c.applicationContext
        Thread {
            try {
                if(!network(app))throw java.io.IOException()
                val conn=URL(FEED).openConnection() as HttpsURLConnection
                val rows=JSONArray()
                try {
                    conn.instanceFollowRedirects=false
                    conn.connectTimeout=12000
                    conn.readTimeout=15000
                    check(synchronized(this){epoch==version && enabled(app)} && conn.responseCode==200)
                    val html=conn.inputStream.bufferedReader().use { reader ->
                        val text=StringBuilder()
                        val buf=CharArray(8192)
                        while(true){
                            check(synchronized(this){epoch==version})
                            val n=reader.read(buf)
                            if(n<0)break
                            check(text.length+n<=1500000)
                            text.append(buf,0,n)
                        }
                        text.toString()
                    }
                    articles(html).forEach { rows.put(JSONArray().put(it.path).put(it.title).put(it.date)) }
                    check(rows.length()>0)
                } finally { conn.disconnect() }
                synchronized(this) {
                    if(epoch==version && enabled(app))prefs(app).edit().putString("rows",rows.toString())
                        .putLong("updated",System.currentTimeMillis()).putString("status","").apply()
                }
            } catch(_:Exception) {
                synchronized(this) {
                    if(epoch==version)prefs(app).edit().putString("status","Không cập nhật được. Đang giữ bản trước.").apply()
                }
            } finally {loading.set(false);done()}
        }.start()
    }
}

class BulletinJob:JobService(){
    override fun onStartJob(params:JobParameters):Boolean {
        if(!Bulletins.enabled(this))return false
        Bulletins.refresh(this){jobFinished(params,false)}
        return true
    }
    override fun onStopJob(params:JobParameters)=false
}
