@file:Suppress("DEPRECATION")
package com.uth.smsguard

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.text.InputFilter
import android.view.*
import android.view.inputmethod.EditorInfo
import android.widget.*
import com.uth.smsguard.platform.inbox.*

/** Process only intentionally shared plain text. Do not open URI payloads or read the clipboard. */
class CheckActivity:Activity(){
    private lateinit var edit:EditText
    private lateinit var result:TextView
    private lateinit var lines:CheckBox
    private var seq=0
    private val worker=java.util.concurrent.Executors.newSingleThreadExecutor()
    private var task:java.util.concurrent.Future<*>?=null
    private val ink=Color.rgb(16,33,62)
    private val blue=Color.rgb(28,82,196)
    private fun dp(n:Int)=(n*resources.displayMetrics.density+.5f).toInt()
    private fun text(s:String,sz:Int=16,fg:Int=ink)=TextView(this).apply{
        text=s;textSize=sz.toFloat();setTextColor(fg);setPadding(0,dp(7),0,dp(7))
        if(sz>=19)typeface=Typeface.DEFAULT_BOLD
    }
    private fun source():String? {
        val i=intent
        return try{
            if(i.type!="text/plain")return null
            val key=when(i.action){
                Intent.ACTION_SEND->Intent.EXTRA_TEXT
                Intent.ACTION_PROCESS_TEXT->Intent.EXTRA_PROCESS_TEXT
                else->return null
            }
            i.getCharSequenceExtra(key)?.let{
                if(it.length>LocalCheck.MAX_CHARS)null else it.toString().takeIf{v->v.isNotBlank()}
            }
        }catch(_:RuntimeException){null}
    }
    override fun onCreate(b:Bundle?){
        super.onCreate(b)
        if(!Accounts.local(this).active()){
            startActivity(Intent(this,MainActivity::class.java))
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.decorView.systemUiVisibility=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val shared=intent.action==Intent.ACTION_SEND || intent.action==Intent.ACTION_PROCESS_TEXT
        val input=source()
        setIntent(Intent())
        val page=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(20),dp(18),dp(20),dp(20))
        }
        val scroll=ScrollView(this).apply{setBackgroundColor(Color.rgb(245,248,253));addView(page)}
        if(android.os.Build.VERSION.SDK_INT>=35)scroll.setOnApplyWindowInsetsListener{v,i->
            val sys=i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
            v.setPadding(sys.left,sys.top,sys.right,sys.bottom);i
        }
        setContentView(scroll)
        page.addView(text("AntiScam UTH   /   Trên thiết bị",15,blue))
        page.addView(text("Kiểm tra tin nhắn",24))
        page.addView(text(if(shared)"Chỉ xét phần đã chọn · Không nhập mã thật."
            else "Dán để kiểm tra ngay · Không nhập mã thật.",15))
        edit=EditText(this).apply{
            hint="Dán hoặc nhập tin cần kiểm tra"
            setPadding(dp(14),dp(14),dp(14),dp(14));background=android.graphics.drawable.GradientDrawable().apply{setColor(Color.WHITE);cornerRadius=dp(16).toFloat()}
            textSize=17f;setTextColor(ink);minLines=2;maxLines=6;gravity=Gravity.START or Gravity.TOP
            isSaveEnabled=false;importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions=EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            // Never place shared digits (including an OTP) in the visible editor.
            filters=arrayOf(InputFilter.LengthFilter(LocalCheck.MAX_CHARS),InputFilter { src,a,b,_,_,_ ->
                maskSms(src.subSequence(a,b).toString())
            })
            setText(maskSms(input.orEmpty()))
        }
        page.addView(edit)
        lines=CheckBox(this).apply{
            text="Cùng người gửi · Mỗi dòng một tin";textSize=16f;setTextColor(ink);minimumHeight=dp(52)
            isSaveEnabled=false
        }
        page.addView(lines)
        page.addView(Button(this).apply{
            text="Kiểm tra ngay";isAllCaps=false;minimumHeight=dp(54);textSize=17f
            setBackgroundColor(blue);setTextColor(Color.WHITE)
            setOnClickListener{evaluate()}
        })
        result=text("",17).apply{isSaveEnabled=false;accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE}
        page.addView(result)
        page.addView(Button(this).apply{
            text="Xóa và đóng";isAllCaps=false;minimumHeight=dp(52)
            setOnClickListener{wipe();finish()}
        })
        page.addView(text("Kết quả chỉ để tham khảo.",14))
        lines.setOnCheckedChangeListener{_,_->seq++;result.text=""}
        edit.addTextChangedListener(object:android.text.TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){
                val version=++seq
                result.text=""
                // Only use a block the user inserted in the empty, masked field.
                // Never poll the clipboard or count this as a listener event.
                if(!shared && before==0 && start==0 && count>1 && count==s?.length){
                    edit.post { if(version==seq && !isFinishing && !isDestroyed && edit.text.isNotBlank())evaluate() }
                }
            }
            override fun afterTextChanged(s:android.text.Editable?){}
        })
        if(input!=null)evaluate()
        else if(shared)result.text="Không nhận được văn bản hợp lệ hoặc quá dài. Chọn phần tin ngắn hơn."
    }
    private fun evaluate(){
        val raw=edit.text.toString()
        val multi=lines.isChecked
        val version=++seq
        if(raw.length>LocalCheck.MAX_CHARS || raw.isBlank()){
            result.text="Chọn từ 1 đến 4.096 ký tự.";return
        }
        if(multi && raw.lines().count{it.isNotBlank()}>8){result.text="Tối đa 8 tin cho mỗi lần kiểm tra.";return}
        result.text="Đang kiểm tra trên máy…"
        val ctx=applicationContext
        task?.cancel(true)
        task=worker.submit {
            val output=try{
                val model=try{loadH0(ctx)}catch(_:Exception){null}
                val engine=Decision(model)
                val outcomes=LocalCheck.evaluate(raw,multi,engine)
                val warning=if(model==null || outcomes.any{it.failed})"AI chưa sẵn sàng. Chỉ kiểm tra theo quy tắc.\n" else ""
                warning+outcomes.mapIndexed {j,o->
                    val prefix=if(multi)"Lượt "+(j+1)+" · " else ""
                    prefix+o.label+" · "+o.tone.label+if(o.post || j==outcomes.lastIndex)
                        "\n"+listOf(o.reason,o.detail).filter{it.isNotBlank()}.joinToString("\n") else ""
                }.joinToString("\n\n")
            }catch(_:Exception){"Chưa kiểm tra được. Đừng làm theo yêu cầu khi chưa xác minh."}
            runOnUiThread { if(!isFinishing && !isDestroyed && seq==version)result.text=output }
        }
    }
    private fun wipe(){task?.cancel(true);seq++;edit.text.clear();result.text=""}
    override fun onDestroy(){worker.shutdownNow();super.onDestroy()}
    override fun onStop(){if(::edit.isInitialized) wipe();super.onStop()}
}
