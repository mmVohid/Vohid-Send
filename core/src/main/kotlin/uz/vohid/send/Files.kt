package uz.vohid.send

import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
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
    /** Aloqa uzildi: qabul qilingan qismi saqlanib, davomi kutilmoqda. */
    fun onPaused(name: String) {}
    /** Kompyuterga berilayotgan fayl; [id] bir vaqtdagi yuklashlarni ajratadi. */
    fun onSending(id: Int, name: String, done: Long, total: Long) {}
    /** Berish tugadi yoki uzildi. */
    fun onSent(id: Int) {}
    fun onText(from: String, text: String)
    fun onError(message: String) {}
    /** Bo'sh joy (bayt); noma'lum bo'lsa null. */
    fun freeSpace(): Long? = null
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

// Mobil internet va VPN interfeyslari: bular orqali ulanishga ruxsat yo'q
private val OUTSIDE = listOf("rmnet", "ccmni", "tun", "ppp", "wwan", "pdp", "v4-", "clat", "ipsec")

fun isOutside(interfaceName: String) = OUTSIDE.any { interfaceName.startsWith(it) }

/** Ulanish faqat lokal tarmoqdagi qurilmadan va mobil bo'lmagan interfeys orqali qabul qilinadi. */
fun isLocalPeer(remote: InetAddress, local: InetAddress): Boolean {
    if (!(remote.isSiteLocalAddress || remote.isLoopbackAddress || remote.isLinkLocalAddress)) return false
    val name = runCatching { NetworkInterface.getByInetAddress(local)?.name }.getOrNull() ?: return true
    return !isOutside(name)
}

// Chrome va Edge bu portlarni ochmaydi
private val BLOCKED_PORTS = setOf(1719, 1720, 1723, 2049, 3659, 4045, 4190, 5060, 5061, 6000, 6566,
    6665, 6666, 6667, 6668, 6669, 6679, 6697, 10080)

fun isUsablePort(port: Int) = port in 1024..65535 && port !in BLOCKED_PORTS

fun localAddresses(): List<String> = NetworkInterface.getNetworkInterfaces().toList()
    .filter { it.isUp && !it.isLoopback && !it.isVirtual && !isOutside(it.name) }
    .flatMap { it.inetAddresses.toList() }
    .filter { it is Inet4Address && it.isSiteLocalAddress }
    .mapNotNull { it.hostAddress }
