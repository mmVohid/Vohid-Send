import uz.vohid.send.*
import java.io.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.random.Random

fun main() {
    val key = newKey()
    val got = mutableMapOf<String, ByteArray>()
    var text = ""; var hello = ""; var errors = 0; var aborted = 0
    var errorLatch = CountDownLatch(1)
    val inbox = object : Inbox {
        override fun openFile(relativePath: String, size: Long) = object : IncomingFile {
            override val stream = ByteArrayOutputStream()
            override fun commit() { got[relativePath] = stream.toByteArray() }
            override fun abort() { aborted++ }
        }
        override fun onText(from: String, t: String) { text = "$from:$t" }
        override fun onHello(from: String, host: String, port: Int) { hello = "$from@$host:$port" }
        override fun onError(message: String) { errors++; errorLatch.countDown() }
    }
    val r = Receiver({ key }, inbox)
    val port = r.start(0)
    val s = Sender("127.0.0.1", port, key, "Telefon")

    s.hello(1234); check(hello == "Telefon@127.0.0.1:1234")
    s.text("Salom, dunyo! O‘zbekcha ✓"); check(text == "Telefon:Salom, dunyo! O‘zbekcha ✓")
    for (size in listOf(0, 1, 65536, 65537, 5_000_000)) {
        val data = Random.nextBytes(size)
        s.file("papka/f$size.bin", size.toLong(), ByteArrayInputStream(data))
        check(got["papka/f$size.bin"].contentEquals(data)) { "size $size" }
    }
    val big = 300L * 1024 * 1024
    var left = big
    val zeros = object : InputStream() {
        override fun read() = error("unused")
        override fun read(b: ByteArray): Int { if (left == 0L) return -1; val n = minOf(left, b.size.toLong()).toInt(); left -= n; return n }
    }
    val sink = Receiver({ key }, object : Inbox by inbox {
        override fun openFile(relativePath: String, size: Long) = object : IncomingFile {
            override val stream = OutputStream.nullOutputStream(); override fun commit() {}; override fun abort() {}
        }
    })
    val p2 = sink.start(0)
    val t0 = System.nanoTime()
    Sender("127.0.0.1", p2, key, "PC").file("big", big, zeros)
    println("Loopback: %.0f MB/s".format(300 / ((System.nanoTime() - t0) / 1e9)))

    errorLatch = CountDownLatch(1)
    check(runCatching { Sender("127.0.0.1", port, newKey(), "Begona").text("x") }.isFailure)
    errorLatch.await(2, TimeUnit.SECONDS); check(errors == 1 && text.startsWith("Telefon"))
    errorLatch = CountDownLatch(1)
    check(runCatching { s.file("qisqa", 100, ByteArrayInputStream(ByteArray(10))) }.isFailure)
    errorLatch.await(2, TimeUnit.SECONDS); check(aborted == 1 && "qisqa" !in got)

    check(safeRelativePath("../../etc/passwd") == "etc/passwd")
    check(safeRelativePath("C:\\Windows\\..\\a.txt") == "C_/Windows/a.txt")
    val p = Pairing(listOf("192.168.1.5"), port, key, "Ish kompyuteri")
    val q = Pairing.parse(p.toUri())!!
    check(q.hosts == p.hosts && q.port == port && q.name == p.name && q.key.contentEquals(key))
    check(Pairing.parse("https://example.com") == null)
    r.stop(); sink.stop()
    println("BARCHA SINOVLAR O'TDI")
}
