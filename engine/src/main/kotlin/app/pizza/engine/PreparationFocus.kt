package app.pizza.engine

import kotlin.math.round

/** A weighing checklist, not a second dough calculator. All ingredients use the existing recipe. */
data class PreparationIngredient(val key: String, val name: String, val grams: Double, val detail: String)

fun preparationFocusSupported(d: PizzaMath.Dough, yeastMode: String): Boolean =
    d.preferment == null || yeastMode != "lsa"

fun preparationFocus(d: PizzaMath.Dough, yeastMode: String, iceG: Int): List<PreparationIngredient> {
    if (!preparationFocusSupported(d, yeastMode)) return emptyList()
    val pf = d.preferment
    val ice = iceG.coerceIn(0, d.water)
    val flourDetail = buildList {
        if (d.blend.f2Pct > 0) add("${d.blend.f1G} g ${d.blend.f1Name} + ${d.blend.f2G} g ${d.blend.f2Name}.")
        else add(d.blend.f1Name)
        if (pf != null) add("Totale: ${pf.flour} g nel prefermento, ${pf.closeFlour} g in chiusura.")
    }.joinToString(" ")
    val waterDetail = buildList {
        if (pf != null) add("Totale: ${pf.water} g nel prefermento, ${pf.closeWater} g in chiusura.")
        if (ice > 0) add("Include ${ice} g di ghiaccio + ${d.water - ice} g di acqua: non aggiungere altra acqua.")
        if (isEmpty()) add("Quantità totale della ricetta.")
    }.joinToString(" ")
    val directYeastName = when (yeastMode) {
        "lsa" -> "Lievito secco attivo (LSA)"
        "lsi" -> "Lievito secco istantaneo (LSI)"
        else -> "Lievito fresco (LBF)"
    }
    val directYeastG = when (yeastMode) {
        "lsa" -> d.lsaYeastG
        "lsi" -> d.lsiYeastG
        else -> d.freshYeastG
    }

    // Existing preferment instructions specify fresh yeast. The engine provides
    // instant-dry phase quantities too, but no active-dry phase quantities.
    // Keep that distinction rather than inventing a new active-dry dose.
    val yeast = if (pf == null) PreparationIngredient("yeast", directYeastName, directYeastG, "Dose totale della ricetta.")
    else {
        val dry = yeastMode == "lsi"
        val first = if (dry) pf.dryYeastG else pf.freshYeastG
        val close = if (dry) pf.closeDryYeastG else pf.closeFreshYeastG
        val name = if (dry) directYeastName else "Lievito fresco (LBF)"
        val detail = "${weighText(first)} g nel prefermento + ${weighText(close)} g in chiusura."
        PreparationIngredient("yeast", name, round((first + close) * 100) / 100, detail)
    }
    return buildList {
        add(PreparationIngredient("flour", "Farina", d.flour.toDouble(), flourDetail))
        add(PreparationIngredient("water", "Acqua", d.water.toDouble(), waterDetail))
        add(PreparationIngredient("salt", "Sale", d.salt, "Quantità totale della ricetta."))
        add(yeast)
        if (d.oil > 0) add(PreparationIngredient("oil", "Olio EVO", d.oil, "Solo se previsto dalla ricetta."))
    }
}

private fun weighText(value: Double) = java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString().replace('.', ',')

fun nextPreparationIngredient(plan: List<PreparationIngredient>, weighed: Set<String>): PreparationIngredient? =
    plan.firstOrNull { it.key !in weighed }
