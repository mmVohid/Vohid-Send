package uz.vohid.send

import java.io.*
import java.net.*
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentSkipListMap
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.net.ssl.SSLContext
import kotlin.concurrent.thread

const val WEB_PORT = 1428
private const val MAX_TRIES = 10          // jami xato urinish: server o'chadi
private const val MAX_TRIES_PER_IP = 3    // bitta manzildan: faqat o'sha manzil bloklanadi
private const val MAX_PER_IP = 8          // brauzer bitta saytga 6 tagacha ulanish ochadi
private const val MAX_CONNECTIONS = 48
private const val IDLE_TIMEOUT = 15_000   // so'rovlar orasida ulanish ochiq turadigan vaqt
private const val HEADER_TIMEOUT = 10_000L
private const val SPARE_SPACE = 50L * 1024 * 1024
private const val MAX_PARTIALS = 4

interface WebHost : Inbox {
    /** Telefon egasidan so'raydi; [number] kompyuter ekranidagi son. Javob bo'lmasa null. */
    fun approve(address: String, number: String): Boolean?
    fun onStopped(reason: String)
    /** Kompyuter muvaffaqiyatli ulandi; [known] bo'lsa telefondan so'ralmadi. */
    fun onConnected(address: String, known: Boolean) {}
    /** Shu belgili kompyuter shu manzilda eslab qolinganmi (kod baribir so'raladi). */
    fun trusted(hash: String, address: String): Boolean = false
    /** Ruxsat berilgach: egasi eslab qolishni tanlagan bo'lsa saqlaydi va true qaytaradi. */
    fun trust(hash: String, address: String): Boolean = false
}

const val TRUST_DAYS = 7
const val CODE_MILLIS = 45_000L

/** Brauzerga beriladigan narsa: fayl (open) yoki matn (text). */
class Shared(val name: String, val size: Long, val text: String? = null, val open: (() -> InputStream)? = null)

fun fingerprint(cert: Certificate): String =
    MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString(":") { "%02X".format(it) }

private class Request(val method: String, val path: String, val query: Map<String, String>,
                      val headers: Map<String, String>, val body: InputStream) {
    val length get() = headers["content-length"]?.toLongOrNull() ?: 0L
}

/** Chala kelgan fayl: aloqa uzilsa, kompyuter shu joydan davom ettiradi. */
private class Partial(val name: String, val total: Long, val file: IncomingFile) {
    var done = 0L
    var busy = false
    var cancelled = false
}

/** So'rov tanasini Content-Length bilan cheklaydi: ulanish qayta ishlatilishi uchun. */
private class Body(private val source: InputStream, var left: Long) : InputStream() {
    override fun read(): Int = if (left <= 0) -1 else source.read().also { if (it >= 0) left-- }
    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (left <= 0) return -1
        return source.read(b, off, minOf(len.toLong(), left).toInt()).also { if (it > 0) left -= it }
    }
}

private class Chunked(private val out: OutputStream) : OutputStream() {
    override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
    override fun write(b: ByteArray, off: Int, len: Int) {
        if (len == 0) return
        out.write("${Integer.toHexString(len)}\r\n".toByteArray())
        out.write(b, off, len)
        out.write("\r\n".toByteArray())
    }
}

/** Javob yozuvchi: [keep] rost bo'lsa ulanish keyingi so'rov uchun ochiq qoladi. */
private class Reply(out: OutputStream, var keep: Boolean) : FilterOutputStream(out) {
    override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
}

class WebShare(private val tls: SSLContext, private val host: WebHost,
               private val idleMillis: Long = 10 * 60_000L,
               private val deviceName: String = "Telefon",
               private val english: Boolean = false,
               private val codeMillis: Long = CODE_MILLIS) {
    private fun t(uz: String, en: String) = if (english) en else uz

    private val random = SecureRandom()
    private var current = newCode()
    private var previous = ""
    private var expires = System.currentTimeMillis() + codeMillis

    private fun newCode(): String = "%06d".format(random.nextInt(1_000_000))

    /** Muddati o'tgan bo'lsa yangisiga almashtiradi: eski kod darhol ishlamay qoladi. */
    @Synchronized
    private fun rotate(now: Long = System.currentTimeMillis()) {
        if (now < expires) return
        previous = current
        do { current = newCode() } while (current == previous)
        expires += ((now - expires) / codeMillis + 1) * codeMillis
    }

    val code: String @Synchronized get() { rotate(); return current }

    /** Ekranda ko'rsatish uchun: kod va qolgan soniya; kompyuter ulangach null. */
    @Synchronized
    fun codeLeft(): Pair<String, Int>? {
        if (token != null) return null
        rotate()
        return current to ((expires - System.currentTimeMillis() + 999) / 1000).toInt().coerceAtLeast(0)
    }
    // Id o'zgarmaydi: element olib tashlansa ham qolganlarining havolasi buzilmaydi
    private val outbox = ConcurrentSkipListMap<Int, Shared>()
    private val ids = AtomicInteger()
    private val partials = LinkedHashMap<String, Partial>()
    private val finished = HashSet<String>()
    private val rejected = HashSet<String>()     // telefonda bekor qilingan yuklashlar
    @Volatile private var cancelledSends = 0
    private var server: ServerSocket? = null
    @Volatile private var token: String? = null
    @Volatile private var client: String? = null
    @Volatile private var lastActivity = System.currentTimeMillis()
    private var tries = 0
    private val failed = HashMap<String, Int>()
    private var asking = false
    private val open = ConcurrentHashMap<Socket, String>()
    private val busy = AtomicInteger()
    private val pool = ThreadPoolExecutor(0, MAX_CONNECTIONS, 30, TimeUnit.SECONDS, SynchronousQueue())

    fun start(preferred: Int = WEB_PORT): Int {
        val factory = tls.serverSocketFactory
        val s = try { factory.createServerSocket(preferred) } catch (e: IOException) { factory.createServerSocket(0) }
        server = s
        thread(isDaemon = true) {
            while (!s.isClosed) {
                val socket = try { s.accept() } catch (e: IOException) { break }
                if (!admit(socket)) { socket.close(); continue }
                try { pool.execute { handle(socket) } } catch (e: Exception) { open.remove(socket); socket.close() }
            }
        }
        thread(isDaemon = true) {
            while (!s.isClosed) {
                Thread.sleep(minOf(1000, idleMillis))
                if (busy.get() == 0 && System.currentTimeMillis() - lastActivity > idleMillis)
                    stop(t("${idleMillis / 60_000} daqiqa ishlatilmagani uchun o'chirildi",
                    "Turned off after ${idleMillis / 60_000} min of inactivity"))
            }
        }
        return s.localPort
    }

    @Synchronized
    fun stop(reason: String = "") {
        val s = server ?: return
        server = null
        token = null
        s.close()
        pool.shutdown()
        // Ochiq turgan ulanishlar ham darhol yopiladi
        open.keys.forEach { runCatching { it.close() } }
        synchronized(partials) {
            // Band bo'lganlarini o'z oqimi o'chiradi
            partials.values.filter { !it.busy }.forEach { runCatching { it.file.abort() } }
            partials.values.removeAll { !it.busy }
        }
        host.onStopped(reason)
    }

    private val sends = AtomicInteger()

    /** Telefonda "Bekor qilish": kompyuterdan kelayotgan fayl tashlanadi. */
    fun cancelIncoming() = synchronized(partials) {
        partials.entries.toList().forEach { (id, part) ->
            rejected.add(id)
            if (part.busy) part.cancelled = true
            else {
                partials.remove(id)
                runCatching { part.file.abort() }
            }
        }
    }

    /** Hozir kompyuterga berilayotganlar to'xtatiladi. */
    fun cancelSending() { cancelledSends = sends.get() }

    fun add(item: Shared): Int {
        val id = ids.getAndIncrement()
        outbox[id] = item
        lastActivity = System.currentTimeMillis()
        return id
    }

    /** Ulashishdan olib tashlaydi: sahifadan yo'qoladi, boshlangan yuklab olish to'xtaydi. */
    fun remove(id: Int) { outbox.remove(id) }

    fun clear() = outbox.clear()

    private fun admit(socket: Socket): Boolean {
        val address = socket.inetAddress.hostAddress ?: return false
        if (!isLocalPeer(socket.inetAddress, socket.localAddress)) return false
        // Kompyuter ulangandan keyin boshqa manzillar umuman qabul qilinmaydi
        if (client != null && address != client) return false
        if (open.values.count { it == address } >= MAX_PER_IP) return false
        open[socket] = address
        return true
    }

    private fun handle(socket: Socket) {
        try {
            socket.use {
                val address = it.inetAddress.hostAddress ?: return
                val input = BufferedInputStream(it.getInputStream())
                val output = BufferedOutputStream(it.getOutputStream())
                it.soTimeout = HEADER_TIMEOUT.toInt()
                while (true) {
                    val request = parse(input) ?: break
                    it.soTimeout = 30_000
                    val body = Body(input, request.length.coerceAtLeast(0))
                    val reply = Reply(output, !request.headers["connection"].equals("close", ignoreCase = true))
                    route(Request(request.method, request.path, request.query, request.headers, body), address, reply)
                    reply.flush()
                    // Tanasi o'qilmay qolgan bo'lsa, ulanishni qayta ishlatib bo'lmaydi
                    if (!reply.keep || body.left > 0 || server == null) break
                    it.soTimeout = IDLE_TIMEOUT
                }
            }
        } catch (e: Exception) {
            // Brauzer ulanishni uzishi yoki kutish vaqti tugashi oddiy hol
        } finally {
            open.remove(socket)
        }
    }

    private fun readLine(input: InputStream, deadline: () -> Long): String {
        val line = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0 || b == '\n'.code) break
            if (b != '\r'.code) line.write(b)
            if (line.size() > 8192) throw IOException("Juda uzun sarlavha")
            // Sarlavhani bittalab yuborib ulanishni band qilishga qarshi
            if (System.currentTimeMillis() > deadline()) throw IOException("Sarlavha juda sekin")
        }
        return line.toString("UTF-8")
    }

    private fun parse(input: InputStream): Request? {
        var limit = Long.MAX_VALUE
        // Muddat birinchi bayt kelgandan boshlab hisoblanadi
        input.mark(1)
        if (input.read() < 0) return null
        input.reset()
        limit = System.currentTimeMillis() + HEADER_TIMEOUT
        val first = readLine(input) { limit }.split(' ')
        if (first.size != 3) return null
        val headers = HashMap<String, String>()
        while (true) {
            val line = readLine(input) { limit }
            if (line.isEmpty()) break
            if (headers.size > 60) throw IOException("Juda ko'p sarlavha")
            headers[line.substringBefore(':').trim().lowercase()] = line.substringAfter(':').trim()
        }
        val query = first[1].substringAfter('?', "").split('&').filter { '=' in it }
            .associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        return Request(first[0], first[1].substringBefore('?'), query, headers, input)
    }

    private fun head(out: OutputStream, status: String, type: String, length: Long?, extra: String = "") {
        out.write(("HTTP/1.1 $status\r\nContent-Type: $type\r\n" +
            (length?.let { "Content-Length: $it\r\n" } ?: "") +
            "Connection: ${if ((out as Reply).keep && length != null) "keep-alive" else "close"}\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\n" +
            "X-Frame-Options: DENY\r\nReferrer-Policy: no-referrer\r\n" +
            "Content-Security-Policy: default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'\r\n" +
            "$extra\r\n").toByteArray())
    }

    private fun reply(out: OutputStream, status: String, body: String = "",
                      type: String = "text/plain; charset=utf-8", extra: String = "") {
        val bytes = body.toByteArray()
        head(out, status, type, bytes.size.toLong(), extra)
        out.write(bytes)
    }

    private fun route(r: Request, address: String, out: OutputStream) {
        // Faqat IP manzil orqali murojaat (DNS rebinding'ga qarshi)
        val hostName = r.headers["host"]?.substringBeforeLast(':') ?: ""
        if (!hostName.matches(Regex("[0-9.]+"))) return reply(out, "403 Forbidden")
        if (r.method == "GET" && r.path == "/") return reply(out, "200 OK", page(), "text/html; charset=utf-8")
        // Boshqa saytlar so'rov yubora olmasligi uchun maxsus sarlavha talab qilinadi
        if (r.method == "POST" && r.headers["x-vohid"] != "1") return reply(out, "403 Forbidden")
        if (r.method == "POST" && r.path == "/api/login") return login(r, address, out)

        val cookie = cookie(r, "vs")
        val expected = token
        if (expected == null || cookie == null || address != client ||
            !MessageDigest.isEqual(cookie.toByteArray(), expected.toByteArray())
        ) return reply(out, "401 Unauthorized")

        if (r.method == "GET" && r.path == "/api/list") return reply(out, "200 OK", listJson(), "application/json",
            host.freeSpace()?.let { "X-Free: ${(it - SPARE_SPACE).coerceAtLeast(0)}\r\n" } ?: "")
        if (r.method == "POST" && r.path == "/api/logout") {
            reply(out, "200 OK")
            out.flush()
            return stop(t("Kompyuter ulanishni uzdi", "The computer disconnected"))
        }
        lastActivity = System.currentTimeMillis()
        busy.incrementAndGet()
        try {
            when {
                r.method == "GET" && r.path == "/api/file" -> download(r, out)
                r.method == "GET" && r.path == "/api/zip" -> zip(out)
                r.method == "POST" && r.path == "/api/upload" -> upload(r, out)
                r.method == "GET" && r.path == "/api/offset" -> offset(r, out)
                r.method == "POST" && r.path == "/api/cancel" -> cancel(r, out)
                r.method == "POST" && r.path == "/api/text" -> {
                    if (r.length !in 1..MAX_TEXT.toLong()) return reply(out, "413 Payload Too Large")
                    val bytes = ByteArray(r.length.toInt())
                    DataInputStream(r.body).readFully(bytes)
                    host.onText("Kompyuter", String(bytes, Charsets.UTF_8))
                    reply(out, "200 OK")
                }
                else -> reply(out, "404 Not Found")
            }
        } finally {
            busy.decrementAndGet()
            lastActivity = System.currentTimeMillis()
        }
    }

    private fun cookie(r: Request, name: String) = r.headers["cookie"]?.split(';')?.map { it.trim() }
        ?.firstOrNull { it.startsWith("$name=") }?.removePrefix("$name=")

    private fun hash(value: String) =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun login(r: Request, address: String, out: OutputStream) {
        if (r.length !in 1..32) return reply(out, "400 Bad Request")
        val body = ByteArray(r.length.toInt()).also { DataInputStream(r.body).readFully(it) }
        val parts = String(body, Charsets.US_ASCII).split(' ')
        val given = parts[0].toByteArray()
        val number = parts.getOrNull(1)?.takeIf { it.matches(Regex("[0-9]{2}")) }
            ?: return reply(out, "400 Bad Request")
        var shutDown = false
        synchronized(this) {
            if (token != null || asking) return reply(out, "409 Conflict")
            if ((failed[address] ?: 0) >= MAX_TRIES_PER_IP) return reply(out, "429 Too Many Requests")
            rotate()
            if (!MessageDigest.isEqual(given, current.toByteArray())) {
                // Hozirgina eskirgan kod: ulanmaydi, lekin xato urinish hisoblanmaydi (hujumchiga foydasi yo'q)
                if (MessageDigest.isEqual(given, previous.toByteArray())) return reply(out, "410 Gone")
                tries++
                val mine = (failed[address] ?: 0) + 1
                failed[address] = mine
                shutDown = tries >= MAX_TRIES
                if (!shutDown) {
                    return if (mine >= MAX_TRIES_PER_IP) reply(out, "429 Too Many Requests")
                    else reply(out, "401 Unauthorized", "${MAX_TRIES_PER_IP - mine}")
                }
            } else asking = true
        }
        if (shutDown) {
            reply(out, "429 Too Many Requests")
            out.flush()
            return stop(t("Kod ko'p marta xato kiritildi, server o'chirildi", "Too many wrong codes, server turned off"))
        }
        val device = cookie(r, "vd")
        val known = device != null && host.trusted(hash(device), address)
        val allowed = try { if (known) true else host.approve(address, number) } finally { asking = false }
        // Egasi ulgurmadi: bu rad etish emas, qayta urinish mumkin (3 martagacha)
        if (allowed == null && server != null) {
            synchronized(this) { failed[address] = (failed[address] ?: 0) + 1 }
            return reply(out, "504 Gateway Timeout")
        }
        if (allowed != true || server == null) {
            // Rad etilgan manzil qayta-qayta so'rov chiqara olmaydi
            synchronized(this) { failed[address] = MAX_TRIES_PER_IP }
            return reply(out, "403 Forbidden")
        }
        val fresh = newToken()
        client = address
        token = fresh
        lastActivity = System.currentTimeMillis()
        // Boshqa manzillardan ochilgan ulanishlar yopiladi
        open.filterValues { it != address }.keys.forEach { runCatching { it.close() } }
        var cookies = "Set-Cookie: vs=$fresh; Path=/; HttpOnly; Secure; SameSite=Strict\r\n"
        if (!known) {
            val remember = newToken()
            if (host.trust(hash(remember), address)) cookies +=
                "Set-Cookie: vd=$remember; Path=/; Max-Age=${TRUST_DAYS * 86_400}; HttpOnly; Secure; SameSite=Strict\r\n"
        }
        reply(out, "200 OK", extra = cookies)
        host.onConnected(address, known)
    }

    private fun page() = WEB_PAGE.replace("__LANG__", if (english) "en" else "uz").replace("__DEVICE__",
        deviceName.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"))

    private fun json(text: String) = buildString {
        append('"')
        for (c in text) when {
            c == '"' || c == '\\' -> append('\\').append(c)
            c < ' ' -> append("\\u%04x".format(c.code))
            else -> append(c)
        }
        append('"')
    }

    private fun listJson() = outbox.entries.map { (id, it) ->
        "{\"id\":$id,\"name\":${json(it.name)},\"size\":${it.size}" +
            (it.text?.let { t -> ",\"text\":${json(t)}" } ?: "") + "}"
    }.joinToString(",", "[", "]")

    private fun download(r: Request, out: OutputStream) {
        val id = r.query["id"]?.toIntOrNull()
        val item = id?.let { outbox[it] }
        // 204: eskirgan havola bosilsa, brauzer sahifadan chiqib ketmaydi
        val opener = item?.open ?: return reply(out, "204 No Content")
        val name = URLEncoder.encode(item.name.substringAfterLast('/'), "UTF-8").replace("+", "%20")
        val key = sends.incrementAndGet()
        try {
            opener().use { source ->
                head(out, "200 OK", "application/octet-stream", item.size,
                    "Content-Disposition: attachment; filename*=UTF-8''$name\r\n")
                val sent = send(key, source, out) {
                    if (!outbox.containsKey(id)) throw IOException("Ulashishdan olib tashlandi")
                    host.onSending(key, item.name, it, item.size)
                }
                // Fayl o'lchami o'zgargan bo'lsa, ulanish qayta ishlatilmaydi
                if (sent != item.size) (out as Reply).keep = false
            }
        } finally {
            host.onSent(key)
        }
    }

    private fun send(key: Int, source: InputStream, out: OutputStream, report: (Long) -> Unit): Long {
        val buf = ByteArray(256 * 1024)
        var sent = 0L
        while (true) {
            if (key <= cancelledSends) throw IOException("Telefonda bekor qilindi")
            val n = source.read(buf)
            if (n < 0) return sent
            out.write(buf, 0, n)
            sent += n
            lastActivity = System.currentTimeMillis()
            report(sent)
        }
    }

    private fun zip(out: OutputStream) {
        (out as Reply).keep = false
        head(out, "200 OK", "application/zip", null,
            "Transfer-Encoding: chunked\r\nContent-Disposition: attachment; filename=VohidSend.zip\r\n")
        // Bo'laklab yuboriladi: uzilsa, brauzer chala arxivni tayyor deb hisoblamaydi
        val zip = ZipOutputStream(Chunked(out))
        val used = HashSet<String>()
        val key = sends.incrementAndGet()
        val items = outbox.entries.filter { it.value.open != null }.map { it.key to it.value }
        var total = items.sumOf { it.second.size }
        var done = 0L
        try {
        for ((id, item) in items) {
            val open = item.open ?: continue
            // Arxivlash davomida olib tashlangani qo'shilmaydi
            if (!outbox.containsKey(id)) { total -= item.size; continue }
            var name = safeRelativePath(item.name)
            var n = 1
            while (!used.add(name)) name = "${n++}_${safeRelativePath(item.name)}"
            zip.putNextEntry(ZipEntry(name))
            val before = done
            done += open().use { source -> send(key, source, zip) { host.onSending(key, "VohidSend.zip", before + it, total) } }
            zip.closeEntry()
        }
        zip.finish()
        out.write("0\r\n\r\n".toByteArray())
        } finally {
            host.onSent(key)
        }
    }

    private fun id(r: Request) = r.query["id"]?.takeIf { it.length in 1..64 }

    /** Qancha bayt yetib kelgani; -1 — fayl to'liq qabul qilingan. */
    private fun offset(r: Request, out: OutputStream) {
        val id = id(r) ?: return reply(out, "400 Bad Request")
        synchronized(partials) {
            val part = partials[id]
            when {
                id in rejected -> reply(out, "200 OK", "-2")
                id in finished -> reply(out, "200 OK", "-1")
                part == null -> reply(out, "200 OK", "0")
                part.busy -> reply(out, "409 Conflict")
                else -> reply(out, "200 OK", "${part.done}")
            }
        }
    }

    private fun cancel(r: Request, out: OutputStream) {
        val id = id(r) ?: return reply(out, "400 Bad Request")
        synchronized(partials) {
            val part = partials[id]
            if (part != null) {
                if (part.busy) part.cancelled = true
                else {
                    partials.remove(id)
                    runCatching { part.file.abort() }
                }
            }
        }
        reply(out, "200 OK")
    }

    private fun upload(r: Request, out: OutputStream) {
        val name = safeRelativePath(r.query["name"] ?: "fayl")
        val size = r.headers["content-length"]?.toLongOrNull()?.takeIf { it >= 0 }
            ?: return reply(out, "411 Length Required")
        val id = id(r)
        val offset = r.query["offset"]?.toLongOrNull() ?: 0L
        if (offset < 0 || (offset > 0 && id == null)) return reply(out, "400 Bad Request")
        val total = offset + size
        if (id != null && synchronized(partials) { id in rejected }) return reply(out, "410 Gone")
        if (id != null && synchronized(partials) { id in finished }) return reply(out, "200 OK")
        val free = host.freeSpace()
        if (free != null && size > free - SPARE_SPACE) {
            host.onError(t("Qabul qilinmadi: telefonda joy yetarli emas", "Not received: not enough space on the phone"))
            return reply(out, "507 Insufficient Storage")
        }
        val part = synchronized(partials) {
            var old = id?.let { partials[it] }
            if (old?.busy == true) return reply(out, "409 Conflict")
            if (old != null && (old.name != name || old.total != total || old.done != offset)) {
                if (offset != 0L) return reply(out, "409 Conflict")
                partials.remove(id)
                old.file.abort()
                old = null
            }
            if (old == null && offset != 0L) return reply(out, "409 Conflict")
            val current = old ?: Partial(name, total, host.openFile(name, total))
            current.busy = true
            current.cancelled = false
            if (id != null) {
                partials[id] = current
                // Tashlab ketilgan eskilari o'chiriladi
                val extra = partials.entries.filter { !it.value.busy }.take((partials.size - MAX_PARTIALS).coerceAtLeast(0))
                extra.map { it.key }.forEach { partials.remove(it)?.file?.abort() }
            }
            current
        }
        try {
            val buf = ByteArray(64 * 1024)
            while (part.done < total && !part.cancelled) {
                // O'qishdagi xato — aloqa uzilishi; yozishdagi xato esa davom ettirib bo'lmaydigan xato
                val n = try {
                    r.body.read(buf, 0, minOf(buf.size.toLong(), total - part.done).toInt())
                } catch (e: IOException) { -1 }
                if (n < 0) break
                part.file.stream.write(buf, 0, n)
                part.done += n
                lastActivity = System.currentTimeMillis()
                host.onProgress(name, part.done, total)
            }
            if (part.done == total) part.file.commit()
        } catch (e: Exception) {
            synchronized(partials) { if (id != null) partials.remove(id) }
            part.file.abort()
            host.onError(t("Qabul qilinmadi", "Not received") + ": ${e.message}")
            throw e
        }
        if (part.done == total) {
            synchronized(partials) {
                if (id != null) {
                    partials.remove(id)
                    finished.add(id)
                }
            }
            host.onFileDone(name)
            return reply(out, "200 OK")
        }
        val dropped = synchronized(partials) {
            val drop = id == null || part.cancelled || server == null
            if (drop) {
                if (id != null) partials.remove(id)
                part.file.abort()
            } else part.busy = false
            drop
        }
        val byPhone = synchronized(partials) { id in rejected }
        val reason = if (byPhone) t("Bekor qilindi", "Cancelled") else t("Qabul qilinmadi", "Not received")
        if (dropped) host.onError("$reason: ${name.substringAfterLast('/')}") else host.onPaused(name)
        if (byPhone) return reply(out, "410 Gone")
        throw IOException("Fayl to'liq kelmadi")
    }
}
