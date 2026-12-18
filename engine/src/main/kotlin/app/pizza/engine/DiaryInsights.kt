package app.pizza.engine

/** Ratings recorded for a single historical bake, not an estimate of recipe quality. */
data class DiaryRatedBake(
    val index: Int,
    val style: String,
    val rating: Int,
    val crust: Int,
    val bake: Int,
    val digest: Int
) {
    val detailSum: Int?
        get() = listOf(crust, bake, digest).takeIf { values ->
            values.all { it in 1..5 }
        }?.sum()
}

data class DiaryInsights(
    val totalOfStyle: Int,
    val ratedOfStyle: Int,
    val successful: List<DiaryRatedBake>
)

/** Same-style comparisons avoid mixing tray and Neapolitan doughs. Only user-rated
 * 4 or 5-star bakes count. Overall rating wins; complete subratings break ties.
 * If still tied, the diary's newest entry (lowest index) is shown first.
 * No generated score, no mutation and no recommendation from missing ratings. */
fun diaryInsights(rows: List<DiaryRatedBake>, style: String): DiaryInsights {
    val matching = rows.filter { it.style == style }
    val rated = matching.filter { it.rating in 1..5 }
    val successful = rated.filter { it.rating >= 4 }.sortedWith(
        compareByDescending<DiaryRatedBake> { it.rating }
            .thenByDescending { it.detailSum ?: -1 }
            .thenBy { it.index }
    )
    return DiaryInsights(matching.size, rated.size, successful)
}
