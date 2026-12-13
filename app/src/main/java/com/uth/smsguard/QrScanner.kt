package com.uth.smsguard

import android.content.Context
import android.graphics.BitmapFactory
import android.hardware.Camera
import android.net.Uri
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.multi.qrcode.QRCodeMultiReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun decodeQr(source: LuminanceSource): String? {
    for (candidate in listOf(source, source.invert())) {
        try {
            val codes = QRCodeMultiReader().decodeMultiple(BinaryBitmap(HybridBinarizer(candidate)), mapOf(DecodeHintType.TRY_HARDER to true))
            if (codes.size > 1) return null
            if (codes.size == 1) return codes.single().text
        } catch (_: ReaderException) { /* Try single-code detector below. */ }
        try {
            return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(candidate)),
                mapOf(DecodeHintType.TRY_HARDER to true)).text
        } catch (_: ReaderException) { /* No readable QR in this frame. */ }
    }
    return null
}

internal fun readQrImage(context: Context, uri: Uri): String? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    require(options.outWidth > 0 && options.outHeight > 0)
    options.inSampleSize = 1
    while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 2560) options.inSampleSize *= 2
    options.inJustDecodeBounds = false
    val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: return null
    return try {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        decodeQr(RGBLuminanceSource(bitmap.width, bitmap.height, pixels))
    } finally { bitmap.recycle() }
}

@Suppress("DEPRECATION")
@Composable
internal fun EmbeddedCameraPreview(modifier: Modifier, onDecoded: (String) -> Unit, onError: () -> Unit) {
    val scope = rememberCoroutineScope()
    val decoded by rememberUpdatedState(onDecoded)
    val failed by rememberUpdatedState(onError)
    val owner = LocalLifecycleOwner.current
    var active by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ ->
            active = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    if (active) {
        val session = remember { CameraSession() }
        DisposableEffect(session) { onDispose { session.close() } }
        AndroidView(modifier = modifier, factory = { context ->
            SurfaceView(context).also { view ->
                view.holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) {
                        try {
                            val camera = Camera.open()
                            session.camera = camera
                            camera.parameters = camera.parameters.apply {
                                previewFormat = android.graphics.ImageFormat.NV21
                                if (supportedFocusModes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) {
                                    focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
                                }
                            }
                            val info = Camera.CameraInfo().also { Camera.getCameraInfo(0, it) }
                            val rotation = when (view.display.rotation) { 1 -> 90; 2 -> 180; 3 -> 270; else -> 0 }
                            camera.setDisplayOrientation((info.orientation - rotation + 360) % 360)
                            camera.setPreviewDisplay(holder)
                            camera.setPreviewCallback { bytes, sourceCamera ->
                                if (!session.busy && !session.finished && session.camera === sourceCamera) {
                                    session.busy = true
                                    val size = sourceCamera.parameters.previewSize
                                    val frame = bytes.copyOf()
                                    scope.launch {
                                        try {
                                            val result = withContext(Dispatchers.Default) {
                                                decodeQr(PlanarYUVLuminanceSource(frame, size.width, size.height,
                                                    0, 0, size.width, size.height, false))
                                            }
                                            if (result != null && session.camera === sourceCamera) {
                                                session.finished = true
                                                decoded(result)
                                            }
                                        } finally { session.busy = false }
                                    }
                                }
                            }
                            camera.startPreview()
                        } catch (_: Exception) { session.close(); failed() }
                    }
                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                    override fun surfaceDestroyed(holder: SurfaceHolder) { session.close() }
                })
            }
        })
    }
}

@Suppress("DEPRECATION")
private class CameraSession {
    var camera: Camera? = null
    var busy = false
    var finished = false
    fun close() {
        val previous = camera
        camera = null
        runCatching { previous?.setPreviewCallback(null); previous?.stopPreview() }
        previous?.release()
    }
}
