package uz.vohid.send.android

import uz.vohid.send.CODE_MILLIS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import uz.vohid.send.localAddresses
import android.Manifest
import android.content.pm.PackageManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.documentfile.provider.DocumentFile
import uz.vohid.send.Shared
import uz.vohid.send.ui.*

@Composable
internal fun Screen(c: Controller, web: WebMode, openSettings: () -> Unit, openFiles: (String) -> Unit) {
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
            Hint(tr("Brauzerda sertifikatning SHA-256 izi shu 8 juftlik bilan boshlansin (katta-kichik harf farqi yo'q):", "The certificate's SHA-256 fingerprint in the browser should start with these 8 pairs (case doesn't matter):"))
            FingerprintView(fingerprint)
        }
    }
}
