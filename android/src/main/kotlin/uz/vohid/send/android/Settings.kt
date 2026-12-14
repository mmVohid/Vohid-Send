package uz.vohid.send.android

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.vohid.send.WEB_PORT
import uz.vohid.send.isUsablePort
import uz.vohid.send.ui.*

private enum class Ask { NAME, THEME, FOLDER, CLEAR, TIMEOUT, PORT, PRINT, ABOUT }

private val THEMES = listOf(null to "Avtomatik", "light" to "Yorug'", "dark" to "Qorong'i")
private val MINUTES = listOf(5, 10, 30)

@Composable
fun SettingsScreen(app: App, onBack: () -> Unit) {
    val c = app.controller
    val context = LocalContext.current
    val links = LocalUriHandler.current
    var ask by remember { mutableStateOf<Ask?>(null) }
    BackHandler(onBack = onBack)

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            app.chooseFolder(uri)
        }
    }
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "" }

    LazyColumn(
        Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column {
                TextButton(onBack, contentPadding = PaddingValues(0.dp)) {
                    Icon(painterResource(R.drawable.ic_back), null, Modifier.size(20.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Orqaga", fontSize = 17.sp)
                }
                Title("Sozlamalar")
            }
        }
        item { SectionTitle("Umumiy") }
        item {
            Group {
                ItemRow(R.drawable.ic_phone, Blue, "Qurilma nomi", c.myName) { ask = Ask.NAME }
                Separator()
                ItemRow(R.drawable.ic_moon, Purple, "Ko'rinish", THEMES.first { it.first == c.theme }.second) { ask = Ask.THEME }
            }
        }
        item { SectionTitle("Fayllar") }
        item {
            Group {
                ItemRow(R.drawable.ic_folder, Orange, "Saqlash papkasi", app.folderName) { ask = Ask.FOLDER }
                Separator()
                ItemRow(R.drawable.ic_trash, Red, "Tarixni tozalash") { ask = Ask.CLEAR }
            }
        }
        item { SectionTitle("Xavfsizlik") }
        item {
            Group {
                ItemRow(R.drawable.ic_timer, Green, "Avto o'chish", "${c.webMinutes} daqiqa") { ask = Ask.TIMEOUT }
                Separator()
                ItemRow(R.drawable.ic_port, Orange, "Port", c.webPort.toString()) { ask = Ask.PORT }
                Separator()
                ItemRow(R.drawable.ic_shield, Blue, "Sertifikat izi") { ask = Ask.PRINT }
            }
        }
        item { SectionTitle("Ilova") }
        item { Group { ItemRow(R.drawable.ic_info, Gray, "Ilova haqida", version) { ask = Ask.ABOUT } } }
    }

    val close = { ask = null }
    when (ask) {
        Ask.NAME -> {
            var name by remember { mutableStateOf(c.myName) }
            Dialog("Qurilma nomi", close, "Saqlash", { c.rename(name); close() }, name.isNotBlank()) {
                OutlinedTextField(name, { name = it.take(40) }, singleLine = true)
            }
        }
        Ask.THEME -> Dialog("Ko'rinish", close) {
            THEMES.forEach { (value, label) -> Choice(label, c.theme == value) { c.chooseTheme(value); close() } }
        }
        Ask.TIMEOUT -> Dialog("Qachon o'chsin?", close) {
            MINUTES.forEach { m -> Choice("$m daqiqa", c.webMinutes == m) { c.chooseWebMinutes(m); close() } }
            Hint("Keyingi yoqishdan boshlab amal qiladi")
        }
        Ask.PORT -> {
            var text by remember { mutableStateOf(c.webPort.toString()) }
            val port = text.toIntOrNull()?.takeIf { isUsablePort(it) }
            Dialog("Port", close, "Saqlash", { port?.let(c::choosePort); close() }, port != null) {
                OutlinedTextField(text, { value -> text = value.filter { it.isDigit() }.take(5) }, singleLine = true,
                    isError = port == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Hint(if (port == null) "1024–65535 oralig'ida, brauzer bloklamaydigan raqam kiriting"
                     else "Keyingi yoqishdan boshlab amal qiladi")
                TextButton({ text = WEB_PORT.toString() }) { Text("Standart ($WEB_PORT)") }
            }
        }
        Ask.FOLDER -> Dialog("Saqlash papkasi", close, "Papka tanlash", { pickFolder.launch(null); close() }) {
            Text(app.folderName)
            TextButton({ app.chooseFolder(null); close() }) { Text("Standart: Download/VohidSend") }
        }
        Ask.CLEAR -> Dialog("Tarix tozalansinmi?", close, "Tozalash", { c.clearHistory(); close() }) {
            Text("Qabul qilingan fayllar o'chmaydi.")
        }
        Ask.PRINT -> {
            val print by produceState("Yuklanmoqda...") {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { app.web.certificate() }.getOrDefault("Sertifikatni o'qib bo'lmadi")
                }
            }
            Dialog("SHA-256 izi", close, "Nusxalash", {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("SHA-256", print))
                close()
            }) { if (':' in print) FingerprintView(print) else Text(print) }
        }
        Ask.ABOUT -> Dialog("Vohid Send $version", close, "GitHub'da ochish",
            { links.openUri("https://github.com/mmVohid/Vohid-Send"); close() }) {
            Text("Telefon va kompyuter o'rtasida lokal tarmoq orqali fayl yuborish. Muallif: Vohid.")
        }
        null -> {}
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.RadioButton, onClick = onClick),
    verticalAlignment = Alignment.CenterVertically,
) {
    RadioButton(selected, null)
    Spacer(Modifier.width(12.dp))
    Text(label)
}

@Composable
private fun Dialog(title: String, close: () -> Unit, action: String? = null, onAction: () -> Unit = {},
                   enabled: Boolean = true, content: @Composable ColumnScope.() -> Unit) = AlertDialog(
    onDismissRequest = close,
    title = { Text(title) },
    text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content) },
    confirmButton = { if (action != null) TextButton(onAction, enabled = enabled) { Text(action) } },
    dismissButton = { TextButton(close) { Text("Yopish") } },
)
