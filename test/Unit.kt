import uz.vohid.send.*
import java.net.InetAddress.getByName as ip
fun main() {
    val lo = ip("127.0.0.1")
    check(isLocalPeer(ip("192.168.137.5"), lo) && isLocalPeer(ip("10.0.0.2"), lo))
    check(!isLocalPeer(ip("8.8.8.8"), lo) && !isLocalPeer(ip("100.64.1.1"), lo))
    check(isOutside("rmnet_data0") && isOutside("tun0") && !isOutside("wlan0") && !isOutside("swlan0") && !isOutside("ap0"))
    check(isUsablePort(1428) && isUsablePort(8443) && !isUsablePort(80) && !isUsablePort(6000) && !isUsablePort(70000))
    println("MANZIL VA PORT SINOVLARI O'TDI")
}
