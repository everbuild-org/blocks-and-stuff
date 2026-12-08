package org.everbuild.blocksandstuff.recipes.smelting.blast_furnace

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.minestom.server.inventory.InventoryType
import org.everbuild.blocksandstuff.recipes.api.BurnTimeResolver
import org.everbuild.blocksandstuff.recipes.smelting.AbstractSmeltingHandler
import org.everbuild.blocksandstuff.recipes.smelting.FurnaceArchetype

class BlastFurnaceHandler @JvmOverloads constructor(resolver: BurnTimeResolver? = null) : AbstractSmeltingHandler(
    BlastFurnaceRecipe::class.java,
    Archetype,
    resolver,
) {
    override fun getKey(): Key = Key.key("minecraft:blast_furnace")

    private object Archetype : FurnaceArchetype(
        title = Component.translatable("container.blast_furnace"),
        inventoryType = InventoryType.BLAST_FURNACE
    )
}
