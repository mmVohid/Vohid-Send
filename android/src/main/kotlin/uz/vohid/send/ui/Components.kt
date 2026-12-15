package uz.vohid.send.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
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

/** iOS uslubidagi ranglar, yorug' va qorong'i. */
private var darkNow by mutableStateOf(false)
val Ink get() = if (darkNow) Color.White else Color.Black
val Muted get() = if (darkNow) Color(0xFF98989F) else Color(0xFF6D6D72)
val Accent get() = if (darkNow) Color(0xFF0A84FF) else Color(0xFF0066CC)
val Success get() = if (darkNow) Color(0xFF30D158) else Color(0xFF1B7F37)
val Danger get() = if (darkNow) Color(0xFFFF6961) else Color(0xFFC9271E)
val Glass get() = if (darkNow) Color(0xFF1C1C1E) else Color.White
val Line get() = if (darkNow) Color(0xFF38383A) else Color(0xFFD1D1D6)
val Ground get() = if (darkNow) Color.Black else Color(0xFFF2F2F7)
/** Boshqaruv elementlari chegarasi: fonga nisbatan kamida 3:1. */
val Control get() = if (darkNow) Color(0xFF7C7C80) else Color(0xFF76767B)
/** Tanlangan tab foni va undagi matn. */
val Selected get() = if (darkNow) Color.White else Color(0xFF1C1C1E)
val OnSelected get() = if (darkNow) Color.Black else Color.White
/** Asosiy tugmadagi matn: qorong'i rejimdagi och ko'k ustida qora o'qiladi. */
val OnAccent get() = if (darkNow) Color.Black else Color.White
val Radius = RoundedCornerShape(12.dp)

/** choice: "dark", "light" yoki null (qurilma sozlamasi). */
@Composable
fun GlassTheme(choice: String?, content: @Composable () -> Unit) {
    val dark = choice?.let { it == "dark" } ?: isSystemInDarkTheme()
    SideEffect { darkNow = dark }
    val scheme = if (dark) darkColorScheme(
        primary = Color(0xFF0A84FF), onPrimary = Color.Black, onSurface = Color.White,
        surface = Color(0xFF1C1C1E), surfaceContainerHigh = Color(0xFF2C2C2E),
    ) else lightColorScheme(
        primary = Color(0xFF0066CC), onPrimary = Color.White, onSurface = Color.Black,
        surface = Color.White, surfaceContainerHigh = Color.White,
    )
    MaterialTheme(colorScheme = scheme) {
        Surface(color = Ground, contentColor = Ink) { Box(Modifier.fillMaxSize()) { content() } }
    }
}

@Composable
fun isDark() = darkNow

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.clip(Radius).background(Glass).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp), content = content,
)

/** Qatorlar guruhi. Ichidagi qatorlar orasiga [Separator] qo'yiladi. */
@Composable
fun Group(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(Radius).background(Glass), content = content)

@Composable
fun Separator() = HorizontalDivider(Modifier.padding(start = 58.dp), thickness = 0.5.dp, color = Line)

@Composable
fun SectionTitle(text: String) =
    Text(text.uppercase(), Modifier.padding(start = 16.dp, top = 8.dp), color = Muted, fontSize = 13.sp)

/** iOS qatori: rangli belgi, nom, o'ngda qiymat va ">". */
@Composable
fun ItemRow(icon: Int, color: Color, title: String, value: String = "", chevron: String = "›", titleColor: Color = Ink, onClick: (() -> Unit)? = null) = Row(
    Modifier.fillMaxWidth()
        .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
        .heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(30.dp).clip(RoundedCornerShape(7.dp)).background(color), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = Color.White)
    }
    Spacer(Modifier.width(14.dp))
    Text(title, Modifier.weight(1f), color = titleColor, fontSize = 17.sp)
    if (value.isNotEmpty()) Text(value, Modifier.padding(start = 8.dp).widthIn(max = 150.dp), color = Muted,
        fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (chevron.isNotEmpty()) Text(chevron, Modifier.padding(start = 8.dp), color = Muted, fontSize = 20.sp)
}

val Blue = Color(0xFF0071E3)
val Green = Color(0xFF248A3D)
val Orange = Color(0xFFC76A00)
val Purple = Color(0xFF5E5CE6)
val Red = Color(0xFFD70015)
val Gray = Color(0xFF636366)

/** iOS "large title". */
@Composable
fun Title(text: String) = Text(text, fontSize = 34.sp, fontWeight = FontWeight.Bold)

@Composable
fun Hint(text: String) = Text(text, color = Muted, fontSize = 13.sp)

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 50.dp), enabled = enabled, shape = Radius,
        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent)) {
        Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }

@Composable
fun TransferCard(p: Progress, label: String, onCancel: () -> Unit) = GlassCard(Modifier.fillMaxWidth()) {
    val fraction = if (p.total == 0L) 1f else p.done.toFloat() / p.total
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(p.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        Text("${(fraction * 100).toInt()}%")
    }
    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().height(8.dp))
    Hint("$label · ${size(p.done)} / ${size(p.total)}")
    if (p.speed > 0) Hint("${size(p.speed)}/s · ${timeLeft((p.total - p.done) / p.speed)} " + tr("qoldi", "left"))
    HorizontalDivider(thickness = 0.5.dp, color = Line)
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onCancel),
        contentAlignment = Alignment.Center) {
        Text(tr("Bekor qilish", "Cancel"), color = Danger, fontSize = 17.sp)
    }
}

