package uz.vohid.send.android

import android.content.Context
import android.content.Intent
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import uz.vohid.send.*
import uz.vohid.send.ui.*
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.security.auth.x500.X500Principal

private const val ALIAS = "vohid-send-web"

data class Request(val address: String, val number: String)
data class WebSession(val urls: List<String>, val fingerprint: String)

/** "Brauzerga ulash" rejimi: telefon HTTPS server bo'ladi. */
class WebMode(private val app: App, private val controller: Controller) {
    var session by mutableStateOf<WebSession?>(null); private set
    var pending by mutableStateOf<Request?>(null); private set
    var message by mutableStateOf(""); private set
    var starting by mutableStateOf(false); private set
    val running get() = session != null

    /** Hozir kompyuter sahifasida ko'rinib turganlar. */
    var shared by mutableStateOf(listOf<Pair<Int, Shared>>()); private set

    private var server: WebShare? = null
    private var port = 0
    private val answer = LinkedBlockingQueue<Boolean>()

    private val queued = mutableListOf<() -> Unit>()

    /** [then] rejim yoqilgach bajariladi (masalan, ulashilgan faylni qo'shish). */
    fun start(then: (() -> Unit)? = null) {
        synchronized(queued) {
            if (running) { then?.invoke(); return }
            then?.let(queued::add)
            if (starting) return
            starting = true
        }
        message = ""
        controller.status = ""
        Thread {
            try {
                val (tls, print) = tls()
                val web = WebShare(tls, host, controller.webMinutes * 60_000L, controller.myName, english)
                port = web.start(controller.webPort)
                server = web
                val urls = urls()
                session = WebSession(urls, print)
                app.startForegroundService(Intent(app, WebService::class.java))
            } catch (e: Exception) {
                message = tr("Server yoqilmadi", "Couldn't start the server") + ": ${e.message}"
            }
            val jobs = synchronized(queued) {
                starting = false
                queued.toList().also { queued.clear() }
            }
            if (running) jobs.forEach { it() }
            WebTile.refresh(app)
        }.start()
    }

    /** Rejimni yoqmasdan sertifikat izini ko'rish uchun. */
    fun certificate(): String = tls().second

    fun stop() {
        val web = server ?: return
        Thread { web.stop() }.start()
    }

    @Volatile private var keepDevice = false

    private fun urls() = localAddresses().sortedBy { !it.startsWith("192.168.") }.map { "https://$it:$port" }

    /** Yoqilgandan keyin Wi-Fi ulansa yoki almashsa, manzil o'zi yangilanadi. */
    fun refresh() {
        if (!running) return
        val urls = runCatching { urls() }.getOrNull() ?: return
        synchronized(notice) {
            val current = session ?: return
            if (current.urls != urls) session = current.copy(urls = urls)
        }
    }

    /** Hozirgi kod va qolgan soniya; kompyuter ulangan bo'lsa null. */
    fun code() = server?.codeLeft()

    fun cancelIncoming() { server?.cancelIncoming() }
    fun cancelSending() { server?.cancelSending() }

    fun answer(allow: Boolean, remember: Boolean = false) {
        keepDevice = allow && remember
        pending = null
        answer.offer(allow)
    }

    private fun share(item: Shared) = synchronized(notice) {
        val id = server?.add(item) ?: return@synchronized
        shared = shared + (id to item)
    }

    fun remove(id: Int) = synchronized(notice) {
        server?.remove(id)
        shared = shared.filter { it.first != id }
    }

    fun removeAll() = synchronized(notice) {
        server?.clear()
        shared = emptyList()
    }

    fun add(items: List<SendItem>) = items.forEach {
        share(Shared(it.path, it.size, open = it.open))
        controller.record(Entry(it.path, "Qo'shildi", size = it.size, uri = it.uri))
    }

    fun addText(text: String) {
        share(Shared(tr("Matn", "Text"), 0, text))
        controller.record(Entry(text.take(60), "Qo'shildi", isText = true))
    }

    private val notice = Any()
    private var noticedAt = 0L
    private var noticed = false

    /** Bildirishnomada uzatish foizi; tugagach odatdagi matn qaytadi. */
    private fun report() = synchronized(notice) {
        if (!running || pending != null) return@synchronized
        val incoming = controller.progress
        val p = incoming ?: controller.sending
        if (p == null) {
            if (noticed) WebService.show(app, WebService.on())
            noticed = false
            return@synchronized
        }
        val now = System.currentTimeMillis()
        // Android tez-tez yangilashni tashlab yuboradi
        if (noticed && now - noticedAt < 500) return@synchronized
        noticedAt = now
        noticed = true
        val label = if (incoming != null) tr("Qabul qilinmoqda", "Receiving") else tr("Yuborilmoqda", "Sending")
        val percent = (p.done * 100 / p.total.coerceAtLeast(1)).toInt()
        val left = if (p.speed > 0) " · ${size(p.speed)}/s · ${timeLeft((p.total - p.done) / p.speed)} " + tr("qoldi", "left") else ""
        WebService.show(app, "$label: $percent%$left", percent)
    }

    private val host = object : WebHost, Inbox by controller {
        override fun onProgress(name: String, done: Long, total: Long) { controller.onProgress(name, done, total); report() }
        override fun onFileDone(name: String) { controller.onFileDone(name); report() }
        override fun onPaused(name: String) { controller.onPaused(name); report() }
        override fun onError(message: String) { controller.onError(message); report() }
        override fun onSending(id: Int, name: String, done: Long, total: Long) { controller.onSending(id, name, done, total); report() }
        override fun onSent(id: Int) { controller.onSent(id); report() }

        override fun freeSpace(): Long? = app.freeSpace()

        override fun approve(address: String, number: String): Boolean? {
            answer.clear()
            pending = Request(address, number)
            WebService.alert(app, tr("Kompyuter ulanmoqchi. Ruxsat berish uchun bosing", "A computer wants to connect. Tap to allow"))
            val allowed = answer.poll(60, TimeUnit.SECONDS)
            pending = null
            WebService.clearAlert(app)
            if (running) WebService.show(app, WebService.on())
            return allowed
        }

        override fun trusted(hash: String, address: String) = controller.isTrusted(hash, address)

        override fun trust(hash: String, address: String): Boolean {
            if (!keepDevice) return false
            keepDevice = false
            controller.addTrusted(hash, address, TRUST_DAYS)
            return true
        }

        override fun onConnected(address: String, known: Boolean) {
            buzz(app)
            // Eslab qolingan kompyuter so'ramasdan ulanadi: egasi buni bilib tursin
            if (known) WebService.alert(app, tr("Ishonchli kompyuter ulandi: $address", "A trusted computer connected: $address"))
        }

        override fun onStopped(reason: String) {
            server = null
            synchronized(notice) { session = null; shared = emptyList() }
            WebService.clearAlert(app)
            message = reason
            app.stopService(Intent(app, WebService::class.java))
            WebTile.refresh(app)
            answer(false)
        }
    }

    /** Sertifikat bir marta yaratiladi, maxfiy kalit AndroidKeyStore'dan chiqmaydi. */
    @Synchronized
    private fun tls(): Pair<SSLContext, String> {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!store.containsAlias(ALIAS)) {
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
                initialize(
                    KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                        .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256,
                            KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512)
                        .setCertificateSubject(X500Principal("CN=Vohid Send"))
                        .build()
                )
                generateKeyPair()
            }
        }
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, null) }
        val context = SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, null) }
        return context to fingerprint(store.getCertificate(ALIAS))
    }
}
