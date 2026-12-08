package com.example.launcher

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class App(val label: String, val pkg: String, val cls: String, val icon: ImageBitmap)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Launcher()
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
fun loadApps(ctx: Context): List<App> {
    val pm = ctx.packageManager
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(i, 0)
        .filter { it.activityInfo.packageName != ctx.packageName }
        .map { App(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.activityInfo.name, it.loadIcon(pm).toBitmap(112, 112).asImageBitmap()) }
        .sortedBy { it.label.lowercase() }
}

fun launch(ctx: Context, a: App) {
    ctx.startActivity(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(a.pkg, a.cls)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

@Composable
fun Launcher() {
    val ctx = LocalContext.current
    val sp = remember { ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE) }
    var apps by remember { mutableStateOf(listOf<App>()) }
    var tick by remember { mutableIntStateOf(0) }
    var drawer by remember { mutableStateOf(false) }
    var pins by remember { mutableStateOf((sp.getString("pins", "") ?: "").split(",").filter { it.isNotBlank() }) }

    LaunchedEffect(tick) { apps = withContext(Dispatchers.IO) { loadApps(ctx) } }

    DisposableEffect(Unit) {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { tick++ }
        }
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(ctx, r, f, ContextCompat.RECEIVER_EXPORTED)
        onDispose { ctx.unregisterReceiver(r) }
    }

    BackHandler(drawer) { drawer = false }

    fun togglePin(pkg: String) {
        pins = if (pkg in pins) pins - pkg else if (pins.size < 5) pins + pkg else pins
        sp.edit().putString("pins", pins.joinToString(",")).apply()
    }

    Box(Modifier.fillMaxSize().background(if (drawer) Color(0xDD000000) else Color(0x44000000))) {
        if (drawer) Drawer(apps, pins, ::togglePin)
        else Home(apps.filter { it.pkg in pins }, ::togglePin) { drawer = true }
    }
}

@Composable
fun Home(dock: List<App>, onPin: (String) -> Unit, onOpen: () -> Unit) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(5000) } }
    val time = remember(now) { SimpleDateFormat("h:mm", Locale.getDefault()).format(now) }
    val date = remember(now) { SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(now) }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp)
            .pointerInput(Unit) {
                var drag = 0f
                detectVerticalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = { if (drag < -120f) onOpen() },
                    onVerticalDrag = { _, d -> drag += d }
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(80.dp))
        Text(time, color = Color.White, fontSize = 80.sp, fontWeight = FontWeight.Light)
        Text(date, color = Color.White, fontSize = 18.sp)
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onOpen) { Text("⌃  كل التطبيقات", color = Color.White) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            dock.forEach { AppItem(it, true) { onPin(it.pkg) } }
        }
    }
}

@Composable
fun Drawer(apps: List<App>, pins: List<String>, onPin: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(12.dp)) {
        OutlinedTextField(
            value = q, onValueChange = { q = it }, singleLine = true,
            label = { Text("ابحث عن تطبيق") }, modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White)
        )
        Spacer(Modifier.height(8.dp))
        LazyVerticalGrid(columns = GridCells.Adaptive(76.dp)) {
            items(apps.filter { it.label.contains(q, ignoreCase = true) }) { a ->
                AppItem(a, a.pkg in pins) { onPin(a.pkg) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppItem(app: App, pinned: Boolean, onTogglePin: () -> Unit) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    Box {
        Column(
            Modifier.width(76.dp).combinedClickable(onClick = { launch(ctx, app) }, onLongClick = { menu = true }).padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(app.icon, null, Modifier.size(52.dp))
            Text(app.label, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(if (pinned) "ازالة من الشاشة الرئيسية" else "تثبيت بالشاشة الرئيسية") },
                onClick = { menu = false; onTogglePin() })
            DropdownMenuItem(text = { Text("معلومات التطبيق") }, onClick = {
                menu = false
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            })
            DropdownMenuItem(text = { Text("حذف") }, onClick = {
                menu = false
                ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            })
        }
    }
}
