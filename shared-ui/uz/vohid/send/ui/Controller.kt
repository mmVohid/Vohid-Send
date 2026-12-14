package uz.vohid.send.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import uz.vohid.send.*
import java.io.InputStream
import java.util.concurrent.Executors

class SendItem(val path: String, val size: Long, val open: () -> InputStream)
data class Peer(val name: String, val hosts: List<String>, val port: Int)
data class Progress(val name: String, val done: Long, val total: Long, val incoming: Boolean)
data class Entry(val title: String, val subtitle: String, val text: String? = null)

interface Store {
    fun get(name: String): String?
    fun put(name: String, value: String)
}

class Controller(
    val myName: String,
    private val store: Store,
    private val openIncoming: (String, Long) -> IncomingFile,
) : Inbox {
    private var key: ByteArray = store.get("key")?.let(::decodeKey) ?: newKey().also { store.put("key", encodeKey(it)) }
    var peer by mutableStateOf(loadPeer()); private set
    var progress by mutableStateOf<Progress?>(null); private set
    var status by mutableStateOf("")
    var port by mutableStateOf(0); private set
    val history = mutableStateListOf<Entry>()

    private val queue = Executors.newSingleThreadExecutor { Thread(it).apply { isDaemon = true } }
    private val receiver = Receiver({ key }, this)

    init { port = receiver.start() }

    fun pairingUri(): String = Pairing(localAddresses(), port, key, myName).toUri()

    /** Telefon tomoni: QR skaner qilingandan keyin. */
    fun pair(uri: String) {
        val p = Pairing.parse(uri) ?: run { status = "Bu Vohid Send kodi emas"; return }
        key = p.key
        store.put("key", encodeKey(key))
        savePeer(Peer(p.name, p.hosts, p.port))
        sayHello()
    }

    fun sayHello() {
        val p = peer ?: return
        status = "Ulanmoqda..."
        queue.execute {
            val host = p.hosts.firstOrNull { runCatching { Sender(it, p.port, key, myName).hello(port) }.isSuccess }
            if (host != null) {
                savePeer(p.copy(hosts = listOf(host) + (p.hosts - host)))
                status = "Ulangan"
            } else status = "Topilmadi. Bir xil Wi-Fi va kompyuterdagi dasturni tekshiring"
        }
    }

    fun forget() {
        key = newKey()
        store.put("key", encodeKey(key))
        store.put("peer", "")
        peer = null
        status = ""
    }

    fun send(items: List<SendItem>) = withPeer { sender ->
        items.forEach { item ->
            var shown = -1L
            sender.file(item.path, item.size, item.open()) { done ->
                val percent = done * 100 / item.size.coerceAtLeast(1)
                if (percent != shown) { shown = percent; progress = Progress(item.path, done, item.size, false) }
            }
            progress = null
            history.add(0, Entry(item.path, "Yuborildi · ${size(item.size)}"))
        }
    }

    fun sendText(text: String) = withPeer {
        it.text(text)
        history.add(0, Entry(text.take(60), "Matn yuborildi"))
    }

    private fun withPeer(action: (Sender) -> Unit) {
        val p = peer ?: run { status = "Avval qurilmani QR kod bilan ulang"; return }
        queue.execute {
            try {
                action(Sender(p.hosts.first(), p.port, key, myName))
                status = "Ulangan"
            } catch (e: Exception) {
                progress = null
                status = "Yuborilmadi: ${e.message}"
            }
        }
    }

    private fun loadPeer(): Peer? = store.get("peer")?.split('\n')?.takeIf { it.size == 3 }
        ?.let { Peer(it[0], it[1].split(','), it[2].toInt()) }

    private fun savePeer(p: Peer) {
        peer = p
        store.put("peer", "${p.name}\n${p.hosts.joinToString(",")}\n${p.port}")
    }

    override fun openFile(relativePath: String, size: Long) = openIncoming(relativePath, size)
    private var lastPercent = -1L
    override fun onProgress(name: String, done: Long, total: Long) {
        val percent = done * 100 / total.coerceAtLeast(1)
        if (percent != lastPercent) { lastPercent = percent; progress = Progress(name, done, total, true) }
    }
    override fun onFileDone(name: String) { progress = null; history.add(0, Entry(name, "Qabul qilindi")) }
    override fun onText(from: String, text: String) { history.add(0, Entry(text.take(60), "$from · matn", text)) }
    override fun onHello(from: String, host: String, port: Int) {
        savePeer(Peer(from, listOf(host), port))
        status = "Ulangan"
    }
    override fun onError(message: String) { progress = null; status = message }
}

fun size(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1L shl 20).toDouble())
    else -> "${(bytes + 1023) / 1024} KB"
}
