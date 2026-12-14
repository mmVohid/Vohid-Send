package uz.vohid.send

import java.io.*
import java.net.*
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.Certificate
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.net.ssl.SSLContext
import kotlin.concurrent.thread

const val WEB_PORT = 8443
private const val MAX_TRIES = 5

interface WebHost : Inbox {
    /** Telefon egasidan so'raydi; javob berilguncha kutadi. */
    fun approve(address: String): Boolean
    fun onStopped(reason: String)
}

/** Brauzerga beriladigan narsa: fayl (open) yoki matn (text). */
class Shared(val name: String, val size: Long, val text: String? = null, val open: (() -> InputStream)? = null)

fun fingerprint(cert: Certificate): String =
    MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString(":") { "%02X".format(it) }

private class Request(val method: String, val path: String, val query: Map<String, String>,
                      val headers: Map<String, String>, val body: InputStream) {
    val length get() = headers["content-length"]?.toLongOrNull() ?: 0L
}

class WebShare(private val tls: SSLContext, private val host: WebHost,
               private val idleMillis: Long = 10 * 60_000L,
               private val deviceName: String = "Telefon") {
    val code: String = "%06d".format(SecureRandom().nextInt(1_000_000))
    private val outbox = CopyOnWriteArrayList<Shared>()
    private var server: ServerSocket? = null
    @Volatile private var token: String? = null
    @Volatile private var client: String? = null
    @Volatile private var lastActivity = System.currentTimeMillis()
    private var tries = 0
    private var asking = false
    private val busy = AtomicInteger()
    private val pool = ThreadPoolExecutor(8, 8, 30, TimeUnit.SECONDS, ArrayBlockingQueue(32))
        .apply { allowCoreThreadTimeOut(true) }

    fun start(preferred: Int = WEB_PORT): Int {
        val factory = tls.serverSocketFactory
        val s = try { factory.createServerSocket(preferred) } catch (e: IOException) { factory.createServerSocket(0) }
        server = s
        thread(isDaemon = true) {
            while (!s.isClosed) {
                val socket = try { s.accept() } catch (e: IOException) { break }
                try { pool.execute { handle(socket) } } catch (e: Exception) { socket.close() }
            }
        }
        thread(isDaemon = true) {
            while (!s.isClosed) {
                Thread.sleep(minOf(1000, idleMillis))
                if (busy.get() == 0 && System.currentTimeMillis() - lastActivity > idleMillis)
                    stop("${idleMillis / 60_000} daqiqa ishlatilmagani uchun o'chirildi")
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
        host.onStopped(reason)
    }

    fun add(item: Shared) {
        outbox.add(item)
        lastActivity = System.currentTimeMillis()
    }

    private fun handle(socket: Socket) {
        try {
            socket.use {
                it.soTimeout = 30_000
                val input = BufferedInputStream(it.getInputStream())
                val output = BufferedOutputStream(it.getOutputStream())
                val request = parse(input) ?: return
                route(request, it.inetAddress.hostAddress ?: return, output)
                output.flush()
            }
        } catch (e: Exception) {
            // Brauzer ulanishni uzishi oddiy hol (masalan, sertifikat ogohlantirishida)
        }
    }

    private fun readLine(input: InputStream): String {
        val line = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0 || b == '\n'.code) break
            if (b != '\r'.code) line.write(b)
            if (line.size() > 8192) throw IOException("Juda uzun sarlavha")
        }
        return line.toString("UTF-8")
    }

    private fun parse(input: InputStream): Request? {
        val first = readLine(input).split(' ')
        if (first.size != 3) return null
        val headers = HashMap<String, String>()
        while (true) {
            val line = readLine(input)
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
            "Connection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\n" +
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

        val cookie = r.headers["cookie"]?.split(';')?.map { it.trim() }
            ?.firstOrNull { it.startsWith("vs=") }?.removePrefix("vs=")
        val expected = token
        if (expected == null || cookie == null || address != client ||
            !MessageDigest.isEqual(cookie.toByteArray(), expected.toByteArray())
        ) return reply(out, "401 Unauthorized")

        if (r.method == "GET" && r.path == "/api/list") return reply(out, "200 OK", listJson(), "application/json")
        if (r.method == "POST" && r.path == "/api/logout") {
            reply(out, "200 OK")
            out.flush()
            return stop("Kompyuter ulanishni uzdi")
        }
        lastActivity = System.currentTimeMillis()
        busy.incrementAndGet()
        try {
            when {
                r.method == "GET" && r.path == "/api/file" -> download(r, out)
                r.method == "GET" && r.path == "/api/zip" -> zip(out)
                r.method == "POST" && r.path == "/api/upload" -> upload(r, out)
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

    private fun login(r: Request, address: String, out: OutputStream) {
        if (r.length !in 1..32) return reply(out, "400 Bad Request")
        val given = ByteArray(r.length.toInt()).also { DataInputStream(r.body).readFully(it) }
        synchronized(this) {
            if (token != null || asking) return reply(out, "409 Conflict")
            if (tries >= MAX_TRIES) return reply(out, "429 Too Many Requests")
            if (!MessageDigest.isEqual(given, code.toByteArray())) {
                tries++
                if (tries < MAX_TRIES) return reply(out, "401 Unauthorized", "${MAX_TRIES - tries}")
            } else asking = true
        }
        if (!asking) {
            reply(out, "429 Too Many Requests")
            out.flush()
            return stop("Kod 5 marta xato kiritildi, server o'chirildi")
        }
        val allowed = try { host.approve(address) } finally { asking = false }
        if (!allowed || server == null) return reply(out, "403 Forbidden")
        val fresh = newToken()
        client = address
        token = fresh
        lastActivity = System.currentTimeMillis()
        reply(out, "200 OK", extra = "Set-Cookie: vs=$fresh; Path=/; HttpOnly; Secure; SameSite=Strict\r\n")
    }

    private fun page() = WEB_PAGE.replace("__DEVICE__",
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

    private fun listJson() = outbox.mapIndexed { id, it ->
        "{\"id\":$id,\"name\":${json(it.name)},\"size\":${it.size}" +
            (it.text?.let { t -> ",\"text\":${json(t)}" } ?: "") + "}"
    }.joinToString(",", "[", "]")

    private fun download(r: Request, out: OutputStream) {
        val item = r.query["id"]?.toIntOrNull()?.let { outbox.getOrNull(it) }
        val open = item?.open ?: return reply(out, "404 Not Found")
        val name = URLEncoder.encode(item.name.substringAfterLast('/'), "UTF-8").replace("+", "%20")
        open().use { source ->
            head(out, "200 OK", "application/octet-stream", item.size,
                "Content-Disposition: attachment; filename*=UTF-8''$name\r\n")
            source.copyTo(out, 64 * 1024)
        }
    }

    private fun zip(out: OutputStream) {
        head(out, "200 OK", "application/zip", null, "Content-Disposition: attachment; filename=VohidSend.zip\r\n")
        val zip = ZipOutputStream(out)
        val used = HashSet<String>()
        for (item in outbox) {
            val open = item.open ?: continue
            var name = safeRelativePath(item.name)
            var n = 1
            while (!used.add(name)) name = "${n++}_${safeRelativePath(item.name)}"
            zip.putNextEntry(ZipEntry(name))
            open().use { it.copyTo(zip, 64 * 1024) }
            zip.closeEntry()
        }
        zip.finish()
    }

    private fun upload(r: Request, out: OutputStream) {
        val name = safeRelativePath(r.query["name"] ?: "fayl")
        val size = r.headers["content-length"]?.toLongOrNull() ?: return reply(out, "411 Length Required")
        val file = host.openFile(name, size)
        try {
            val buf = ByteArray(64 * 1024)
            var done = 0L
            while (done < size) {
                val n = r.body.read(buf, 0, minOf(buf.size.toLong(), size - done).toInt())
                if (n < 0) throw IOException("Fayl to'liq kelmadi")
                file.stream.write(buf, 0, n)
                done += n
                lastActivity = System.currentTimeMillis()
                host.onProgress(name, done, size)
            }
            file.commit()
        } catch (e: Exception) {
            file.abort()
            host.onError("Qabul qilinmadi: ${e.message}")
            throw e
        }
        host.onFileDone(name)
        reply(out, "200 OK")
    }
}
