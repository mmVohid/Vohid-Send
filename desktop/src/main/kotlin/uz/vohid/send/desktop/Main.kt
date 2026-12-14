package uz.vohid.send.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import uz.vohid.send.IncomingFile
import uz.vohid.send.ui.*
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.dnd.*
import java.awt.image.BufferedImage
import java.io.File
import java.net.InetAddress
import java.util.Properties
import javax.imageio.ImageIO
import javax.swing.JFileChooser

private val appDir = File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "VohidSend").apply { mkdirs() }
private val downloads = File(System.getProperty("user.home"), "Downloads/VohidSend")

private class FileStore : Store {
    private val file = File(appDir, "settings.properties")
    private val props = Properties().apply { if (file.exists()) file.inputStream().use { load(it) } }
    @Synchronized override fun get(name: String): String? = props.getProperty(name)
    @Synchronized override fun put(name: String, value: String) {
        props.setProperty(name, value)
        file.outputStream().use { props.store(it, null) }
    }
}

private fun incoming(path: String): IncomingFile {
    val wanted = File(downloads, path)
    wanted.parentFile.mkdirs()
    val part = File.createTempFile("qabul", ".part", wanted.parentFile)
    val out = part.outputStream()
    return object : IncomingFile {
        override val stream = out
        override fun commit() {
            out.close()
            var target = wanted
            var n = 1
            while (target.exists()) {
                val ext = if (wanted.extension.isEmpty()) "" else ".${wanted.extension}"
                target = File(wanted.parentFile, "${wanted.nameWithoutExtension} (${n++})$ext")
            }
            check(part.renameTo(target)) { "Faylni saqlab bo'lmadi" }
        }
        override fun abort() { out.close(); part.delete() }
    }
}

private fun fileItems(files: List<File>): List<SendItem> = files.flatMap { root ->
    root.walkTopDown().filter { it.isFile }.map { f ->
        SendItem(f.relativeTo(root.absoluteFile.parentFile).invariantSeparatorsPath, f.length()) { f.inputStream() }
    }.toList()
}

private fun sendFiles(c: Controller, files: List<File>) {
    // Katta papkalar oynani qotirmasligi uchun alohida oqimda o'qiladi
    Thread { c.send(fileItems(files.map { it.absoluteFile })) }.start()
}

private fun sendClipboard(c: Controller) {
    val clip = Toolkit.getDefaultToolkit().systemClipboard
    when {
        clip.isDataFlavorAvailable(DataFlavor.javaFileListFlavor) ->
            sendFiles(c, (clip.getData(DataFlavor.javaFileListFlavor) as List<*>).filterIsInstance<File>())
        clip.isDataFlavorAvailable(DataFlavor.imageFlavor) -> {
            val image = clip.getData(DataFlavor.imageFlavor) as java.awt.Image
            val copy = BufferedImage(image.getWidth(null), image.getHeight(null), BufferedImage.TYPE_INT_ARGB)
            copy.createGraphics().apply { drawImage(image, 0, 0, null); dispose() }
            val file = File.createTempFile("rasm-", ".png").apply { deleteOnExit() }
            ImageIO.write(copy, "png", file)
            sendFiles(c, listOf(file))
        }
        clip.isDataFlavorAvailable(DataFlavor.stringFlavor) -> c.sendText(clip.getData(DataFlavor.stringFlavor) as String)
    }
}

private fun chooseFiles(c: Controller) {
    val chooser = JFileChooser().apply {
        isMultiSelectionEnabled = true
        fileSelectionMode = JFileChooser.FILES_AND_DIRECTORIES
    }
    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) sendFiles(c, chooser.selectedFiles.toList())
}

@Composable
private fun QrCode(text: String, modifier: Modifier) {
    val matrix = remember(text) { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 2)) }
    Canvas(modifier.background(Color.White)) {
        val cell = size.width / matrix.width
        for (x in 0 until matrix.width) for (y in 0 until matrix.height)
            if (matrix[x, y]) drawRect(Color(0xFF14181F), Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
    }
}

fun main() = application {
    val c = remember {
        System.setProperty("apple.awt.application.name", "Vohid Send")
        Controller(runCatching { InetAddress.getLocalHost().hostName }.getOrDefault("Kompyuter"), FileStore()) { path, _ -> incoming(path) }
    }
    Window(
        onCloseRequest = ::exitApplication, title = "Vohid Send",
        state = rememberWindowState(size = DpSize(900.dp, 640.dp)),
        onKeyEvent = {
            if (it.type == KeyEventType.KeyDown && it.isCtrlPressed && it.key == Key.V) { sendClipboard(c); true } else false
        },
    ) {
        LaunchedEffect(Unit) {
            window.contentPane.dropTarget = object : DropTarget() {
                override fun drop(event: DropTargetDropEvent) {
                    event.acceptDrop(DnDConstants.ACTION_COPY)
                    val list = event.transferable.getTransferData(DataFlavor.javaFileListFlavor) as List<*>
                    sendFiles(c, list.filterIsInstance<File>())
                    event.dropComplete(true)
                }
            }
        }
        var tab by remember { mutableStateOf(0) }
        GlassTheme(c.theme) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(180.dp).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("Yuborish", "Tarix", "Sozlamalar").forEachIndexed { i, name ->
                        NavigationDrawerItem({ Text(name) }, selected = tab == i, onClick = { tab = i })
                    }
                    val dark = isDark()
                    TextButton({ c.chooseTheme(if (dark) "light" else "dark") }) { Text(if (dark) "Yorug' rejim" else "Qorong'i rejim") }
                }
                Column(Modifier.weight(1f).fillMaxHeight().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Title(listOf("Yuborish", "Tarix", "Sozlamalar")[tab])
                    Hint(c.peer?.let { "${it.name} · ${c.status.ifEmpty { "saqlangan" }}" }
                        ?: c.status.ifEmpty { "Telefondagi Vohid Send bilan QR kodni skanerlang" })
                    when (tab) {
                        0 -> {
                            Row(Modifier.height(300.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Column(
                                    Modifier.weight(1f).fillMaxHeight().clip(Radius).background(Glass)
                                        .border(2.dp, Accent, Radius).padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                                ) {
                                    Text("Fayllarni shu yerga sudrab tashlang", fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                                    Hint("yoki Ctrl+V bilan matn va rasm yuboring")
                                    PrimaryButton("Fayl yoki papka tanlash") { chooseFiles(c) }
                                    TextButton({ sendClipboard(c) }) { Text("Buferdagini yuborish") }
                                }
                                GlassCard(Modifier.width(220.dp).fillMaxHeight()) {
                                    // status o'qilishi tarmoq o'zgarganda kodni yangilaydi
                                    val uri = remember(c.status, c.peer) { c.pairingUri() }
                                    QrCode(uri, Modifier.size(188.dp))
                                    Text("Skanerlang va ulaning", fontWeight = FontWeight.SemiBold)
                                    Hint("Ikkalasi bitta Wi-Fi'da bo'lsin")
                                }
                            }
                            c.progress?.let { TransferCard(it) }
                        }
                        1 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(c.history) { entry ->
                                EntryCard(entry) { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(it), null) }
                            }
                        }
                        else -> GlassCard(Modifier.fillMaxWidth()) {
                            Text("Qabul qilingan fayllar")
                            Hint(downloads.absolutePath)
                            PrimaryButton("Papkani ochish") { downloads.mkdirs(); java.awt.Desktop.getDesktop().open(downloads) }
                            OutlinedButton({ c.forget() }) { Text("Qurilmani uzish va yangi kod olish") }
                        }
                    }
                }
            }
        }
    }
}
