package app.pizza.coach

import app.pizza.engine.Tray
import app.pizza.engine.validTrays
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

internal fun traysJson(trays: List<Tray>): JSONArray = JSONArray().apply {
    trays.forEach { put(JSONObject().put("round", it.round).put("width", it.width).put("depth", it.depth).put("density", it.density)) }
}
internal fun readTrays(array: JSONArray?): List<Tray> {
    if (array == null || array.length() !in 1..30) return emptyList()
    val trays = (0 until array.length()).map { i ->
        val row = array.optJSONObject(i) ?: return emptyList()
        Tray(row.optBoolean("round"), row.optInt("width"), row.optInt("depth"), row.optDouble("density"))
    }
    return trays.takeIf { it.validTrays() } ?: emptyList()
}

internal fun traySummary(trays: List<Tray>): String =
    "${trays.size} teglie · ${trays.sumOf { it.grams }} g · ${trays.joinToString(" + ") { "${it.grams} g" }}"

@Composable
private fun TrayPreview(index: Int, tray: Tray) {
    val c = LocalPizzaColors.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val shape = if (tray.round) CircleShape else RoundedCornerShape(6.dp)
        Box(Modifier.size(width = if (tray.round) 56.dp else 72.dp, height = 56.dp)
            .background(c.inset, shape).border(2.dp, c.accent2, shape))
        Column(Modifier.weight(1f)) {
            Muted("Teglia ${index + 1} · " + if (tray.round) "Rotonda" else "Rettangolare")
            Muted("${tray.dimensions} · ${fmt(tray.density)} g/cm²")
            Text("${tray.grams} g", color = c.fg, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
internal fun MixedTraysEditor(vm: PizzaViewModel) {
    val ui = vm.ui
    val applied = ui.dough.trays
    var editing by remember { mutableStateOf(false) }
    var confirmEqual by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var draft by remember(applied) { mutableStateOf(applied) }
    PizzaCard {
        CardTitle("Teglie multiple")
        Muted("Una sola infornata, misure diverse")
        if (applied.isNotEmpty()) Muted("Impasto applicato: " + traySummary(applied))
        if (failed) Notice(vm.persistenceNotice.ifBlank { "Teglie non applicate. Verifica e riprova." }, ok = false)
        if (!editing) {
            applied.forEachIndexed { index, tray -> TrayPreview(index, tray) }
            if (applied.isNotEmpty()) Text("Impasto totale: ${applied.sumOf { it.grams }} g",
                color = LocalPizzaColors.current.accent2, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            PizzaButton(if (applied.isEmpty()) "Configura teglie multiple" else "Modifica teglie", {
                draft = applied.ifEmpty { listOf(Tray(false, ui.tegliaW, ui.tegliaD, 0.60), Tray(true, 30, 30, 0.60)) }
                editing = true
                confirmEqual = false
                failed = false
            }, Btn.Secondary)
            if (applied.isNotEmpty()) {
                if (!confirmEqual) PizzaButton("Torna alle teglie uguali", { confirmEqual = true; failed = false }, Btn.Ghost)
                else {
                    Muted("Ripristinare le misure e il numero di teglie uguali precedenti? Le dosi cambieranno.")
                    PizzaButton("Conferma teglie uguali", {
                        if (vm.applyTrays(emptyList())) { confirmEqual = false; failed = false }
                        else failed = true
                    }, Btn.Primary)
                    PizzaButton("Annulla", { confirmEqual = false; failed = false }, Btn.Ghost)
                }
            }
        } else {
            draft.forEachIndexed { index, tray ->
                fun replace(value: Tray) { draft = draft.toMutableList().apply { set(index, value) } }
                TrayPreview(index, tray)
                PillRow {
                    Pill("Rettangolare", !tray.round) { replace(tray.copy(round = false)) }
                    Pill("Rotonda", tray.round) { replace(tray.copy(round = true)) }
                }
                val cells = mutableListOf<@Composable () -> Unit>()
                cells += { Stepper(if (tray.round) "Diametro" else "Larghezza", "${tray.width} cm", { replace(tray.copy(width = (tray.width - 1).coerceAtLeast(15))) }, { replace(tray.copy(width = (tray.width + 1).coerceAtMost(70))) }) }
                if (!tray.round) cells += { Stepper("Profondità", "${tray.depth} cm", { replace(tray.copy(depth = (tray.depth - 1).coerceAtLeast(15))) }, { replace(tray.copy(depth = (tray.depth + 1).coerceAtMost(70))) }) }
                cells += { Stepper("Densità", "${fmt(tray.density)} g/cm²", { replace(tray.copy(density = ((kotlin.math.round(tray.density * 100) - 5) / 100).coerceAtLeast(0.45))) }, { replace(tray.copy(density = ((kotlin.math.round(tray.density * 100) + 5) / 100).coerceAtMost(0.90))) }) }
                StepGrid(cells)
                if (draft.size > 1) PizzaButton("Elimina teglia ${index + 1}", { draft = draft.filterIndexed { idx, _ -> idx != index } }, Btn.Danger, compact = true)
            }
            Text("Impasto totale: ${draft.sumOf { it.grams }} g", color = LocalPizzaColors.current.accent2,
                fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            if (draft.size < 30) PizzaButton("+ Aggiungi teglia", { draft = draft + Tray(false, 40, 30, 0.60) }, Btn.Secondary)
            PizzaButton("Usa queste teglie", {
                if (vm.applyTrays(draft)) { editing = false; failed = false }
                else failed = true
            }, Btn.Primary, modifier = Modifier.testTag("apply-mixed-trays"))
            PizzaButton("Annulla", { draft = applied; editing = false; failed = false }, Btn.Ghost)
        }
    }
}
