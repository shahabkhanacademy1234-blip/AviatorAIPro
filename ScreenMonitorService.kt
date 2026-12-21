package com.example.aviatorai

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.regex.Pattern

class ScreenMonitorService : Service() {
 private var projection: MediaProjection? = null
 private var display: VirtualDisplay? = null
 private var reader: ImageReader? = null
 private var worker: HandlerThread? = null
 private var lastMultiplier: String? = null
 private var lastScanAt = 0L
 private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

 override fun onCreate() {
  super.onCreate()
  val channel = "aviator_screen_monitor"
  if (Build.VERSION.SDK_INT >= 26) {
   getSystemService(NotificationManager::class.java).createNotificationChannel(
    NotificationChannel(channel, "Screen monitoring", NotificationManager.IMPORTANCE_LOW))
  }
  val notification = NotificationCompat.Builder(this, channel)
   .setSmallIcon(android.R.drawable.ic_menu_view)
   .setContentTitle("Aviator AI screen monitor")
   .setContentText("Screen capture active. Stop it from the app.")
   .setOngoing(true).build()
  startForeground(41, notification)
 }

 override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
  val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
  val data = if (Build.VERSION.SDK_INT >= 33) intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
   else @Suppress("DEPRECATION") intent?.getParcelableExtra(EXTRA_DATA)
  if (resultCode != Activity.RESULT_OK || data == null) { stopSelf(); return START_NOT_STICKY }
  val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
  projection = manager.getMediaProjection(resultCode, data)
  startCapture()
  return START_NOT_STICKY
 }

 private fun startCapture() {
  val dm = resources.displayMetrics
  val width = dm.widthPixels; val height = dm.heightPixels; val density = dm.densityDpi
  worker = HandlerThread("aviator-ocr").also { it.start() }
  val handler = Handler(worker!!.looper)
  reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
  reader?.setOnImageAvailableListener({ ir ->
   val now = System.currentTimeMillis()
   val image = try { ir.acquireLatestImage() } catch (_: Exception) { null }
   if (image != null) {
    if (now - lastScanAt >= 1000) {
     lastScanAt = now
     try {
      val plane = image.planes[0]
      val buffer = plane.buffer
      val pixelStride = plane.pixelStride
      val rowPadding = plane.rowStride - pixelStride * width
      val bitmap = Bitmap.createBitmap(width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888)
      bitmap.copyPixelsFromBuffer(buffer)
      val cropped = Bitmap.createBitmap(bitmap, 0, 0, width, height)
      recognizer.process(InputImage.fromBitmap(cropped, 0))
       .addOnSuccessListener { parseAndSend(it.text) }
       .addOnCompleteListener { cropped.recycle(); bitmap.recycle() }
     } catch (_: Exception) { }
    }
    image.close()
   }
  }, handler)
  // Android 14+ requires a callback to be registered before creating the virtual display.
  projection?.registerCallback(object : MediaProjection.Callback() {
   override fun onStop() { stopCapture(); stopSelf() }
  }, handler)
  display = projection?.createVirtualDisplay("AviatorAI-screen", width, height, density,
   DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader?.surface, null, handler)
  if (display == null) {
   sendStatus("Could not start screen capture. Please reconnect and allow screen sharing.")
   stopSelf()
   return
  }
  sendStatus("Screen monitoring active. OCR is best-effort.")
 }

 private fun parseAndSend(text: String) {
  val matcher = Pattern.compile("(?i)(\\d{1,5}(?:[.,]\\d{1,2})?)\\s*[x×]").matcher(text)
  val values = mutableListOf<Double>()
  while (matcher.find()) {
   val value = matcher.group(1)?.replace(',', '.')?.toDoubleOrNull()
   if (value != null && value >= 1.0 && value <= 100000.0) values.add(value)
  }
  val candidate = values.lastOrNull() ?: return
  val formatted = String.format(java.util.Locale.US, "%.2fx", candidate)
  if (formatted != lastMultiplier) {
   lastMultiplier = formatted
   sendBroadcast(Intent(ACTION_OCR).setPackage(packageName)
    .putExtra(EXTRA_MULTIPLIER, formatted).putExtra(EXTRA_OCR_TEXT, text.take(1000)))
  }
 }
 private fun sendStatus(s: String) {
  sendBroadcast(Intent(ACTION_STATUS).setPackage(packageName).putExtra(EXTRA_STATUS, s))
 }
 private fun stopCapture() {
  display?.release(); display = null
  reader?.close(); reader = null
  worker?.quitSafely(); worker = null
  projection = null
  try { recognizer.close() } catch (_: Exception) {}
 }
 override fun onDestroy() { stopCapture(); super.onDestroy() }
 override fun onBind(intent: Intent?): IBinder? = null

 companion object {
  const val ACTION_OCR = "com.example.aviatorai.OCR"
  const val ACTION_STATUS = "com.example.aviatorai.STATUS"
  const val EXTRA_MULTIPLIER = "multiplier"
  const val EXTRA_OCR_TEXT = "ocr_text"
  const val EXTRA_STATUS = "status"
  const val EXTRA_RESULT_CODE = "result_code"
  const val EXTRA_DATA = "result_data"
 }
}
