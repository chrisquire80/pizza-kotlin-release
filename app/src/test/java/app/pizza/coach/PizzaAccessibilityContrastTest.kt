package app.pizza.coach

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class PizzaAccessibilityContrastTest {
    private fun assertContrast(label: String, fg: Color, bg: Color, min: Float = 4.5f) {
        val a = fg.compositeOver(bg).luminance()
        val b = bg.luminance()
        val ratio = (maxOf(a, b) + .05f) / (minOf(a, b) + .05f)
        assertTrue("$label: ${ratio} < $min", ratio >= min)
    }

    @Test fun normalAndHighContrastPalettesKeepTextReadable() {
        for (dark in listOf(false, true)) for (high in listOf(false, true)) {
            val c = pizzaColors(dark, high)
            val label = "dark=$dark high=$high"
            for (bg in listOf(c.bg, c.card, c.inset, c.field, c.bar.compositeOver(c.bg))) {
                assertContrast("$label text", c.fg, bg)
                assertContrast("$label muted", c.muted, bg)
                assertContrast("$label amber", c.accent2, bg)
                assertContrast("$label alert", c.warn, bg)
                assertContrast("$label accent", c.accent, bg)
            }
            assertContrast("$label selection", c.onAccent, c.accent)
            assertContrast("$label rating", c.accent2, c.card)
            assertContrast("$label badge", c.accent2, c.accent2.copy(alpha=.18f).compositeOver(c.card))
            assertContrast("$label positive notice", c.ok, c.ok.copy(alpha=.14f).compositeOver(c.card))
            assertContrast("$label warning notice", c.warn, c.warn.copy(alpha=.14f).compositeOver(c.card))
        }
        assertContrast("Primary gradient start", Color.White, PrimaryRedStart)
        assertContrast("Primary gradient end", Color.White, PrimaryRedEnd)
        assertContrast("Amber action", BrandAmberInk, BrandAmberFill)
    }
}
