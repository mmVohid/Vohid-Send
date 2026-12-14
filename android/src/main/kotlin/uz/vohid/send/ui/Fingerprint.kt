package uz.vohid.send.ui

import uz.vohid.send.android.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val ICONS = listOf(
    R.drawable.fp_star, R.drawable.fp_heart, R.drawable.fp_bolt, R.drawable.fp_moon,
    R.drawable.fp_sun, R.drawable.fp_cloud, R.drawable.fp_key, R.drawable.fp_anchor,
    R.drawable.fp_leaf, R.drawable.fp_drop, R.drawable.fp_bell, R.drawable.fp_flag,
    R.drawable.fp_house, R.drawable.fp_car, R.drawable.fp_gift, R.drawable.fp_note,
    R.drawable.fp_camera, R.drawable.fp_umbrella, R.drawable.fp_crown, R.drawable.fp_diamond,
    R.drawable.fp_cup, R.drawable.fp_fish, R.drawable.fp_plane, R.drawable.fp_tree,
)

private val TILES = listOf(
    Color(0xFFE6F1FB) to Color(0xFF0C447C),
    Color(0xFFE1F5EE) to Color(0xFF085041),
    Color(0xFFFAEEDA) to Color(0xFF633806),
    Color(0xFFFBEAF0) to Color(0xFF72243E),
    Color(0xFFEEEDFE) to Color(0xFF3C3489),
)

/** Izdan 5 xil belgi: bitta telefon uchun doim bir xil. */
private fun icons(bytes: List<String>): List<Int> {
    val left = ICONS.toMutableList()
    return bytes.takeLast(5).map { left.removeAt(it.toInt(16) % left.size) }
}

/** 5 ta belgi (bezak) va brauzerdagi iz bilan solishtiriladigan dastlabki 5 juftlik. */
@Composable
fun FingerprintView(fingerprint: String) {
    val bytes = fingerprint.split(':')
    var full by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        icons(bytes).forEach { Icon(painterResource(it), null, Modifier.size(32.dp), tint = Accent) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        bytes.take(5).forEachIndexed { i, pair ->
            val (ground, ink) = TILES[i]
            Text(pair, Modifier.weight(1f).background(ground, RoundedCornerShape(8.dp)).padding(vertical = 8.dp),
                color = ink, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center)
        }
    }
    TextButton({ full = !full }) { Text(if (full) tr("To'liq izni yashirish", "Hide full fingerprint") else tr("To'liq iz", "Full fingerprint")) }
    if (full) Text(fingerprint, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
}
