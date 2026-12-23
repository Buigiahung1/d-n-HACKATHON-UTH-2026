package com.uth.smsguard

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.os.CancellationSignal
import android.provider.Telephony.Sms
import android.widget.ArrayAdapter
import android.widget.Toast
import java.text.DateFormat

internal fun classifyInbox(cursor:android.database.Cursor,signal:CancellationSignal):List<Pair<String,SmsKind>> {
    val dates=DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT)
    val result=mutableListOf<Pair<String,SmsKind>>()
    while(!signal.isCanceled && cursor.moveToNext()){
        val kind=suggest(maskSms(cursor.getString(1).orEmpty()))
        result.add(dates.format(java.util.Date(cursor.getLong(0))) to kind)
    }
    return result.sortedBy { it.second }
}

internal class InboxSync(private val host:Activity) {
    val available=true
    private var task:CancellationSignal?=null
    private var dialog:AlertDialog?=null
    private var editor:AlertDialog?=null
    fun stop(){
        task?.cancel()
        task=null
        editor?.dismiss()
        editor=null
        dialog?.dismiss()
        dialog=null
    }
    fun start(){
        if(host.checkSelfPermission(Manifest.permission.READ_SMS)!=PackageManager.PERMISSION_GRANTED){
            host.requestPermissions(arrayOf(Manifest.permission.READ_SMS),701)
            Toast.makeText(host,"Sau khi cấp quyền, bấm đồng bộ lại. Nếu bị chặn, hãy dán tin.",Toast.LENGTH_LONG).show()
            return
        }
        stop()
        val signal=CancellationSignal()
        task=signal
        val rows=mutableListOf<Pair<String,SmsKind>>()
        val labels=ArrayAdapter<String>(host,android.R.layout.simple_list_item_1)
        val box=AlertDialog.Builder(host).setTitle("Đang phân loại…")
            .setAdapter(labels,null).setNegativeButton("Đóng",null).create()
        dialog=box
        box.setOnDismissListener { if(dialog===box)stop() }
        box.show()
        box.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        box.listView.setOnItemClickListener { _,_,i,_ ->
            val kinds=SmsKind.values()
            editor=AlertDialog.Builder(host).setTitle("Sửa nhãn trong phiên")
                .setItems(kinds.map{it.label}.toTypedArray()){_,j->
                    rows[i]=rows[i].first to kinds[j]
                    labels.clear()
                    labels.addAll(rows.map{it.first+" · "+it.second.label})
                }.show()
        }
        Thread {
            val ok=try {
                host.contentResolver.query(Sms.Inbox.CONTENT_URI,arrayOf(Sms.DATE,Sms.BODY),
                    null,null,"date DESC, _id DESC",signal)?.use { cursor ->
                    rows.addAll(classifyInbox(cursor,signal))
                    true
                } ?: false
            } catch(_:RuntimeException){false}
            host.runOnUiThread {
                if(task===signal && !signal.isCanceled && box.isShowing){
                    if(ok){
                        labels.addAll(rows.map{it.first+" · "+it.second.label})
                        box.setTitle("SMS đến: "+rows.size+" · Chạm để sửa")
                    }else box.setTitle("Không đọc được SMS. Hãy dán tin.")
                }
            }
        }.start()
    }
}