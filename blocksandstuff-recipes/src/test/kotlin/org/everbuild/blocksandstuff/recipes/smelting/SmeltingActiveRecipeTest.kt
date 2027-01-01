package org.everbuild.blocksandstuff.recipes.smelting

import net.minestom.server.instance.block.Block
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SmeltingActiveRecipeTest {
    @Test
    fun `changing or removing the active recipe resets cooking progress`() {
        val gold = SmeltingRecipeData(ItemStack.of(Material.GOLD_INGOT), 0f, 200)
        val copper = SmeltingRecipeData(ItemStack.of(Material.COPPER_INGOT), 0f, 200)

        var block = startCooking(Block.SMOKER, gold)
        block = block.withTag(AbstractSmeltingHandler.cookingTimeSpent, 50L)
        assertTrue(isActiveRecipe(block, gold))

        assertFalse(isActiveRecipe(block, copper))
        val copperStart = startCooking(block, copper)
        assertEquals(0L, copperStart.getTag(AbstractSmeltingHandler.cookingTimeSpent))
        assertEquals(200L, copperStart.getTag(AbstractSmeltingHandler.cookingTotalTime))
        assertEquals(Material.COPPER_INGOT, copperStart.getTag(AbstractSmeltingHandler.cookingResult)!!.material())

        assertFalse(isActiveRecipe(block, null))
        val cleared = clearCooking(block)
        assertEquals(0L, cleared.getTag(AbstractSmeltingHandler.cookingTimeSpent))
        assertEquals(0L, cleared.getTag(AbstractSmeltingHandler.cookingTotalTime))
        assertTrue(cleared.getTag(AbstractSmeltingHandler.cookingResult)!!.isAir)
    }
}
