package uz.vohid.send.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import uz.vohid.send.*
import java.io.InputStream

/** [uri] keyin qayta yuborish va ulashish uchun. */
class SendItem(val path: String, val size: Long, val uri: String? = null, val open: () -> InputStream)
data class Trusted(val hash: String, val until: Long, val address: String)
data class Progress(val name: String, val done: Long, val total: Long, val speed: Long)
/** Tarix yozuvi. [time] = 0 eski yozuvlarda, [size] = -1 noma'lum. [text] diskka yozilmaydi. */
data class Entry(
    val title: String,
    val subtitle: String,
    val text: String? = null,
    val time: Long = System.currentTimeMillis(),
    val size: Long = -1,
    val uri: String? = null,
    val isText: Boolean = false,
)

interface Store {
    fun get(name: String): String?
    fun put(name: String, value: String)
}

/** Ilova holati: sozlamalar, uzatish jarayoni va tarix. */
class Controller(
    defaultName: String,
    private val store: Store,
    private val openIncoming: (String, Long) -> IncomingFile,
) : Inbox {
    var myName by mutableStateOf(store.get("name") ?: defaultName); private set
    var webMinutes by mutableStateOf(store.get("webMinutes")?.toIntOrNull() ?: 10); private set
    var webPort by mutableStateOf(store.get("webPort")?.toIntOrNull()?.takeIf { isUsablePort(it) } ?: WEB_PORT); private set
    init { english = store.get("lang") == "en" }

    fun chooseEnglish(value: Boolean) {
        english = value
        store.put("lang", if (value) "en" else "uz")
    }

    var theme by mutableStateOf(store.get("theme")?.ifEmpty { null }); private set
    var progress by mutableStateOf<Progress?>(null); private set
    var sending by mutableStateOf<Progress?>(null); private set
    var status by mutableStateOf("")
    val history = mutableStateListOf<Entry>().apply { addAll(load()) }
    var onReceived: (Entry) -> Unit = {}

    private fun received(entry: Entry) {
        record(entry)
        onReceived(entry)
    }

    fun rename(name: String) {
        myName = name.trim().ifEmpty { return }
        store.put("name", myName)
    }

    fun chooseWebMinutes(minutes: Int) {
        webMinutes = minutes
        store.put("webMinutes", minutes.toString())
    }

    fun choosePort(port: Int) {
        if (!isUsablePort(port)) return
        webPort = port
        store.put("webPort", port.toString())
    }

    /** "dark", "light" yoki null (avtomatik). */
    fun chooseTheme(value: String?) {
        theme = value
        store.put("theme", value ?: "")
    }

    @Synchronized
    fun record(entry: Entry) {
        history.add(0, entry)
        while (history.size > 100) history.removeAt(history.lastIndex)
        save()
    }

    @Synchronized
    fun remove(entry: Entry) {
        history.remove(entry)
        save()
    }

    @Synchronized
    fun clearHistory() {
        history.clear()
        save()
    }

    // Matnning to'liq nusxasi diskka yozilmaydi (parol yoki shaxsiy ma'lumot bo'lishi mumkin)
    private fun save() = store.put("history", history.joinToString("\n") {
        listOf(it.title.clean(), it.subtitle.clean(), it.time, it.size, it.uri.orEmpty(), if (it.isText) 1 else 0)
            .joinToString("\t")
    })

    private fun String.clean() = replace('\t', ' ').replace('\n', ' ')

    private fun load(): List<Entry> = store.get("history").orEmpty().split('\n').mapNotNull {
        val p = it.split('\t')
        when (p.size) {
            2 -> Entry(p[0], p[1], time = 0) // 1.7 va undan eski yozuvlar
            6 -> Entry(p[0], p[1], time = p[2].toLongOrNull() ?: 0, size = p[3].toLongOrNull() ?: -1,
                uri = p[4].ifEmpty { null }, isText = p[5] == "1")
            else -> null
        }
    }

    private var startedAt = 0L
    private var lastName = ""
    private var lastDone = 0L
    private var lastPercent = -1L

    override fun openFile(relativePath: String, size: Long): IncomingFile {
        val file = openIncoming(relativePath, size)
        return object : IncomingFile by file {
            override fun commit() {
                file.commit()
                received(Entry(relativePath, "Qabul qilindi", size = size, uri = file.location))
            }
        }
    }

    override fun onProgress(name: String, done: Long, total: Long) {
        val now = System.currentTimeMillis()
        val fresh = name != lastName || done < lastDone
        if (fresh) { lastName = name; startedAt = now }
        lastDone = done
        if (progress == null) status = ""
        val percent = done * 100 / total.coerceAtLeast(1)
        if (!fresh && percent == lastPercent) return
        lastPercent = percent
        val elapsed = now - startedAt
        progress = Progress(name, done, total, if (elapsed > 500) done * 1000 / elapsed else 0)
    }

    /** Birinchi ochilishdagi tanishtiruv. */
    var intro by mutableStateOf(store.get("intro") == null); private set
    fun finishIntro() { store.put("intro", "1"); intro = false }

    /** Eslab qolingan kompyuterlar: belgi xeshi, muddati, manzili. */
    var trusted by mutableStateOf(loadTrusted()); private set

    private fun loadTrusted() = store.get("trusted").orEmpty().split('\n').mapNotNull {
        val p = it.split('\t')
        val until = p.getOrNull(1)?.toLongOrNull()
        if (p.size == 3 && until != null && until > System.currentTimeMillis()) Trusted(p[0], until, p[2]) else null
    }

    private fun saveTrusted(list: List<Trusted>) {
        trusted = list
        store.put("trusted", list.joinToString("\n") { "${it.hash}\t${it.until}\t${it.address}" })
    }

    @Synchronized
    fun addTrusted(hash: String, address: String, days: Int) = saveTrusted(
        loadTrusted().filter { it.address != address } + Trusted(hash, System.currentTimeMillis() + days * 86_400_000L, address))

    fun isTrusted(hash: String, address: String) = loadTrusted().any { it.hash == hash && it.address == address }

    @Synchronized
    fun forgetTrusted() = saveTrusted(emptyList())

    override fun onFileDone(name: String) {
        progress = null
    }

    /** Kompyuterga berilayotganlar: bir nechtasi bo'lsa bitta umumiy foiz. */
    private val active = LinkedHashMap<Int, Progress>()
    private var sendStarted = 0L
    private var sentBytes = 0L
    private var sentTotal = 0L
    private var sentCount = 0

    @Synchronized
    override fun onSending(id: Int, name: String, done: Long, total: Long) {
        if (active.isEmpty()) {
            sendStarted = System.currentTimeMillis()
            sentBytes = 0; sentTotal = 0; sentCount = 0
        }
        active[id] = Progress(name, done, total, 0)
        showSending()
    }

    @Synchronized
    override fun onSent(id: Int) {
        val last = active.remove(id) ?: return
        sentBytes += last.done
        sentTotal += last.total
        sentCount++
        if (active.isEmpty()) sending = null else showSending()
    }

    private fun showSending() {
        val done = sentBytes + active.values.sumOf { it.done }
        val total = sentTotal + active.values.sumOf { it.total }
        val count = sentCount + active.size
        val name = if (count == 1) active.values.first().name.substringAfterLast('/') else tr("$count ta fayl", "$count files")
        val old = sending
        // Har bo'lakda emas, foiz o'zgarganda yangilanadi
        if (old != null && old.name == name && old.total == total && old.done * 100 / total.coerceAtLeast(1) == done * 100 / total.coerceAtLeast(1)) return
        val elapsed = System.currentTimeMillis() - sendStarted
        sending = Progress(name, done, total, if (elapsed > 500) done * 1000 / elapsed else 0)
    }

    override fun onPaused(name: String) {
        progress = null
        lastPercent = -1
        status = tr("Aloqa uzildi, davomi kutilmoqda", "Connection lost, waiting to resume")
    }

    override fun onText(from: String, text: String) = received(Entry(text.take(60), "Qabul qilindi", text, isText = true))

    override fun onError(message: String) {
        progress = null
        status = message
    }
}

fun timeLeft(seconds: Long): String =
    if (seconds >= 60) tr("${seconds / 60} daqiqa ${seconds % 60} soniya", "${seconds / 60} min ${seconds % 60} s")
    else tr("$seconds soniya", "$seconds s")

fun size(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1L shl 20).toDouble())
    else -> "${(bytes + 1023) / 1024} KB"
}
