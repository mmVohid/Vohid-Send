package uz.vohid.send.android

import uz.vohid.send.CODE_MILLIS
import uz.vohid.send.TRUST_DAYS
import androidx.compose.foundation.selection.toggleable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import uz.vohid.send.localAddresses
import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.documentfile.provider.DocumentFile
import uz.vohid.send.IncomingFile
import uz.vohid.send.Shared
import uz.vohid.send.ui.*


class App : Application() {
    val controller by lazy {
        val prefs = getSharedPreferences("vohid-send", MODE_PRIVATE)
        val store = object : Store {
            override fun get(name: String) = prefs.getString(name, null)
            override fun put(name: String, value: String) = prefs.edit().putString(name, value).apply()
        }
        Controller(Build.MODEL, store) { path, _ -> incoming(path) }
    }
    val web by lazy { WebMode(this, controller) }

    var folderName by mutableStateOf("Download/VohidSend"); private set

    /** Standart papka uchun bo'sh joy; boshqa papka tanlangan bo'lsa noma'lum (SD karta bo'lishi mumkin). */
    fun freeSpace(): Long? =
        if (folder() != null) null else StatFs(Environment.getExternalStorageDirectory().path).availableBytes

    override fun onCreate() {
        super.onCreate()
        controller.onReceived = { notifyReceived(this, it); buzz(this) }
        folderName = describe(folder())
    }

    private fun folder(): Uri? = getSharedPreferences("vohid-send", MODE_PRIVATE).getString("folder", null)?.let(Uri::parse)

    private fun describe(uri: Uri?): String =
        uri?.let { DocumentFile.fromTreeUri(this, it)?.name } ?: "Download/VohidSend"

    fun chooseFolder(uri: Uri?) {
        getSharedPreferences("vohid-send", MODE_PRIVATE).edit().putString("folder", uri?.toString()).apply()
        folderName = describe(uri)
    }

    /** Foydalanuvchi tanlagan papkaga yozish. */
    private fun incomingTo(tree: Uri, path: String): IncomingFile {
        var dir = DocumentFile.fromTreeUri(this, tree)?.takeIf { it.canWrite() }
            ?: error(tr("Tanlangan papkaga yozib bo'lmadi. Sozlamalardan qayta tanlang", "Can't write to the chosen folder. Pick it again in Settings"))
        path.split('/').dropLast(1).forEach { part ->
            dir = dir.findFile(part)?.takeIf { it.isDirectory } ?: dir.createDirectory(part) ?: error(tr("Papka yaratilmadi", "Couldn't create the folder"))
        }
        val name = path.substringAfterLast('/')
        val file = dir.createFile(mime(name), name) ?: error(tr("Faylni yaratib bo'lmadi", "Couldn't create the file"))
        val out = contentResolver.openOutputStream(file.uri) ?: error(tr("Faylni ochib bo'lmadi", "Couldn't open the file"))
        return object : IncomingFile {
            override val stream = out
            override val location = file.uri.toString()
            override fun commit() = out.close()
            override fun abort() { out.close(); file.delete() }
        }
    }

    private fun mime(name: String) = MimeTypeMap.getSingleton()
        .getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

    fun deliver(items: List<SendItem>) {
        web.start { web.add(items) }
    }

    fun deliverText(text: String) {
        web.start { web.addText(text) }
    }

    /** Fayllar Download/VohidSend ichiga, ruxsat so'ramasdan (Android 10+) yoziladi. */
    private fun incoming(path: String): IncomingFile {
        folder()?.let { return incomingTo(it, path) }
        val name = path.substringAfterLast('/')
        val folder = path.substringBeforeLast('/', "")
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime(name))
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/VohidSend/$folder")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error(tr("Faylni yaratib bo'lmadi", "Couldn't create the file"))
        val out = contentResolver.openOutputStream(uri) ?: error(tr("Faylni ochib bo'lmadi", "Couldn't open the file"))
        return object : IncomingFile {
            override val stream = out
            override val location = uri.toString()
            override fun commit() {
                out.close()
                contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            }
            override fun abort() { out.close(); contentResolver.delete(uri, null, null) }
        }
    }
}

/** Tanlangan faylni keyinroq ham o'qiy olish uchun ruxsatni saqlaydi (ko'pi bilan 100 ta). */
private fun Context.keep(uri: Uri) = runCatching {
    contentResolver.persistedUriPermissions.filter { !it.isWritePermission }.sortedBy { it.persistedTime }.dropLast(100)
        .forEach { contentResolver.releasePersistableUriPermission(it.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

internal fun Context.item(uri: Uri, path: String? = null): SendItem {
    var name = "fayl"
    var size = -1L
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
        if (it.moveToFirst()) {
            name = it.getString(0) ?: name
            if (!it.isNull(1)) size = it.getLong(1)
        }
    }
    val open = { contentResolver.openInputStream(uri) ?: error(tr("Faylni o'qib bo'lmadi", "Couldn't read the file")) }
    if (size < 0) size = open().use { input ->
        val buf = ByteArray(65536)
        generateSequence { input.read(buf).takeIf { it >= 0 } }.sumOf { it.toLong() }
    }
    return SendItem(path ?: name, size, uri.toString(), open)
}

private fun Context.folder(dir: DocumentFile, prefix: String): List<SendItem> = dir.listFiles().flatMap {
    val path = "$prefix/${it.name ?: "fayl"}"
    if (it.isDirectory) folder(it, path) else listOf(item(it.uri, path))
}

private val Context.app get() = applicationContext as App

private fun Context.sendUris(uris: List<Uri>) {
    if (uris.isNotEmpty()) Thread {
        runCatching { uris.map { item(it) } }.onSuccess { app.deliver(it) }
            .onFailure { app.controller.status = tr("Faylni o'qib bo'lmadi", "Couldn't read the file") }
    }.start()
}

class MainActivity : ComponentActivity() {
    private val controller get() = (application as App).controller
    private var requested by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Uch tugmali panel qorong'i rejimda och rangli parda bilan qolmasin
        window.isNavigationBarContrastEnforced = false
        @Suppress("DEPRECATION")
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        setContent {
            GlassTheme(controller.theme) {
                var page by rememberSaveable { mutableStateOf("home") }
                LaunchedEffect(requested) { requested?.let { page = it; requested = null } }
                SystemBars()
                // Rejim yoqiq bo'lsa "Orqaga" ilovani yopmaydi, fonga o'tkazadi
                BackHandler(enabled = app.web.running) { moveTaskToBack(true) }
                if (controller.intro) IntroScreen(controller::finishIntro) else {
                    // iOS kabi: ichkariga o'ngdan kiradi, orqaga chapdan qaytadi
                    AnimatedContent(page, transitionSpec = {
                        val side = if (depth(targetState) >= depth(initialState)) 1 else -1
                        slideInHorizontally(tween(280)) { it * side } togetherWith slideOutHorizontally(tween(280)) { -it * side }
                    }, label = "page") { shown ->
                        when (shown) {
                            "settings" -> SettingsScreen(app, { page = "home" }) { page = "help" }
                            "help" -> HelpScreen(app) { page = "settings" }
                            "received" -> FilesScreen(controller, sent = false) { page = "home" }
                            "sent" -> FilesScreen(controller, sent = true) { page = "home" }
                            else -> Screen(controller, app.web, { page = "settings" }) { page = it }
                        }
                    }
                }
                Approval(app.web)
            }
        }
        if (savedInstanceState == null) {
            show(intent)
            share(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        show(intent)
        share(intent)
    }

    /** Bildirishnomadan kelganda kerakli ekranni ochadi. */
    private fun show(intent: Intent) {
        if (intent.getStringExtra("page") == "received") requested = "received"
    }

    @Suppress("DEPRECATION")
    private fun share(intent: Intent) {
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
            Intent.ACTION_SEND_MULTIPLE -> intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
            else -> return
        }
        // Ulashishdan kirilganda ham bildirishnomalar ko'rinsin
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        if (uris.isNotEmpty()) sendUris(uris)
        else intent.getStringExtra(Intent.EXTRA_TEXT)?.let(app::deliverText)
    }
}

private fun depth(page: String) = when (page) {
    "home" -> 0
    "help" -> 2
    else -> 1
}

/** Ulanish so'rovi: qaysi ekranda bo'lsangiz ham chiqadi. */
@Composable
private fun Approval(web: WebMode) {
    val request = web.pending ?: return
    var keep by remember(request) { mutableStateOf(false) }
    // Tashqariga tasodifan bosish rad etib yubormasin
    Alert(tr("Ruxsat berasizmi?", "Allow connection?"), listOf(
        Action(tr("Rad etish", "Deny"), danger = true) { web.answer(false) },
        Action(tr("Ruxsat berish", "Allow"), strong = true) { web.answer(true, keep) },
    ), { web.answer(false) }, closeOutside = false) {
        Text(request.number, fontSize = 48.sp, fontWeight = FontWeight.Bold)
        Text(tr("Kompyuter ekranida ham shu son chiqqan bo'lsagina ruxsat bering. Manzil: ${request.address}",
            "Allow only if the computer shows the same number. Address: ${request.address}"),
            fontSize = 13.sp, textAlign = TextAlign.Center)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(keep, role = Role.Checkbox) { keep = it },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            Checkbox(keep, null)
            Spacer(Modifier.width(8.dp))
            Text(tr("$TRUST_DAYS kun eslab qol", "Remember for $TRUST_DAYS days"), fontSize = 15.sp)
        }
    }
}

@Composable
private fun SystemBars() {
    val view = LocalView.current
    val dark = isDark()
    SideEffect {
        (view.context as? android.app.Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
}

@Composable
private fun Screen(c: Controller, web: WebMode, openSettings: () -> Unit, openFiles: (String) -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    SideEffect { view.keepScreenOn = c.progress != null || c.sending != null }

    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { context.keep(it) }
        context.sendUris(uris)
    }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val dir = uri?.let { DocumentFile.fromTreeUri(context, it) } ?: return@rememberLauncherForActivityResult
        context.keep(uri)
        Thread {
            runCatching { context.folder(dir, dir.name ?: tr("papka", "folder")) }
                .onSuccess { context.app.deliver(it) }.onFailure { c.status = tr("Papkani o'qib bo'lmadi", "Couldn't read the folder") }
        }.start()
    }
    // Lokal tarmoq (Wi-Fi yoki hotspot) yo'qligini yoqishdan oldin bildiradi
    val offline by produceState(false) {
        while (true) {
            value = withContext(Dispatchers.IO) {
                web.refresh()
                runCatching { localAddresses().isEmpty() }.getOrDefault(false)
            }
            delay(3000)
        }
    }
    var writing by remember { mutableStateOf(false) }
    var allShared by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    val session = web.session

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        LazyColumn(
            Modifier.weight(1f).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Title("Vohid Send") }
                    IconButton(openSettings) { Icon(painterResource(R.drawable.ic_settings), tr("Sozlamalar", "Settings"), tint = Accent) }
                }
            }
            item { Status(web) }
            if (!web.running && offline) item {
                Group {
                    ItemRow(R.drawable.ic_info, Orange, tr("Wi-Fi ulanmagan", "No Wi-Fi connection")) {
                        context.startActivity(Intent(android.provider.Settings.ACTION_WIFI_SETTINGS))
                    }
                }
            }
            val note = web.message.ifEmpty { c.status }
            if (note.isNotEmpty()) item { Hint(note) }
            c.progress?.let { p -> item { TransferCard(p, tr("Qabul qilinmoqda", "Receiving"), web::cancelIncoming) } }
            c.sending?.let { p -> item { TransferCard(p, tr("Yuborilmoqda", "Sending"), web::cancelSending) } }
            // Tarmoq yo'q bo'lsa kod va yuborish tugmalari foydasiz
            val noNetwork = session != null && session.urls.isEmpty()
            if (noNetwork) item { NoWifiCard() }
            else if (session != null) {
                item { AddressCard(session, web::code) }
                item { SecurityCard(session.fingerprint) }
            }
            // Yuborish faqat rejim yoqiq bo'lganda mumkin
            if (web.running && !noNetwork) {
                item { SectionTitle(tr("Yuborish", "Send")) }
                item {
                    Row(Modifier.fillMaxWidth().clip(Radius).background(Glass).padding(horizontal = 4.dp)) {
                        SendTile(R.drawable.ic_file, Blue, tr("Fayl", "File")) { files.launch(arrayOf("*/*")) }
                        SendTile(R.drawable.ic_image, Green, tr("Rasm", "Photo")) { files.launch(arrayOf("image/*", "video/*")) }
                        SendTile(R.drawable.ic_text, Orange, tr("Matn", "Text")) { writing = true }
                        SendTile(R.drawable.ic_folder, Purple, tr("Papka", "Folder")) { tree.launch(null) }
                    }
                }
                val shared = web.shared
                if (shared.isNotEmpty()) item {
                    SharedList(shared, allShared, { allShared = true }, web::remove, web::removeAll)
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilesTile(R.drawable.ic_up, Accent, tr("Yuborilgan", "Sent")) { openFiles("sent") }
                    FilesTile(R.drawable.ic_down, Success, tr("Kelgan", "Received")) { openFiles("received") }
                }
            }
        }
    }

    if (writing) Alert(tr("Matn yuborish", "Send text"), listOf(
        Action(tr("Bekor qilish", "Cancel")) { writing = false },
        Action(tr("Yuborish", "Send"), strong = true, enabled = text.isNotBlank()) {
            context.app.deliverText(text); text = ""; writing = false
        },
    ), { writing = false }, closeOutside = false) {
        Field(text, { text = it }, tr("Yuboriladigan matn", "Text to send"), lines = 4)
    }
}

private fun copy(context: Context, value: String) =
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Vohid Send", value))

/** O'chiq holatda katta karta, yoqiq holatda holat va amal bitta qatorda. */
@Composable
private fun Status(web: WebMode) {
    val context = LocalContext.current
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { web.start() }
    // Android 13+ da bildirishnoma ruxsati so'raladi; rad etilsa ham rejim ishlaydi
    val turnOn = {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notify.launch(Manifest.permission.POST_NOTIFICATIONS) else web.start()
    }
    if (!web.running) GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (web.starting) tr("Yoqilmoqda...", "Turning on...") else tr("O'chiq", "Off"),
                fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Text(tr("Telefon va kompyuter bitta Wi-Fi'da bo'lsin.", "Keep the phone and computer on the same Wi-Fi."),
                color = Muted, fontSize = 14.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            PrimaryButton(tr("Yoqish", "Turn on"), Modifier.fillMaxWidth(), enabled = !web.starting) { turnOn() }
        }
    } else Group {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(9.dp).background(Success, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(tr("Yoqiq", "On"), Modifier.weight(1f), fontSize = 17.sp)
            Button(
                { web.stop() },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Danger.copy(alpha = 0.18f), contentColor = Danger),
            ) {
                Text(tr("O'chirish", "Turn off"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Kompyuter sahifasida ko'rinib turganlar; papka yuborilsa ro'yxat cho'zilib ketmasligi uchun qisqartiriladi. */
@Composable
private fun SharedList(
    items: List<Pair<Int, Shared>>, all: Boolean, showAll: () -> Unit, remove: (Int) -> Unit, removeAll: () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Box(Modifier.weight(1f).padding(bottom = 6.dp)) { SectionTitle(tr("Ulashilmoqda", "Sharing")) }
        Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = removeAll).padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center) {
            Text(tr("Hammasini olib tashlash", "Remove all"), color = Accent, fontSize = 15.sp)
        }
    }
    val visible = if (all) items else items.take(SHARED_PREVIEW)
    Group {
        visible.forEachIndexed { index, (id, item) ->
            key(id) {
                if (index > 0) Separator()
                val text = item.text
                val name = text ?: item.name.substringAfterLast('/')
                val kind = kindOf(item.name, text != null)
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)).background(kind.color),
                        contentAlignment = Alignment.Center) {
                        Icon(painterResource(kind.icon), null, Modifier.size(20.dp), tint = Color.White)
                    }
                    Column(Modifier.weight(1f).padding(start = 14.dp, top = 8.dp, bottom = 8.dp)) {
                        Text(name, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (text != null) tr("Matn", "Text") else size(item.size), color = Muted, fontSize = 13.sp)
                    }
                    IconButton({ remove(id) }) {
                        Icon(painterResource(R.drawable.ic_close), tr("Olib tashlash", "Remove") + ": $name",
                            Modifier.size(20.dp), tint = Muted)
                    }
                }
            }
        }
        if (visible.size < items.size) {
            Separator()
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = showAll),
                contentAlignment = Alignment.Center) {
                val more = items.size - visible.size
                Text(tr("Yana $more tasini ko'rsatish", "Show $more more"), color = Accent, fontSize = 15.sp)
            }
        }
    }
}

private const val SHARED_PREVIEW = 5

@Composable
private fun RowScope.SendTile(icon: Int, color: Color, label: String, onClick: () -> Unit) = Column(
    Modifier.weight(1f).clip(Radius).clickable(role = Role.Button, onClick = onClick)
        .padding(vertical = 12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(color), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = Color.White)
    }
    Text(label, fontSize = 13.sp, maxLines = 1)
}

@Composable
private fun RowScope.FilesTile(icon: Int, color: Color, title: String, onClick: () -> Unit) = Row(
    Modifier.weight(1f).clip(Radius).background(Glass).clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 56.dp).padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(30.dp).background(color.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), tint = color)
    }
    Spacer(Modifier.width(9.dp))
    Text(title, Modifier.weight(1f), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text("›", Modifier.padding(start = 6.dp), color = Muted, fontSize = 20.sp)
}

@Composable
private fun NoWifiCard() {
    val context = LocalContext.current
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Wi-Fi'ga ulaning", "Connect to Wi-Fi"), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(tr("Ulangach, manzil shu yerda o'zi chiqadi.", "The address will appear here once connected."),
                color = Muted, fontSize = 14.sp, textAlign = TextAlign.Center)
            PrimaryButton(tr("Wi-Fi sozlamalari", "Wi-Fi settings"), Modifier.fillMaxWidth()) {
                context.startActivity(Intent(android.provider.Settings.ACTION_WIFI_SETTINGS))
            }
        }
    }
}

@Composable
private fun AddressCard(session: WebSession, code: () -> Pair<String, Int>?) {
    val context = LocalContext.current
    var qr by rememberSaveable { mutableStateOf(false) }
    GlassCard(Modifier.fillMaxWidth()) {
        Hint(tr("Kompyuter brauzerida oching (bitta Wi-Fi)", "Open in the computer's browser (same Wi-Fi)"))
        session.urls.forEach { url ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(url, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                IconButton({ copy(context, url) }) { Icon(painterResource(R.drawable.ic_copy), tr("Manzilni nusxalash", "Copy address"), tint = Accent) }
            }
        }
        session.urls.firstOrNull()?.let { url ->
            Text(if (qr) tr("QR kodni yashirish", "Hide QR code") else tr("QR kod", "QR code"), color = Accent, fontSize = 15.sp,
                modifier = Modifier.clickable(role = Role.Button) { qr = !qr }.heightIn(min = 48.dp).wrapContentHeight())
            if (qr) QrCode(url, Modifier.align(Alignment.CenterHorizontally))
        }
        HorizontalDivider(thickness = 0.5.dp, color = Line)
        // Har soniyada yangilanadi: kod 45 soniyada almashadi
        val now by produceState(code(), session) {
            while (true) { value = code(); delay(250) }
        }
        val current = now
        if (current == null) Text(tr("Kompyuter ulangan", "Computer connected"), color = Success, fontSize = 17.sp)
        else {
            val (digits, left) = current
            Hint(tr("Kod", "Code"))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(digits.chunked(3).joinToString(" "), Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 36.sp)
                CircularProgressIndicator(progress = { left * 1000f / CODE_MILLIS }, Modifier.size(24.dp), strokeWidth = 3.dp)
                Text(tr("$left s", "$left s"), Modifier.padding(start = 8.dp).widthIn(min = 36.dp), color = Muted, fontSize = 15.sp)
            }
        }
        Hint(tr("Ogohlantirishda: \"Qo'shimcha\" → \"O'tish\"", "On the warning: \"Advanced\" → \"Continue\""))
    }
}

@Composable
private fun SecurityCard(fingerprint: String) {
    var open by rememberSaveable { mutableStateOf(false) }
    Group {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }
                .heightIn(min = 52.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_shield), null, tint = Accent)
            Spacer(Modifier.width(12.dp))
            Text(tr("Xavfsizlikni tekshirish", "Verify security"), Modifier.weight(1f), fontSize = 17.sp)
            Text(if (open) "⌄" else "›", color = Muted, fontSize = 20.sp)
        }
        if (open) Column(
            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Hint(tr("Brauzerda sertifikatning SHA-256 izi shu 5 juftlik bilan boshlansin (katta-kichik harf farqi yo'q):", "The certificate's SHA-256 fingerprint in the browser should start with these 5 pairs (case doesn't matter):"))
            FingerprintView(fingerprint)
        }
    }
}
