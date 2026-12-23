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
        val builtIn = PizzaMath.decodeRecipeParams("?r=1&fl=caputo_fioreglut&fn=Fake")
        assertEquals("Caputo Fioreglut (Senza Glutine)", builtIn.recipe.flour1Name)
        assertEquals("caputo_fioreglut", builtIn.flour1Id)
        val unsafe = PizzaMath.decodeRecipeParams("?r=1&fl=custom&fn=Wrong%0AName&f2w=600")
        assertEquals("Tipo 00", unsafe.recipe.flour1Name)
        assertEquals(420, unsafe.recipe.flour2W)
    }
}
