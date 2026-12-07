package org.everbuild.blocksandstuff.recipes.smelting.smoker

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.minestom.server.inventory.InventoryType
import org.everbuild.blocksandstuff.recipes.api.BurnTimeResolver
import org.everbuild.blocksandstuff.recipes.smelting.AbstractSmeltingHandler
import org.everbuild.blocksandstuff.recipes.smelting.FurnaceArchetype

class SmokerHandler @JvmOverloads constructor(resolver: BurnTimeResolver? = null) : AbstractSmeltingHandler(
    SmokerRecipe::class.java,
    Archetype,
    resolver,
) {
    override fun getKey(): Key = Key.key("minecraft:smoker")

    private object Archetype : FurnaceArchetype(
        title = Component.translatable("container.smoker"),
        inventoryType = InventoryType.SMOKER
    )
}
