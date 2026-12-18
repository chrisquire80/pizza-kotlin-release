package app.pizza.coach

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Cold snapshots and repeated recompositions never generate a completion pulse. */
internal class CompletionEdge {
    private var previous: Boolean? = null
    fun observe(completed: Boolean): Boolean {
        val rising = previous == false && completed
        previous = completed
        return rising
    }
}

internal fun confirmedPhase(before: Boolean, after: Boolean, saved: Boolean): Boolean =
    !before && after && saved

/** A short non-blocking accent; text/check state is the accessible feedback. */
@Composable
internal fun Modifier.completionHighlight(sequence: Int): Modifier {
    val context = LocalContext.current
    val colors = LocalPizzaColors.current
    val pulse = remember { Animatable(0f) }
    // The local counter starts at zero whenever a row is first displayed.
    LaunchedEffect(sequence) {
        pulse.snapTo(0f)
        if (sequence > 0 && !colors.highContrast &&
            runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }.getOrDefault(false)) {
            pulse.animateTo(0.20f, tween(100))
            pulse.animateTo(0f, tween(360))
        }
    }
    return background(colors.accent2.copy(alpha = if (colors.highContrast) 0f else pulse.value), RoundedCornerShape(8.dp))
}
