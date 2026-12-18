package app.pizza.engine

/** Planned timings, not a fermentation simulator. Complete steps are never moved. */
object SmartTimeline {
    data class Result(val steps: List<PizzaMath.TimelineStep> = emptyList(), val error: String? = null,
                      val warning: String? = null)
    private val doughOrder = listOf("preferment", "mix", "folds", "fridge", "balling", "bake")
    fun recalculate(oldPlan: List<PizzaMath.TimelineStep>, newPlan: List<PizzaMath.TimelineStep>,
                    completed: Map<String, Long>, now: Long): Result {
        if (completed.containsKey("bake")) return Result(error = "Infornata già completata. Azzera le spunte per una nuova pizzata.")
        if (newPlan.any { it.id !in completed && it.atMs < now })
            return Result(error = "Il nuovo orario lascia operazioni non completate nel passato. Conferma solo le fasi realmente eseguite, oppure scegli un orario successivo.")
        val mapped = newPlan.map { step ->
            completed[step.id]?.let { step.copy(atMs = it) } ?: step
        }
        val old = oldPlan.associateBy { it.id }
        val new = mapped.associateBy { it.id }
        var stretched = false
        val order = doughOrder.filter { it in old && it in new }
        for ((a,b) in order.zipWithNext() + listOf("preheat" to "bake")) {
            val first = new[a] ?: continue
            val second = new[b] ?: continue
            if (b in completed) continue
            val originalFirst = old[a] ?: continue
            val originalSecond = old[b] ?: continue
            val original = (originalSecond.atMs - originalFirst.atMs).coerceAtLeast(0)
            val actual = second.atMs - first.atMs
            if (actual < original && a in completed)
                return Result(error = "L’orario anticipato accorcerebbe la fase tra ${first.title} e ${second.title} rispetto alla ricetta. Scegli un orario più tardi.")
            if (a in completed && actual > original + 60_000L) stretched = true
        }
        return Result(mapped, warning = if (stretched)
            "Almeno una fase diventa più lunga del piano della ricetta. Dosi e lievito restano invariati: controlla l’impasto e la temperatura."
            else null)
    }
}
