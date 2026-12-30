package app.pizza.coach

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults

data class PizzaColors(
    val bg: Color,
    val card: Color,
    val line: Color,
    val fg: Color,
    val muted: Color,
    val accent: Color,
    val accent2: Color,
    val ok: Color,
    val warn: Color,
    val bar: Color,
    val inset: Color,
    val field: Color,
    val onAccent: Color,
    val deltaPos: Color,
    val deltaNeg: Color,
    val highContrast: Boolean,
    val dark: Boolean
)

fun pizzaColors(dark: Boolean, highContrast: Boolean): PizzaColors {
    if (highContrast) {
        val fg = if (dark) Color.White else Color.Black
        val bg = if (dark) Color.Black else Color.White
        return PizzaColors(
            bg = bg, card = bg, line = fg, fg = fg, muted = fg,
            accent = fg, accent2 = fg, ok = fg, warn = fg, bar = bg, inset = bg, field = bg,
            onAccent = bg, deltaPos = fg, deltaNeg = fg,
            highContrast = true, dark = dark
        )
    }
    return if (dark) {
        PizzaColors(
            bg = Color(0xFF0B0807),
            card = Color(0xFF171210),
            line = Color.White.copy(alpha = 0.10f),
            fg = Color(0xFFFAF7F2),
            muted = Color(0xFFFAF7F2).copy(alpha = 0.62f),
            accent = Color(0xFFF87171),
            accent2 = Color(0xFFF59E0B),
            ok = Color(0xFF4ADE80),
            warn = Color(0xFFF87171),
            bar = Color(0xF214100E),
            inset = Color(0xFF241C18),
            field = Color(0xFF120E0C),
            onAccent = BrandAmberInk,
            deltaPos = Color(0xFF4ADE80),
            deltaNeg = Color(0xFFFB923C),
            highContrast = false,
            dark = true
        )
    } else {
        PizzaColors(
            bg = Color(0xFFFAF6F0),
            card = Color(0xFFFFFBF7),
            line = Color(0xFF1C1410).copy(alpha = 0.12f),
            fg = Color(0xFF1C1410),
            muted = Color(0xFF1C1410).copy(alpha = 0.62f),
            accent = Color(0xFFB91C1C),
            accent2 = Color(0xFF8F4300),
            ok = Color(0xFF116A31),
            warn = Color(0xFFB91C1C),
            bar = Color(0xF2FAF6F0),
            inset = Color(0xFFF4EDE4),
            field = Color.White,
            onAccent = Color.White,
            deltaPos = Color(0xFF116A31),
            deltaNeg = Color(0xFFC2410C),
            highContrast = false,
            dark = false
        )
    }
}

internal val PrimaryRedStart = Color(0xFFDC2626)
internal val PrimaryRedEnd = Color(0xFFB91C1C)
internal val BrandAmberFill = Color(0xFFF59E0B)
internal val BrandAmberInk = Color(0xFF171210)

val LocalPizzaColors = staticCompositionLocalOf { pizzaColors(dark = true, highContrast = false) }

@Composable
fun ProvidePizzaColors(colors: PizzaColors, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPizzaColors provides colors, content = content)
}

@Composable
fun PizzaBackdrop(content: @Composable () -> Unit) {
    val c = LocalPizzaColors.current
    Box(
        Modifier.fillMaxSize().background(c.bg).drawBehind {
            if (c.highContrast) return@drawBehind
            val red = Color(0xFFEF4444).copy(alpha = if (c.dark) 0.18f else 0.11f)
            val amber = Color(0xFFF59E0B).copy(alpha = if (c.dark) 0.13f else 0.09f)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(red, Color.Transparent),
                    center = Offset(size.width * 0.86f, 0f),
                    radius = size.maxDimension * 0.55f
                ),
                radius = size.maxDimension * 0.55f,
                center = Offset(size.width * 0.86f, 0f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(amber, Color.Transparent),
                    center = Offset(size.width * 0.08f, size.height),
                    radius = size.maxDimension * 0.48f
                ),
                radius = size.maxDimension * 0.48f,
                center = Offset(size.width * 0.08f, size.height)
            )
        }
    ) { content() }
}

private val CardShape = RoundedCornerShape(20.dp)
private val BtnShape = RoundedCornerShape(14.dp)
private val PillShape = RoundedCornerShape(999.dp)
private val Tabular = TextStyle(fontFeatureSettings = "tnum")

@Composable
fun PizzaHeader(onQuickBake: () -> Unit) {
    val c = LocalPizzaColors.current
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.ic_pizza_brand),
            contentDescription = null,
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
        )
        Column(Modifier.padding(start = 10.dp).weight(1f)) {
            Text(
                "NAPOLETANA COACH",
                color = c.muted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.3.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Pizza",
                    color = c.fg,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp
                )
                Text(
                    APP_VER,
                    color = c.onAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .background(c.accent, PillShape)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
        PizzaButton("🔥 80s", onQuickBake, Btn.Secondary, compact = true)
    }
}

@Composable
fun PizzaTabBar(selected: Tab, onSelect: (Tab) -> Unit) {
    val c = LocalPizzaColors.current
    val items = listOf(
        Tab.IMPASTO to "🥣",
        Tab.TIMELINE to "⏱",
        Tab.SPESA to "🛒",
        Tab.DIARIO to "📖",
        Tab.ALTRO to "⚙️"
    )
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.bar)
            .border(BorderStroke(1.dp, c.line))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        items.forEach { (tab, icon) ->
            val on = tab == selected
            val shape = RoundedCornerShape(14.dp)
            Column(
                Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(
                        when {
                            !on -> SolidColor(Color.Transparent)
                            c.highContrast -> SolidColor(c.fg)
                            else -> Brush.linearGradient(listOf(PrimaryRedStart, PrimaryRedEnd))
                        }
                    )
                    .selectable(selected = on, role = Role.Tab, onClick = { onSelect(tab) })
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(icon, fontSize = 16.sp)
                Text(
                    tab.label,
                    color = if (on) (if (c.highContrast) c.onAccent else Color.White) else c.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
fun TimerDock(vm: PizzaViewModel) {
    val t = vm.timer
    val c = LocalPizzaColors.current
    val urgent = t.leftSec in 1..15
    val shape = CardShape
    val targetProgress = if (t.totalSec <= 0) 0f else (t.leftSec.toFloat() / t.totalSec.toFloat()).coerceIn(0f, 1f)
    // Only the visual ring eases between ticks; the numeric countdown remains exact.
    val easedProgress by animateFloatAsState(targetProgress, animationSpec = tween(220), label = "Timer progress")
    val progress = if (c.highContrast) targetProgress else easedProgress
    Column(
        Modifier
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .fillMaxWidth()
            .shadow(14.dp, shape)
            .clip(shape)
            .background(c.bar)
            .border(1.dp, c.accent.copy(alpha = if (urgent) 0.9f else 0.45f), shape)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TimerRing(progress, urgent)
            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                Text(
                    (t.label + if (t.watchOnly) " · SOLO WATCH" else "").uppercase(),
                    color = c.muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "%02d:%02d".format(t.leftSec / 60, t.leftSec % 60),
                    color = if (urgent) c.accent else c.accent2,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                    style = Tabular
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PizzaButton("−15s", { vm.adjustTimer(-15) }, Btn.Ghost, compact = true, fill = true, modifier = Modifier.weight(1f), accessibilityLabel = "Riduci timer di 15 secondi (−15s)")
            PizzaButton("+15s", { vm.adjustTimer(15) }, Btn.Ghost, compact = true, fill = true, modifier = Modifier.weight(1f), accessibilityLabel = "Aumenta timer di 15 secondi (+15s)")
            PizzaButton(if (t.watchOnly) "Watch ON" else "Watch", { vm.toggleWatch() }, Btn.Ghost, compact = true, fill = true, modifier = Modifier.weight(1.3f), accessibilityLabel = if (t.watchOnly) "Watch ON: solo orologio attivo" else "Watch: solo orologio disattivato")
            PizzaButton("Stop", { vm.stopTimer() }, Btn.Danger, compact = true, fill = true, modifier = Modifier.weight(1f), accessibilityLabel = "Stop timer")
        }
    }
}

@Composable
private fun TimerRing(progress: Float, urgent: Boolean) {
    val c = LocalPizzaColors.current
    val color = if (urgent) c.accent else c.accent2
    Canvas(Modifier.size(42.dp)) {
        val stroke = 4.dp.toPx()
        val top = Offset(stroke / 2, stroke / 2)
        val arc = Size(size.width - stroke, size.height - stroke)
        drawArc(c.line, 0f, 360f, false, top, arc, style = Stroke(stroke, cap = StrokeCap.Round))
        drawArc(color, -90f, 360f * progress.coerceIn(0f, 1f), false, top, arc, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

@Composable
fun PizzaCard(
    modifier: Modifier = Modifier,
    hero: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalPizzaColors.current
    Column(
        modifier
            .fillMaxWidth()
            .then(if (hero) Modifier.shadow(12.dp, CardShape, spotColor = Color.Black.copy(alpha = 0.45f)) else Modifier)
            .clip(CardShape)
            .background(c.card)
            .border(
                if (c.highContrast) 2.dp else 1.dp,
                if (hero) c.accent.copy(alpha = 0.45f) else c.line,
                CardShape
            )
            .padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

@Composable
fun CardTitle(text: String) {
    Text(
        text,
        color = LocalPizzaColors.current.fg,
        fontSize = 17.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.2).sp
    )
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = LocalPizzaColors.current.muted, fontSize = 13.sp, lineHeight = 18.sp)
}

@Composable
fun GroupTitle(text: String) {
    Text(
        text,
        color = LocalPizzaColors.current.fg,
        fontSize = 16.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.padding(start = 2.dp, top = 6.dp)
    )
}

@Composable
fun Badge(text: String) {
    val c = LocalPizzaColors.current
    Text(
        text,
        color = c.accent2,
        fontSize = 12.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier
            .background(c.accent2.copy(alpha = 0.18f), PillShape)
            .padding(horizontal = 9.dp, vertical = 3.dp)
    )
}

enum class Btn { Primary, Secondary, Ghost, Danger }

@Composable
fun PizzaButton(
    text: String,
    onClick: () -> Unit,
    kind: Btn = Btn.Secondary,
    compact: Boolean = false,
    fill: Boolean = false,
    modifier: Modifier = Modifier,
    brandPrimary: Boolean = false,
    accessibilityLabel: String? = null,
    enabled: Boolean = true
) {
    val c = LocalPizzaColors.current
    val bg = when {
        kind == Btn.Primary && c.highContrast -> SolidColor(c.fg)
        kind == Btn.Primary && brandPrimary -> SolidColor(BrandAmberFill)
        kind == Btn.Primary -> Brush.linearGradient(listOf(PrimaryRedStart, PrimaryRedEnd))
        kind == Btn.Secondary -> SolidColor(c.inset)
        else -> SolidColor(Color.Transparent)
    }
    val fg = when (kind) {
        Btn.Primary -> when {
            c.highContrast -> c.onAccent
            brandPrimary -> BrandAmberInk
            else -> Color.White
        }
        Btn.Danger -> c.warn
        Btn.Ghost -> c.muted
        Btn.Secondary -> c.fg
    }
    val border = when (kind) {
        Btn.Primary -> Color.Transparent
        Btn.Danger -> c.warn.copy(alpha = 0.4f)
        else -> c.line
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .then(if (fill) Modifier.fillMaxWidth() else Modifier)
                .then(
                    if (kind == Btn.Primary && !c.highContrast)
                        Modifier.shadow(6.dp, BtnShape, spotColor = c.accent.copy(alpha = 0.35f))
                    else Modifier
                )
                .clip(BtnShape)
                .background(bg)
                .border(1.dp, border, BtnShape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .then(if (accessibilityLabel != null) Modifier.semantics { contentDescription = accessibilityLabel } else Modifier)
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .padding(horizontal = if (compact) 8.dp else 14.dp, vertical = if (compact) 8.dp else 11.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text,
                color = fg,
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (compact) 12.sp else 14.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BtnRow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = { content() }
    )
}

@Composable
fun Pill(text: String, on: Boolean, onClick: () -> Unit) {
    val c = LocalPizzaColors.current
    Text(
        text,
        color = if (on) c.onAccent else c.fg,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier
            .then(if (on && !c.highContrast) Modifier.shadow(4.dp, PillShape, spotColor = c.accent.copy(alpha = 0.35f)) else Modifier)
            .clip(PillShape)
            .background(if (on) c.accent else c.card)
            .border(1.dp, if (on) c.accent else c.line, PillShape)
            .selectable(selected = on, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PillRow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) { content() }
}

@Composable
fun Segment(options: List<Pair<String, Boolean>>, onPick: (Int) -> Unit) {
    val c = LocalPizzaColors.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .clip(shape)
            .background(c.inset)
            .border(1.dp, c.line, shape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for ((i, pair) in options.withIndex()) {
            val (label, on) = pair
            val item = RoundedCornerShape(9.dp)
            Text(
                label,
                color = if (on) c.onAccent else c.muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(item)
                    .background(if (on) c.accent else Color.Transparent)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onPick(i) })
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
fun StyleTabs(style: String, onPick: (String) -> Unit) {
    val c = LocalPizzaColors.current
    val shape = RoundedCornerShape(14.dp)
    val options = listOf("napoletana" to "🍕 Tonda", "teglia" to "🟩 Teglia", "pala" to "🥖 Pala")
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card)
            .border(1.dp, c.line, shape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for ((id, label) in options) {
            val on = style == id
            val item = RoundedCornerShape(10.dp)
            Text(
                label,
                color = if (on) c.onAccent else c.muted,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(item)
                    .background(if (on) c.accent else Color.Transparent)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onPick(id) })
                    .heightIn(min = 48.dp)
                    .padding(vertical = 10.dp)
            )
        }
    }
}

@Composable
fun Stepper(label: String, value: String, minus: () -> Unit, plus: () -> Unit, warn: Boolean = false) {
    val c = LocalPizzaColors.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.inset)
            .border(1.dp, if (warn) c.warn.copy(alpha = 0.55f) else c.line, shape)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            label,
            color = c.muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StepBtn("−", "Riduci $label (−)", minus)
            Text(
                value,
                color = if (warn) c.warn else c.fg,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                style = Tabular,
                modifier = Modifier.weight(1f)
            )
            StepBtn("+", "Aumenta $label (+)", plus)
        }
    }
}

@Composable
private fun StepBtn(glyph: String, label: String, onClick: () -> Unit) {
    val c = LocalPizzaColors.current
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .size(48.dp)
            .clip(shape)
            .background(c.card)
            .border(1.dp, c.line, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Text(glyph, color = c.fg, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
    }
}

@Composable
fun StepGrid(cells: List<@Composable () -> Unit>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth < 340.dp || LocalDensity.current.fontScale > 1.15f) 1 else 2
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            for (row in cells.chunked(columns)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    row.forEach { cell -> Box(Modifier.weight(1f)) { cell() } }
                    if (row.size < columns) Box(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun DoseChip(label: String, value: String, on: Boolean, highlight: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = LocalPizzaColors.current
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .clip(shape)
            .background(if (on) c.ok.copy(alpha = 0.14f) else c.inset)
            .border(1.dp, if (on) c.ok.copy(alpha = 0.7f) else c.line, shape)
            .toggleable(value = on, enabled = enabled, role = Role.Checkbox, onValueChange = { onClick() })
            .heightIn(min = 48.dp)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            (if (on) "✓ " else "") + label.uppercase(),
            color = c.muted,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            value,
            color = when {
                on -> c.ok
                highlight -> c.accent2
                else -> c.fg
            },
            fontWeight = FontWeight.Black,
            fontSize = 14.sp,
            style = Tabular,
            maxLines = 1
        )
    }
}

@Composable
fun Kpi(label: String, value: String, hint: String, accent: Boolean = false, modifier: Modifier = Modifier) {
    val c = LocalPizzaColors.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .background(c.inset)
            .border(1.dp, c.line, shape)
            .padding(12.dp)
    ) {
        Text(label.uppercase(), color = c.muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
        Text(
            value,
            color = if (accent) c.accent2 else c.fg,
            fontSize = 22.sp,
            fontWeight = FontWeight.Black,
            style = Tabular,
            modifier = Modifier.padding(top = 2.dp)
        )
        Text(hint, color = c.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
fun StatBox(label: String, value: String, modifier: Modifier = Modifier) {
    val c = LocalPizzaColors.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .clip(shape)
            .background(c.inset)
            .border(1.dp, c.line, shape)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = c.muted, fontSize = 11.sp, maxLines = 1)
        Text(value, color = c.fg, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, style = Tabular, maxLines = 1)
    }
}

@Composable
fun Notice(text: String, ok: Boolean = true) {
    if (text.isBlank()) return
    val c = LocalPizzaColors.current
    val color = if (ok) c.ok else c.warn
    Text(
        text,
        color = color,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    )
}

@Composable
fun PizzaField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    singleLine: Boolean = true,
    minLines: Int = 1,
    pill: Boolean = false
) {
    val c = LocalPizzaColors.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = if (pill) null else { { Text(label) } },
        placeholder = if (placeholder.isNotBlank() || pill) { { Text(if (pill) label else placeholder, color = c.muted) } } else null,
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        minLines = minLines,
        keyboardOptions = keyboardOptions,
        shape = if (pill) PillShape else RoundedCornerShape(12.dp),
        textStyle = TextStyle(color = c.fg, fontSize = 15.sp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = c.accent,
            unfocusedBorderColor = c.muted,
            focusedContainerColor = c.field,
            unfocusedContainerColor = c.field,
            cursorColor = c.accent,
            focusedLabelColor = c.muted,
            unfocusedLabelColor = c.muted,
            focusedTextColor = c.fg,
            unfocusedTextColor = c.fg
        )
    )
}

@Composable
fun SelectField(label: String, options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    val c = LocalPizzaColors.current
    var open by remember { mutableStateOf(false) }
    val current = options.find { it.first == selected }?.second ?: label
    val shape = RoundedCornerShape(12.dp)
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(c.field)
                .border(1.dp, c.line, shape)
                .clickable { open = true }
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(current, color = c.fg, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("▾", color = c.muted)
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.heightIn(max = 320.dp),
            containerColor = c.card,
            shape = RoundedCornerShape(14.dp)
        ) {
            for ((id, name) in options) {
                DropdownMenuItem(
                    text = { Text(name, color = if (id == selected) c.accent else c.fg, fontWeight = if (id == selected) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { open = false; onPick(id) }
                )
            }
        }
    }
}

@Composable
fun Stars(value: Int, onPick: ((Int) -> Unit)? = null, size: Int = 22, label: String = "Valutazione") {
    val amber = LocalPizzaColors.current.accent2
    Row(horizontalArrangement = Arrangement.spacedBy(1.dp),
        modifier = if (onPick == null) Modifier.semantics { contentDescription = "$label: $value su 5" } else Modifier) {
        for (i in 1..5) {
            if (onPick == null) Text(if (i <= value) "★" else "☆", color = amber, fontSize = size.sp)
            else Box(
                Modifier.size(48.dp)
                    .selectable(selected = i == value, role = Role.RadioButton, onClick = { onPick(i) })
                    .semantics { contentDescription = "$label: $i su 5" },
                contentAlignment = Alignment.Center
            ) { Text(if (i <= value) "★" else "☆", color = amber, fontSize = size.sp) }
        }
    }
}

@Composable
fun CheckBox(done: Boolean, modifier: Modifier = Modifier, label: String, onClick: () -> Unit) {
    val c = LocalPizzaColors.current
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier
            .size(48.dp)
            .toggleable(value = done, role = Role.Checkbox, onValueChange = { onClick() })
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(26.dp).clip(shape)
                .background(if (done) c.ok else Color.Transparent)
                .border(2.dp, if (done) c.ok else c.muted, shape),
            contentAlignment = Alignment.Center
        ) {
            if (done) {
                val mark = when {
                    c.highContrast -> c.bg
                    c.dark -> Color(0xFF0B0807)
                    else -> Color.White
                }
                Text("✓", color = mark, fontWeight = FontWeight.Black, fontSize = 14.sp)
            }
        }
    }
}

@Composable
fun Hairline() {
    Box(Modifier.fillMaxWidth().padding(vertical = 2.dp).height(1.dp).background(LocalPizzaColors.current.line))
}

fun struck(done: Boolean): TextDecoration? = if (done) TextDecoration.LineThrough else null
