package uz.vohid.send.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Ink = Color(0xFF17152B)
val Muted = Color(0xFF4A4766)
val Accent = Color(0xFF5B34D6)
val Glass = Color.White.copy(alpha = 0.62f)
val Radius = RoundedCornerShape(24.dp)

@Composable
fun GlassTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = lightColorScheme(primary = Accent, onPrimary = Color.White, onSurface = Ink, surface = Color(0xFFF4EEFF)),
) {
    Surface(color = Color.Transparent, contentColor = Ink) {
        Box(Modifier.fillMaxSize().background(
            Brush.linearGradient(listOf(Color(0xFFDCE7FF), Color(0xFFF0E4FF), Color(0xFFFFE6DA)))
        )) { content() }
    }
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.clip(Radius).background(Glass).border(BorderStroke(1.dp, Color.White), Radius).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp), content = content,
)

@Composable
fun Title(text: String) = Text(text, fontSize = 26.sp, fontWeight = FontWeight.Bold)

@Composable
fun Hint(text: String) = Text(text, color = Muted, fontSize = 13.sp)

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 48.dp), enabled = enabled, shape = RoundedCornerShape(14.dp)) {
        Text(text, fontWeight = FontWeight.SemiBold)
    }

@Composable
fun Tile(text: String, modifier: Modifier, onClick: () -> Unit) = Box(
    modifier.height(76.dp).clip(Radius).background(Glass).border(1.dp, Color.White, Radius)
        .clickable(role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center,
) { Text(text, fontWeight = FontWeight.SemiBold, color = Accent) }

@Composable
fun TransferCard(p: Progress) = GlassCard(Modifier.fillMaxWidth()) {
    val fraction = if (p.total == 0L) 1f else p.done.toFloat() / p.total
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(p.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        Text("${(fraction * 100).toInt()}%")
    }
    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().height(8.dp))
    Hint("${if (p.incoming) "Qabul qilinmoqda" else "Yuborilmoqda"} · ${size(p.done)} / ${size(p.total)}")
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
