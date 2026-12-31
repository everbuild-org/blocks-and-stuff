package org.everbuild.blocksandstuff.blocks

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.minestom.server.MinecraftServer
import net.minestom.server.instance.block.BlockManager
import net.minestom.server.inventory.InventoryType
import net.minestom.server.sound.SoundEvent
import org.everbuild.blocksandstuff.blocks.behavior.BlockContainerHandler
import org.everbuild.blocksandstuff.blocks.behavior.CrafterHandler
import org.everbuild.blocksandstuff.blocks.behavior.CrafterSessions
import org.everbuild.blocksandstuff.blocks.behavior.ContainerAnimation
import org.everbuild.blocksandstuff.blocks.behavior.ContainerArchetype
import org.everbuild.blocksandstuff.blocks.behavior.DispenserHandler
import org.everbuild.blocksandstuff.blocks.behavior.DropperHandler
import org.everbuild.blocksandstuff.blocks.behavior.EnderChestHandler
import org.everbuild.blocksandstuff.blocks.behavior.HopperHandler
import org.everbuild.blocksandstuff.blocks.behavior.ShulkerClickGuard
import org.everbuild.blocksandstuff.common.tag.BlockTags
import org.everbuild.blocksandstuff.recipes.smelting.AbstractSmeltingHandler
import org.everbuild.blocksandstuff.recipes.smelting.blast_furnace.BlastFurnaceHandler
import org.everbuild.blocksandstuff.recipes.smelting.furnace.FurnaceHandler
import org.everbuild.blocksandstuff.recipes.smelting.smoker.SmokerHandler

object ContainerRegistrations {
    private const val EJECTOR_SIZE = 9
    private val colors =
        listOf(
            "white",
            "orange",
            "magenta",
            "light_blue",
            "yellow",
            "lime",
            "pink",
            "gray",
            "light_gray",
            "cyan",
            "purple",
            "blue",
            "brown",
            "green",
            "red",
            "black",
        )

    @JvmStatic
    fun registerDefault() {
        registerChest("minecraft:chest")
        registerChest("minecraft:trapped_chest")
        for (copperChest in BlockTags.getTaggedWith("minecraft:copper_chests")) {
            val name = copperChest.key().value()
            val (open, close) = when {
                name.contains("weathered") -> SoundEvent.BLOCK_COPPER_CHEST_WEATHERED_OPEN to SoundEvent.BLOCK_COPPER_CHEST_WEATHERED_CLOSE
                name.contains("oxidized") -> SoundEvent.BLOCK_COPPER_CHEST_OXIDIZED_OPEN to SoundEvent.BLOCK_COPPER_CHEST_OXIDIZED_CLOSE
                else -> SoundEvent.BLOCK_COPPER_CHEST_OPEN to SoundEvent.BLOCK_COPPER_CHEST_CLOSE
            }
            register(
                copperChest.key().asString(),
                "container.chest",
                InventoryType.CHEST_3_ROW,
                open,
                close,
                ContainerAnimation.BLOCK_EVENT,
            )
        }
        register(
            "minecraft:barrel",
            "container.barrel",
            InventoryType.CHEST_3_ROW,
            SoundEvent.BLOCK_BARREL_OPEN,
            SoundEvent.BLOCK_BARREL_CLOSE,
            ContainerAnimation.OPEN_PROPERTY,
        )
        registerShulker("minecraft:shulker_box")
        for (color in colors) {
            registerShulker("minecraft:${color}_shulker_box")
        }
        registerHopper()
        registerDropper()
        registerDispenser()
        registerSmeltingIfAbsent()
        MinecraftServer.getBlockManager().registerHandler("minecraft:crafter") { CrafterHandler() }
        CrafterSessions.registerDefault()
        MinecraftServer.getBlockManager().registerHandler("minecraft:ender_chest") { EnderChestHandler() }
        ShulkerClickGuard.enable()
    }

    private fun registerHopper() {
        val key = Key.key("minecraft:hopper")
        val archetype =
            ContainerArchetype(
                Component.translatable("container.hopper"),
                InventoryType.HOPPER,
                InventoryType.HOPPER.size,
            )
        MinecraftServer.getBlockManager().registerHandler("minecraft:hopper") {
            HopperHandler(key, archetype)
        }
    }

    private fun registerDropper() {
        val key = Key.key("minecraft:dropper")
        val archetype =
            ContainerArchetype(
                Component.translatable("container.dropper"),
                InventoryType.WINDOW_3X3,
                EJECTOR_SIZE,
            )
        MinecraftServer.getBlockManager().registerHandler("minecraft:dropper") {
            DropperHandler(key, archetype)
        }
    }

    private fun registerDispenser() {
        val key = Key.key("minecraft:dispenser")
        val archetype =
            ContainerArchetype(
                Component.translatable("container.dispenser"),
                InventoryType.WINDOW_3X3,
                EJECTOR_SIZE,
            )
        MinecraftServer.getBlockManager().registerHandler("minecraft:dispenser") {
            DispenserHandler(key, archetype)
        }
    }
    private fun registerSmeltingIfAbsent() {
        val blocks = MinecraftServer.getBlockManager()
        registerIfAbsent(blocks, "minecraft:furnace") { FurnaceHandler() }
        registerIfAbsent(blocks, "minecraft:blast_furnace") { BlastFurnaceHandler() }
        registerIfAbsent(blocks, "minecraft:smoker") { SmokerHandler() }
    }

    private fun registerIfAbsent(
        blocks: BlockManager,
        blockKey: String,
        factory: () -> AbstractSmeltingHandler,
    ) {
        if (blocks.getHandler(blockKey) != null) return
        blocks.registerHandler(blockKey, factory)
    }

    private fun registerChest(blockKey: String) {
        register(
            blockKey,
            "container.chest",
            InventoryType.CHEST_3_ROW,
            SoundEvent.BLOCK_CHEST_OPEN,
            SoundEvent.BLOCK_CHEST_CLOSE,
            ContainerAnimation.BLOCK_EVENT,
        )
    }

    private fun registerShulker(blockKey: String) {
        register(
            blockKey,
            "container.shulkerBox",
            InventoryType.SHULKER_BOX,
            SoundEvent.BLOCK_SHULKER_BOX_OPEN,
            SoundEvent.BLOCK_SHULKER_BOX_CLOSE,
            ContainerAnimation.BLOCK_EVENT,
            keepContentsInItem = true,
            acceptsShulkerBoxes = false,
        )
    }

    private fun register(
        blockKey: String,
        titleKey: String,
        inventoryType: InventoryType,
        openSound: SoundEvent,
        closeSound: SoundEvent,
        animation: ContainerAnimation,
        keepContentsInItem: Boolean = false,
        acceptsShulkerBoxes: Boolean = true,
    ) {
        val key = Key.key(blockKey)
        val archetype =
            ContainerArchetype(
                Component.translatable(titleKey),
                inventoryType,
                inventoryType.size,
                acceptsShulkerBoxes,
            )
        MinecraftServer.getBlockManager().registerHandler(blockKey) {
            BlockContainerHandler(key, archetype, openSound, closeSound, animation, keepContentsInItem)
        }
    }
}
