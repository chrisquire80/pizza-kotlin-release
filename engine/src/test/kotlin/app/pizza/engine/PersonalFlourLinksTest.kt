package app.pizza.engine

import org.junit.Assert.*
import org.junit.Test

class PersonalFlourLinksTest {
    @Test fun personalFlourSnapshotsRoundTripWithoutCatalog() {
        val input = PizzaMath.DoughInput(flour1Name = "Molino Speciale & 00", flour1W = 300,
            flour1Pct = 80, flour2Name = "Molino Tipo 1", flour2W = 320)
        val link = PizzaMath.decodeRecipeParams(PizzaMath.encodeRecipeParams("napoletana", input, "custom", "lbf"))
        assertTrue(link.found)
        assertEquals("custom", link.flour1Id)
        assertEquals(input.flour1Name, link.recipe.flour1Name)
        assertEquals(input.flour1W, link.recipe.flour1W)
        assertEquals(input.flour2Name, link.recipe.flour2Name)
        assertEquals(input.flour2W, link.recipe.flour2W)
        assertEquals(input.flour1Pct, link.recipe.flour1Pct)
        assertEquals(PizzaMath.calculateDough(input).blend, PizzaMath.calculateDough(link.recipe).blend)
    }

    @Test fun oldLinksAndTrustedBuiltInMetadataStillDecode() {
        val old = PizzaMath.decodeRecipeParams("?r=1&fl=custom&fw=300&fp=90")
        assertEquals("Tipo 00", old.recipe.flour1Name)
        assertEquals(300, old.recipe.flour1W)
        assertEquals("Tipo 1", old.recipe.flour2Name)
        assertEquals(260, old.recipe.flour2W)
        assertTrue(old.legacyDefaults)
        val builtIn = PizzaMath.decodeRecipeParams("?r=1&fl=caputo_fioreglut&fn=Fake")
        assertEquals("Caputo Fioreglut (Senza Glutine)", builtIn.recipe.flour1Name)
        assertEquals("caputo_fioreglut", builtIn.flour1Id)
        val unsafe = PizzaMath.decodeRecipeParams("?r=1&fl=custom&fn=Wrong%0AName&f2w=600")
        assertEquals("Tipo 00", unsafe.recipe.flour1Name)
        assertEquals(420, unsafe.recipe.flour2W)
    }
    @Test fun v2PalaAndNamedBlendDecodeWithoutLegacyDowngrade() {
        val q = "?r=2&st=pala&b=2&bw=795&h=78&sa=2.8&o=2&ta=8&tc=16&ac=21&pt=direct&pp=0&fl=custom&fp=70&fw=300&ym=lbf&fn=Farina%20A&f2n=Farina%20B&f2w=350&pl=42&pw=30&pn=0.63"
        val decoded = PizzaMath.decodeRecipeParams(q)
        assertTrue(decoded.found)
        assertEquals("pala", decoded.style)
        assertEquals(795, decoded.recipe.ballWeight)
        assertEquals(300, decoded.recipe.flour1W)
        assertEquals("Farina A", decoded.recipe.flour1Name)
        assertEquals(350, decoded.recipe.flour2W)
        assertEquals("Farina B", decoded.recipe.flour2Name)
        assertEquals(42, decoded.palaL)
        assertEquals(30, decoded.palaW)
        assertEquals(0.63, decoded.palaDensity, 0.0)
        assertEquals(q, PizzaMath.encodeRecipeParams("pala", decoded.recipe, "custom", "lbf",
            palaL = 42.0, palaW = 30.0, palaDensity = 0.63))
        assertFalse(decoded.legacyDefaults)
        assertFalse(PizzaMath.decodeRecipeParams(q.replace("r=2", "r=1")).found)
        assertFalse(PizzaMath.decodeRecipeParams(q.replace("&pn=0.63", "")).found)
        assertFalse(PizzaMath.decodeRecipeParams(q.replace("f2w=350", "f2w=bad")).found)
    }
    @Test fun defaultSecondFlourRequiresV2WhenBlendIsActive() {
        val input = PizzaMath.DoughInput(flour1Name = "Caputo Pizzeria (Blu)", flour1W = 280, flour1Pct = 75)
        val query = PizzaMath.encodeRecipeParams("napoletana", input, "caputo_pizzeria", "lbf")
        assertTrue(query.startsWith("?r=2&"))
        val decoded = PizzaMath.decodeRecipeParams(query)
        assertTrue(decoded.found)
        assertEquals("Tipo 1", decoded.recipe.flour2Name)
        assertEquals(260, decoded.recipe.flour2W)
    }
    @Test fun v2RejectsTruncatedAndInvalidCoreRecipeFields() {
        val q = PizzaMath.encodeRecipeParams("pala", PizzaMath.DoughInput(flour1Name = "Farina A"), "custom", "lbf",
            palaL = 42.0, palaW = 30.0, palaDensity = 0.63)
        assertTrue(PizzaMath.decodeRecipeParams(q).found)
        for (pair in q.removePrefix("?").split("&")) {
            val key = pair.substringBefore('=')
            if (key == "r") continue
            val truncated = "?" + q.removePrefix("?").split("&").filterNot { it.startsWith("$key=") }.joinToString("&")
            assertFalse("missing $key", PizzaMath.decodeRecipeParams(truncated).found)
        }
        assertFalse(PizzaMath.decodeRecipeParams(q.replace("h=65", "h=not-a-number")).found)
        assertFalse(PizzaMath.decodeRecipeParams(q.replace("bw=795", "bw=999")).found)
    }
}
