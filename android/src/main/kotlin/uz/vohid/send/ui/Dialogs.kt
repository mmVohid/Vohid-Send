package uz.vohid.send.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val PANEL: Color @Composable get() = if (isDark()) Color(0xFF2C2C2E) else Color.White
private val HAIR: Color @Composable get() = if (isDark()) Color(0xFF48484A) else Color(0xFFC6C6C8)
private val Corner = RoundedCornerShape(14.dp)

/** Oyna tugmasi. [strong] asosiy amal, [danger] o'chirish kabi qaytmas amal. */
class Action(
    val label: String,
    val strong: Boolean = false,
    val danger: Boolean = false,
    val enabled: Boolean = true,
    val selected: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
private fun ActionRow(action: Action, modifier: Modifier, center: Boolean) = Row(
    modifier.heightIn(min = 50.dp).clickable(enabled = action.enabled, role = Role.Button, onClick = action.onClick)
        .padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = if (center) Arrangement.Center else Arrangement.SpaceBetween,
) {
    val color = when {
        !action.enabled -> Muted
        action.danger -> Danger
        center -> Accent
        else -> Ink
    }
    Text(action.label, color = color, fontSize = 17.sp, textAlign = TextAlign.Center,
        fontWeight = if (action.strong) FontWeight.SemiBold else FontWeight.Normal)
    if (action.selected) Text("✓", color = Accent, fontSize = 19.sp)
}

/** iOS "action sheet": pastdan chiqadigan tanlov, ostida alohida "Bekor qilish". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionSheet(title: String, options: List<Action>, onDismiss: () -> Unit) =
    // ModalBottomSheet tizim tugmalari joyini o'zi hisobga oladi
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(8.dp)) {
            Column(
                Modifier.fillMaxWidth().weight(1f, fill = false).clip(Corner).background(PANEL)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(title, Modifier.padding(16.dp), color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                options.forEach {
                    HorizontalDivider(thickness = 0.5.dp, color = HAIR)
                    ActionRow(it, Modifier.fillMaxWidth(), center = false)
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().clip(Corner).background(PANEL)) {
                ActionRow(Action(tr("Bekor qilish", "Cancel"), strong = true, onClick = onDismiss),
                    Modifier.fillMaxWidth(), center = true)
            }
        }
    }

/** iOS "alert": o'rtada. Ikki tugma yonma-yon, ko'p bo'lsa ustma-ust. */
@Composable
fun Alert(
    title: String,
    actions: List<Action>,
    onDismiss: () -> Unit,
    message: String? = null,
    closeOutside: Boolean = true,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) = Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = closeOutside)) {
    Column(
        Modifier.padding(24.dp).widthIn(max = 300.dp).fillMaxWidth().clip(Corner).background(PANEL),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            if (message != null) Text(message, fontSize = 13.sp, textAlign = TextAlign.Center)
            content?.invoke(this)
        }
        HorizontalDivider(thickness = 0.5.dp, color = HAIR)
        if (actions.size == 2) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            ActionRow(actions[0], Modifier.weight(1f).fillMaxHeight(), center = true)
            Box(Modifier.width(0.5.dp).fillMaxHeight().background(HAIR))
            ActionRow(actions[1], Modifier.weight(1f).fillMaxHeight(), center = true)
        } else actions.forEachIndexed { i, action ->
            if (i > 0) HorizontalDivider(thickness = 0.5.dp, color = HAIR)
            ActionRow(action, Modifier.fillMaxWidth(), center = true)
        }
    }
}

/** Oyna ichidagi yozish maydoni. */
@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, number: Boolean = false, lines: Int = 1) =
    BasicTextField(
        value, onChange,
        Modifier.fillMaxWidth().semantics { contentDescription = label },
        singleLine = lines == 1,
        minLines = lines,
        maxLines = if (lines == 1) 1 else 8,
        textStyle = TextStyle(color = Ink, fontSize = 16.sp),
        cursorBrush = SolidColor(Accent),
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        decorationBox = { inner ->
            Box(Modifier.clip(RoundedCornerShape(9.dp)).background(Ground)
                .border(1.dp, Control, RoundedCornerShape(9.dp)).padding(horizontal = 10.dp, vertical = 12.dp)) { inner() }
        },
    )

/** Yonma-yon tanlov (iOS segmented control). */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) =
    Row(Modifier.fillMaxWidth().clip(Radius).background(Glass).border(1.dp, Control, Radius).padding(3.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            Text(label,
                Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                    .background(if (on) Selected else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(value) }.heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically),
                textAlign = TextAlign.Center, fontSize = 14.sp, color = if (on) OnSelected else Ink,
                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
        }
    }

/** Ichki ekranlardagi "‹ Orqaga". */
@Composable
fun BackLink(onBack: () -> Unit) = Box(
    Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onBack).padding(end = 16.dp),
    contentAlignment = Alignment.CenterStart,
) {
    Text("‹ " + tr("Orqaga", "Back"), color = Accent, fontSize = 17.sp)
}
