package uz.vohid.send

import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Base64

data class Pairing(val hosts: List<String>, val port: Int, val key: ByteArray, val name: String) {
    fun toUri(): String = "vohidsend://pair?h=${hosts.joinToString(",")}&p=$port" +
        "&k=${encodeKey(key)}&n=${URLEncoder.encode(name, "UTF-8")}"

    companion object {
        fun parse(text: String): Pairing? = runCatching {
            require(text.startsWith("vohidsend://pair?"))
            val q = text.substringAfter('?').split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
            val key = decodeKey(q.getValue("k"))
            require(key.size == 32)
            Pairing(q.getValue("h").split(',').filter { it.isNotBlank() }, q.getValue("p").toInt(),
                key, URLDecoder.decode(q.getValue("n"), "UTF-8"))
        }.getOrNull()
    }
}

fun newKey() = ByteArray(32).also { SecureRandom().nextBytes(it) }
fun encodeKey(key: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(key)
fun decodeKey(text: String): ByteArray = Base64.getUrlDecoder().decode(text)

fun localAddresses(): List<String> = NetworkInterface.getNetworkInterfaces().toList()
    .filter { it.isUp && !it.isLoopback && !it.isVirtual }
    .flatMap { it.inetAddresses.toList() }
    .filter { it is Inet4Address && it.isSiteLocalAddress }
    .mapNotNull { it.hostAddress }
