package com.example.aviatorai

import android.app.Activity
import android.content.*
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val Green = Color(0xFF45D6A3)
private val Bg = Color(0xFF091522)
private val Panel = Color(0xFF142538)

class MainActivity : ComponentActivity() {
 private val prefs by lazy { getSharedPreferences("rounds", MODE_PRIVATE) }
 private val rounds = mutableStateListOf<Double>()
 private var status by mutableStateOf("Screen monitoring is off")
 private var lastOcr by mutableStateOf("No screen text captured yet")
 private val captureLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
  if (result.resultCode == Activity.RESULT_OK && result.data != null) {
   val service = Intent(this, ScreenMonitorService::class.java)
    .putExtra(ScreenMonitorService.EXTRA_RESULT_CODE, result.resultCode)
    .putExtra(ScreenMonitorService.EXTRA_DATA, result.data)
   if (Build.VERSION.SDK_INT >= 26) startForegroundService(service) else startService(service)
   status = "Monitoring active — OCR is best-effort"
  } else status = "Screen capture permission was not granted"
 }
 private val receiver = object : BroadcastReceiver() {
  override fun onReceive(context: Context?, intent: Intent?) {
   when (intent?.action) {
    ScreenMonitorService.ACTION_OCR -> {
     val value = intent.getStringExtra(ScreenMonitorService.EXTRA_MULTIPLIER) ?: return
     lastOcr = value
     val n = value.removeSuffix("x").toDoubleOrNull()
     if (n != null && (rounds.lastOrNull() == null || kotlin.math.abs(rounds.last() - n) > 0.0001)) {
      rounds.add(n); persist()
     }
    }
    ScreenMonitorService.ACTION_STATUS -> status = intent.getStringExtra(ScreenMonitorService.EXTRA_STATUS) ?: status
   }
  }
 }
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  prefs.getString("values", "").orEmpty().split(",").mapNotNull { it.toDoubleOrNull() }.forEach { rounds.add(it) }
  val filter = IntentFilter().apply { addAction(ScreenMonitorService.ACTION_OCR); addAction(ScreenMonitorService.ACTION_STATUS) }
  if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED) else @Suppress("DEPRECATION") registerReceiver(receiver, filter)
  setContent { AviatorApp(rounds, status, lastOcr,
   onStart = { val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager; captureLauncher.launch(mgr.createScreenCaptureIntent()) },
   onStop = { stopService(Intent(this, ScreenMonitorService::class.java)); status = "Monitoring stopped" },
   onAdd = { rounds.add(it); persist() }, onClear = { rounds.clear(); persist() }) }
 }
 private fun persist() { prefs.edit().putString("values", rounds.joinToString(",")).apply() }
 override fun onDestroy() { try { unregisterReceiver(receiver) } catch (_: Exception) {}; super.onDestroy() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AviatorApp(rounds: List<Double>, status: String, lastOcr: String,
 onStart: () -> Unit, onStop: () -> Unit, onAdd: (Double) -> Unit, onClear: () -> Unit) {
 var entry by remember { mutableStateOf("") }
 var question by remember { mutableStateOf("") }
 val chat = remember { mutableStateListOf("AI: Assalam-o-alaikum! Connect dabayein aur Android screen-sharing permission dein. Main visible text ko OCR se read karne ki koshish karunga.") }
 val avg = rounds.average().takeIf { rounds.isNotEmpty() } ?: 0.0
 val min = rounds.minOrNull(); val max = rounds.maxOrNull()
 val below2 = rounds.count { it < 2.0 }; val above2 = rounds.count { it >= 2.0 }
 val last100 = rounds.takeLast(100)
 MaterialTheme(colorScheme = darkColorScheme(primary = Green, background = Bg, surface = Panel)) {
  Scaffold(containerColor = Bg, topBar = {
   TopAppBar(title = { Column { Text("AVIATOR AI PRO", fontWeight = FontWeight.Bold); Text("Live screen OCR • Round statistics", fontSize = 11.sp, color = Color.LightGray) } },
    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF101F30), titleContentColor = Color.White))
  }) { pad ->
   LazyColumn(Modifier.fillMaxSize().padding(pad).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    item {
     Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
      Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
       Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Monitor, null, tint = Green); Spacer(Modifier.width(8.dp)); Text("LIVE SCREEN CONNECTION", color = Green, fontWeight = FontWeight.Bold) }
       Text(status, color = Color.White, fontSize = 13.sp)
       Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onStart, modifier = Modifier.weight(1f)) { Icon(Icons.Default.PlayArrow, null); Text("Connect") }
        OutlinedButton(onClick = onStop, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Stop, null); Text("Stop") }
       }
       Text("Last OCR candidate: $lastOcr", color = Color.LightGray, fontSize = 12.sp)
       Text("Android will ask permission for screen capture. Keep the game visible. OCR can misread multipliers; verify saved records.", color = Color(0xFFFFD18A), fontSize = 11.sp)
      }
     }
    }
    item {
     Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
      Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
       Text("HISTORICAL ANALYSIS", color = Green, fontWeight = FontWeight.Bold)
       Text("${rounds.size} saved round records", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
       Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Metric("Average", if (rounds.isEmpty()) "—" else fmt(avg))
        Metric("Minimum", min?.let { fmt(it) } ?: "—")
        Metric("Maximum", max?.let { fmt(it) } ?: "—")
       }
       HorizontalDivider(color = Color(0xFF33465D))
       Text("Below 2x: $below2  •  2x or above: $above2", color = Color.White)
       Text("Last 100 average: ${if (last100.isEmpty()) "—" else fmt(last100.average())}", color = Color.LightGray, fontSize = 12.sp)
       Text("Past minimum/maximum are not estimates of the next round. Independent random outcomes cannot be reliably forecast from this history.", color = Color(0xFFFFD18A), fontSize = 12.sp)
      }
     }
    }
    item {
     Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
       Text("MANUAL ROUND ENTRY", color = Color.White, fontWeight = FontWeight.Bold)
       Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(entry, { entry = it }, modifier = Modifier.weight(1f), label = { Text("Multiplier e.g. 1.75") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
        IconButton(onClick = { val n = entry.trim().lowercase().removeSuffix("x").replace(',', '.').toDoubleOrNull(); if (n != null && n >= 1.0 && n <= 100000.0) { onAdd(n); entry = "" } }) { Icon(Icons.Default.Add, "Add", tint = Green) }
       }
      }
     }
    }
    item {
     Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
       Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("RECENT HISTORY", color = Color.White, fontWeight = FontWeight.Bold)
        TextButton(onClick = onClear) { Text("Clear") }
       }
       if (rounds.isEmpty()) Text("No rounds recorded yet.", color = Color.LightGray)
       else Text(rounds.takeLast(40).asReversed().chunked(5).joinToString("\\n") { row -> row.joinToString("     ") { fmt(it) } }, color = Green, fontSize = 13.sp)
       Text("OCR may duplicate or misread values. Correct records manually.", color = Color.LightGray, fontSize = 11.sp)
      }
     }
    }
    item {
     Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
      Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
       Text("AI CHAT", color = Green, fontWeight = FontWeight.Bold)
       chat.takeLast(10).forEach { Text(it, color = Color.White, fontSize = 13.sp) }
       OutlinedTextField(question, { question = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Ask in Urdu / English") })
       Button(onClick = {
        val q = question.trim().lowercase(Locale.US)
        if (q.isNotEmpty()) {
         chat.add("You: $question")
         val answer = when {
          rounds.isEmpty() -> "Abhi saved rounds nahi hain. Connect karein ya multipliers manually add karein."
          "average" in q || "avg" in q -> "${rounds.size} saved rounds ka average ${fmt(avg)} hai."
          "minimum" in q || "lowest" in q -> "Past history ka lowest recorded multiplier ${fmt(min ?: 1.0)} hai."
          "maximum" in q || "highest" in q -> "Past history ka highest recorded multiplier ${fmt(max ?: 1.0)} hai."
          "2x" in q || "distribution" in q || "count" in q -> "$below2 rounds 2x se neeche aur $above2 rounds 2x ya upar record huay."
          "analyse" in q || "analysis" in q || "analyze" in q -> "Saved ${rounds.size} rounds: average ${fmt(avg)}, historical minimum ${fmt(min ?: 1.0)}, historical maximum ${fmt(max ?: 1.0)}. Ye past-data summary hai, next-round forecast nahi."
          else -> "Main average, historical minimum/maximum aur 2x distribution bata sakta hoon. Agla round ka exact minimum/maximum reliably predict nahi hota."
         }
         chat.add("AI: $answer"); question = ""
        }
       }, modifier = Modifier.align(Alignment.End)) { Icon(Icons.Default.Send, null); Text(" Send") }
      }
     }
    }
    item { Text("Privacy: screen frames are processed on-device with ML Kit OCR and are not uploaded. No 1xBet login, deposits, betting or cash-out automation.", color = Color.LightGray, fontSize = 11.sp) }
   }
  }
 }
}
@Composable private fun Metric(label: String, value: String) {
 Column { Text(label, color = Color.LightGray, fontSize = 11.sp); Text(value, color = Color.White, fontWeight = FontWeight.Bold) }
}
private fun fmt(v: Double) = String.format(Locale.US, "%.2fx", v)
