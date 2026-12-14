package uz.vohid.send.android

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.vohid.send.ui.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class Kind(val icon: Int, val color: Color) {
    IMAGE(R.drawable.ic_image, Green),
    VIDEO(R.drawable.ic_video, Purple),
    TEXT(R.drawable.ic_text, Orange),
    DOCUMENT(R.drawable.ic_file, Red),
}

private val Entry.kind: Kind
    get() = if (isText) Kind.TEXT else when (title.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg", "png", "gif", "webp", "heic", "bmp" -> Kind.IMAGE
        "mp4", "mkv", "mov", "avi", "webm", "3gp" -> Kind.VIDEO
        else -> Kind.DOCUMENT
    }

/** Men yuborganmi (eski versiyalardagi yozuvlar "Yuborildi" deb saqlangan). */
val Entry.isSent: Boolean
    get() = subtitle.contains("qo'shildi", ignoreCase = true) || subtitle.contains("yuborildi", ignoreCase = true)

private fun filters() = listOf(tr("Barchasi", "All"), tr("Rasm", "Photo"), tr("Video", "Video"), tr("Hujjat", "Docs"))

private fun Entry.matches(filter: Int) = when (filter) {
    1 -> kind == Kind.IMAGE
    2 -> kind == Kind.VIDEO
    3 -> kind == Kind.DOCUMENT || kind == Kind.TEXT
    else -> true
}

private fun Entry.localTime() = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())

private fun day(entry: Entry): String {
    if (entry.time == 0L) return tr("Oldinroq", "Earlier")
    val date = entry.localTime().toLocalDate()
    return when (date) {
        LocalDate.now() -> tr("Bugun", "Today")
        LocalDate.now().minusDays(1) -> tr("Kecha", "Yesterday")
        else -> date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
    }
}

/** Kelgan yoki yuborilgan fayllar: tur bo'yicha filtr va kun bo'yicha guruhlar. */
@Composable
fun FilesScreen(c: Controller, sent: Boolean, onBack: () -> Unit) {
    var filter by rememberSaveable { mutableStateOf(0) }
    BackHandler(onBack = onBack)
    val groups = c.history.filter { it.isSent == sent && it.matches(filter) }.groupBy(::day)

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
            }
        }
        item {
            Row(Modifier.fillMaxWidth().clip(Radius).background(Glass).padding(3.dp)) {
                filters().forEachIndexed { i, name ->
                    val selected = i == filter
                    Text(name,
                        Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                            .background(if (selected) Line else Color.Transparent)
                            .clickable(role = Role.Tab) { filter = i }.padding(vertical = 12.dp),
                        textAlign = TextAlign.Center, fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
        if (groups.isEmpty()) item { Hint(tr("Bu yerda hali fayl yo'q.", "No files here yet.")) }
        groups.forEach { (title, entries) ->
            item { SectionTitle(title) }
            item { FileGroup(c, entries) }
        }
    }
}

@Composable
fun FileGroup(c: Controller, entries: List<Entry>) = Group {
    entries.forEachIndexed { i, entry ->
        if (i > 0) Separator()
        key(entry) { FileRow(c, entry) }
    }
}

/** Bir qatorli fayl: tur belgisi, nomi, holati, o'lchami, vaqti. Bosilsa ochiladi yoki nusxalanadi, bosib turilsa menyu. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(c: Controller, entry: Entry) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val available = entry.text != null || entry.uri != null
    val action: (() -> Unit)? = when {
        entry.text != null -> ({ copyText(context, entry.text!!) })
        entry.uri != null -> ({ open(context, entry.uri!!) })
        else -> null
    }
    val details = listOfNotNull(
        // Tarixda o'zbekcha saqlanadi, ko'rsatishda tarjima qilinadi
        if (entry.isSent) tr("Qo'shildi", "Added") else tr("Qabul qilindi", "Received"),
        if (entry.size >= 0) size(entry.size) else null,
        if (entry.time > 0) entry.localTime().format(DateTimeFormatter.ofPattern("HH:mm")) else null,
        if (entry.text != null) tr("nusxalash", "copy") else null,
    ).joinToString(" · ")
    Box {
    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(role = Role.Button, onClick = { action?.invoke() }, onLongClick = { menu = true },
                onLongClickLabel = tr("Menyu", "Menu"))
            .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)).background(entry.kind.color), contentAlignment = Alignment.Center) {
            Icon(painterResource(entry.kind.icon), null, Modifier.size(20.dp), tint = Color.White)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            // Matnda "/" bo'lishi mumkin, shuning uchun faqat fayl yo'li qisqartiriladi
            Text(if (entry.isText) entry.title else entry.title.substringAfterLast('/'),
                maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp)
            Hint(details)
        }
    }
        DropdownMenu(menu, { menu = false }) {
            if (available) {
                DropdownMenuItem({ Text(tr("Ulashish", "Share")) }, { menu = false; share(context, entry) })
                DropdownMenuItem({ Text(if (entry.isSent) tr("Qayta yuborish", "Send again") else tr("Kompyuterga yuborish", "Send to computer")) },
                    { menu = false; resend(context, entry) })
            }
            DropdownMenuItem({ Text(tr("O'chirish", "Delete"), color = Danger) }, { menu = false; confirm = true })
        }
    }

    if (confirm) {
        // Faqat kelgan fayl o'chirilishi mumkin: yuborilganlar foydalanuvchining asl fayllari
        val file = entry.uri.takeIf { !entry.isSent }
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(tr("O'chirilsinmi?", "Delete?")) },
            text = { Text(entry.title.substringAfterLast('/'), maxLines = 2, overflow = TextOverflow.Ellipsis) },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton({ confirm = false; c.remove(entry) }) { Text(tr("Faqat ro'yxatdan", "From list only")) }
                    if (file != null) TextButton({
                        confirm = false
                        if (delete(context, file)) c.remove(entry)
                        else Toast.makeText(context, tr("Faylni o'chirib bo'lmadi", "Couldn't delete the file"), Toast.LENGTH_SHORT).show()
                    }) { Text(tr("Faylni ham o'chirish", "Delete file too"), color = Danger) }
                }
            },
            dismissButton = { TextButton({ confirm = false }) { Text(tr("Bekor qilish", "Cancel")) } },
        )
    }
}

private fun share(context: Context, entry: Entry) {
    val intent = Intent(Intent.ACTION_SEND)
    val text = entry.text
    if (text != null) intent.setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    else {
        val uri = Uri.parse(entry.uri ?: return)
        intent.setType(context.contentResolver.getType(uri) ?: "*/*").putExtra(Intent.EXTRA_STREAM, uri)
        intent.clipData = ClipData.newRawUri("", uri)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, tr("Ulashish", "Share"))) }
        .onFailure { Toast.makeText(context, tr("Ulashib bo'lmadi", "Couldn't share"), Toast.LENGTH_SHORT).show() }
}

private fun resend(context: Context, entry: Entry) {
    val app = context.applicationContext as App
    entry.text?.let { app.deliverText(it); return }
    val uri = Uri.parse(entry.uri ?: return)
    Thread {
        runCatching { context.item(uri, entry.title) }
            .onSuccess { app.deliver(listOf(it)) }
            .onFailure { app.controller.status = tr("Faylni endi o'qib bo'lmaydi, qaytadan tanlang", "This file can't be read anymore, pick it again") }
    }.start()
    Toast.makeText(context, tr("Navbatga qo'shildi", "Added to queue"), Toast.LENGTH_SHORT).show()
}

private fun delete(context: Context, location: String): Boolean = runCatching {
    val uri = Uri.parse(location)
    if (DocumentsContract.isDocumentUri(context, uri)) DocumentsContract.deleteDocument(context.contentResolver, uri)
    else context.contentResolver.delete(uri, null, null) > 0
}.getOrDefault(false)

private fun copyText(context: Context, value: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Vohid Send", value))
    Toast.makeText(context, tr("Nusxalandi", "Copied"), Toast.LENGTH_SHORT).show()
}

private fun open(context: Context, location: String) {
    val uri = Uri.parse(location)
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, context.contentResolver.getType(uri))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }.onFailure { Toast.makeText(context, tr("Faylni ochib bo'lmadi", "Couldn't open the file"), Toast.LENGTH_SHORT).show() }
}
