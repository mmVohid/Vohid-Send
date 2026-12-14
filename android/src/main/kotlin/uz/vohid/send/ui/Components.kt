package uz.vohid.send.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** "A: Toza" ranglari, yorug' va qorong'i. */
private var darkNow by mutableStateOf(false)
val Ink get() = if (darkNow) Color(0xFFEEF1F6) else Color(0xFF14181F)
val Muted get() = if (darkNow) Color(0xFFA7B1C2) else Color(0xFF566072)
val Accent get() = if (darkNow) Color(0xFF8AB0FF) else Color(0xFF1D5BD8)
val Glass get() = if (darkNow) Color(0xFF1A2029) else Color.White
val Line get() = if (darkNow) Color(0xFF2C3544) else Color(0xFFDDE2EA)
val Ground get() = if (darkNow) Color(0xFF0F131A) else Color(0xFFF8F9FB)
val Radius = RoundedCornerShape(16.dp)

/** choice: "dark", "light" yoki null (qurilma sozlamasi). */
@Composable
fun GlassTheme(choice: String?, content: @Composable () -> Unit) {
    val dark = choice?.let { it == "dark" } ?: isSystemInDarkTheme()
    SideEffect { darkNow = dark }
    val scheme = if (dark) darkColorScheme(
        primary = Color(0xFF8AB0FF), onPrimary = Color(0xFF0B1630), onSurface = Color(0xFFEEF1F6),
        surface = Color(0xFF1A2029), secondaryContainer = Color(0xFF24324F), onSecondaryContainer = Color(0xFFEEF1F6),
    ) else lightColorScheme(
        primary = Color(0xFF1D5BD8), onPrimary = Color.White, onSurface = Color(0xFF14181F),
        surface = Color.White, secondaryContainer = Color(0xFFE4ECFC), onSecondaryContainer = Color(0xFF14181F),
    )
    MaterialTheme(colorScheme = scheme) {
        Surface(color = Ground, contentColor = Ink) { Box(Modifier.fillMaxSize()) { content() } }
    }
}

@Composable
fun isDark() = darkNow

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.clip(Radius).background(Glass).border(BorderStroke(1.dp, Line), Radius).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp), content = content,
)

@Composable
fun Title(text: String) = Text(text, fontSize = 26.sp, fontWeight = FontWeight.Bold)

@Composable
fun Hint(text: String) = Text(text, color = Muted, fontSize = 13.sp)

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 48.dp), enabled = enabled, shape = RoundedCornerShape(12.dp)) {
        Text(text, fontWeight = FontWeight.SemiBold)
    }

@Composable
fun Tile(text: String, icon: Int, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) = Column(
    modifier.height(84.dp).clip(Radius).background(Glass).border(1.dp, Line, Radius)
        .clickable(role = Role.Button, onClick = onClick),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
) {
    val tint = if (enabled) Accent else Muted
    Icon(painterResource(icon), null, tint = tint)
    Text(text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = tint)
}

@Composable
fun TransferCard(p: Progress) = GlassCard(Modifier.fillMaxWidth()) {
    val fraction = if (p.total == 0L) 1f else p.done.toFloat() / p.total
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(p.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        Text("${(fraction * 100).toInt()}%")
    }
    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().height(8.dp))
    Hint("Qabul qilinmoqda · ${size(p.done)} / ${size(p.total)}")
    if (p.speed > 0) Hint("${size(p.speed)}/s · ${timeLeft((p.total - p.done) / p.speed)} qoldi")
}

@Composable
fun EntryCard(entry: Entry, onCopy: (String) -> Unit) = GlassCard(Modifier.fillMaxWidth()) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(entry.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Hint(entry.subtitle)
        }
        entry.text?.let { full -> TextButton({ onCopy(full) }) { Text("Nusxalash") } }
    }
}
