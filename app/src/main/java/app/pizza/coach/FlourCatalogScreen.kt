package app.pizza.coach

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.pizza.engine.PizzaMath
import java.util.UUID

/** Explicit entry from the flour card, without replacing the recipe on catalog edits. */
@Composable
fun FlourCatalogButton(vm: PizzaViewModel) {
    var open by remember { mutableStateOf(false) }
    PizzaButton("Le mie farine", { open = true }, Btn.Secondary, fill = true,
        modifier = Modifier.testTag("personal-flours-open"))
    if (open) FlourCatalogDialog(vm) { open = false }
}

@Composable
private fun FlourCatalogDialog(vm: PizzaViewModel, close: () -> Unit) {
    val ui = vm.ui
    val entries = ui.personalFlours
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    var editing by remember { mutableStateOf(false) }
    var editId by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var w by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var removing by remember { mutableStateOf<PersonalFlour?>(null) }
    var applying by remember { mutableStateOf<Pair<PersonalFlour, Int>?>(null) }
    fun begin(flour: PersonalFlour?) {
        editId = flour?.id ?: UUID.randomUUID().toString()
        brand = flour?.brand.orEmpty()
        type = flour?.type.orEmpty()
        name = flour?.name.orEmpty()
        w = flour?.w?.toString().orEmpty()
        error = ""
        editing = true
    }
    fun matches(vararg values: String): Boolean =
        query.trim().split(Regex("\\s+")).all { token -> values.any { it.contains(token, ignoreCase = true) } }

    Dialog(onDismissRequest = close) {
        PizzaCard(Modifier.heightIn(max = 620.dp).testTag("personal-flours-dialog")) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CardTitle("Le mie farine")
                Muted("Catalogo locale. Le modifiche non cambiano le ricette già salvate né l’impasto corrente.")
                if (error.isNotBlank()) Notice(error, ok = false)
                val toRemove = removing
                val toApply = applying
                when {
                    editing -> {
                        CardTitle(if (entries.any { it.id == editId }) "Modifica farina" else "Aggiungi farina")
                        PizzaField(brand, { brand = it; error = "" }, "Marca")
                        PizzaField(type, { type = it; error = "" }, "Tipo (es. 00, 0, 1)")
                        PizzaField(name, { name = it; error = "" }, "Nome")
                        PizzaField(w, { w = it; error = "" }, "Forza W dichiarata",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        Muted("Inserisci il W dichiarato dal produttore, tra 160 e 420. Nessun valore stimato. Per le miscele personali non sono disponibili indicazioni specifiche senza glutine.")
                        PizzaButton("Salva farina", {
                            val valid = PersonalFlour.validated(editId, brand, type, name, w)
                            if (valid == null) error = "Compila marca, tipo e nome (massimo 60 caratteri) e un W intero da 160 a 420."
                            else if (vm.savePersonalFlour(valid)) {
                                editing = false
                                error = ""
                                filter = "personal"
                                query = ""
                            } else error = "Salvataggio non confermato. Controlla i dati locali o il limite del catalogo."
                        }, Btn.Primary, fill = true)
                        PizzaButton("Annulla", { editing = false; error = "" }, fill = true)
                    }
                    toRemove != null -> {
                        CardTitle("Eliminare ${toRemove.label}?")
                        Muted("L’impasto corrente, i preset e il diario conservano nome e W già scelti.")
                        PizzaButton("Elimina farina", {
                            if (vm.deletePersonalFlour(toRemove.id)) { removing = null; error = "" }
                            else error = "Eliminazione non confermata. Controlla i dati locali."
                        }, Btn.Danger, fill = true)
                        PizzaButton("Annulla", { removing = null; error = "" }, fill = true)
                    }
                    toApply != null -> {
                        CardTitle("Usare ${toApply.first.label}?")
                        Muted("Farina ${toApply.second}: ${toApply.first.w} W. Sostituisce solo nome e W nell’impasto corrente. Le percentuali e gli altri parametri non cambiano.")
                        if (ui.gfNote != null && toApply.second == 1) {
                            Notice("La scelta sostituisce la farina senza glutine del catalogo. Non garantisce l’assenza di glutine.", ok = false)
                        }
                        PizzaButton("Conferma farina ${toApply.second}", {
                            if (vm.usePersonalFlour(toApply.first.id, toApply.second)) close()
                            else error = "Scelta non confermata. Controlla i dati locali e la quota della seconda farina."
                        }, Btn.Primary, fill = true)
                        PizzaButton("Annulla", { applying = null; error = "" }, fill = true)
                    }
                    else -> {
                        PizzaField(query, { query = it }, "Cerca farine")
                        SelectField("Mostra", listOf("all" to "Tutte", "personal" to "Personalizzate",
                            "catalog" to "Catalogo"), filter) { filter = it }
                        PizzaButton("Aggiungi farina", { begin(null) }, Btn.Primary, fill = true)
                        val personal = if (filter != "catalog") entries.filter { matches(it.brand, it.type, it.name, it.w.toString()) } else emptyList()
                        val builtIn = if (filter != "personal") PizzaMath.FLOUR_CATALOG.filter {
                            matches(it.name, it.type, it.w.toString())
                        } else emptyList()
                        personal.forEach { flour ->
                            PizzaCard {
                                CardTitle(flour.label)
                                Muted("Tipo ${flour.type} · W ${flour.w} · Personale")
                                PizzaButton("Usa come farina 1", { applying = flour to 1 }, fill = true,
                                    accessibilityLabel = "Usa ${flour.label} come farina 1")
                                if (ui.gfNote == null && ui.dough.blend.f2Pct > 0) {
                                    PizzaButton("Usa come farina 2", { applying = flour to 2 }, fill = true,
                                        accessibilityLabel = "Usa ${flour.label} come farina 2")
                                }
                                PizzaButton("Modifica", { begin(flour) }, fill = true,
                                    accessibilityLabel = "Modifica ${flour.label}")
                                PizzaButton("Elimina", { removing = flour; error = "" }, Btn.Ghost, fill = true,
                                    accessibilityLabel = "Elimina ${flour.label}")
                            }
                        }
                        builtIn.forEach { flour ->
                            PizzaCard {
                                CardTitle(flour.name)
                                Muted("Tipo ${flour.type} · W ${flour.w} · Catalogo")
                                PizzaButton("Usa come farina 1", { vm.setFlour(flour.id); close() }, fill = true,
                                    accessibilityLabel = "Usa ${flour.name} come farina 1")
                            }
                        }
                        if (personal.isEmpty() && builtIn.isEmpty()) Muted("Nessuna farina corrispondente.")
                    }
                }
            }
            PizzaButton("Chiudi", close, Btn.Secondary, fill = true)
        }
    }
}
