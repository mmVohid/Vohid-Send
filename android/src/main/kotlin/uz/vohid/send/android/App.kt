package uz.vohid.send.android

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.documentfile.provider.DocumentFile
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
internal fun Context.keep(uri: Uri) = runCatching {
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

internal fun Context.folder(dir: DocumentFile, prefix: String): List<SendItem> = dir.listFiles().flatMap {
    val path = "$prefix/${it.name ?: "fayl"}"
    if (it.isDirectory) folder(it, path) else listOf(item(it.uri, path))
}

internal val Context.app get() = applicationContext as App

internal fun Context.sendUris(uris: List<Uri>) {
    if (uris.isNotEmpty()) Thread {
        runCatching { uris.map { item(it) } }.onSuccess { app.deliver(it) }
            .onFailure { app.controller.status = tr("Faylni o'qib bo'lmadi", "Couldn't read the file") }
    }.start()
}
