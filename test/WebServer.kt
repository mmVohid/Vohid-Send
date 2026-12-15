// Sinov serveri: keytool bilan yaratilgan sertifikat orqali WebShare'ni ishga tushiradi
import uz.vohid.send.*
import java.io.*
import java.security.KeyStore
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

fun main(args: Array<String>) {
    val pass = "sinov123".toCharArray()
    val ks = KeyStore.getInstance("PKCS12").apply { File(args[0]).inputStream().use { load(it, pass) } }
    val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(ks, pass) }
    val tls = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
    val out = File(args[1])
    val web = WebShare(tls, object : WebHost {
        override fun approve(address: String, number: String): Boolean? {
            println("ASK $number")
            // APPROVE=timeout: egasi javob bermadi; APPROVE=deny: rad etdi
            return when (System.getenv("APPROVE")) { "timeout" -> null; "deny" -> false; else -> true }
        }
        override fun freeSpace() = 200L * 1024 * 1024
        override fun onStopped(reason: String) { println("STOP $reason") }
        override fun openFile(relativePath: String, size: Long) = object : IncomingFile {
            val file = File(out, relativePath).apply { parentFile.mkdirs() }
            // SLOW: sekin yozish, yuklash o'rtasida bekor qilishni sinash uchun
            override val stream: OutputStream = object : FilterOutputStream(file.outputStream()) {
                override fun write(b: ByteArray, off: Int, len: Int) {
                    if (System.getenv("SLOW") != null) Thread.sleep(20)
                    this.out.write(b, off, len)
                }
            }
            override fun commit() = stream.close()
            override fun abort() { stream.close(); file.delete() }
        }
        override fun onSending(id: Int, name: String, done: Long, total: Long) { if (done == total && System.getenv("SENDLOG") != null) println("SEND $id $done/$total") }
        override fun onError(message: String) { if (System.getenv("SLOW") != null) println("ERR $message") }
        override fun onPaused(name: String) { if (System.getenv("SLOW") != null) println("PAUSED $name") }
        override fun onSent(id: Int) { if (System.getenv("SENDLOG") != null) println("SENT $id") }
        private var saved = ""
        // TRUSTED_AT: qurilma belgisi shu manzil uchun eslab qolingan
        override fun trusted(hash: String, address: String) = hash == saved || address == System.getenv("TRUSTED_AT")
        override fun trust(hash: String, address: String): Boolean { saved = hash; return System.getenv("TRUST") != null }
        override fun onText(from: String, text: String) { File(out, "matn.txt").writeText(text) }
    }, english = args.getOrNull(2) == "en",
        codeMillis = System.getenv("CODE_MS")?.toLong() ?: 3_600_000L)
    val data = "Salom telefondan".toByteArray()
    web.add(Shared("salom.txt", data.size.toLong()) { ByteArrayInputStream(data) })
    web.add(Shared("papka/ikkinchi o‘zbek.txt", data.size.toLong()) { ByteArrayInputStream(data) })
    web.add(Shared("Matn", 0, "https://example.com <b>qalin</b>"))
    println("PORT ${web.start(0)} CODE ${web.code}")
    kotlin.concurrent.thread(isDaemon = true) {
        while (true) when (readLine() ?: break) { "ci" -> web.cancelIncoming(); "co" -> web.cancelSending(); "rm 0" -> web.remove(0); "rmall" -> web.clear() }
    }
    Thread.sleep(600_000)
}
