package app.pizza.coach

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pizza.engine.PizzaMath
import kotlin.math.abs

@Composable
fun ImpastoScreen(vm: PizzaViewModel) {
    val ui = vm.ui
    val d = ui.dough
    val warns = warnKeys(ui.warnings)
    var focusOpen by rememberSaveable { mutableStateOf(false) }
    val focusPlan = ui.preparationIngredients()
    val focusSupported = ui.preparationSupported()
    val focusYeast = focusPlan.firstOrNull { it.key == "yeast" }
    if (focusOpen && focusSupported) PreparationFocusDialog(vm) { focusOpen = false }
    ScreenColumn {
        StyleTabs(ui.style) { vm.setStyle(it) }
        if (ui.style == "napoletana") {
            PillRow {
                for (p in PizzaMath.PRESETS) {
                    Pill(p.name, ui.presetId == p.id) { vm.applyPreset(p.id) }
                }
            }
            Muted(PizzaMath.PRESETS.find { it.id == ui.presetId }?.sub ?: "")
        }
        if (ui.presetsCustom.isNotEmpty()) {
            PillRow {
                for ((id, name, on) in ui.presetsCustom) {
                    Pill("⭐ $name", on) { vm.loadPreset(id) }
                    Pill("×", false) { vm.deletePreset(id) }
                }
            }
        }
        PizzaCard(hero = true) {
            Text(
                "DOSI IMPASTO · ${d.totalWeight} G",
                color = LocalPizzaColors.current.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Segment(
                listOf("LBF" to (ui.yeastMode == "lbf"), "LSA" to (ui.yeastMode == "lsa"), "LSI" to (ui.yeastMode == "lsi"))
            ) { i -> vm.setYeast(listOf("lbf", "lsa", "lsi")[i]) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DoseChip("Farina", "${d.flour} g", "flour" in vm.weighed, false, { vm.toggleWeigh("flour") }, Modifier.weight(1f))
                DoseChip("Acqua", "${d.water} g", "water" in vm.weighed, false, { vm.toggleWeigh("water") }, Modifier.weight(1f))
                DoseChip("Sale", "${fmt(d.salt)} g", "salt" in vm.weighed, false, { vm.toggleWeigh("salt") }, Modifier.weight(1f))
                DoseChip(ui.yeastCode, "${fmt(focusYeast?.grams ?: ui.yeastG)} g", "yeast" in vm.weighed, true,
                    { vm.toggleWeigh("yeast") }, Modifier.weight(1f), enabled = focusSupported)
            }
            if (focusSupported) {
                PizzaButton("Focus · Pesa ingredienti", { focusOpen = true }, Btn.Primary, fill = true,
                    modifier = Modifier.fillMaxWidth().testTag("preparation-focus-entry"))
            } else {
                Notice("Focus non disponibile con prefermento e LSA: le dosi LSA delle singole fasi non sono calcolate. Seleziona LBF o LSI per usare il Focus.", ok = false)
            }
            vm.weighNotice?.let { Notice(it, ok = false) }
            if (focusPlan.any { it.key in vm.weighed })
                Muted("${focusPlan.count { it.key in vm.weighed }} di ${focusPlan.size} ingredienti pesati")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Muted(
                    (if (d.preferment != null && focusYeast != null) focusYeast.name + " · " + focusYeast.detail
                     else "${ui.yeastCode} (${ui.yeastName}) · ${ui.yeastAlt}") + if (d.oil > 0) " · Olio ${fmt(d.oil)}g" else "",
                    Modifier.weight(1f).padding(end = 8.dp)
                )
                if (d.trays.isEmpty()) PizzaButton("🔗 Link", { vm.shareRecipe() }, Btn.Ghost, compact = true)
                else Muted("Link non disponibile per teglie diverse", Modifier.weight(1f))
            }
        }
        if (ui.style == "teglia") MixedTraysEditor(vm)
        PizzaCard {
            CardTitle("Parametri " + when (ui.style) {
                "teglia" -> "Teglia"
                "pala" -> "Pala Romana"
                else -> "Napoletana"
            })
            val cells = mutableListOf<@Composable () -> Unit>()
            if (ui.style == "teglia" && d.trays.isEmpty()) {
                cells += { Stepper("Larghezza teglia", "${ui.tegliaW} cm", { vm.step("_tegliaW", -2.0) }, { vm.step("_tegliaW", 2.0) }) }
                cells += { Stepper("Profondità teglia", "${ui.tegliaD} cm", { vm.step("_tegliaD", -2.0) }, { vm.step("_tegliaD", 2.0) }) }
            } else if (ui.style == "pala") {
                cells += { Stepper("Lunghezza pala", "${ui.palaL} cm", { vm.step("_palaL", -2.0) }, { vm.step("_palaL", 2.0) }) }
                cells += { Stepper("Larghezza pala", "${ui.palaW} cm", { vm.step("_palaW", -2.0) }, { vm.step("_palaW", 2.0) }) }
            }
            val unit = if (ui.style == "teglia") "Numero teglie" else if (ui.style == "pala") "Numero pale" else "Panetti"
            if (d.trays.isEmpty()) cells += { Stepper(unit, "${d.balls}", { vm.step("balls", -1.0) }, { vm.step("balls", 1.0) }) }
            if (ui.style == "teglia" && d.trays.isEmpty()) cells += { Stepper("Spessore", fmt(ui.tegliaDensity), { vm.step("_tegliaDens", -0.05) }, { vm.step("_tegliaDens", 0.05) }) }
            else if (ui.style == "pala") cells += { Stepper("Spessore", fmt(ui.palaDensity), { vm.step("_palaDens", -0.05) }, { vm.step("_palaDens", 0.05) }) }
            else if (ui.style != "teglia") cells += { Stepper("Peso panetto", "${d.ballWeight} g", { vm.step("ballWeight", -5.0) }, { vm.step("ballWeight", 5.0) }) }
            cells += { Stepper("Idratazione", "${fmt(d.hydration)} %", { vm.step("hydration", -1.0) }, { vm.step("hydration", 1.0) }, "hydration" in warns) }
            cells += { Stepper("Sale", "${fmt(d.saltPct)} %", { vm.step("saltPct", -0.1) }, { vm.step("saltPct", 0.1) }, "salt" in warns) }
            cells += { Stepper("Liev. TA", "${fmt(d.taHours)} h", { vm.step("taHours", -1.0) }, { vm.step("taHours", 1.0) }) }
            cells += { Stepper("TA °C", "${fmt(d.ambientC)} °", { vm.step("ambientC", -0.5) }, { vm.step("ambientC", 0.5) }, "ambient" in warns) }
            cells += { Stepper("Frigo (4 °C)", "${fmt(d.tcHours)} h", { vm.step("tcHours", -2.0) }, { vm.step("tcHours", 2.0) }) }
            cells += { Stepper("Olio EVO", "${fmt(d.oilPct)} %", { vm.step("oilPct", -0.5) }, { vm.step("oilPct", 0.5) }) }
            StepGrid(cells)
            if (d.trays.isNotEmpty()) Muted(traySummary(d.trays))
            else if (ui.style != "napoletana") Muted("Peso calcolato: ${d.ballWeight} g / " + if (ui.style == "teglia") "teglia" else "pala")
            for (w in ui.warnings) Notice(w, ok = false)
            BtnRow {
                PizzaButton("Pianifica Timeline ⏱", { vm.selectTab(Tab.TIMELINE) }, Btn.Primary)
                PizzaButton("⭐ Salva preset", { vm.askPreset = true }, Btn.Secondary)
                PizzaButton("Diario 📖", { vm.selectTab(Tab.DIARIO) }, Btn.Secondary)
            }
        }
        MeteoCard(vm, quiet = true)
        d.preferment?.let { pf ->
            PizzaCard {
                CardTitle(if (pf.type == PizzaMath.PrefType.BIGA) "Prefermento · Biga 45%" else "Prefermento · Poolish 100%")
                Badge("${fmt(pf.pct)}%")
                Muted("${pf.flour} g farina · ${pf.water} g acqua · ${fmt(pf.freshYeastG)} g lievito fresco")
                Muted("Chiusura: +${pf.closeFlour} g farina · +${pf.closeWater} g acqua · ${fmt(d.salt)} g sale" + if (pf.closeFreshYeastG > 0) " · +${fmt(pf.closeFreshYeastG)} g lievito" else "")
            }
        }
        PizzaCard {
            CardTitle(if (ui.mixer) "Planetaria e temp. acqua" else "Impasto a mano")
            Segment(listOf("Planetaria" to ui.mixer, "A mano" to !ui.mixer)) { vm.setMixer(it == 0) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Kpi("Acqua consigliata", "${fmt(ui.water.waterC)} °C", "Chiusura ${fmt(ui.targetC)} °C", accent = true, modifier = Modifier.weight(1f))
                Kpi("Ghiaccio", "${ui.water.iceG} g", if (ui.water.iceG > 0) "Il resto in acqua fredda" else "Non necessario", modifier = Modifier.weight(1f))
            }
            StepGrid(listOf(
                { Stepper("Temp. farina", "${fmt(ui.flourC)} °C", { vm.step("_flourC", -0.5) }, { vm.step("_flourC", 0.5) }) },
                { Stepper("Chiusura target", "${fmt(ui.targetC)} °C", { vm.step("_targetC", -0.5) }, { vm.step("_targetC", 0.5) }) }
            ))
            Muted(ui.water.advice)
            Text("Passaggi " + if (ui.mixer) "in planetaria" else "a mano", color = LocalPizzaColors.current.accent2, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            for (ms in ui.mixerSteps) {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(ms.phase, fontWeight = FontWeight.ExtraBold, color = LocalPizzaColors.current.fg)
                            Badge(ms.speed)
                        }
                        Muted(ms.detail)
                    }
                    PizzaButton("▶ ${ms.timerSec / 60}m", { vm.startTimer(ms.timerSec, ms.phase) }, Btn.Secondary, compact = true)
                }
            }
        }
        PizzaCard {
            CardTitle("Farina e blend")
            Muted("Consigliata ${d.recommendedW}")
            FlourCatalogButton(vm)
            SelectField(
                "Farina",
                listOf("custom" to "Personalizzata (W manuale)") + PizzaMath.FLOUR_CATALOG.map { it.id to it.name },
                ui.flour1Id,
                { vm.setFlour(it) }
            )
            StepGrid(listOf(
                { Stepper("Quota farina 1", "${d.blend.f1Pct} %", { vm.step("flour1Pct", -5.0) }, { vm.step("flour1Pct", 5.0) }) },
                { Stepper("Forza W farina 1", "${d.blend.f1W} W", { vm.step("flour1W", -10.0) }, { vm.step("flour1W", 10.0) }) }
            ))
            ui.gfNote?.let { note ->
                Notice(note, ok = true)
                if (ui.gfHydro != null && ui.gfOil != null) {
                    PizzaButton("Applica idro ${fmt(ui.gfHydro)}% + olio ${fmt(ui.gfOil)}%", { vm.applyGf() }, Btn.Secondary)
                }
            }
            ui.flourWarn?.let { Notice(it, ok = false) }
            if (d.blend.f2Pct > 0) Muted("${d.blend.f1G} g ${d.blend.f1Name} + ${d.blend.f2G} g ${d.blend.f2Name} → W medio ${d.blend.avgW}")
            else Muted("100% ${d.blend.f1Name} (${d.flour} g · W ${d.blend.f1W})")
        }
        PizzaCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                CardTitle(if (d.trays.isEmpty()) "Valori per pizza" else "Valori medi per teglia")
                PizzaButton("📋 Copia", { vm.copyMacros() }, Btn.Ghost, compact = true)
            }
            SelectField(
                "Condimento",
                PizzaMath.toppingIds().map { it to PizzaMath.toppingLabel(it) },
                ui.nutrTopping
            ) { vm.setTopping(it) }
            val n = ui.nutrition.perPizza
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatBox("Kcal", "${n.kcal}", Modifier.weight(1f))
                StatBox("Carbo", "${n.carbs} g", Modifier.weight(1f))
                StatBox("Prot", "${n.protein} g", Modifier.weight(1f))
                StatBox("Grassi", "${n.fat} g", Modifier.weight(1f))
            }
            Muted("Solo impasto: ${ui.nutrition.doughOnly.kcal} kcal")
        }
        PizzaCard {
            CardTitle("Confronto impasti")
            Muted("Attuale vs ${ui.compareName}. Preset riscalato allo stesso peso totale (${d.totalWeight} g).")
            SelectField("Confronta con", PizzaMath.PRESETS.map { it.id to it.name }, ui.compareId) { vm.setCompare(it) }
            val b = ui.compareDough
            val c = ui.compareDiff
            CompareTable(
                ui.compareName,
                listOf(
                    CompareLine("Idratazione", "${fmt(d.hydration)}%", "${fmt(b.hydration)}%", c.hydration, "%"),
                    CompareLine("Farina", "${d.flour} g", "${b.flour} g", c.flour.toDouble(), "g"),
                    CompareLine("Acqua", "${d.water} g", "${b.water} g", c.water.toDouble(), "g"),
                    CompareLine("Lievito LBF", "${fmt(d.freshYeastG)} g", "${fmt(b.freshYeastG)} g", c.freshYeastG, "g"),
                    CompareLine("Ore", "${fmt(d.totalHours)} h", "${fmt(b.totalHours)} h", c.totalHours, "h")
                )
            )
        }
        PizzaCard {
            CardTitle("Correggi impasto al volo")
            Muted("Ti è scappato un ingrediente sulla bilancia? Ribilancia senza perdere le percentuali.")
            PillRow {
                Pill("Troppa acqua", ui.rescueType == "water") { vm.setRescueType("water") }
                Pill("Troppa farina", ui.rescueType == "flour") { vm.setRescueType("flour") }
                Pill("Troppo sale", ui.rescueType == "salt") { vm.setRescueType("salt") }
            }
            val stepG = if (ui.rescueType == "salt") 1.0 else 5.0
            Stepper("Grammi in eccesso", "${fmt(ui.rescueG)} g", { vm.step("_rescueG", -stepG) }, { vm.step("_rescueG", stepG) })
            Kpi("Nuovo totale", "${ui.rescueTotal} g", "Stesso rapporto degli ingredienti")
            Notice(ui.rescueSummary)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun TimelineScreen(vm: PizzaViewModel) {
    val ui = vm.ui
    var bake by remember(ui.bakeAt) { mutableStateOf(ui.bakeAt) }
    // A single selection, shared by the focus card and the checklist.
    // Order is the displayed recipe order, not the clock or last tap.
    val nextPhase = ui.timeline.firstOrNull { it.id !in ui.done }
    val focusKey = nextPhase?.id ?: if (ui.timeline.isEmpty()) "empty" else "complete"
    var focusConfirmation by remember { mutableStateOf(0) }
    var pulseTarget by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(focusKey, vm.persistenceNotice) {
        if (pulseTarget != focusKey || vm.persistenceNotice.isNotBlank()) pulseTarget = null
    }

    fun togglePhase(id: String): Boolean {
        val before = id in vm.ui.done
        val previousNext = vm.ui.timeline.firstOrNull { it.id !in vm.ui.done }?.id
        vm.toggleStep(id)
        val confirmed = confirmedPhase(before, id in vm.ui.done, vm.persistenceNotice.isBlank())
        val followingNext = vm.ui.timeline.firstOrNull { it.id !in vm.ui.done }?.id
        // Explicit successful completion of the current phase only. Reopen,
        // replan, undo, out-of-order checklist taps and failed saves do not pulse.
        if (confirmed && previousNext == id && followingNext != id) {
            focusConfirmation++
            pulseTarget = followingNext ?: "complete"
        } else {
            pulseTarget = null
        }
        return confirmed
    }

    ScreenColumn {
        PizzaCard(
            modifier = Modifier.testTag("timeline-focus-$focusKey"),
            hero = true
        ) {
            Column(
                Modifier.fillMaxWidth().completionHighlight(
                    if (pulseTarget == focusKey && vm.persistenceNotice.isBlank()) focusConfirmation else 0
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when {
                    nextPhase != null -> {
                        CardTitle("Prossima fase da completare")
                        Text(nextPhase.title, color = LocalPizzaColors.current.fg,
                            fontWeight = FontWeight.ExtraBold, fontSize = 23.sp)
                        Text(WidgetPlan.formatWhen(nextPhase.atMs), color = LocalPizzaColors.current.accent2,
                            fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Muted(nextPhase.detail)
                        PizzaButton(
                            "Segna come fatta",
                            {
                                // A stale event from an already-completed card
                                // must never undo a spunta or skip another phase.
                                if (vm.ui.timeline.firstOrNull { it.id !in vm.ui.done }?.id == nextPhase.id)
                                    togglePhase(nextPhase.id)
                            },
                            Btn.Primary,
                            fill = true,
                            accessibilityLabel = "Segna come fatta: ${nextPhase.title}"
                        )
                        Muted("Le fasi successive restano pianificate.")
                    }
                    ui.timeline.isNotEmpty() -> {
                        CardTitle("Stato della timeline")
                        if (vm.persistenceNotice.isBlank()) Notice("Tutte le fasi sono spuntate.")
                        else Muted("Tutte le fasi sono spuntate in memoria; verifica il salvataggio.")
                    }
                    else -> {
                        CardTitle("Timeline intelligente")
                        Muted("Nessuna fase pianificata. Imposta la prima infornata qui sotto.")
                    }
                }
            }
        }
        PizzaCard {
            CardTitle("Timeline intelligente")
            Muted("Modifica la prima infornata per ripianificare le fasi ancora da fare. Le spunte, le dosi e i timer già avviati non cambiano.")
            PizzaField(bake, { bake = it }, "Prima infornata · AAAA-MM-GGTHH:mm", singleLine = true)
            BtnRow {
                PizzaButton("−30 min", { vm.shiftBake(-30) }, Btn.Secondary)
                PizzaButton("+30 min", { vm.shiftBake(30) }, Btn.Secondary)
                PizzaButton("+1 ora", { vm.shiftBake(60) }, Btn.Secondary)
            }
            BtnRow {
                PizzaButton("Ricalcola", { vm.setBakeAt(bake) }, Btn.Primary)
                PizzaButton(if (ui.timelineAlarms) "🔔 Aggiorna notifiche" else "🔔 Attiva notifiche", { vm.scheduleAlarms() }, Btn.Secondary)
                PizzaButton("Azzera spunte", { vm.resetSteps() }, Btn.Ghost)
            }
            if (vm.notice.isNotBlank() && vm.noticeScope.isEmpty()) Notice(vm.notice)
        }
        MeteoCard(vm, quiet = false)
        PizzaCard {
            CardTitle("Tabella di marcia · ricetta ${fmt(ui.dough.totalHours)} h")
            val mixAt = ui.timeline.firstOrNull { it.id == "mix" }?.atMs
            val bakeAt = ui.timeline.firstOrNull { it.id == "bake" }?.atMs
            if (mixAt != null && bakeAt != null && bakeAt >= mixAt) Muted("Intervallo impasto → infornata: ${fmt((bakeAt-mixAt)/3600_000.0)} h")
            if (ui.timelineNote.isNotBlank()) Notice(ui.timelineNote)
            val nextPhaseId = nextPhase?.id
            for ((index, st) in ui.timeline.withIndex()) key(st.id) {
                var confirmation by remember { mutableStateOf(0) }
                val done = st.id in ui.done
                if (index > 0) Hairline()
                Row(
                    Modifier.fillMaxWidth().testTag("timeline-row-${st.id}")
                        .completionHighlight(if (done) confirmation else 0).padding(vertical = 6.dp)
                ) {
                    CheckBox(done, Modifier.testTag("phase-${st.id}"), label = "Fase: ${st.title}") {
                        if (togglePhase(st.id)) confirmation++
                    }
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        if (st.id == nextPhaseId) {
                            Badge("Prossima fase")
                            Spacer(Modifier.height(4.dp))
                        }
                        Text(
                            WidgetPlan.formatWhen(st.atMs) + if (done) (if (st.id in ui.doneStepAt) " · Confermata" else " · Pianificata") else "",
                            color = LocalPizzaColors.current.accent2,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                        Text(
                            st.title,
                            color = if (done) LocalPizzaColors.current.muted else LocalPizzaColors.current.fg,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            textDecoration = struck(done)
                        )
                        Text(
                            st.detail,
                            color = LocalPizzaColors.current.muted,
                            fontSize = 13.sp,
                            textDecoration = struck(done)
                        )
                        st.timerSec?.let { sec ->
                            Spacer(Modifier.height(6.dp))
                            PizzaButton(
                                if (sec >= 60) "▶ Avvia timer (${sec / 60} min)" else "▶ Avvia timer (${sec}s)",
                                { vm.startTimer(sec, st.title) },
                                Btn.Secondary,
                                compact = true
                            )
                        }
                    }
                }
            }
        }
        PizzaCard {
            CardTitle("Registro temperature")
            Muted("Annota le temperature reali per capire perché una lievitazione è andata diversamente.")
            StepGrid(listOf(
                { TempField("Ambiente impasto (°C)", ui.temp["mixAmb"].orEmpty()) { vm.setTemp("mixAmb", it) } },
                { TempField("Chiusura impasto (°C)", ui.temp["mixClose"].orEmpty()) { vm.setTemp("mixClose", it) } },
                { TempField("Ambiente staglio (°C)", ui.temp["ballAmb"].orEmpty()) { vm.setTemp("ballAmb", it) } },
                { TempField("Platea forno (°C)", ui.temp["ovenC"].orEmpty()) { vm.setTemp("ovenC", it) } }
            ))
        }
        PizzaCard {
            CardTitle("Timer multipli in parallelo")
            Muted("Impasto, pieghe, staglio e appretto possono correre insieme.")
            BtnRow {
                PizzaButton("🥣 Impasto 15m", { vm.addMulti(900, "Impasto") }, Btn.Secondary)
                PizzaButton("🔄 Pieghe 20m", { vm.addMulti(1200, "Pieghe") }, Btn.Secondary)
                PizzaButton("✂️ Staglio 10m", { vm.addMulti(600, "Staglio") }, Btn.Secondary)
                PizzaButton("⏳ Appretto 1h", { vm.addMulti(3600, "Appretto") }, Btn.Secondary)
            }
            if (ui.extra.isEmpty()) Muted("Nessun timer parallelo attivo.")
            for (t in ui.extra) key(t.id) {
                val edge = remember { CompletionEdge() }
                var completion by remember { mutableStateOf(0) }
                LaunchedEffect(t.done) { if (edge.observe(t.done)) completion++ }
                Hairline()
                Row(Modifier.fillMaxWidth().completionHighlight(completion).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t.label, fontWeight = FontWeight.ExtraBold, color = LocalPizzaColors.current.fg, textDecoration = if (t.remainSec == 0) TextDecoration.LineThrough else null)
                        if (t.remainSec == 0) Text("Finito!", color = LocalPizzaColors.current.ok, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Text(
                        "%02d:%02d".format(t.remainSec / 60, t.remainSec % 60),
                        color = LocalPizzaColors.current.accent2,
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp
                    )
                    PizzaButton("×", { vm.deleteMulti(t.id) }, Btn.Ghost, compact = true, accessibilityLabel = "Elimina timer ${t.label} (×)")
                }
            }
        }
        PizzaCard {
            CardTitle("Timer rapidi forno e pieghe")
            Muted("Funzionano sul blocco schermo, nell’isola dinamica e in Solo Watch.")
            BtnRow {
                PizzaButton("🔥 60s", { vm.startTimer(60, "Cottura 480°C") }, Btn.Secondary)
                PizzaButton("🔥 80s", { vm.startTimer(80, "Cottura 450°C") }, Btn.Secondary)
                PizzaButton("🔥 90s", { vm.startTimer(90, "Cottura 430°C") }, Btn.Secondary)
                PizzaButton("🥣 Pieghe 20m", { vm.startTimer(1200, "Pieghe") }, Btn.Secondary)
            }
        }
    }
}

@Composable
fun SpesaScreen(vm: PizzaViewModel) {
    val ui = vm.ui
    ScreenColumn {
        PizzaCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                CardTitle("Gusti per la pizzata")
                Badge("${ui.shop.totalPizzas} / ${ui.dough.balls} " + if (ui.dough.trays.isNotEmpty()) "teglie" else "panetti")
            }
            StepGrid(PizzaMath.TOPPING_PRESETS.map { t ->
                val n = ui.shopCounts[t.id] ?: 0
                { Stepper("${t.emoji} ${t.name}", "$n", { vm.shopQty(t.id, -1) }, { vm.shopQty(t.id, 1) }) }
            })
        }
        PizzaCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                CardTitle("Lista spesa condimenti")
                PizzaButton("Reset spunte", { vm.shopClear() }, Btn.Ghost, compact = true)
            }
            if (ui.shop.items.isEmpty()) Muted("Seleziona almeno un gusto.")
            for (it in ui.shop.items) {
                val done = it.name in ui.shopChecked
                Hairline()
                Row(
                    Modifier.fillMaxWidth().toggleable(value = done, role = Role.Checkbox, onValueChange = { _ -> vm.shopCheck(it.name) }).heightIn(min = 48.dp).padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        (if (done) "✅  " else "⬜  ") + it.name,
                        color = if (done) LocalPizzaColors.current.muted else LocalPizzaColors.current.fg,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = if (done) TextDecoration.LineThrough else null,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Text("${it.qty} ${it.unit}", color = LocalPizzaColors.current.fg, fontWeight = FontWeight.ExtraBold)
                }
            }
            BtnRow {
                PizzaButton("Copia lista", { vm.copyShop() }, Btn.Secondary)
                PizzaButton("Invia su Telegram", { vm.shopTelegram() }, Btn.Secondary)
            }
            if (vm.notice.isNotBlank()) Notice(vm.notice)
        }
    }
}

@Composable
fun DiarioScreen(vm: PizzaViewModel) {
    val ui = vm.ui
    val draft = vm.draft
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ctx = vm.getApplication<android.app.Application>()
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@rememberLauncherForActivityResult
        vm.setPhoto(jpegDataUrl(bytes))
    }
    var section by rememberSaveable { mutableStateOf(0) }
    var showForm by rememberSaveable { mutableStateOf(draft.title.isNotBlank() || draft.note.isNotBlank() || draft.photo.isNotBlank()) }
    ScreenColumn {
        RecipeGalleryHeader(section) { section = it }
        if (section == 1) {
            PresetGallery(vm)
        } else {
            PizzaButton(if (showForm) "Chiudi registrazione" else "+ Nuova pizzata", { showForm = !showForm }, Btn.Primary, fill = true)
            if (showForm) {
                PizzaCard {
                    CardTitle("Registra pizzata")
                    Muted((if (ui.dough.trays.isNotEmpty()) traySummary(ui.dough.trays) else "${ui.dough.balls}×${ui.dough.ballWeight} g") + " · ${fmt(ui.dough.hydration)}% idro · ${fmt(ui.dough.totalHours)} h, solo sul telefono.")
                    PizzaField(draft.title, { vm.updateDraft(draft.copy(title = it)) }, "Titolo")
                    Text("Valutazione", color = LocalPizzaColors.current.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Stars(draft.rating, onPick = { vm.updateDraft(draft.copy(rating = it)) })
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SubRate("Cornicione", draft.crust, { vm.updateDraft(draft.copy(crust = it)) }, Modifier.fillMaxWidth())
                        SubRate("Cottura", draft.bake, { vm.updateDraft(draft.copy(bake = it)) }, Modifier.fillMaxWidth())
                        SubRate("Digeribilità", draft.digest, { vm.updateDraft(draft.copy(digest = it)) }, Modifier.fillMaxWidth())
                    }
                    PizzaField(draft.note, { vm.updateDraft(draft.copy(note = it)) }, "Note", singleLine = false, minLines = 2)
                    PizzaButton("Foto pizza", { picker.launch("image/*") }, Btn.Secondary)
                    Photo(draft.photo)
                    PizzaButton("Salva pizzata", { vm.saveDiary() }, Btn.Primary)
                    if (vm.notice.isNotBlank() && vm.tab == Tab.DIARIO) Notice(vm.notice, ok = !vm.diaryActionFailed && vm.persistenceNotice.isBlank())
                }
            }
            if (ui.diary.isNotEmpty()) {
                PizzaField(ui.diaryQuery, { vm.setQuery(it) }, "Cerca titolo, farina, idratazione o note", pill = true)
                PillRow {
                    val filters = listOf(
                        "all" to "Tutte (${ui.diary.size})",
                        "5" to "⭐ 5 stelle",
                        "4+" to "🔥 4+ stelle",
                        "napoletana" to "🍕 Napoletana",
                        "teglia" to "🟩 Teglia",
                        "pala" to "Pala romana"
                    )
                    for ((id, label) in filters) {
                        Pill(label, ui.diaryFilter == id) { vm.setDiaryFilter(id) }
                    }
                }
            }
            val visible = ui.diary.filter { it.index in ui.diaryVisible }
            if (ui.diary.isNotEmpty() && visible.isEmpty()) {
                PizzaCard { Muted("Nessuna pizzata trovata con questo filtro.") }
            }
            if (ui.diary.isEmpty()) {
                PizzaCard { Muted("Non hai ancora registrato pizzate. Aggiungi la prima con «Nuova pizzata».") }
            }
            // Bound decoded bitmaps even for large restored diaries. Filters still search the whole journal.
            var page by remember(ui.diaryFilter, ui.diaryQuery) { mutableStateOf(0) }
            val lastPage = (visible.size - 1).coerceAtLeast(0) / 8
            val shownPage = page.coerceAtMost(lastPage)
            for (row in visible.drop(shownPage * 8).take(8)) {
                key(row.index, row.title, row.dateLabel) { DiaryGalleryCard(row, vm) }
            }
            if (lastPage > 0) {
                Muted("Pagina ${shownPage + 1} di ${lastPage + 1}")
                BtnRow {
                    if (shownPage > 0) PizzaButton("Precedenti", { page = shownPage - 1 }, Btn.Secondary)
                    if (shownPage < lastPage) PizzaButton("Altre pizzate", { page = shownPage + 1 }, Btn.Secondary)
                }
            }
            DiaryInsightsCard(vm)
        }
    }
}

@Composable
fun AltroScreen(vm: PizzaViewModel) {
    val ui = vm.ui
    val ctx = LocalContext.current
    val act = ctx as Activity
    val fri = vm.fridayStatus()
    val isl = vm.islandStatus()
    val tg = vm.telegramStatus()
    var token by remember { mutableStateOf("") }
    var chat by remember(tg.chatId) { mutableStateOf(tg.chatId) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching { act.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
        vm.importBackup(text.orEmpty())
    }
    ScreenColumn {
        GroupTitle("App")
        PizzaCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Image(
                    painter = painterResource(R.drawable.ic_pizza_brand),
                    contentDescription = null,
                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp))
                )
                Column {
                    CardTitle("Aggiornamento app")
                    Muted("Versione installata")
                    Text("Android ${BuildConfig.VERSION_NAME} · Interfaccia $APP_VER",
                        color = LocalPizzaColors.current.fg, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
            when (vm.updateStatus) {
                UpdateStatus.IDLE -> Muted("Nessun controllo riuscito")
                UpdateStatus.CHECKING -> Muted("Controllo aggiornamenti…")
                UpdateStatus.CURRENT -> Notice("Sei già all’ultima versione")
                UpdateStatus.AVAILABLE -> vm.update?.let { Badge("Nuova versione ${it.latest} disponibile") }
                UpdateStatus.STALE -> Muted("Disponibilità da verificare: ultimo controllo non recente.")
                UpdateStatus.ERROR -> Notice("Controllo non riuscito. Riprova.", ok = false)
            }
            if (vm.updateStatus != UpdateStatus.AVAILABLE) vm.update?.let {
                Badge("Ultima versione rilevata: ${it.latest}")
            }
            vm.updateInstallError?.let { Notice(it, ok = false) }
            vm.updateNotice?.let { Muted(it) }
            vm.updateProgress?.let { Muted("Download… $it% · verifica integrità e firma prima dell’installazione") }
            PizzaButton("Controlla aggiornamenti", { vm.checkUpdate() }, Btn.Primary, fill = true, modifier = Modifier.fillMaxWidth(), brandPrimary = true, enabled = !vm.updateBusy)
            vm.update?.let {
                PizzaButton(if (vm.updateStatus == UpdateStatus.AVAILABLE) "Aggiorna" else "Verifica disponibilità",
                    { vm.openUpdateDialog() }, Btn.Primary, fill = true, modifier = Modifier.fillMaxWidth(), brandPrimary = true, enabled = !vm.updateBusy)
            }
            PizzaButton("Novità", { vm.openChangelog() }, Btn.Secondary, fill = true, modifier = Modifier.fillMaxWidth())
            SettingLine("Controllo automatico", "All’avvio e periodicamente (circa ogni 6 ore), senza download automatico.") {
                PizzaButton(if (vm.autoUpdateCheck) "Attivo" else "Spento",
                    { vm.setAutomaticUpdates(!vm.autoUpdateCheck) },
                    if (vm.autoUpdateCheck) Btn.Primary else Btn.Secondary, compact = true, enabled = !vm.updateBusy)
            }
            Muted(if (vm.updateLastSuccess > 0L) "Ultimo controllo riuscito · " +
                java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.ITALIAN).format(java.util.Date(vm.updateLastSuccess))
                else "Nessun controllo riuscito")
            if (!vm.updateNotificationsAllowed && vm.autoUpdateCheck) {
                Muted("Notifiche non consentite. Gli aggiornamenti restano visibili nell’app.")
                PizzaButton("Impostazioni notifiche aggiornamenti", {
                    ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                }, Btn.Secondary, compact = true)
            }
            Muted("Scarica solo versioni stabili di Pizza. Il file viene verificato prima dell’installazione; Android chiederà conferma.")
        }
        PlaceCard(vm)
        PizzaCard {
            CardTitle("Tema e schermo")
            Segment(listOf("Auto" to (ui.theme == "auto"), "Scuro" to (ui.theme == "dark"), "Chiaro" to (ui.theme == "light"))) {
                vm.setTheme(listOf("auto", "dark", "light")[it])
            }
            SettingLine("Schermo sempre acceso", "Utile mentre impasti o inforni.") {
                PizzaButton(if (ui.keepScreenOn) "Attivo" else "Spento", { vm.toggleKeepScreen() }, if (ui.keepScreenOn) Btn.Primary else Btn.Secondary, compact = true)
            }
            Text("Accessibilità testo", color = LocalPizzaColors.current.fg, fontWeight = FontWeight.ExtraBold)
            Muted("Dimensione caratteri e contrasto.")
            BtnRow {
                PizzaButton("Norm", { vm.setScale("normal") }, if (ui.textScale == "normal") Btn.Primary else Btn.Ghost, compact = true)
                PizzaButton("Grande", { vm.setScale("lg") }, if (ui.textScale == "lg") Btn.Primary else Btn.Ghost, compact = true)
                PizzaButton("XL", { vm.setScale("xl") }, if (ui.textScale == "xl") Btn.Primary else Btn.Ghost, compact = true)
                PizzaButton(if (ui.highContrast) "Contrasto ON" else "Contrasto", { vm.toggleContrast() }, if (ui.highContrast) Btn.Primary else Btn.Secondary, compact = true)
            }
        }
        PizzaCard {
            CardTitle("Notifiche, Solo Watch e isola")
            SettingLine("Solo Watch / silenzioso", "Muta il telefono a fine timer e notifica solo lo smartwatch.") {
                PizzaButton(if (ui.watchOnly) "Attivo" else "Spento", { vm.toggleWatch() }, if (ui.watchOnly) Btn.Primary else Btn.Secondary, compact = true)
            }
            SettingLine("Isola dinamica flottante", "Pillola del timer sopra le altre app.") {
                val on = isl.enabled && isl.permitted
                PizzaButton(if (on) "Attiva" else "Spenta", { vm.toggleIsland() }, if (on) Btn.Primary else Btn.Secondary, compact = true)
            }
            SettingLine("Promemoria del venerdì", "Ogni venerdì alle %02d:00 per impastare.".format(fri.hour)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PizzaButton("−1h", { vm.shiftFriday(-1) }, Btn.Ghost, compact = true)
                    PizzaButton("+1h", { vm.shiftFriday(1) }, Btn.Ghost, compact = true)
                    PizzaButton(if (fri.enabled) "Attivo" else "Spento", { vm.toggleFriday() }, if (fri.enabled) Btn.Primary else Btn.Secondary, compact = true)
                }
            }
            val lead = ui.fridgeLeadMin
            val notifOn = (ctx.getSystemService(NotificationManager::class.java))?.areNotificationsEnabled() != false
            SettingLine(
                "Togli l'impasto dal frigo",
                "Avviso sul telefono quando il piano passa dal frigo alla temperatura ambiente. Resta attivo a app chiusa e dopo un riavvio, e si sposta o si annulla se cambi il piano."
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PizzaButton("−15 min", { vm.shiftFridgeLead(-15) }, Btn.Ghost, compact = true)
                    PizzaButton("+15 min", { vm.shiftFridgeLead(15) }, Btn.Ghost, compact = true)
                    PizzaButton(if (ui.fridgeNotify) "Attivo" else "Spento", { vm.toggleFridgeNotify() }, if (ui.fridgeNotify) Btn.Primary else Btn.Secondary, compact = true)
                }
                Muted(if (lead <= 0) "All'orario esatto, senza anticipo." else "Anticipo di $lead minuti.")
                if (!notifOn) {
                    Muted("Permesso notifiche disattivato: abilitalo per ricevere l'avviso.")
                    PizzaButton("Impostazioni notifiche", {
                        ctx.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                        )
                    }, Btn.Secondary, compact = true)
                }
            }
        }
        PizzaCard {
            CardTitle("Telegram diretto")
            Muted(if (tg.configured) "Attivo · Chat ID ${tg.chatId}" else "Il token del bot resta solo sul telefono.")
            PizzaField(token, { token = it }, "Bot token", placeholder = if (tg.hasToken) "Token salvato" else "123456789:AAH...", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            PizzaField(chat, { chat = it }, "Chat ID", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            BtnRow {
                PizzaButton("Salva", { vm.saveTelegram(token, chat) }, Btn.Primary)
                PizzaButton("Rileva Chat ID", { vm.detectTelegram(token) }, Btn.Secondary)
                if (tg.configured) PizzaButton("Prova invio", { vm.testTelegram() }, Btn.Secondary)
                if (tg.hasToken) PizzaButton("Rimuovi", { vm.clearTelegram() }, Btn.Danger)
            }
            if (vm.noticeScope == "telegram" && vm.notice.isNotBlank()) Notice(vm.notice)
        }
        PizzaCard {
            CardTitle("Backup locale")
            Muted("Esporta o ripristina diario e impostazioni in un file JSON, lo stesso della versione precedente.")
            BtnRow {
                PizzaButton("Esporta backup JSON", { vm.exportBackup() }, Btn.Secondary)
                PizzaButton("Importa JSON", { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }, Btn.Secondary)
            }
            if (vm.noticeScope == "backup" && vm.notice.isNotBlank()) Notice(vm.notice, ok = !vm.backupActionFailed)
        }
    }
}

@Composable
private fun MeteoCard(vm: PizzaViewModel, quiet: Boolean) {
    val w = vm.weather
    val s = w.suggestion
    if (quiet && w.status == "off") return
    PizzaCard {
        CardTitle("Meteo fuori dal frigo")
        when {
            w.status == "loading" && s == null -> Muted("Lettura della previsione…")
            w.status == "ready" && s != null -> {
                if (s.indoor) {
                    Muted("Meteo esterno: ${fmt(s.tempC)} °C e ${fmt(s.humidityPct)}% UR → in casa stimati ${fmt(s.roomTempC)} °C (equivalenti ${fmt(s.equivalentC)} °C con umidità).")
                } else {
                    Muted("Previsione sulle ore fuori dal frigo: ${fmt(s.tempC)} °C e ${fmt(s.humidityPct)}% di umidità.")
                    Muted("Temperatura usata per la correzione: ${fmt(s.equivalentC)} °C, al posto dei ${fmt(w.recipeC)} °C impostati.")
                    if (abs(s.equivalentC - s.tempC) >= 0.3) {
                        Muted("L'umidità entra nella stessa curva del lievito e sposta la temperatura usata da ${fmt(s.tempC)} a ${fmt(s.equivalentC)} °C.")
                    }
                    if (s.tempC < 15.0 || s.tempC > 28.0) {
                        Muted("T° esterna estrema: se impasti al chiuso passa alla modalità «In casa» in Altro.")
                    }
                }
                if (w.note.isNotBlank()) Muted(w.note)
                val suggested = when (w.yeastMode) {
                    "lsa" -> s.lsaYeastG
                    "lsi" -> s.lsiYeastG
                    else -> s.freshYeastG
                }
                val yeastDelta = suggested - w.yeastNow
                val taDelta = s.taHours - w.taNow
                val close = abs(s.equivalentC - w.recipeC) < 0.3 && abs(yeastDelta) < 0.05 && abs(taDelta) < 0.1
                if (close) {
                    Muted("Nessuna correzione proposta: la previsione è vicina alla temperatura impostata.")
                } else {
                    Muted("Lievito ${w.yeastCode}: ${fmt(suggested)} g invece di ${fmt(w.yeastNow)} g, a ore invariate.")
                    Muted(
                        if (w.tcNow > 0)
                            "Ore a TA: ${fmt(s.taHours)} h invece di ${fmt(w.taNow)} h, con gli stessi grammi di lievito. Il frigo resta ${fmt(w.tcNow)} h."
                        else
                            "Ore a TA: ${fmt(s.taHours)} h invece di ${fmt(w.taNow)} h, con gli stessi grammi di lievito."
                    )
                    if (s.humidityPct < 50) Muted("Aria secca: tieni l'impasto coperto, la superficie si secca e la lievitazione rallenta un poco.")
                    else if (s.humidityPct > 80) Muted("Umidità alta: la lievitazione è un filo più rapida.")
                    BtnRow {
                        if (abs(yeastDelta) >= 0.05) PizzaButton("Applica al lievito", { vm.applyForecastYeast() }, Btn.Primary)
                        if (abs(taDelta) >= 0.1) PizzaButton("Applica ai tempi", { vm.applyForecastTime() }, Btn.Secondary)
                    }
                }
                if (w.place.isNotBlank() || w.fetchedAtMs > 0L) {
                    val ts = if (w.fetchedAtMs > 0L) formatWeatherTime(w.fetchedAtMs) else ""
                    val parts = buildList {
                        if (w.place.isNotBlank()) add("Luogo: ${w.place}")
                        if (ts.isNotBlank()) add("Ultima previsione delle $ts" + if (w.fromCache) " (ultima disponibile)" else "")
                    }
                    Muted(parts.joinToString(" · ") + ".")
                }
            }
            w.status == "unavailable" -> Muted(w.note.ifBlank { "Meteo non disponibile: uso la temperatura impostata." })
            else -> Muted("Con una città in Altro, o con la posizione approssimativa del telefono, la temperatura prevista corregge lievito o tempi. Senza luogo o senza rete il calcolo resta quello di sempre.")
        }
    }
}

@Composable
private fun PlaceCard(vm: PizzaViewModel) {
    val ui = vm.ui
    val ctx = LocalContext.current
    var city by remember(ui.placeLabel, ui.placeMode) {
        mutableStateOf(if (ui.placeMode == "city") ui.placeLabel else "")
    }
    val askLoc = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.usePhoneLocation() else vm.notePlaceDenied()
    }
        PizzaCard {
            CardTitle("Meteo lievitazione")
            Muted("Serve per le ore in cui l'impasto sta fuori dal frigo. Puoi indicare una città oppure usare la posizione approssimativa del telefono. Se manca la rete o il luogo, dosi e tempi restano quelli di sempre. A Open-Meteo partono solo le coordinate, arrotondate.")
            Segment(listOf("In casa" to ui.weatherIndoor, "Esterno / Veranda" to !ui.weatherIndoor)) { vm.setWeatherIndoor(it == 0) }
            Muted(
                if (ui.weatherIndoor) "In casa mantiene la T° della cucina applicando solo umidità e deriva stagionale (±1,5 °C), evitando dosi da esterno in inverno o estate."
                else "Esterno / Veranda usa direttamente la temperatura esterna prevista sulle ore fuori dal frigo."
            )
            Muted(
            when {
                ui.placeMode == "city" && ui.placeReady -> "Città impostata: ${ui.placeLabel}."
                ui.placeMode == "phone" && ui.placeReady -> "Posizione approssimativa del telefono, arrotondata."
                ui.placeMode == "phone" -> "Posizione del telefono non ancora disponibile."
                else -> "Nessun luogo impostato."
            }
        )
        PizzaField(city, { city = it }, "Città", placeholder = "Roma")
        BtnRow {
            PizzaButton("Salva città", { vm.saveCity(city) }, Btn.Primary)
            PizzaButton("Usa posizione del telefono", {
                val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
                if (granted) vm.usePhoneLocation() else askLoc.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }, Btn.Secondary)
            if (ui.placeMode != "none") PizzaButton("Non usare il meteo", { vm.clearPlace() }, Btn.Ghost)
        }
        if (ui.placeReady) PizzaButton("Aggiorna previsione", { vm.refreshWeather(true) }, Btn.Ghost)
        if (vm.noticeScope == "place" && vm.notice.isNotBlank()) Notice(vm.notice, ok = false)
    }
}

@Composable
private fun ScreenColumn(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
private fun SettingLine(title: String, body: String, trailing: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column {
            Text(title, color = LocalPizzaColors.current.fg, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            Muted(body)
        }
        trailing()
    }
}

@Composable
private fun SubRate(label: String, value: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalPizzaColors.current
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier.clip(shape).border(1.dp, c.line, shape).padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label.uppercase(), color = c.muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp)
        Stars(value, onPick, size = 14, label = label)
    }
}

@Composable
private fun Photo(dataUrl: String) {
    val bmp = remember(dataUrl) { decodeDataUrl(dataUrl) }
    if (bmp != null) {
        Image(
            bmp.asImageBitmap(),
            "Foto pizza",
            Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, LocalPizzaColors.current.line, RoundedCornerShape(14.dp)),
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
private fun TempField(label: String, value: String, onChange: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    PizzaField(text, { text = it; onChange(it) }, label, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
}

private data class CompareLine(val name: String, val a: String, val b: String, val delta: Double, val unit: String)

@Composable
private fun CompareTable(other: String, rows: List<CompareLine>) {
    val c = LocalPizzaColors.current
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text("", Modifier.weight(1.2f))
            HeadCell("Attuale")
            HeadCell(other.take(12))
            HeadCell("Delta")
        }
        rows.forEach { row ->
            Hairline()
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(row.name, Modifier.weight(1.2f), color = c.muted, fontSize = 12.sp)
                Cell(row.a)
                Cell(row.b)
                Text(
                    deltaText(row.delta, row.unit),
                    Modifier.weight(1f),
                    color = when {
                        row.delta > 0 -> c.deltaPos
                        row.delta < 0 -> c.deltaNeg
                        else -> c.muted
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun RowScope.HeadCell(text: String) {
    Text(text, Modifier.weight(1f), color = LocalPizzaColors.current.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
}

@Composable
private fun RowScope.Cell(text: String) {
    Text(text, Modifier.weight(1f), color = LocalPizzaColors.current.fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
}

private fun deltaText(v: Double, unit: String): String {
    if (v == 0.0) return "0"
    val sign = if (v > 0) "+" else ""
    return "$sign${fmt(v)}$unit"
}

private fun warnKeys(warnings: List<String>): Set<String> = buildSet {
    warnings.forEach {
        if (it.contains("Idratazione", ignoreCase = true)) add("hydration")
        if (it.contains("Sale", ignoreCase = true)) add("salt")
        if (it.contains("Ambiente", ignoreCase = true)) add("ambient")
    }
}

private fun formatWeatherTime(atMs: Long): String {
    val calNow = java.util.Calendar.getInstance()
    val calAt = java.util.Calendar.getInstance().apply { timeInMillis = atMs }
    val sameDay = calNow.get(java.util.Calendar.YEAR) == calAt.get(java.util.Calendar.YEAR) &&
        calNow.get(java.util.Calendar.DAY_OF_YEAR) == calAt.get(java.util.Calendar.DAY_OF_YEAR)
    val pattern = if (sameDay) "HH:mm" else "dd/MM HH:mm"
    return java.text.SimpleDateFormat(pattern, java.util.Locale.ITALY).format(java.util.Date(atMs))
}
