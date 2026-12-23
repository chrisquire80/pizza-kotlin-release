package app.pizza.coach

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.Base64
import app.pizza.engine.PizzaMath
import java.io.ByteArrayOutputStream

fun decodeDataUrl(dataUrl: String): Bitmap? {
    val comma = dataUrl.indexOf(',')
    if (comma < 0 || !dataUrl.startsWith("data:image")) return null
    return try {
        val bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (_: Exception) { null }
}

fun jpegDataUrl(bytes: ByteArray): String {
    val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return ""
    val maxDim = 960f
    val scale = minOf(1f, maxDim / maxOf(src.width, src.height).toFloat())
    val w = (src.width * scale).toInt().coerceAtLeast(1)
    val h = (src.height * scale).toInt().coerceAtLeast(1)
    val bmp = if (scale < 1f) Bitmap.createScaledBitmap(src, w, h, true) else src
    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
    return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}

object ShareCard {
    fun render(card: PizzaMath.ShareCardData, photo: Bitmap?): ByteArray {
        val w = 1080
        val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint().apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(Color.parseColor("#0B0807"), Color.parseColor("#150E0B"), Color.parseColor("#090706")), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        val cream = Color.parseColor("#FAF7F2")
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cream; textSize = 54f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(160, 250, 247, 242); textSize = 28f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
        c.drawCircle(92f, 106f, 16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EF4444") })
        c.drawText("PIZZA", 124f, 118f, title.apply { textSize = 40f })
        c.drawText(card.dateLabel, 124f, 156f, small)
        val pill = "${recordedDiaryValue(card.hydration)}% IDRO"
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 28f; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); textAlign = Paint.Align.CENTER }
        val pw = maxOf(220f, pillPaint.measureText(pill) + 54f)
        val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EF4444") }
        c.drawRoundRect(RectF(w - 76f - pw, 82f, w - 76f, 138f), 28f, 28f, pillBg)
        c.drawText(pill, w - 76f - pw / 2f, 120f, pillPaint)
        var y = 200f
        if (photo != null) {
            val ph = 420f
            val box = RectF(76f, y, w - 76f, y + ph)
            val sc = maxOf(box.width() / photo.width, box.height() / photo.height)
            val dw = photo.width * sc
            val dh = photo.height * sc
            val dst = RectF(box.centerX() - dw / 2f, box.centerY() - dh / 2f, box.centerX() + dw / 2f, box.centerY() + dh / 2f)
            c.save()
            c.clipRect(box)
            c.drawBitmap(photo, null, dst, null)
            c.restore()
            y += ph + 36f
        }
        title.textSize = 54f
        title.color = Color.WHITE
        c.drawText(card.title, 76f, y + 44f, title)
        y += if (card.rating > 0) {
            c.drawText(card.stars, 76f, y + 100f, title.apply { color = Color.parseColor("#F59E0B"); textSize = 40f })
            130f
        } else 80f
        val kpis = listOf(
            Triple("MATURAZIONE", "${recordedDiaryValue(card.totalHours)}h", "${recordedDiaryValue(card.taHours)}h TA · ${recordedDiaryValue(card.tcHours)}h frigo"),
            Triple(if (card.traySummary != null) "TEGLIE" else "PANETTI", card.traySummary ?: "${recordedDiaryPositive(card.balls)} × ${recordedDiaryPositive(card.ballWeight)}g", card.flourLabel),
            Triple("FORNO", "${recordedDiaryPositive(card.bakeTempC)} °C", if (card.bakeTempC > 0) "Temperatura registrata" else "Dato non registrato"),
            Triple("LIEVITO FRESCO", "${recordedDiaryValue(card.freshYeastG)} g", "Farina ${recordedDiaryPositive(card.flour)}g · Acqua ${recordedDiaryPositive(card.water)}g")
        )
        val gw = (w - 152 - 24) / 2f
        val gh = 148f
        kpis.forEachIndexed { i, k ->
            val col = i % 2
            val row = i / 2
            val x = 76f + col * (gw + 24f)
            val cy = y + row * (gh + 20f)
            val box = RectF(x, cy, x + gw, cy + gh)
            c.drawRoundRect(box, 26f, 26f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(16, 255, 255, 255) })
            c.drawText(k.first, x + 26f, cy + 42f, small)
            title.textSize = 42f
            title.color = if (i == 0) Color.parseColor("#F59E0B") else Color.WHITE
            c.drawText(k.second, x + 26f, cy + 96f, title)
            c.drawText(k.third, x + 26f, cy + 128f, small.apply { textSize = 22f })
            small.textSize = 28f
        }
        if (card.note.isNotBlank()) {
            val note = "“" + card.note.take(68) + (if (card.note.length > 68) "…" else "") + "”"
            c.drawText(note, 76f, y + 2 * gh + 70f, small)
        }
        c.drawText("Pizza · Napoletana STG & Contemporanea", 76f, h - 64f, small.apply { textSize = 24f })
        val ver = Paint(small).apply { color = Color.parseColor("#F59E0B"); textAlign = Paint.Align.RIGHT; textSize = 24f }
        c.drawText(card.version, w - 76f, h - 64f, ver)
        val bytes = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, bytes)
        return bytes.toByteArray()
    }
}
