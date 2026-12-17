package com.uth.smsguard

import android.Manifest
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.*
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Microphone input only. Nothing written to storage or uploaded on stop. */
@Composable
internal fun VoiceCapture(enabled:Boolean, change:(ByteArray?)->Unit, active:(Boolean)->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var recording by remember { mutableStateOf(false) }
    var waiting by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var task by remember { mutableStateOf<Job?>(null) }
    fun record(){
        if(task?.isActive==true || !enabled) return
        if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            note="Chưa cấp quyền micro. Bạn vẫn có thể chọn tệp."; return
        }
        change(null)
        recording=true; active(true)
        task=scope.launch {
            try {
                val capture=withContext(Dispatchers.IO){
                    val mono=AudioFormat.CHANNEL_IN_MONO
                    val pcm=AudioFormat.ENCODING_PCM_16BIT
                    val min=AudioRecord.getMinBufferSize(16000,mono,pcm)
                    check(min>0)
                    val mic=AudioRecord(MediaRecorder.AudioSource.MIC,16000,mono,pcm,maxOf(min,6400))
                    val bytes=ByteArray(44+30*32000)
                    var used=0
                    try{
                        mic.startRecording()
                        check(mic.recordingState==AudioRecord.RECORDSTATE_RECORDING)
                        while(recording && used<30*32000){
                            ensureActive()
                            val n=mic.read(bytes,44+used,minOf(3200,30*32000-used))
                            check(n>0)
                            used+=n
                            note="Đang ghi · ${used/32000} / 30 giây"
                        }
                    }finally{mic.release()}
                    require(used>=16000)
                    val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                    b.put("RIFF".toByteArray()).putInt(36+used).put("WAVEfmt ".toByteArray())
                    b.putInt(16).putShort(1).putShort(1).putInt(16000).putInt(32000)
                    b.putShort(2).putShort(16).put("data".toByteArray()).putInt(used)
                    bytes.copyOf(used+44)
                }
                change(capture); note="Bản ghi đã sẵn sàng. Chưa gửi đi."
            }catch(e:CancellationException){note="Đã hủy ghi âm.";throw e}
            catch(_:Exception){note="Không ghi được. Kiểm tra micro và ghi ít nhất nửa giây."}
            finally{recording=false; active(false)}
        }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ granted ->
        if(waiting && granted) record() else note="Chưa bắt đầu ghi âm."
        waiting=false
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP){waiting=false;task?.cancel()}
    DisposableEffect(Unit){onDispose { task?.cancel();active(false) }}
    Text("Chỉ ghi khi mọi người đồng ý. Tự dừng sau 30 giây.")
    OutlinedButton(enabled=enabled || recording,onClick={
        if(recording) recording=false
        else if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED) record()
        else {waiting=true;permission.launch(Manifest.permission.RECORD_AUDIO)}
    }){Text(if(recording) "Dừng ghi" else "Ghi âm bằng micro")}
    if(note.isNotEmpty()) Text(note)
}
