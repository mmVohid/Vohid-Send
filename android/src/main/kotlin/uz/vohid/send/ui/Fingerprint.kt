package uz.vohid.send.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val TILES = listOf(
    Color(0xFFE6F1FB) to Color(0xFF0C447C),
    Color(0xFFE1F5EE) to Color(0xFF085041),
    Color(0xFFFAEEDA) to Color(0xFF633806),
    Color(0xFFFBEAF0) to Color(0xFF72243E),
    Color(0xFFEEEDFE) to Color(0xFF3C3489),
)

/** Brauzerdagi iz bilan solishtiriladigan dastlabki 8 juftlik (64 bit), ikki qatorda. */
@Composable
fun FingerprintView(fingerprint: String) {
    val bytes = fingerprint.split(':')
    var full by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        bytes.take(8).chunked(4).forEachIndexed { line, pairs ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pairs.forEachIndexed { i, pair ->
                    val (ground, ink) = TILES[(line * 4 + i) % TILES.size]
                    Text(pair, Modifier.weight(1f).background(ground, RoundedCornerShape(8.dp)).padding(vertical = 8.dp),
                        color = ink, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
                }
            }
        }
    }
    TextButton({ full = !full }) { Text(if (full) tr("To'liq izni yashirish", "Hide full fingerprint") else tr("To'liq iz", "Full fingerprint")) }
    if (full) Text(fingerprint, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
}
