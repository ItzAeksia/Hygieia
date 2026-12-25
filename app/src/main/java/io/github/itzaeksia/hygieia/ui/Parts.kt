package io.github.itzaeksia.hygieia.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.itzaeksia.hygieia.medicine.short
import io.github.itzaeksia.hygieia.theme.LocalShades
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

val CardShape = RoundedCornerShape(22.dp)
val TileShape = RoundedCornerShape(14.dp)

@Composable
fun GlyphIcon(glyph: Glyph, tint: Color, modifier: Modifier = Modifier, size: Dp = 24.dp, says: String? = null) {
    Icon(glyph.image, contentDescription = says, tint = tint, modifier = modifier.size(size))
}

@Composable
fun RoundButton(glyph: Glyph, says: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shades = LocalShades.current
    Box(
        modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { GlyphIcon(glyph, shades.text, says = says) }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundButton(Glyph.BACK, "Back", onClick = onBack)
        Text(
            title,
            Modifier.weight(1f).padding(horizontal = 6.dp).semantics { heading() },
            color = LocalShades.current.text,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.semantics { heading() },
        color = LocalShades.current.text,
        style = MaterialTheme.typography.titleLarge,
    )
}

/** A pill that can be on or off. With [tick], several in a group can be on at once. */
@Composable
fun Pill(text: String, on: Boolean, modifier: Modifier = Modifier, glyph: Glyph? = null, tick: Boolean = false, onClick: () -> Unit) {
    val shades = LocalShades.current
    val back by animateColorAsState(if (on) shades.main else shades.surface, label = "pill")
    val front by animateColorAsState(if (on) shades.onAccent else shades.text, label = "pill text")
    Row(
        modifier.heightIn(min = 48.dp).padding(vertical = 3.dp).clip(CircleShape).background(back)
            .border(1.dp, if (on) shades.main else shades.line, CircleShape)
            .then(
                if (tick) Modifier.toggleable(on, role = Role.Checkbox) { onClick() }
                else Modifier.selectable(selected = on, role = Role.RadioButton, onClick = onClick),
            )
            .padding(horizontal = 15.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
    ) {
        if (glyph != null) GlyphIcon(glyph, front, size = 18.dp)
        Text(text, color = front, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** Two or three choices sharing one track. */
@Composable
fun <T> Switcher(options: List<Pair<T, String>>, chosen: T, modifier: Modifier = Modifier, onChoose: (T) -> Unit) {
    val shades = LocalShades.current
    Row(modifier.clip(CircleShape).background(shades.raised).padding(4.dp)) {
        for ((option, label) in options) {
            val on = option == chosen
            val back by animateColorAsState(if (on) shades.main else shades.raised, label = "switcher")
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(CircleShape).background(back)
                    .selectable(selected = on, role = Role.RadioButton) { onChoose(option) }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = if (on) shades.onAccent else shades.text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, glyph: Glyph? = null, onClick: () -> Unit) {
    val shades = LocalShades.current
    Row(
        modifier.heightIn(min = 54.dp).widthIn(min = 160.dp).clip(CircleShape).background(shades.main)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) GlyphIcon(glyph, shades.onAccent, size = 20.dp)
        Text(text, color = shades.onAccent, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, glyph: Glyph? = null, colour: Color = LocalShades.current.text, onClick: () -> Unit) {
    val shades = LocalShades.current
    Row(
        modifier.heightIn(min = 50.dp).clip(CircleShape).border(1.dp, shades.line, CircleShape)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) GlyphIcon(glyph, colour, size = 20.dp)
        Text(text, color = colour, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

/** Read out in one go, in these words. */
fun Modifier.says(text: String): Modifier = semantics(mergeDescendants = true) { contentDescription = text }

@Composable
fun Label(text: String) {
    Text(text, color = LocalShades.current.muted, style = MaterialTheme.typography.labelMedium)
}

@Composable
fun Field(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    hint: String? = null,
    keyboard: KeyboardType = KeyboardType.Text,
    capitals: KeyboardCapitalization = KeyboardCapitalization.None,
    lines: Int = 1,
    /** Something to check, shown in yellow. */
    warn: String? = null,
    /** Shown as dots. */
    secret: Boolean = false,
) {
    val shades = LocalShades.current
    val below = error ?: warn ?: hint
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        supportingText = if (below != null) ({ Text(below, color = if (error == null && warn != null) shades.warn else Color.Unspecified) }) else null,
        isError = error != null,
        singleLine = lines == 1,
        minLines = lines,
        textStyle = MaterialTheme.typography.bodyLarge,
        shape = TileShape,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(capitalization = capitals, keyboardType = if (secret) KeyboardType.Password else keyboard, imeAction = if (lines == 1) ImeAction.Next else ImeAction.Default),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = shades.bg, unfocusedContainerColor = shades.bg, errorContainerColor = shades.bg,
            unfocusedBorderColor = if (warn != null) shades.warn else shades.line,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickDate(date: LocalDate, onClose: () -> Unit, onPick: (LocalDate) -> Unit) {
    val shades = LocalShades.current
    val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    val colours = DatePickerDefaults.colors(containerColor = shades.surface)
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onClose()
            }) { Text("Use this date", style = MaterialTheme.typography.labelLarge) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel", color = shades.text, style = MaterialTheme.typography.labelLarge) } },
        colors = colours,
    ) { DatePicker(state, colors = colours, showModeToggle = false, title = null) }
}

@Composable
fun Ask(title: String, about: String, yes: String, no: String, onNo: () -> Unit, danger: Boolean = true, onDismiss: () -> Unit = onNo, onYes: () -> Unit) {
    val shades = LocalShades.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onYes) { Text(yes, color = if (danger) shades.bad else shades.main, style = MaterialTheme.typography.labelLarge) } },
        dismissButton = { TextButton(onClick = onNo) { Text(no, color = shades.text, style = MaterialTheme.typography.labelLarge) } },
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = { Text(about, style = MaterialTheme.typography.bodyLarge) },
        containerColor = shades.surface,
        titleContentColor = shades.text,
        textContentColor = shades.muted,
    )
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().clip(CardShape).background(LocalShades.current.surface).padding(18.dp)) { content() }
}

@Composable
fun DateRow(date: LocalDate, today: LocalDate, warn: Boolean = false, onClick: () -> Unit) {
    val shades = LocalShades.current
    Row(
        Modifier.fillMaxWidth().clip(TileShape).border(if (warn) 2.dp else 1.dp, if (warn) shades.warn else shades.line, TileShape).background(shades.surface)
            .clickable(onClickLabel = "Change the date", onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlyphIcon(Glyph.CALENDAR, shades.main, size = 22.dp)
        Text(date.short(today), color = shades.text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun SwitchRow(title: String, about: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val shades = LocalShades.current
    Row(
        Modifier.fillMaxWidth().clip(TileShape).toggleable(on, role = Role.Switch, onValueChange = onChange).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = shades.text, style = MaterialTheme.typography.bodyLarge)
            Text(about, color = shades.muted, style = MaterialTheme.typography.bodySmall)
        }
        Switch(on, onCheckedChange = null)
    }
}

@Composable
fun SettingRow(title: String, about: String, value: String? = null, onClick: () -> Unit) {
    val shades = LocalShades.current
    Row(
        Modifier.fillMaxWidth().clip(CardShape).background(shades.surface).clickable(role = Role.Button, onClick = onClick).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = shades.text, style = MaterialTheme.typography.titleMedium)
            if (about.isNotEmpty()) Text(about, color = shades.muted, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (value != null) Text(value, color = shades.main, style = MaterialTheme.typography.titleMedium)
        GlyphIcon(Glyph.CHEVRON, shades.muted, size = 20.dp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickTime(title: String, minute: Int, onClose: () -> Unit, error: (Int) -> String? = { null }, onPick: (Int) -> Unit) {
    val shades = LocalShades.current
    val state = rememberTimePickerState(minute / 60, minute % 60, is24Hour = true)
    val chosen = state.hour * 60 + state.minute
    val wrong = error(chosen)
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onClick = { onPick(chosen) }, enabled = wrong == null) { Text("Use this time", style = MaterialTheme.typography.labelLarge) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel", color = shades.text, style = MaterialTheme.typography.labelLarge) } },
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column {
                TimeInput(state)
                if (wrong != null) Text(wrong, color = shades.bad, style = MaterialTheme.typography.bodyMedium)
            }
        },
        containerColor = shades.surface,
        titleContentColor = shades.text,
    )
}
