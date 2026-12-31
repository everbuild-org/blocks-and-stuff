package org.everbuild.blocksandstuff.blocks

import net.kyori.adventure.key.Key
import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player
import net.minestom.server.entity.PlayerHand
import net.minestom.server.instance.Instance
import net.minestom.server.instance.anvil.AnvilLoader
import net.minestom.server.instance.block.Block
import net.minestom.server.instance.block.BlockFace
import net.minestom.server.inventory.PlayerInventory
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material
import net.minestom.server.listener.BlockPlacementListener
import net.minestom.server.network.packet.client.play.ClientPlayerBlockPlacementPacket
import org.everbuild.blocksandstuff.common.blockinventory.BlockInventoryHolder
import org.everbuild.blocksandstuff.recipes.smelting.AbstractSmeltingHandler
import org.everbuild.blocksandstuff.recipes.smelting.FurnaceArchetype
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import java.nio.file.Files
import java.nio.file.Path

class ContainerRegistrationsFurnaceTest {
    private lateinit var directory: Path
    private lateinit var instance: Instance

    @BeforeEach
    fun setup() {
        MinecraftServer.init()
        ContainerRegistrations.registerDefault()
        BlockPlacementRuleRegistrations.registerDefault()
        PlacedHandlerRegistration.registerDefault()
        directory = Files.createTempDirectory("blocksandstuff-furnace-persistence")
        instance = MinecraftServer.getInstanceManager().createInstanceContainer(anvilLoader())
    }

    @AfterEach
    fun teardown() {
        try {
            MinecraftServer.stopCleanly()
        } catch (_: Exception) {
        }
        directory.toFile().deleteRecursively()
    }

    private fun anvilLoader(): AnvilLoader = AnvilLoader(directory, Key.key("minecraft", "overworld"))

    @Test
    fun `container registrations include smelting blocks`() {
        val blockManager = MinecraftServer.getBlockManager()
        listOf("minecraft:furnace", "minecraft:blast_furnace", "minecraft:smoker").forEach { key ->
            val handler = blockManager.getHandler(key)
            Assertions.assertNotNull(handler, "$key handler must be registered")
            Assertions.assertTrue(handler is AbstractSmeltingHandler, "$key must use a smelting handler")
        }
    }

    @Test
    fun `furnace contents and progress survive chunk save and reload`() {
        val stonePosition = Pos(8.0, 63.0, 8.0)
        val furnacePosition = Pos(8.0, 64.0, 8.0)
        instance.loadChunk(0, 0).join()
        instance.setBlock(stonePosition, Block.STONE)

        BlockPlacementListener.listener(placementPacket(stonePosition), placementPlayer(ItemStack.of(Material.FURNACE)))

        val placed = instance.getBlock(furnacePosition)
        val handler = placed.handler()
        Assertions.assertNotNull(handler, "placed furnace must keep its handler")

        val inventory = (handler as BlockInventoryHolder).getInventory(instance, furnacePosition)
        inventory.getViewableInventory().setItemStack(FurnaceArchetype.SLOT_INPUT, ItemStack.of(Material.IRON_ORE, 3))
        inventory.getViewableInventory().setItemStack(FurnaceArchetype.SLOT_FUEL, ItemStack.of(Material.COAL, 2))
        instance.setBlock(
            furnacePosition,
            instance
                .getBlock(furnacePosition)
                .withTag(AbstractSmeltingHandler.litTimeRemaining, 200.toShort())
                .withTag(AbstractSmeltingHandler.litTotalTime, 1600L)
                .withTag(AbstractSmeltingHandler.cookingTotalTime, 200L)
                .withTag(AbstractSmeltingHandler.cookingTimeSpent, 42L),
            false,
        )
        instance.saveChunkToStorage(instance.getChunkAt(furnacePosition)).join()
        MinecraftServer.stopCleanly()

        MinecraftServer.init()
        ContainerRegistrations.registerDefault()
        val reloadedInstance = MinecraftServer.getInstanceManager().createInstanceContainer(anvilLoader())
        reloadedInstance.loadChunk(0, 0).join()

        val reloadedBlock = reloadedInstance.getBlock(furnacePosition)
        val reloadedHandler = reloadedBlock.handler()
        Assertions.assertNotNull(reloadedHandler, "reloaded furnace must keep its handler")
        val reloadedInventory =
            (reloadedHandler as BlockInventoryHolder).getInventory(reloadedInstance, furnacePosition)

        Assertions.assertEquals(Material.IRON_ORE, reloadedInventory[FurnaceArchetype.SLOT_INPUT].material())
        Assertions.assertEquals(3, reloadedInventory[FurnaceArchetype.SLOT_INPUT].amount())
        Assertions.assertEquals(Material.COAL, reloadedInventory[FurnaceArchetype.SLOT_FUEL].material())
        Assertions.assertEquals(2, reloadedInventory[FurnaceArchetype.SLOT_FUEL].amount())
        Assertions.assertEquals(200.toShort(), reloadedBlock.getTag(AbstractSmeltingHandler.litTimeRemaining))
        Assertions.assertEquals(1600L, reloadedBlock.getTag(AbstractSmeltingHandler.litTotalTime))
        Assertions.assertEquals(200L, reloadedBlock.getTag(AbstractSmeltingHandler.cookingTotalTime))
        Assertions.assertEquals(42L, reloadedBlock.getTag(AbstractSmeltingHandler.cookingTimeSpent))
    }

    private fun placementPacket(position: Pos): ClientPlayerBlockPlacementPacket =
        ClientPlayerBlockPlacementPacket(PlayerHand.MAIN, position, BlockFace.TOP, 0.5f, 0.5f, 0.5f, false, false, 0)

    private fun placementPlayer(item: ItemStack): Player =
        mock {
            on { getInstance() } doReturn instance
            on { getItemInHand(any()) } doReturn item
            on { itemInMainHand } doReturn item
            on { getInventory() } doReturn mock<PlayerInventory>()
            on { heldSlot } doReturn 0.toByte()
            on { isSneaking } doReturn false
        }
}
