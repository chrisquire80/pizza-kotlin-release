package app.pizza.engine

import kotlin.math.PI
import kotlin.math.roundToInt

/** A rectangular tray or a circular tray (width is its diameter). */
data class Tray(val round: Boolean, val width: Int, val depth: Int, val density: Double) {
    val valid: Boolean get() = width in 15..70 && depth in 15..70 && density in 0.45..0.90
    val grams: Int get() = ((if (round) PI * width * width / 4 else (width * depth).toDouble()) * density).roundToInt()
    val dimensions: String get() = if (round) "Ø $width cm" else "$width × $depth cm"
}

fun List<Tray>.validTrays(): Boolean = size in 1..30 && all { it.valid }
