package uz.vohid.send.android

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.documentfile.provider.DocumentFile
import uz.vohid.send.IncomingFile
import uz.vohid.send.ui.*

const val NOT_CONNECTED = "Avval brauzer rejimini yoqing"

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
            ?: error("Tanlangan papkaga yozib bo'lmadi. Sozlamalardan qayta tanlang")
        path.split('/').dropLast(1).forEach { part ->
            dir = dir.findFile(part)?.takeIf { it.isDirectory } ?: dir.createDirectory(part) ?: error("Papka yaratilmadi")
        }
        val name = path.substringAfterLast('/')
        val file = dir.createFile(mime(name), name) ?: error("Faylni yaratib bo'lmadi")
        val out = contentResolver.openOutputStream(file.uri) ?: error("Faylni ochib bo'lmadi")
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
        if (web.running) web.add(items) else controller.status = NOT_CONNECTED
    }

    fun deliverText(text: String) {
        if (web.running) web.addText(text) else controller.status = NOT_CONNECTED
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
            ?: error("Faylni yaratib bo'lmadi")
        val out = contentResolver.openOutputStream(uri) ?: error("Faylni ochib bo'lmadi")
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

private fun Context.item(uri: Uri, path: String? = null): SendItem {
    var name = "fayl"
    var size = -1L
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
        if (it.moveToFirst()) {
            name = it.getString(0) ?: name
            if (!it.isNull(1)) size = it.getLong(1)
        }
    }
    val open = { contentResolver.openInputStream(uri) ?: error("Faylni o'qib bo'lmadi") }
    if (size < 0) size = open().use { input ->
        val buf = ByteArray(65536)
        generateSequence { input.read(buf).takeIf { it >= 0 } }.sumOf { it.toLong() }
    }
    return SendItem(path ?: name, size, open)
}

private fun Context.folder(dir: DocumentFile, prefix: String): List<SendItem> = dir.listFiles().flatMap {
    val path = "$prefix/${it.name ?: "fayl"}"
    if (it.isDirectory) folder(it, path) else listOf(item(it.uri, path))
}

private val Context.app get() = applicationContext as App

private fun Context.sendUris(uris: List<Uri>) {
    if (uris.isNotEmpty()) Thread {
        runCatching { uris.map { item(it) } }.onSuccess { app.deliver(it) }
            .onFailure { app.controller.status = "Faylni o'qib bo'lmadi" }
    }.start()
}

class MainActivity : ComponentActivity() {
    private val controller get() = (application as App).controller

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Uch tugmali panel qorong'i rejimda och rangli parda bilan qolmasin
        window.isNavigationBarContrastEnforced = false
        @Suppress("DEPRECATION")
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        setContent {
            GlassTheme(controller.theme) {
                var page by rememberSaveable { mutableStateOf("home") }
                SystemBars()
                // Rejim yoqiq bo'lsa "Orqaga" ilovani yopmaydi, fonga o'tkazadi
                BackHandler(enabled = app.web.running) { moveTaskToBack(true) }
                when (page) {
                    "settings" -> SettingsScreen(app) { page = "home" }
                    "files" -> FilesScreen(controller) { page = "home" }
                    else -> Screen(controller, app.web, { page = "settings" }) { page = "files" }
                }
            }
        }
        if (savedInstanceState == null) share(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        share(intent)
    }

    @Suppress("DEPRECATION")
    private fun share(intent: Intent) {
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
            Intent.ACTION_SEND_MULTIPLE -> intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
            else -> return
        }
        if (uris.isNotEmpty()) sendUris(uris)
        else intent.getStringExtra(Intent.EXTRA_TEXT)?.let(app::deliverText)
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
private fun Screen(c: Controller, web: WebMode, openSettings: () -> Unit, openFiles: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    SideEffect { view.keepScreenOn = c.progress != null }

    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { context.sendUris(it) }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val dir = uri?.let { DocumentFile.fromTreeUri(context, it) } ?: return@rememberLauncherForActivityResult
        Thread {
            runCatching { context.folder(dir, dir.name ?: "papka") }
                .onSuccess { context.app.deliver(it) }.onFailure { c.status = "Papkani o'qib bo'lmadi" }
        }.start()
    }
    var writing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    val session = web.session

    fun ready(action: () -> Unit) {
        if (web.running) action()
        else Toast.makeText(context, NOT_CONNECTED, Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        LazyColumn(
            Modifier.weight(1f).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        IconButton(openSettings) { Icon(painterResource(R.drawable.ic_settings), "Sozlamalar", tint = Accent) }
                    }
                    Title("Vohid Send")
                }
            }
            item { Status(web) }
            val note = web.message.ifEmpty { c.status }
            item { Hint(note.ifEmpty { "Telefon va kompyuter bitta Wi-Fi'da bo'lsin." }) }
            c.progress?.let { p -> item { TransferCard(p) } }
            if (session != null) {
                item { AddressCard(session) }
                item { SecurityCard(session.fingerprint) }
            }
            item { SectionTitle("Yuborish") }
            item {
                Group {
                    ItemRow(R.drawable.ic_file, Blue, "Fayl") { ready { files.launch(arrayOf("*/*")) } }
                    Separator()
                    ItemRow(R.drawable.ic_image, Green, "Rasm") { ready { files.launch(arrayOf("image/*", "video/*")) } }
                    Separator()
                    ItemRow(R.drawable.ic_text, Orange, "Matn") { ready { writing = true } }
                    Separator()
                    ItemRow(R.drawable.ic_folder, Purple, "Papka") { ready { tree.launch(null) } }
                }
            }
            item { SectionTitle("Qabul qilingan va yuborilgan") }
            item {
                Group {
                    ItemRow(R.drawable.ic_folder, Gray, "Fayllar", c.history.size.takeIf { it > 0 }?.toString().orEmpty(),
                        onClick = openFiles)
                }
            }
        }
        // Asosiy amal doim pastda, bosh barmoq yetadigan joyda
        Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) { PowerButton(web) }
    }

    web.pending?.let { request ->
        AlertDialog(
            onDismissRequest = { web.answer(false) },
            title = { Text("Ruxsat berasizmi?") },
            text = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(request.number, fontSize = 48.sp, fontWeight = FontWeight.Bold)
                    Text("Kompyuter ekranida ham shu son chiqqan bo'lsagina ruxsat bering. Manzil: ${request.address}")
                }
            },
            confirmButton = { TextButton({ web.answer(true) }) { Text("Ruxsat berish") } },
            dismissButton = { TextButton({ web.answer(false) }) { Text("Rad etish") } },
        )
    }

    if (writing) AlertDialog(
        onDismissRequest = { writing = false },
        title = { Text("Matn yuborish") },
        text = { OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 4) },
        confirmButton = {
            TextButton({ context.app.deliverText(text); text = ""; writing = false }, enabled = text.isNotBlank()) { Text("Yuborish") }
        },
        dismissButton = { TextButton({ writing = false }) { Text("Bekor qilish") } },
    )
}

private fun copy(context: Context, value: String) =
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Vohid Send", value))

@Composable
private fun Status(web: WebMode) {
    val (label, color) = when {
        web.running -> "Yoqiq" to Success
        web.starting -> "Yoqilmoqda..." to Accent
        else -> "O'chiq" to Muted
    }
    Group {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Holat", Modifier.weight(1f), fontSize = 17.sp)
            Box(Modifier.size(9.dp).background(color, CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(label, color = color, fontSize = 17.sp)
        }
    }
}

@Composable
private fun AddressCard(session: WebSession) {
    val context = LocalContext.current
    GlassCard(Modifier.fillMaxWidth()) {
        Hint("Kompyuter brauzerida oching")
        if (session.urls.isEmpty()) Text("Wi-Fi'ga ulanmagansiz")
        session.urls.forEach { url ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(url, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                IconButton({ copy(context, url) }) { Icon(painterResource(R.drawable.ic_copy), "Manzilni nusxalash", tint = Accent) }
            }
        }
        Hint("Ogohlantirish chiqsa: \"Qo'shimcha\", keyin \"O'tish\"")
        Hint("Kod")
        Text(session.code.chunked(3).joinToString(" "), fontWeight = FontWeight.Bold, fontSize = 36.sp)
    }
}

@Composable
private fun SecurityCard(fingerprint: String) {
    var open by rememberSaveable { mutableStateOf(false) }
    GlassCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).clickable(role = Role.Button) { open = !open },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(painterResource(R.drawable.ic_shield), null, tint = Accent)
            Text("Xavfsizlikni tekshirish", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Text(if (open) "⌃" else "⌄", color = Muted, fontSize = 18.sp)
        }
        if (open) {
            Hint("Brauzerda sertifikatning SHA-256 izi shu 5 juftlik bilan boshlansin (katta-kichik harf farqi yo'q):")
            FingerprintView(fingerprint)
        }
    }
}

@Composable
private fun PowerButton(web: WebMode) {
    val context = LocalContext.current
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { web.start() }
    if (web.running) {
        Button({ web.stop() }, Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = Radius,
            colors = ButtonDefaults.buttonColors(containerColor = Glass, contentColor = Danger)) {
            Text("O'chirish", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
    } else {
        PrimaryButton(if (web.starting) "Yoqilmoqda..." else "Yoqish", Modifier.fillMaxWidth(), !web.starting) {
            // Android 13+ da bildirishnoma ruxsati so'raladi; rad etilsa ham rejim ishlaydi
            if (Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) notify.launch(Manifest.permission.POST_NOTIFICATIONS) else web.start()
        }
    }
}
