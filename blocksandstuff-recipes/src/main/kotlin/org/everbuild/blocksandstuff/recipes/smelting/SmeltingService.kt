package org.everbuild.blocksandstuff.recipes.smelting

import net.kyori.adventure.key.Key
import net.minestom.server.component.DataComponents
import net.minestom.server.inventory.InventoryType
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material
import net.minestom.server.loot.number.ResolvableInt
import org.everbuild.blocksandstuff.common.blockinventory.PhysicalInventory
import org.everbuild.blocksandstuff.recipes.smelting.FurnaceArchetype.Companion.SLOT_FUEL
import org.everbuild.blocksandstuff.recipes.smelting.FurnaceArchetype.Companion.SLOT_INPUT
import org.everbuild.blocksandstuff.recipes.smelting.FurnaceArchetype.Companion.SLOT_OUTPUT

private val vanillaBurnTimes = mapOf(
    "time_bamboo" to 50,
    "time_blaze_rod" to 2400,
    "time_boats" to 1200,
    "time_coal" to 1600,
    "time_coal_block" to 16000,
    "time_dried_kelp_block" to 4001,
    "time_dry_plants" to 100,
    "time_hanging_signs" to 800,
    "time_lava_bucket" to 20000,
    "time_roots" to 300,
    "time_wood_blocks" to 300,
    "time_wood_items_extra_small" to 100,
    "time_wood_items_large" to 200,
    "time_wood_items_small" to 300,
    "time_wood_slabs" to 150,
    "time_wool" to 100,
    "time_wool_carpets" to 67,
    "time_wool_slabs" to 50,
)

internal fun burnTime(
    fuel: ItemStack,
    inventoryType: InventoryType,
    resolveReference: (Key) -> Int? = { null },
): Int {
    val duration = fuel.get(DataComponents.COOKING_FUEL)?.burnTime() ?: return 0
    return when (duration) {
        is ResolvableInt.Constant -> duration.value()
        is ResolvableInt.Reference -> {
            val key = duration.key()
            resolveReference(key)?.let { return it.coerceAtLeast(0) }
            if (key.namespace() != "minecraft" || !key.value().startsWith("cooking/")) return 0
            val ticks = vanillaBurnTimes[key.value().removePrefix("cooking/")] ?: return 0
            when (inventoryType) {
                InventoryType.BLAST_FURNACE, InventoryType.SMOKER -> ticks / 2
                else -> ticks
            }
        }
    }.coerceAtLeast(0)
}

fun useFuel(inventory: PhysicalInventory): Int = useFuel(inventory) { null }

internal fun useFuel(inventory: PhysicalInventory, resolveReference: (Key) -> Int?): Int {
    val fuel = inventory[SLOT_FUEL]
    val burnTime = burnTime(fuel, inventory.archetype.inventoryType, resolveReference)
    if (burnTime == 0) return 0
    val newFuelSlotItem =
        if (fuel.isSimilar(ItemStack.of(Material.LAVA_BUCKET))) {
            ItemStack.of(Material.BUCKET)
        } else {
            fuel.withAmount(fuel.amount() - 1)
        }
    inventory.transact { setter -> setter(SLOT_FUEL, newFuelSlotItem) }

    return burnTime
}

fun insertResult(
    inventory: PhysicalInventory,
    recipeData: SmeltingRecipeData,
) {
    val outputSlotItem = inventory[SLOT_OUTPUT]
    val resultItem =
        if (outputSlotItem.isAir) {
            recipeData.result
        } else {
            outputSlotItem.withAmount(outputSlotItem.amount() + recipeData.result.amount())
        }

    val inputSlotItem = inventory[SLOT_INPUT]
    val newInputItem =
        if (inputSlotItem.amount() <= 1) {
            ItemStack.AIR
        } else {
            inputSlotItem.withAmount(inputSlotItem.amount() - 1)
        }

    inventory.transact { setter ->
        setter(SLOT_INPUT, newInputItem)
        setter(SLOT_OUTPUT, resultItem)
    }
}
