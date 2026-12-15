package uz.vohid.send.android

import uz.vohid.send.TRUST_DAYS
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.vohid.send.ui.*

/** Ulanish so'rovi: qaysi ekranda bo'lsangiz ham chiqadi. */
@Composable
internal fun Approval(web: WebMode) {
    val request = web.pending ?: return
    var keep by remember(request) { mutableStateOf(false) }
    // Tashqariga tasodifan bosish rad etib yubormasin
    Alert(tr("Ruxsat berasizmi?", "Allow connection?"), listOf(
        Action(tr("Rad etish", "Deny"), danger = true) { web.answer(false) },
        Action(tr("Ruxsat berish", "Allow"), strong = true) { web.answer(true, keep) },
    ), { web.answer(false) }, closeOutside = false) {
        Text(request.number, fontSize = 48.sp, fontWeight = FontWeight.Bold)
        Text(tr("Kompyuter ekranida ham shu son chiqqan bo'lsagina ruxsat bering. Manzil: ${request.address}",
            "Allow only if the computer shows the same number. Address: ${request.address}"),
            fontSize = 13.sp, textAlign = TextAlign.Center)
        // Son faqat so'rov sizniki ekanini bildiradi, o'rtadagi hujumchini aniqlamaydi
        Text(tr("Umumiy Wi-Fi'da bo'lsangiz, avval \"Xavfsizlikni tekshirish\" orqali sertifikat izini solishtiring.",
            "On a public Wi-Fi, first compare the certificate fingerprint under \"Verify security\"."),
            fontSize = 13.sp, color = Muted, textAlign = TextAlign.Center)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(keep, role = Role.Checkbox) { keep = it },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            Checkbox(keep, null)
            Spacer(Modifier.width(8.dp))
            Text(tr("$TRUST_DAYS kun eslab qol", "Remember for $TRUST_DAYS days"), fontSize = 15.sp)
        }
    }
}
