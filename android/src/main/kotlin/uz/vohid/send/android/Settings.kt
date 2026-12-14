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

private enum class Ask { LANGUAGE, NAME, THEME, FOLDER, CLEAR, TIMEOUT, PORT, PRINT, ABOUT }

private fun themes() = listOf(null to tr("Avtomatik", "Auto"), "light" to tr("Yorug'", "Light"), "dark" to tr("Qorong'i", "Dark"))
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
                    Text(tr("Orqaga", "Back"), fontSize = 17.sp)
                }
                Title(tr("Sozlamalar", "Settings"))
            }
        }
        item { SectionTitle(tr("Umumiy", "General")) }
        item {
            Group {
                ItemRow(R.drawable.ic_phone, Blue, tr("Qurilma nomi", "Device name"), c.myName) { ask = Ask.NAME }
                Separator()
                ItemRow(R.drawable.ic_globe, Green, "Til / Language", if (english) "English" else "O'zbekcha") { ask = Ask.LANGUAGE }
                Separator()
                ItemRow(R.drawable.ic_moon, Purple, tr("Ko'rinish", "Appearance"), themes().first { it.first == c.theme }.second) { ask = Ask.THEME }
            }
        }
        item { SectionTitle(tr("Fayllar", "Files")) }
        item {
            Group {
                ItemRow(R.drawable.ic_folder, Orange, tr("Saqlash papkasi", "Save folder"), app.folderName) { ask = Ask.FOLDER }
                Separator()
                ItemRow(R.drawable.ic_trash, Red, tr("Tarixni tozalash", "Clear history")) { ask = Ask.CLEAR }
            }
        }
        item { SectionTitle(tr("Xavfsizlik", "Security")) }
        item {
            Group {
                ItemRow(R.drawable.ic_timer, Green, tr("Avto o'chish", "Auto off"), tr("${c.webMinutes} daqiqa", "${c.webMinutes} min")) { ask = Ask.TIMEOUT }
                Separator()
                ItemRow(R.drawable.ic_port, Orange, "Port", c.webPort.toString()) { ask = Ask.PORT }
                Separator()
                ItemRow(R.drawable.ic_shield, Blue, tr("Sertifikat izi", "Certificate fingerprint")) { ask = Ask.PRINT }
            }
        }
        item { SectionTitle(tr("Ilova", "App")) }
        item { Group { ItemRow(R.drawable.ic_info, Gray, tr("Ilova haqida", "About"), version) { ask = Ask.ABOUT } } }
    }

    val close = { ask = null }
    when (ask) {
        Ask.LANGUAGE -> Dialog("Til / Language", close) {
            Choice("O'zbekcha", !english) { c.chooseEnglish(false); close() }
            Choice("English", english) { c.chooseEnglish(true); close() }
            Hint(tr("Kompyuter sahifasi keyingi yoqishdan boshlab shu tilda bo'ladi",
                "The computer page switches the next time you turn it on"))
        }
        Ask.NAME -> {
            var name by remember { mutableStateOf(c.myName) }
            Dialog(tr("Qurilma nomi", "Device name"), close, tr("Saqlash", "Save"), { c.rename(name); close() }, name.isNotBlank()) {
                OutlinedTextField(name, { name = it.take(40) }, singleLine = true)
            }
        }
        Ask.THEME -> Dialog(tr("Ko'rinish", "Appearance"), close) {
            themes().forEach { (value, label) -> Choice(label, c.theme == value) { c.chooseTheme(value); close() } }
        }
        Ask.TIMEOUT -> Dialog(tr("Qachon o'chsin?", "Turn off after?"), close) {
            MINUTES.forEach { m -> Choice(tr("$m daqiqa", "$m min"), c.webMinutes == m) { c.chooseWebMinutes(m); close() } }
            Hint(tr("Keyingi yoqishdan boshlab amal qiladi", "Applies the next time you turn it on"))
        }
        Ask.PORT -> {
            var text by remember { mutableStateOf(c.webPort.toString()) }
            val port = text.toIntOrNull()?.takeIf { isUsablePort(it) }
            Dialog("Port", close, tr("Saqlash", "Save"), { port?.let(c::choosePort); close() }, port != null) {
                OutlinedTextField(text, { value -> text = value.filter { it.isDigit() }.take(5) }, singleLine = true,
                    isError = port == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Hint(if (port == null) tr("1024–65535 oralig'ida, brauzer bloklamaydigan raqam kiriting", "Enter a number from 1024 to 65535 that browsers don't block")
                     else tr("Keyingi yoqishdan boshlab amal qiladi", "Applies the next time you turn it on"))
                TextButton({ text = WEB_PORT.toString() }) { Text(tr("Standart ($WEB_PORT)", "Default ($WEB_PORT)")) }
            }
        }
        Ask.FOLDER -> Dialog(tr("Saqlash papkasi", "Save folder"), close, tr("Papka tanlash", "Choose folder"), { pickFolder.launch(null); close() }) {
            Text(app.folderName)
            TextButton({ app.chooseFolder(null); close() }) { Text(tr("Standart: Download/VohidSend", "Default: Download/VohidSend")) }
        }
        Ask.CLEAR -> Dialog(tr("Tarix tozalansinmi?", "Clear history?"), close, tr("Tozalash", "Clear"), { c.clearHistory(); close() }) {
            Text(tr("Qabul qilingan fayllar o'chmaydi.", "Received files are not deleted."))
        }
        Ask.PRINT -> {
            val print by produceState(tr("Yuklanmoqda...", "Loading...")) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { app.web.certificate() }.getOrDefault(tr("Sertifikatni o'qib bo'lmadi", "Couldn't read the certificate"))
                }
            }
            Dialog(tr("SHA-256 izi", "SHA-256 fingerprint"), close, tr("Nusxalash", "Copy"), {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("SHA-256", print))
                close()
            }) { if (':' in print) FingerprintView(print) else Text(print) }
        }
        Ask.ABOUT -> Dialog("Vohid Send $version", close, tr("GitHub'da ochish", "Open on GitHub"),
            { links.openUri("https://github.com/mmVohid/Vohid-Send"); close() }) {
            Text(tr("Telefon va kompyuter o'rtasida lokal tarmoq orqali fayl yuborish. Muallif: Vohid.", "Send files between phone and computer over your local network. Author: Vohid."))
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
    dismissButton = { TextButton(close) { Text(tr("Yopish", "Close")) } },
)
