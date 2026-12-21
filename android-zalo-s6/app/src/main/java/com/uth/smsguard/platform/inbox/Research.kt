package com.uth.smsguard.platform.inbox

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Main thread owns mutable state. Loading assets is off-thread, after explicit opt-in. */
internal object Research {
    private val main=Handler(Looper.getMainLooper())
    private val report=MutableStateFlow("Đã tắt phân tích thử.")
    val status=report.asStateFlow()
    private val review=MutableStateFlow(false)
    val suggestCheck=review.asStateFlow()
    private val enabled=MutableStateFlow(false)
    val active=enabled.asStateFlow()
    private var version=0
    private var risk:LearnedRisk?=null
    private var topics:NewsTopics?=null
    private val purge=object:Runnable {
        override fun run() {
            risk?.prune(SystemClock.elapsedRealtime())
            if(enabled.value) main.postDelayed(this,15000)
        }
    }
    private val expire=Runnable { review.value=false; report.value="Hết hạn kết quả. Đang chờ tin mới." }

    fun stop() {
        version++
        main.removeCallbacks(expire)
        main.removeCallbacks(purge)
        risk?.clear()
        risk=null
        topics=null
        review.value=false
        enabled.value=false
        report.value="Đã tắt phân tích thử."
    }
    fun start(context:Context) {
        if(enabled.value) return
        val assets=context.applicationContext.assets
        enabled.value=true
        val current=++version
        report.value="Đang nạp mô hình trên máy…"
        Thread {
            try {
                val model=LearnedRisk(assets.open("uth2_signals.txt"),assets.open("uth2_weights.txt"))
                val news=NewsTopics(assets.open("topics.bin"))
                main.post {
                    if(current==version) {
                        risk=model
                        topics=news
                        report.value="Đã nạp mô hình H0 và News100. Chờ tin Zalo mới có nội dung."
                        main.postDelayed(purge,15000)
                    }
                }
            } catch (_:Exception) {
                main.post {
                    if(current==version) {
                        stop()
                        report.value="Lỗi nạp mô hình thử. Kiểm tra tệp trong APK."
                    }
                }
            }
        }.start()
    }

    // Called only AFTER the ordinary alert path. Never changes its output.
    fun observe(thread:String?, body:String, now:Long, ruleUrgent:Boolean) {
        val model=risk ?: return
        try {
            val result=model.step(thread,body,now)
            val topic=topics?.topic(body)
            val ms=SystemClock.elapsedRealtime()-now
            val message=buildString {
                append("Nhãn AI mô phỏng · "+ms+" ms\n")
                append(if(result.linked) "Cửa sổ ${result.used} lượt. " else "Thiếu khóa ghép. Chỉ xét một tin. ")
                append(when {
                    !result.evidence -> "Chưa đủ dấu hiệu để xét."
                    result.margin>0 -> "AI gợi ý xác minh."
                    else -> "Chưa vượt ngưỡng thử. Vẫn cần thận trọng."
                })
                append("\nChủ đề tham khảo · "+(topic ?: "chưa đủ dấu hiệu"))
                append("\nChỉ xét rủi ro hiện tại. Chưa bật dự báo.")
            }
            review.value=!ruleUrgent && result.evidence && result.margin>0
            report.value=message
            main.removeCallbacks(expire)
            main.postDelayed(expire,120000)
        } catch (_:Exception) {
            stop()
            report.value="Lỗi suy luận thử. Cảnh báo chính vẫn hoạt động theo luật."
        }
    }
}
