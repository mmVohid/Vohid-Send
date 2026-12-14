package uz.vohid.send.android

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.vohid.send.WEB_PORT
import uz.vohid.send.isUsablePort
import uz.vohid.send.ui.*

private enum class Ask { TRUSTED, LANGUAGE, NAME, FOLDER, CLEAR, TIMEOUT, PORT, PRINT, ABOUT }

private fun themes() = listOf(null to tr("Avtomatik", "Auto"), "light" to tr("Yorug'", "Light"), "dark" to tr("Qorong'i", "Dark"))
private val MINUTES = listOf(5, 10, 30)

@Composable
fun SettingsScreen(app: App, onBack: () -> Unit, onHelp: () -> Unit) {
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
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BackLink(onBack)
                Spacer(Modifier.weight(1f))
                val label = tr("Yordam", "Help")
                Box(
                    // Ko'rinishi kichik, bosish maydoni 48dp
                    Modifier.size(48.dp).clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onHelp).semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(34.dp).background(Blue, CircleShape), contentAlignment = Alignment.Center) {
                        Text("?", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().clip(Radius).background(Glass)
                    .clickable(role = Role.Button) { ask = Ask.NAME }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(Blue), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_phone), null, Modifier.size(26.dp), tint = Color.White)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(c.myName, fontSize = 20.sp)
                    Hint(tr("Qurilma nomi", "Device name"))
                }
                Text("›", color = Muted, fontSize = 20.sp)
            }
        }
        item { SectionTitle(tr("Ko'rinish", "Appearance")) }
        item { Segmented(themes(), c.theme) { c.chooseTheme(it) } }
        item {
            Group {
                ItemRow(R.drawable.ic_globe, Green, "Til / Language", if (english) "English" else "O'zbekcha") { ask = Ask.LANGUAGE }
            }
        }
        item { SectionTitle(tr("Fayllar", "Files")) }
        item {
            Group {
                ItemRow(R.drawable.ic_folder, Orange, tr("Saqlash papkasi", "Save folder"),
                    app.folderName.removePrefix("Download/")) { ask = Ask.FOLDER }
                Separator()
                ItemRow(R.drawable.ic_trash, Red, tr("Tarixni tozalash", "Clear history"), chevron = "", titleColor = Danger) { ask = Ask.CLEAR }
            }
        }
        item { SectionTitle(tr("Xavfsizlik", "Security")) }
        item {
            Group {
                ItemRow(R.drawable.ic_timer, Green, tr("Avto o'chish", "Auto off"),
                    tr("${c.webMinutes} daqiqa", "${c.webMinutes} min")) { ask = Ask.TIMEOUT }
                Separator()
                ItemRow(R.drawable.ic_port, Orange, "Port", c.webPort.toString()) { ask = Ask.PORT }
                Separator()
                ItemRow(R.drawable.ic_shield, Blue, tr("Sertifikat izi", "Certificate fingerprint")) { ask = Ask.PRINT }
                Separator()
                ItemRow(R.drawable.ic_laptop, Gray, tr("Ishonchli kompyuterlar", "Trusted computers"), c.trusted.size.toString()) { ask = Ask.TRUSTED }
            }
        }
        item { Group { ItemRow(R.drawable.ic_info, Gray, tr("Ilova haqida", "About"), version) { ask = Ask.ABOUT } } }
    }

    val close = { ask = null }
    // Faqat ekran qayta ochiladi: yoqilgan rejim va ulanish uzilmaydi
    val language = { value: Boolean ->
        close()
        if (value != english) {
            c.chooseEnglish(value)
            context.startActivity(Intent.makeRestartActivityTask(ComponentName(context, MainActivity::class.java)))
        }
    }
    val cancel = Action(tr("Bekor qilish", "Cancel"), onClick = close)
    when (ask) {
        Ask.NAME -> {
            var name by remember { mutableStateOf(c.myName) }
            Alert(tr("Qurilma nomi", "Device name"), listOf(cancel,
                Action(tr("Saqlash", "Save"), strong = true, enabled = name.isNotBlank()) { c.rename(name); close() }),
                close) {
                Field(name, { name = it.take(40) }, tr("Qurilma nomi", "Device name"))
            }
        }
        Ask.LANGUAGE -> ActionSheet("Til / Language · " + tr("Kompyuter sahifasi keyingi yoqishdan o'zgaradi",
            "The computer page changes next time you turn it on"), listOf(
            Action("O'zbekcha", selected = !english) { language(false) },
            Action("English", selected = english) { language(true) },
        ), close)
        Ask.TIMEOUT -> ActionSheet(tr("Qachon o'chsin? Keyingi yoqishdan amal qiladi",
            "Turn off after? Applies next time you turn it on"), MINUTES.map { m ->
            Action(tr("$m daqiqa", "$m min"), selected = c.webMinutes == m) { c.chooseWebMinutes(m); close() }
        }, close)
        Ask.PORT -> {
            var text by remember { mutableStateOf(c.webPort.toString()) }
            val port = text.toIntOrNull()?.takeIf { isUsablePort(it) }
            Alert("Port", listOf(cancel,
                Action(tr("Saqlash", "Save"), strong = true, enabled = port != null) { port?.let(c::choosePort); close() }),
                close,
                message = if (port == null) tr("1024–65535 oralig'ida, brauzer bloklamaydigan raqam kiriting",
                    "Enter a number from 1024 to 65535 that browsers don't block")
                    else tr("Keyingi yoqishdan boshlab amal qiladi", "Applies the next time you turn it on")) {
                Field(text, { value -> text = value.filter { it.isDigit() }.take(5) }, "Port", number = true)
                Text(tr("Standart ($WEB_PORT)", "Default ($WEB_PORT)"), color = Accent, fontSize = 15.sp,
                    modifier = Modifier.clickable(role = Role.Button) { text = WEB_PORT.toString() }.padding(14.dp))
            }
        }
        Ask.FOLDER -> ActionSheet(tr("Fayllar shu yerga saqlanadi: ", "Files are saved to: ") + app.folderName, listOf(
            Action("Download/VohidSend", selected = app.folderName == "Download/VohidSend") { app.chooseFolder(null); close() },
            Action(tr("Boshqa papka tanlash…", "Choose another folder…")) { pickFolder.launch(null); close() },
        ), close)
        Ask.CLEAR -> Alert(tr("Tarix tozalansinmi?", "Clear history?"), listOf(cancel,
            Action(tr("Tozalash", "Clear"), strong = true, danger = true) { c.clearHistory(); close() }), close,
            message = tr("Qabul qilingan fayllar o'chmaydi.", "Received files are not deleted."))
        Ask.PRINT -> {
            val print by produceState(tr("Yuklanmoqda...", "Loading...")) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { app.web.certificate() }.getOrDefault(tr("Sertifikatni o'qib bo'lmadi", "Couldn't read the certificate"))
                }
            }
            Alert(tr("SHA-256 izi", "SHA-256 fingerprint"), listOf(
                Action(tr("Yopish", "Close"), onClick = close),
                Action(tr("Nusxalash", "Copy"), strong = true) {
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("SHA-256", print))
                    close()
                }), close) { if (':' in print) FingerprintView(print) else Text(print) }
        }
        Ask.ABOUT -> Alert("Vohid Send $version", listOf(
            Action(tr("Yopish", "Close"), onClick = close),
            Action("GitHub", strong = true) { links.openUri("https://github.com/mmVohid/Vohid-Send"); close() }), close,
            message = tr("Telefon va kompyuter o'rtasida lokal tarmoq orqali fayl yuborish. Muallif: Vohid.",
                "Send files between phone and computer over your local network. Author: Vohid."))
        Ask.TRUSTED -> Alert(tr("Ishonchli kompyuterlar", "Trusted computers"), buildList {
            add(Action(tr("Yopish", "Close"), onClick = close))
            if (c.trusted.isNotEmpty()) add(Action(tr("Hammasini unutish", "Forget all"), danger = true) { c.forgetTrusted(); close() })
        }, close, message = if (c.trusted.isEmpty()) tr("Hozircha yo'q. Ulanishga ruxsat berayotganda eslab qolishni belgilashingiz mumkin.",
            "None yet. You can choose to remember one when allowing a connection.")
            else c.trusted.joinToString("\n") {
                it.address + " · " + java.text.SimpleDateFormat("dd.MM", java.util.Locale.US).format(java.util.Date(it.until)) +
                    tr(" gacha", " (until)")
            })
        null -> {}
    }
}
