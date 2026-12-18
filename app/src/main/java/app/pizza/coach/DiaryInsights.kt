package app.pizza.coach

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.pizza.engine.DiaryRatedBake
import app.pizza.engine.diaryInsights
import java.util.Locale

/** Advice from the local diary only: repeating a recipe always requires a user tap. */
@Composable
fun DiaryInsightsCard(vm: PizzaViewModel) {
    val ui = vm.ui
    val styleName = when (ui.style) {
        "teglia" -> "Teglia"
        "pala" -> "Pala romana"
        "tonda" -> "Tonda"
        "napoletana" -> "Napoletana"
        else -> ui.style.ifBlank { "Stile corrente" }
    }
    val insights = diaryInsights(ui.diary.map {
        DiaryRatedBake(it.index, it.style, it.rating, it.crust, it.bake, it.digest)
    }, ui.style)
    val best = insights.successful.firstOrNull()?.let { rank -> ui.diary.find { it.index == rank.index } }
    val next = insights.successful.getOrNull(1)?.let { rank -> ui.diary.find { it.index == rank.index } }
    PizzaCard {
        CardTitle("La tua ricetta migliore")
        Muted("$styleName · ${insights.totalOfStyle} pizzate · ${insights.ratedOfStyle} valutate · ${insights.successful.size} riuscite (4–5 stelle)")
        if (best == null) {
            Muted(if (insights.totalOfStyle == 0) "Registra una pizzata di questo stile per iniziare il confronto." else "Non ci sono ancora pizzate da 4 o 5 stelle per questo stile. Continua a registrare le prove.")
        } else {
            Muted("Dal tuo storico, indipendentemente dai filtri. Prima il voto generale; a parità contano le tre valutazioni complete, poi la prova più recente.")
            InsightRecipe(best, "Miglior prova registrata")
            if (next != null) {
                InsightRecipe(next, "Altra prova riuscita")
                val differences = listOfNotNull(
                    insightDifference(best.hydration, next.hydration, "Idratazione", " punti %"),
                    insightDifference(best.totalHours, next.totalHours, "Lievitazione", " h")
                )
                if (differences.isNotEmpty()) Muted("Prima rispetto alla seconda: " + differences.joinToString(" · "))
            } else {
                Muted("Una sola prova riuscita: non basta ancora per un confronto tra ricette.")
            }
            Muted("È un suggerimento dai tuoi voti, non una garanzia per il prossimo impasto. Nessuna dose viene cambiata automaticamente.")
            if (best.hasRecipeSnapshot) {
                PizzaButton("Ripeti la ricetta migliore", { vm.repeatDiary(best.index) }, Btn.Primary)
            } else {
                Muted("Questa voce storica non contiene la ricetta completa da ripetere.")
            }
        }
    }
}

@Composable
private fun InsightRecipe(row: DiaryRow, label: String) {
    Text(label, color = LocalPizzaColors.current.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    Text(row.title, color = LocalPizzaColors.current.fg, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
    Stars(row.rating, size = 14)
    val ratings = listOfNotNull(
        row.crust.takeIf { it in 1..5 }?.let { "Cornicione $it/5" },
        row.bake.takeIf { it in 1..5 }?.let { "Cottura $it/5" },
        row.digest.takeIf { it in 1..5 }?.let { "Digeribilità $it/5" }
    )
    if (ratings.isNotEmpty()) Muted(ratings.joinToString(" · "))
    val details = listOfNotNull(
        row.dateLabel.takeIf { it.isNotBlank() },
        row.flourLabel.takeIf { it.isNotBlank() },
        row.hydration.takeIf { it.isFinite() && it > 0 }?.let { "${insightNum(it)}% idro" },
        row.totalHours.takeIf { it.isFinite() && it > 0 }?.let { "${insightNum(it)} h totali" }
    )
    if (details.isNotEmpty()) Muted(details.joinToString(" · "))
    val doses = listOfNotNull(
        row.flour.takeIf { it > 0 }?.let { "Farina $it g" },
        row.water.takeIf { it > 0 }?.let { "Acqua $it g" },
        row.salt.takeIf { it.isFinite() && it >= 0 }?.let { "Sale ${insightNum(it)} g" },
        row.freshYeastG.takeIf { it.isFinite() && it >= 0 }?.let { "LBF ${insightNum(it)} g" }
    )
    if (doses.isNotEmpty()) Muted(doses.joinToString(" · "))
}

private fun insightNum(value: Double): String =
    String.format(Locale.ITALY, "%.2f", value).trimEnd('0').trimEnd(',')

private fun insightDifference(a: Double, b: Double, label: String, unit: String): String? {
    if (!a.isFinite() || !b.isFinite() || a <= 0 || b <= 0) return null
    val delta = a - b
    return "$label ${if (delta > 0.005) "+" else ""}${insightNum(if (kotlin.math.abs(delta) < 0.005) 0.0 else delta)}$unit"
}
