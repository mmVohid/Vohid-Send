package uz.vohid.send

import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.Base64

const val MAX_TEXT = 60_000

interface IncomingFile {
    val stream: OutputStream
    /** Saqlangan faylni keyin ochish uchun manzil. */
    val location: String? get() = null
    fun commit()
    fun abort()
}

interface Inbox {
    fun openFile(relativePath: String, size: Long): IncomingFile
    fun onProgress(name: String, done: Long, total: Long) {}
    fun onFileDone(name: String) {}
    fun onText(from: String, text: String)
    fun onError(message: String) {}
}

/** Yo'ldagi "..", disk harfi va taqiqlangan belgilarni olib tashlaydi. */
fun safeRelativePath(path: String): String =
    path.split('/', '\\')
        .map { part -> part.replace(Regex("[<>:\"|?*\\x00-\\x1F]"), "_").trim().trimEnd('.') }
        .filter { it.isNotEmpty() && it != "." && it != ".." }
        .joinToString("/")
        .ifEmpty { "fayl" }

fun newToken(): String = Base64.getUrlEncoder().withoutPadding()
    .encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })

fun localAddresses(): List<String> = NetworkInterface.getNetworkInterfaces().toList()
    .filter { it.isUp && !it.isLoopback && !it.isVirtual }
    .flatMap { it.inetAddresses.toList() }
    .filter { it is Inet4Address && it.isSiteLocalAddress }
    .mapNotNull { it.hostAddress }
