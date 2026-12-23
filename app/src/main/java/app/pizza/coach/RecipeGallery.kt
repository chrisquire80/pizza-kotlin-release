package app.pizza.coach

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pizza.engine.PizzaMath

@Composable
internal fun RecipeGalleryHeader(section: Int, select: (Int) -> Unit) {
    Text("RICETTE E DIARIO", color = LocalPizzaColors.current.muted, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    Text("Le mie ricette", color = LocalPizzaColors.current.fg, fontWeight = FontWeight.ExtraBold, fontSize = 29.sp)
    Muted("Le tue prove migliori, tutte da ripetere")
    Segment(listOf("Diario" to (section == 0), "Preset" to (section == 1)), select)
}

private fun galleryArt(style: String): Int? = when (style) {
    "napoletana" -> R.drawable.gallery_napoletana
    "teglia" -> R.drawable.gallery_teglia
    "pala" -> R.drawable.gallery_pala
    else -> null
}

/** Decode the locally saved photo only; cap size and avoid oversized backup images. */
private fun galleryBitmap(data: String): android.graphics.Bitmap? {
    if (data.length > 8_000_000) return null
    val comma = data.indexOf(',')
    if (comma < 0 || !data.startsWith("data:image/")) return null
    return try {
        val bytes = Base64.decode(data.substring(comma + 1), Base64.DEFAULT)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 960) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (_: IllegalArgumentException) { null }
}

@Composable
private fun GalleryPhoto(photo: String, style: String, isPreset: Boolean = false, rating: Int = 0) {
    val bitmap = remember(photo) { galleryBitmap(photo) }
    val shape = RoundedCornerShape(14.dp)
    val imageModifier = Modifier.fillMaxWidth().height(170.dp).clip(shape)
    val art = galleryArt(style)
    if (bitmap != null || art != null) {
        Box(imageModifier) {
            if (bitmap != null) {
                Image(bitmap.asImageBitmap(), "Foto della pizzata", Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            } else if (art != null) {
                Image(painterResource(art), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            }
            if (rating in 1..5) {
                Text(
                    "★ $rating/5",
                    Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF21150F)).padding(horizontal = 12.dp, vertical = 7.dp),
                    color = Color(0xFFFFCF5C), fontWeight = FontWeight.Bold
                )
            }
        }
        Muted(if (bitmap != null) "Foto del tuo diario" else if (isPreset) "Foto illustrativa" else "Foto illustrativa · nessuna foto salvata")
    } else {
        Muted(if (isPreset) "Nessuna foto del preset" else "Nessuna foto salvata")
        if (rating in 1..5) Text("★ $rating/5", color = LocalPizzaColors.current.fg, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun DiaryGalleryCard(row: DiaryRow, vm: PizzaViewModel) {
    var confirmation by remember(row) { mutableStateOf("") }
    PizzaCard {
        GalleryPhoto(row.photo, row.style, rating = row.rating)
        CardTitle(row.title)
        if (row.rating !in 1..5) Muted("Senza valutazione")
        Muted("${row.dateLabel} · ${recordedDiaryValue(row.hydration)}% idro · ${recordedDiaryValue(row.totalHours)} h")
        val portion = when (row.style) {
            "teglia" -> "teglie"
            "pala" -> "pale"
            else -> "panetti"
        }
        Muted(if (row.trays.isNotEmpty()) traySummary(row.trays) else "${recordedDiaryPositive(row.balls)} $portion × ${recordedDiaryPositive(row.ballWeight)} g")
        Muted("Farina ${recordedDiaryPositive(row.flour)} g (${row.flourLabel}) · Acqua ${recordedDiaryPositive(row.water)} g · Sale ${recordedDiaryValue(row.salt, allowZero = true)} g · LBF ${recordedDiaryValue(row.freshYeastG, allowZero = true)} g")
        listOf("Cornicione" to row.crust, "Cottura" to row.bake, "Digeribilità" to row.digest)
            .filter { it.second in 1..5 }.takeIf { it.isNotEmpty() }?.let {
                Muted(it.joinToString(" · ") { (label, score) -> "$label $score/5" })
            }
        if (row.note.isNotBlank()) Text(row.note, color = LocalPizzaColors.current.fg, fontSize = 15.sp)
        if (row.hasRecipeSnapshot) {
            PizzaButton("Ripeti", { confirmation = "repeat" }, Btn.Primary, fill = true)
        } else Muted("Ricetta storica incompleta: consultabile, non ricaricabile.")
        BtnRow {
            PizzaButton("Card PNG 📸", { vm.shareCard(row.index) }, Btn.Secondary)
            PizzaButton("Telegram", { vm.diaryTelegram(row.index) }, Btn.Secondary)
            PizzaButton("Elimina", { confirmation = "delete" }, Btn.Danger)
        }
    }
    if (confirmation.isNotEmpty()) {
        val repeating = confirmation == "repeat"
        GalleryConfirm(
            title = if (repeating) "Ripetere questa ricetta?" else "Eliminare questa pizzata?",
            detail = if (repeating) "Ricarichi i parametri salvati e azzeri la Timeline attuale. La voce del diario resta invariata." else "Elimini «${row.title}» dal diario locale.",
            action = if (repeating) "Ripeti ricetta" else "Elimina",
            dismiss = { confirmation = "" },
            confirm = {
                confirmation = ""
                if (repeating && row.hasRecipeSnapshot) vm.repeatDiary(row.index)
                else if (!repeating) vm.deleteDiary(row.index)
            }
        )
    }
}

@Composable
internal fun PresetGallery(vm: PizzaViewModel) {
    PizzaButton("+ Salva ricetta attuale", { vm.askPreset = true }, Btn.Primary, fill = true)
    Muted("Scegli una ricetta e modifica i parametri nella scheda Impasto.")
    if (vm.ui.presetsCustom.isNotEmpty()) {
        GroupTitle("I tuoi preset")
        for ((id, name, selected) in vm.ui.presetsCustom) {
            key(id) {
                PresetGalleryCard(name, if (selected) "Preset attuale" else "Ricetta personale", vm.ui.customPresetStyles[id],
                    load = { vm.loadPreset(id); vm.selectTab(Tab.IMPASTO) },
                    remove = { vm.deletePreset(id) })
            }
        }
    }
    GroupTitle("Preset consigliati")
    for (preset in PizzaMath.PRESETS) {
        key(preset.id) {
            PresetGalleryCard(preset.name, preset.sub, if (preset.id == "gf24") null else "napoletana",
                load = { vm.applyPreset(preset.id); vm.selectTab(Tab.IMPASTO) })
        }
    }
}

@Composable
private fun PresetGalleryCard(name: String, subtitle: String, style: String?, load: () -> Unit, remove: (() -> Unit)? = null) {
    var confirmation by remember { mutableStateOf("") }
    PizzaCard {
        GalleryPhoto("", style.orEmpty(), isPreset = true)
        CardTitle(name)
        Muted(subtitle)
        PizzaButton("Apri e modifica", { confirmation = "load" }, Btn.Primary, fill = true, accessibilityLabel = "Apri e modifica $name")
        if (remove != null) PizzaButton("Elimina preset", { confirmation = "remove" }, Btn.Danger, fill = true)
    }
    if (confirmation.isNotEmpty()) {
        val loading = confirmation == "load"
        GalleryConfirm(
            title = if (loading) "Caricare «$name»?" else "Eliminare «$name»?",
            detail = if (loading) "Sostituisci i parametri dell’impasto attuale e azzeri la Timeline. Potrai regolare le dosi prima di procedere." else "Elimini il preset personale, non le pizzate nel diario.",
            action = if (loading) "Carica preset" else "Elimina",
            dismiss = { confirmation = "" },
            confirm = { confirmation = ""; if (loading) load() else remove?.invoke() }
        )
    }
}

@Composable
private fun GalleryConfirm(title: String, detail: String, action: String, dismiss: () -> Unit, confirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = { Text(detail) },
        confirmButton = { TextButton(onClick = confirm) { Text(action) } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Annulla") } }
    )
}
