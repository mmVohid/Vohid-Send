package uz.vohid.send.android

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.documentfile.provider.DocumentFile
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import uz.vohid.send.IncomingFile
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
    val web by lazy { WebMode(controller) }

    var folderName by mutableStateOf("Download/VohidSend"); private set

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
            override fun commit() = out.close()
            override fun abort() { out.close(); file.delete() }
        }
    }

    private fun mime(name: String) = MimeTypeMap.getSingleton()
        .getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

    /** Brauzer rejimi yoqilgan bo'lsa sahifaga, aks holda juftlangan kompyuterga. */
    fun deliver(items: List<SendItem>) = if (web.running) web.add(items) else controller.send(items)
    fun deliverText(text: String) = if (web.running) web.addText(text) else controller.sendText(text)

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
        controller.sayHello()
        setContent {
            GlassTheme(controller.theme) {
                var settings by rememberSaveable { mutableStateOf(false) }
                SystemBars()
                if (settings) SettingsScreen(app) { settings = false }
                else Screen(controller, app.web) { settings = true }
            }
        }
        if (savedInstanceState == null) share(intent)
    }

    override fun onDestroy() {
        if (isFinishing) app.web.stop()
        super.onDestroy()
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
private fun Screen(c: Controller, web: WebMode, openSettings: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val view = LocalView.current
    SideEffect { view.keepScreenOn = c.progress != null || web.running }

    val scan = rememberLauncherForActivityResult(ScanContract()) { result -> result.contents?.let(c::pair) }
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

    LazyColumn(
        Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp),
        contentPadding = PaddingValues(vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Title("Vohid Send") }
                OutlinedIconButton(openSettings, Modifier.size(48.dp), shape = Radius) {
                    Icon(painterResource(R.drawable.ic_settings), "Sozlamalar", tint = Accent)
                }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Text(c.peer?.name ?: "Kompyuter ulanmagan", fontWeight = FontWeight.SemiBold)
                Hint(c.status.ifEmpty { "Kompyuterdagi Vohid Send QR kodini skanerlang" })
                PrimaryButton(if (c.peer == null) "QR kod bilan ulash" else "Boshqa kompyuterni ulash", Modifier.fillMaxWidth()) {
                    scan.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                        .setPrompt("Kompyuterdagi QR kodni ko'rsating").setBeepEnabled(false).setOrientationLocked(false))
                }
                if (c.peer != null) Row {
                    TextButton({ c.sayHello() }) { Text("Qayta ulanish") }
                    TextButton({ c.forget() }) { Text("Uzish") }
                }
            }
        }
        item { WebCard(web) }
        if (web.running) item { Hint("Quyida tanlaganlaringiz brauzer sahifasiga chiqadi") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile("Fayl", Modifier.weight(1f)) { files.launch(arrayOf("*/*")) }
                Tile("Rasm", Modifier.weight(1f)) { files.launch(arrayOf("image/*", "video/*")) }
                Tile("Matn", Modifier.weight(1f)) { writing = true }
                Tile("Papka", Modifier.weight(1f)) { tree.launch(null) }
            }
        }
        c.progress?.let { p -> item { TransferCard(p) } }
        items(c.history) { entry ->
            EntryCard(entry) {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Vohid Send", it))
            }
        }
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

@Composable
private fun WebCard(web: WebMode) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Brauzerga ulash", fontWeight = FontWeight.SemiBold)
        val session = web.session
        if (session == null) {
            Hint(web.message.ifEmpty { "Kompyuterga hech narsa o'rnatmasdan yuboring. Ikkalasi bitta Wi-Fi'da bo'lsin." })
            PrimaryButton(if (web.starting) "Yoqilmoqda..." else "Brauzer rejimini yoqish", Modifier.fillMaxWidth(), !web.starting) { web.start() }
        } else {
            Hint("1. Kompyuter brauzerida shu manzilni oching")
            if (session.urls.isEmpty()) Text("Wi-Fi'ga ulanmagansiz")
            session.urls.forEach { Text(it, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
            Hint("2. Ogohlantirish chiqsa \"Qo'shimcha\", keyin \"O'tish\"ni bosing. Sertifikatning SHA-256 izi quyidagiga teng bo'lsin:")
            Text(session.fingerprint, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            Hint("3. Kodni kiriting")
            Text(session.code.chunked(3).joinToString(" "), fontWeight = FontWeight.Bold, fontSize = 32.sp)
            OutlinedButton({ web.stop() }, Modifier.fillMaxWidth()) { Text("O'chirish") }
        }
    }
    web.pending?.let { address ->
        AlertDialog(
            onDismissRequest = { web.answer(false) },
            title = { Text("Ruxsat berasizmi?") },
            text = { Text("$address manzilidagi kompyuter ulanmoqchi. Kodni o'zingiz kiritgan bo'lsangizgina ruxsat bering.") },
            confirmButton = { TextButton({ web.answer(true) }) { Text("Ruxsat berish") } },
            dismissButton = { TextButton({ web.answer(false) }) { Text("Rad etish") } },
        )
    }
}
