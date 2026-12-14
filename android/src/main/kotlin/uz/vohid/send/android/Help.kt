package uz.vohid.send.android

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.vohid.send.ui.*

/** Qisqa yordam: ulanish, ogohlantirish, muammolar va aloqa. */
@Composable
fun HelpScreen(app: App, onBack: () -> Unit) {
    val links = LocalUriHandler.current
    BackHandler(onBack = onBack)
    val port = app.controller.webPort

    LazyColumn(
        Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { BackLink(onBack) }
        item { Title(tr("Yordam", "Help")) }
        item { SectionTitle(tr("Qanday ulanish", "How to connect")) }
        item {
            Card(
                tr("1. Bosh ekranda \"Yoqish\"ni bosing.", "1. Tap \"Turn on\" on the home screen."),
                tr("2. Kompyuter brauzerida ekrandagi manzilni oching.", "2. Open the address shown in your computer's browser."),
                tr("3. 6 xonali kodni kiriting, keyin telefonda son bir xilligini tekshirib ruxsat bering.",
                    "3. Enter the 6-digit code, check that the numbers match, then allow on the phone."),
            )
        }
        item { SectionTitle(tr("Brauzer ogohlantirishi", "Browser warning")) }
        item {
            Card(
                tr("Telefon o'z sertifikatini ishlatadi, shuning uchun brauzer uni tanimaydi.",
                    "Your phone uses its own certificate, so the browser doesn't recognise it."),
                tr("\"Qo'shimcha\", keyin \"O'tish\"ni bosing. Ishonch uchun sertifikat izini solishtiring.",
                    "Choose \"Advanced\", then \"Continue\". To be sure, compare the certificate fingerprint."),
            )
        }
        item { SectionTitle(tr("Sahifa ochilmasa", "If the page doesn't open")) }
        item {
            Card(
                tr("• Telefon va kompyuter bitta Wi-Fi'da ekanini tekshiring.", "• Check both devices are on the same Wi-Fi."),
                tr("• Kompyuterdagi VPN'ni o'chiring.", "• Turn off the VPN on the computer."),
                tr("• Manzil https:// bilan boshlansin va oxirida :$port bo'lsin.",
                    "• The address must start with https:// and end with :$port."),
                tr("• Kod ko'p xato kiritilgan bo'lsa, o'chirib qaytadan yoqing.",
                    "• After too many wrong codes, turn it off and on again."),
            )
        }
        item { SectionTitle(tr("Aloqa", "Contact")) }
        item {
            Group {
                ItemRow(R.drawable.ic_text, Blue, "Telegram", "@mmvohidbot") { links.openUri("https://t.me/mmvohidbot") }
            }
        }
    }
}

@Composable
private fun Card(vararg lines: String) = GlassCard(Modifier.fillMaxWidth()) {
    lines.forEach { Text(it, fontSize = 15.sp, lineHeight = 21.sp) }
}

/** Birinchi ochilishda uch qadam. */
@Composable
fun IntroScreen(onDone: () -> Unit) = Column(
    Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp).verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(16.dp),
) {
    Spacer(Modifier.height(32.dp))
    Text("Vohid Send", Modifier.fillMaxWidth(), fontSize = 34.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Card(
        tr("1. Telefon va kompyuterni bitta Wi-Fi'ga ulang.", "1. Connect the phone and computer to the same Wi-Fi."),
        tr("2. \"Yoqish\"ni bosib, manzilni brauzerda oching.", "2. Tap \"Turn on\" and open the address in a browser."),
        tr("3. Kodni kiriting va telefonda ruxsat bering.", "3. Enter the code and allow on the phone."),
    )
    PrimaryButton(tr("Boshlash", "Get started"), Modifier.fillMaxWidth(), onClick = onDone)
}
