package uz.vohid.send

import java.io.*
import java.net.*
import java.security.SecureRandom
import java.util.Collections
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

const val DEFAULT_PORT = 47800
private const val CHUNK = 64 * 1024
private const val MAGIC = 0x56533031 // "VS01"
private const val HELLO = 1
private const val FILE = 2
private const val TEXT = 3
const val MAX_TEXT = 60_000

/** Shifrlangan kadrlar: har ulanishga alohida kalit, har kadrga alohida nonce. */
internal class Channel(psk: ByteArray, salt: ByteArray, private val input: DataInputStream,
                       private val output: DataOutputStream, private val isClient: Boolean) {
    private val key = SecretKeySpec(Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(psk, "HmacSHA256")); doFinal(salt)
    }, "AES")
    private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    private var sent = 0L
    private var received = 0L

    private fun nonce(fromClient: Boolean, n: Long) = ByteArray(12).also {
        it[0] = if (fromClient) 1 else 2
        for (i in 0 until 8) it[11 - i] = (n ushr (8 * i)).toByte()
    }

    fun write(data: ByteArray, len: Int = data.size) {
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, nonce(isClient, sent++)))
        val out = cipher.doFinal(data, 0, len)
        output.writeInt(out.size); output.write(out)
    }

    fun read(): ByteArray {
        val size = input.readInt()
        if (size < 16 || size > 4 * CHUNK) throw IOException("Noto'g'ri kadr")
        val buf = ByteArray(size).also { input.readFully(it) }
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, nonce(!isClient, received++)))
        return cipher.doFinal(buf)
    }

    fun flush() = output.flush()
}

interface IncomingFile {
    val stream: OutputStream
    fun commit()
    fun abort()
}

interface Inbox {
    fun openFile(relativePath: String, size: Long): IncomingFile
    fun onProgress(name: String, done: Long, total: Long) {}
    fun onFileDone(name: String) {}
    fun onText(from: String, text: String)
    fun onHello(from: String, host: String, port: Int)
    fun onError(message: String) {}
}

/** Yo'ldagi "..", disk harfi va taqiqlangan belgilarni olib tashlaydi. */
fun safeRelativePath(path: String): String =
    path.split('/', '\\')
        .map { part -> part.replace(Regex("[<>:\"|?*\\x00-\\x1F]"), "_").trim().trimEnd('.') }
        .filter { it.isNotEmpty() && it != "." && it != ".." }
        .joinToString("/")
        .ifEmpty { "fayl" }

class Receiver(private val key: () -> ByteArray, private val inbox: Inbox) {
    private var server: ServerSocket? = null
    private val seenSalts = Collections.synchronizedSet(HashSet<String>())

    fun start(preferred: Int = DEFAULT_PORT): Int {
        val s = try { ServerSocket(preferred) } catch (e: IOException) { ServerSocket(0) }
        server = s
        thread(isDaemon = true) {
            while (!s.isClosed) {
                val client = try { s.accept() } catch (e: IOException) { break }
                thread(isDaemon = true) { handle(client) }
            }
        }
        return s.localPort
    }

    fun stop() { server?.close() }

    private fun handle(socket: Socket) = socket.use {
        try {
            socket.soTimeout = 30_000
            val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
            val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
            if (input.readInt() != MAGIC) return@use
            val salt = ByteArray(16).also { input.readFully(it) }
            val channel = Channel(key(), salt, input, output, isClient = false)
            val header = DataInputStream(ByteArrayInputStream(channel.read()))
            // Kalit to'g'riligi tasdiqlangach, takroriy (replay) ulanishni rad etamiz
            if (!seenSalts.add(salt.joinToString(",") { it.toString() })) return@use
            val type = header.readByte().toInt()
            val from = header.readUTF()
            when (type) {
                HELLO -> inbox.onHello(from, socket.inetAddress.hostAddress ?: return@use, header.readInt())
                TEXT -> inbox.onText(from, String(channel.read(), Charsets.UTF_8))
                FILE -> receiveFile(channel, safeRelativePath(header.readUTF()), header.readLong())
                else -> return@use
            }
            channel.write(byteArrayOf(1)); channel.flush()
        } catch (e: Exception) {
            inbox.onError("Qabul qilishda xato: ${e.message ?: "kod mos emas"}")
        }
    }

    private fun receiveFile(channel: Channel, path: String, size: Long) {
        val file = inbox.openFile(path, size)
        try {
            var done = 0L
            while (true) {
                val chunk = channel.read()
                if (chunk.isEmpty()) break
                done += chunk.size
                if (done > size) throw IOException("Fayl hajmi mos emas")
                file.stream.write(chunk)
                inbox.onProgress(path, done, size)
            }
            if (done != size) throw IOException("Fayl to'liq kelmadi")
            file.commit()
            inbox.onFileDone(path)
        } catch (e: Exception) {
            file.abort()
            throw e
        }
    }
}

class Sender(private val host: String, private val port: Int, private val key: ByteArray,
             private val myName: String) {

    private fun session(type: Int, header: DataOutputStream.() -> Unit, body: (Channel) -> Unit) {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), 4_000)
            socket.soTimeout = 30_000
            val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
            val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            output.writeInt(MAGIC); output.write(salt)
            val channel = Channel(key, salt, input, output, isClient = true)
            val bytes = ByteArrayOutputStream()
            DataOutputStream(bytes).apply { writeByte(type); writeUTF(myName); header() }
            channel.write(bytes.toByteArray())
            body(channel)
            channel.flush()
            if (channel.read().firstOrNull() != 1.toByte()) throw IOException("Qabul tasdiqlanmadi")
        }
    }

    fun hello(myPort: Int) = session(HELLO, { writeInt(myPort) }) {}

    fun text(text: String) {
        val data = text.toByteArray(Charsets.UTF_8)
        require(data.size <= MAX_TEXT) { "Matn juda uzun, uni fayl qilib yuboring" }
        session(TEXT, {}) { it.write(data) }
    }

    fun file(path: String, size: Long, source: InputStream, progress: (Long) -> Unit = {}) =
        source.use { stream ->
            session(FILE, { writeUTF(path); writeLong(size) }) { channel ->
                val buf = ByteArray(CHUNK)
                var done = 0L
                while (true) {
                    val n = stream.read(buf)
                    if (n < 0) break
                    if (n == 0) continue
                    channel.write(buf, n)
                    done += n
                    progress(done)
                }
                channel.write(ByteArray(0))
            }
        }
}
