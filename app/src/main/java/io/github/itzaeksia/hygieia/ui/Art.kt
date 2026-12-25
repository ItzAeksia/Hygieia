package io.github.itzaeksia.hygieia.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.itzaeksia.hygieia.medicine.Form
import io.github.itzaeksia.hygieia.medicine.Medicine
import io.github.itzaeksia.hygieia.medicine.PillColour
import io.github.itzaeksia.hygieia.medicine.PillShape
import io.github.itzaeksia.hygieia.theme.LocalShades

/** The letter upsilon built from three capsules, which fall into place one after another. */
@Composable
fun CapsuleUpsilon(modifier: Modifier = Modifier) {
    val shades = LocalShades.current
    val still = LocalInspectionMode.current
    val drop = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { drop.animateTo(1f, tween(1000, easing = FastOutSlowInEasing)) }
    Canvas(modifier) {
        val unit = size.width / 100f
        val join = Offset(50f * unit, 54f * unit)
        for ((order, piece) in listOf(180f to shades.link, -38f to shades.main, 38f to shades.pop).withIndex()) {
            val part = ((drop.value - order * 0.22f) / 0.5f).coerceIn(0f, 1f)
            if (part <= 0f) continue
            val (turn, colour) = piece
            translate(top = -(1f - part) * 34f * unit) {
                rotate(turn + (1f - part) * 40f, join) {
                    val box = Rect(join.x - 9f * unit, join.y - 44f * unit, join.x + 9f * unit, join.y + 9f * unit)
                    val path = Path().apply { addRoundRect(RoundRect(box, CornerRadius(9f * unit))) }
                    clipPath(path) {
                        drawRect(shades.raised, box.topLeft, box.size, alpha = part)
                        drawRect(colour, box.topLeft, Size(box.width, box.height * 0.52f), alpha = part)
                        drawRect(Color.White, Offset(box.left + 3.5f * unit, box.top), Size(2.6f * unit, box.height), alpha = 0.22f * part)
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyScreen(title: String, about: String, action: String? = null, onAction: () -> Unit = {}) {
    val shades = LocalShades.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CapsuleUpsilon(Modifier.size(170.dp))
        Text(title, color = shades.text, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(about, Modifier.widthIn(max = 320.dp), color = shades.muted, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(10.dp))
            BigButton(action, glyph = Glyph.PLUS, onClick = onAction)
        }
    }
}

private val PillColour.ink get() = Color(colour)

/** Draws the pill as it really looks, or an icon in its colour for anything that isn't a pill. */
@Composable
fun MedicineTile(medicine: Medicine, size: Dp = 48.dp) = MedicineTile(medicine.form, medicine.shape, medicine.colour, medicine.second, size)

@Composable
fun MedicineTile(form: Form, shape: PillShape, colour: PillColour, second: PillColour?, size: Dp = 48.dp) {
    val shades = LocalShades.current
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(shades.raised), contentAlignment = Alignment.Center) {
        if (form != Form.TABLET && form != Form.CAPSULE) {
            // The pill colours are the same in every theme, so the icon keeps to the theme and sits on a dab of colour.
            Box(Modifier.size(size * 0.72f).clip(RoundedCornerShape(size * 0.24f)).background(colour.ink), contentAlignment = Alignment.Center) {
                val dark = colour in setOf(PillColour.BLACK, PillColour.PURPLE, PillColour.BROWN, PillColour.RED, PillColour.BLUE)
                GlyphIcon(form.glyph, if (dark) Color.White else Color(0xFF1C1826), size = size * 0.5f)
            }
        } else Canvas(Modifier.size(size * 0.72f)) {
            if (form == Form.CAPSULE) rotate(-35f) { pill(RoundRect(middle(1f, 0.42f), CornerRadius(this.size.height)), colour.ink, (second ?: colour).ink, seam = true) }
            else when (shape) {
                PillShape.ROUND -> pill(RoundRect(middle(0.8f, 0.8f), CornerRadius(this.size.height)), colour.ink, (second ?: colour).ink, seam = true)
                PillShape.OVAL -> rotate(-25f) { pill(middle(1f, 0.62f), colour.ink, (second ?: colour).ink) }
                PillShape.LONG -> rotate(-35f) { pill(RoundRect(middle(1f, 0.38f), CornerRadius(this.size.height)), colour.ink, (second ?: colour).ink, seam = true) }
                PillShape.SQUARE -> pill(RoundRect(middle(0.72f, 0.72f), CornerRadius(this.size.height * 0.14f)), colour.ink, (second ?: colour).ink, seam = true)
                PillShape.DIAMOND -> rotate(45f) { pill(RoundRect(middle(0.62f, 0.62f), CornerRadius(this.size.height * 0.12f)), colour.ink, (second ?: colour).ink) }
            }
        }
    }
}

private fun DrawScope.middle(wide: Float, tall: Float): Rect {
    val box = Size(size.width * wide, size.height * tall)
    return Rect(Offset((size.width - box.width) / 2, (size.height - box.height) / 2), box)
}

private fun DrawScope.pill(oval: Rect, left: Color, right: Color) = pill(Path().apply { addOval(oval) }, oval, left, right, seam = false)

private fun DrawScope.pill(shape: RoundRect, left: Color, right: Color, seam: Boolean = false) =
    pill(Path().apply { addRoundRect(shape) }, Rect(shape.left, shape.top, shape.right, shape.bottom), left, right, seam)

private fun DrawScope.pill(path: Path, box: Rect, left: Color, right: Color, seam: Boolean) {
    clipPath(path) {
        drawRect(left, box.topLeft, Size(box.width / 2, box.height))
        drawRect(right, Offset(box.center.x, box.top), Size(box.width / 2, box.height))
        drawRect(Color.White, box.topLeft, Size(box.width, box.height * 0.3f), alpha = 0.25f)
        drawRect(Color.Black, Offset(box.left, box.bottom - box.height * 0.2f), Size(box.width, box.height * 0.2f), alpha = 0.1f)
        if (seam) drawLine(Color.Black, Offset(box.center.x, box.top), Offset(box.center.x, box.bottom), strokeWidth = box.width * 0.035f, alpha = 0.22f)
    }
    // An edge, so a white pill shows on a light theme and a black one on a dark theme.
    drawPath(path, Color(0xFF7D7A88), style = Stroke(size.width * 0.03f))
}
