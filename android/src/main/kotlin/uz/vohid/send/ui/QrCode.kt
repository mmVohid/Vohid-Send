package uz.vohid.send.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/** Manzilning QR kodi: qorong'i rejimda ham oq fonda, aks holda kamera o'qimaydi. */
@Composable
fun QrCode(text: String, modifier: Modifier = Modifier) {
    val bits = remember(text) { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 3)) }
    val label = tr("Manzil QR kodi", "Address QR code")
    Canvas(modifier.size(200.dp).semantics { contentDescription = label }) {
        val cell = size.width / bits.width
        drawRect(Color.White)
        for (y in 0 until bits.height) for (x in 0 until bits.width) {
            // Yarim piksel ustma-ust: kataklar orasida chiziq qolmasin
            if (bits.get(x, y)) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
        }
    }
}
