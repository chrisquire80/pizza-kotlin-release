package app.pizza.coach

import org.json.JSONObject

/** New sized-style rows preserve geometry; old rows lacking it cannot safely be repeated. */
internal fun diarySizingKeys(style: String): List<String> = when (style) {
    "teglia" -> listOf("tegliaW", "tegliaD", "tegliaDensity")
    "pala" -> listOf("palaL", "palaW", "palaDensity")
    else -> emptyList()
}

/** Require all recipe inputs rather than blending an incomplete snapshot with current values. */
internal fun canRepeatDiaryRecipe(row: JSONObject): Boolean {
    val recipe = row.optJSONObject("recipeSnapshot") ?: return false
    val style = row.optString("style")
    if (style !in setOf("napoletana", "teglia", "pala", "tonda")) return false
    val positive = listOf("balls", "ballWeight", "hydration", "flour1W", "bakeTempC", "bakeSec")
    val nonNegative = listOf("saltPct", "oilPct", "taHours", "tcHours", "prefPct", "flour1Pct", "flour2W", "preheatMin")
    if (!positive.all { recipe.optDouble(it, Double.NaN).let { v -> v.isFinite() && v > 0 } }) return false
    if (!nonNegative.all { recipe.optDouble(it, Double.NaN).let { v -> v.isFinite() && v >= 0 } }) return false
    if (!recipe.optDouble("ambientC", Double.NaN).isFinite() ||
        recipe.optString("prefType") !in setOf("direct", "biga", "poolish") ||
        recipe.optString("flour1Name").isBlank() || !recipe.has("flour2Name") || recipe.isNull("flour2Name")) return false
    val sizingKeys = diarySizingKeys(style)
    if (sizingKeys.isNotEmpty()) {
        val sizing = row.optJSONObject("recipeSizing") ?: return false
        if (!sizingKeys.all { sizing.optDouble(it, Double.NaN).let { v -> v.isFinite() && v > 0 } }) return false
    }
    return true
}

internal fun recordedDiaryPositive(value: Int): String = if (value > 0) value.toString() else "—"

internal fun recordedDiaryValue(value: Double, allowZero: Boolean = false): String =
    if (value.isFinite() && (value > 0.0 || (allowZero && value == 0.0))) fmt(value) else "—"
