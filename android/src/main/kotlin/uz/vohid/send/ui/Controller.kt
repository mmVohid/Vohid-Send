package uz.vohid.send.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import uz.vohid.send.*
import java.io.InputStream

class SendItem(val path: String, val size: Long, val open: () -> InputStream)
data class Progress(val name: String, val done: Long, val total: Long, val speed: Long)
data class Entry(val title: String, val subtitle: String, val text: String? = null)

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
    var theme by mutableStateOf(store.get("theme")?.ifEmpty { null }); private set
    var progress by mutableStateOf<Progress?>(null); private set
    var status by mutableStateOf("")
    val history = mutableStateListOf<Entry>().apply { addAll(load()) }

    fun rename(name: String) {
        myName = name.trim().ifEmpty { return }
        store.put("name", myName)
    }

    fun chooseWebMinutes(minutes: Int) {
        webMinutes = minutes
        store.put("webMinutes", minutes.toString())
    }

    /** "dark", "light" yoki null (avtomatik). */
    fun chooseTheme(value: String?) {
        theme = value
        store.put("theme", value ?: "")
    }

    @Synchronized
    fun record(entry: Entry) {
        history.add(0, entry)
        while (history.size > 20) history.removeAt(history.lastIndex)
        save()
    }

    @Synchronized
    fun clearHistory() {
        history.clear()
        save()
    }

    // Matnning to'liq nusxasi diskka yozilmaydi (parol yoki shaxsiy ma'lumot bo'lishi mumkin)
    private fun save() = store.put("history", history.joinToString("\n") {
        "${it.title.clean()}\t${it.subtitle.clean()}"
    })

    private fun String.clean() = replace('\t', ' ').replace('\n', ' ')

    private fun load(): List<Entry> = store.get("history").orEmpty().split('\n').mapNotNull {
        val parts = it.split('\t')
        if (parts.size == 2) Entry(parts[0], parts[1]) else null
    }

    private var startedAt = 0L
    private var lastName = ""
    private var lastDone = 0L
    private var lastPercent = -1L

    override fun openFile(relativePath: String, size: Long) = openIncoming(relativePath, size)

    override fun onProgress(name: String, done: Long, total: Long) {
        val now = System.currentTimeMillis()
        val fresh = name != lastName || done < lastDone
        if (fresh) { lastName = name; startedAt = now }
        lastDone = done
        val percent = done * 100 / total.coerceAtLeast(1)
        if (!fresh && percent == lastPercent) return
        lastPercent = percent
        val elapsed = now - startedAt
        progress = Progress(name, done, total, if (elapsed > 500) done * 1000 / elapsed else 0)
    }

    override fun onFileDone(name: String) {
        progress = null
        record(Entry(name, "Qabul qilindi"))
    }

    override fun onText(from: String, text: String) = record(Entry(text.take(60), "$from · matn", text))

    override fun onError(message: String) {
        progress = null
        status = message
    }
}

fun timeLeft(seconds: Long): String =
    if (seconds >= 60) "${seconds / 60} daqiqa ${seconds % 60} soniya" else "$seconds soniya"

fun size(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1L shl 20).toDouble())
    else -> "${(bytes + 1023) / 1024} KB"
}
