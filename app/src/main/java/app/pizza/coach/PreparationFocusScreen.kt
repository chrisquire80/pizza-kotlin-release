package app.pizza.coach

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.pizza.engine.preparationFocus
import app.pizza.engine.preparationFocusSupported
import app.pizza.engine.nextPreparationIngredient

internal fun AppUi.preparationIngredients() = preparationFocus(dough, yeastMode, water.iceG)
internal fun AppUi.preparationSupported() = preparationFocusSupported(dough, yeastMode)
internal fun AppUi.weighableKeys(): Set<String> = if (preparationSupported())
    preparationIngredients().map { it.key }.toSet() else setOf("flour", "water", "salt")

internal fun AppUi.preparationScope(): String = listOf(
    "focus-v1", style, presetId, flour1Id, yeastMode, dough, water.iceG,
    tegliaW, tegliaD, tegliaDensity, palaL, palaW, palaDensity
).joinToString("|")

@Composable
internal fun PreparationFocusDialog(vm: PizzaViewModel, onDismiss: () -> Unit) {
    val plan = vm.ui.preparationIngredients()
    val done = vm.weighed.intersect(plan.map { it.key }.toSet())
    val ingredient = nextPreparationIngredient(plan, done)
    val next = plan.firstOrNull { it.key != ingredient?.key && it.key !in done }
    val c = LocalPizzaColors.current
    var showList by rememberSaveable { mutableStateOf(false) }
    var askReset by rememberSaveable { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(c.bg).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("PREPARAZIONE GUIDATA", fontSize = 12.sp, color = c.muted, fontWeight = FontWeight.Bold)
                    Text("Focus impasto", fontSize = 24.sp, color = c.fg, fontWeight = FontWeight.ExtraBold)
                }
                PizzaButton("Chiudi", onDismiss, Btn.Ghost, compact = true)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (item in plan) {
                    Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(4.dp))
                        .background(if (item.key in done) c.accent else c.line))
                }
            }
            Text("${done.size} di ${plan.size} ingredienti pesati", color = c.muted, fontSize = 14.sp,
                modifier = Modifier.testTag("focus-progress"))
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                vm.weighNotice?.let { Notice(it, ok = false) }
                if (!showList && ingredient != null) {
                    PizzaCard(hero = true, modifier = Modifier.testTag("focus-current-${ingredient.key}")) {
                        Text("INGREDIENTE ${plan.indexOf(ingredient) + 1} / ${plan.size}", color = c.accent,
                            fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(ingredient.name, color = c.fg, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
                        Text("${fmt(ingredient.grams)} g", color = c.fg,
                            fontWeight = FontWeight.ExtraBold, fontSize = 54.sp, lineHeight = 60.sp)
                        Muted(ingredient.detail)
                    }
                    next?.let {
                        PizzaCard {
                            Muted("PROSSIMO INGREDIENTE")
                            Text("${it.name} · ${fmt(it.grams)} g", color = c.fg,
                                fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else if (!showList) {
                    PizzaCard(hero = true, modifier = Modifier.testTag("focus-complete")) {
                        CardTitle("Tutti gli ingredienti pesati")
                        Muted("Puoi procedere alla preparazione. Nessun timer è stato avviato.")
                    }
                }
                if (showList) {
                    PizzaCard {
                        CardTitle("Tutti gli ingredienti")
                        for (item in plan) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, color = c.fg, fontWeight = FontWeight.Bold)
                                    Muted("${fmt(item.grams)} g")
                                    Muted(item.detail)
                                }
                                PizzaButton(if (item.key in done) "Annulla" else "Pesato",
                                    { vm.toggleWeigh(item.key) }, Btn.Secondary, compact = true,
                                    accessibilityLabel = (if (item.key in done) "Annulla pesatura " else "Conferma pesatura ") + item.name)
                            }
                        }
                        if (done.isNotEmpty()) {
                            if (askReset) {
                                Muted("Vuoi ricominciare a pesare tutti gli ingredienti?")
                                PizzaButton("Conferma azzeramento", { vm.clearWeighed(); askReset = false }, Btn.Secondary, fill = true)
                                PizzaButton("Annulla azzeramento", { askReset = false }, Btn.Ghost, fill = true)
                            } else PizzaButton("Azzera pesate", { askReset = true }, Btn.Ghost, fill = true)
                        }
                    }
                }
            }
            if (ingredient != null) {
                PizzaButton("Pesato · continua", { vm.confirmWeigh(ingredient.key) }, Btn.Primary, fill = true,
                    modifier = Modifier.fillMaxWidth())
            } else {
                PizzaButton("Vai alla Timeline", { onDismiss(); vm.selectTab(Tab.TIMELINE) },
                    Btn.Primary, fill = true, modifier = Modifier.fillMaxWidth())
            }
            PizzaButton(if (showList) "Nascondi elenco" else "Tutti gli ingredienti",
                { showList = !showList; askReset = false }, Btn.Secondary, fill = true, modifier = Modifier.fillMaxWidth())
        }
    }
}
