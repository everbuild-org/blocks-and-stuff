package org.everbuild.blocksandstuff.blocks.behavior

import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.BlockVec
import net.minestom.server.entity.EntityType
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.server.instance.block.BlockFace
import net.minestom.server.instance.block.rule.BlockPlacementRule
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material
import net.minestom.server.tag.Tag
import org.everbuild.blocksandstuff.blocks.BlockPlacementRuleRegistrations
import org.everbuild.blocksandstuff.blocks.ContainerRegistrations
import org.everbuild.blocksandstuff.common.blockinventory.BlockInventoryHolder
import org.everbuild.blocksandstuff.common.blockinventory.PhysicalInventory
import org.everbuild.blocksandstuff.blocks.group.VanillaBlockBehaviour
import org.everbuild.twaddle.common.block.tick.RandomTickHandler
import org.everbuild.twaddle.stacked_behaviour_block.ruleset.BlockRuleset
import org.everbuild.twaddle.stacked_behaviour_block.type.TickActivityContext
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class DeepFreezeBehaviourTest {
    private lateinit var instance: Instance
    private val pos = BlockVec(8, 64, 8)
    private val above = pos.relative(BlockFace.TOP)
    private val records = Tag.ItemStack("RecordItem")

    @BeforeEach
    fun setup() {
        MinecraftServer.init()
        instance = MinecraftServer.getInstanceManager().createInstanceContainer()
        instance.loadChunk(0, 0).join()
    }

    @AfterEach
    fun teardown() {
        MinecraftServer.stopCleanly()
    }

    @Test
    fun playlistSwapsDiscsAndWrapsAroundInCopperChest() {
        val chest = setChest(Block.WAXED_OXIDIZED_COPPER_CHEST)
        val calico = ItemStack.of(Material.MUSIC_DISC_CAT)
        val flurry = ItemStack.of(Material.MUSIC_DISC_FLURRY)
        chest.transact { set ->
            set(0, ItemStack.of(Material.DIAMOND))
            set(4, calico)
            set(7, flurry)
        }

        assertEquals("true", instance.getBlock(pos).getProperty("playlist_mode"))
        tickJukebox()
        assertEquals(calico, instance.getBlock(pos).getTag(records))
        assertEquals("true", instance.getBlock(pos).getProperty("playlist_mode"))
        assertEquals(ItemStack.AIR, chest[4])
        assertEquals(flurry, chest[7])

        instance.setWorldAge(1)
        tickJukebox()
        assertEquals(calico, instance.getBlock(pos).getTag(records))
        assertEquals(flurry, chest[7])

        instance.setWorldAge(20_000)
        tickJukebox()
        assertEquals(flurry, instance.getBlock(pos).getTag(records))
        assertEquals(7, jukeboxComparatorOutput(instance.getBlock(pos)))
        assertEquals(calico, chest[7])

        instance.setWorldAge(40_000)
        tickJukebox()
        assertEquals(calico, instance.getBlock(pos).getTag(records))
        assertEquals(flurry, chest[7])
        assertEquals(ItemStack.of(Material.DIAMOND), chest[0])
    }

    @Test
    fun doubleChestDoesNotSupplyPlaylist() {
        instance.setBlock(above.relative(BlockFace.EAST), Block.CHEST.withProperties(mapOf("facing" to "north", "type" to "right")), false)
        val chest = setChest(Block.CHEST.withProperties(mapOf("facing" to "north", "type" to "left")))
        val disc = ItemStack.of(Material.MUSIC_DISC_CAT)
        chest.transact { set -> set(0, disc) }

        tickJukebox()

        assertEquals("false", instance.getBlock(pos).getProperty("playlist_mode"))
        assertEquals("false", instance.getBlock(pos).getProperty("has_record"))
        assertEquals(disc, chest[0])
    }

    @Test
    fun brittleIceCracksWithCooldownAndBreaksWithoutWater() {
        instance.setBlock(pos, Block.BRITTLE_ICE)
        instance.setWorldAge(0)
        stepOnBrittleIce(instance, pos, EntityType.FROSTBITE)
        assertEquals("0", instance.getBlock(pos).getProperty("age"))

        stepOnBrittleIce(instance, pos, EntityType.PLAYER)
        assertEquals("1", instance.getBlock(pos).getProperty("age"))

        instance.setWorldAge(23)
        stepOnBrittleIce(instance, pos, EntityType.PLAYER)
        assertEquals("1", instance.getBlock(pos).getProperty("age"))

        instance.setWorldAge(24)
        stepOnBrittleIce(instance, pos, EntityType.PLAYER)
        assertEquals("2", instance.getBlock(pos).getProperty("age"))

        instance.setWorldAge(48)
        stepOnBrittleIce(instance, pos, EntityType.PLAYER)
        assertEquals("3", instance.getBlock(pos).getProperty("age"))

        instance.setWorldAge(72)
        val adjacent = pos.relative(BlockFace.WEST)
        instance.setBlock(adjacent, Block.BRITTLE_ICE)
        stepOnBrittleIce(instance, pos, EntityType.PLAYER)
        assertEquals(Block.AIR, instance.getBlock(pos))
        assertEquals("1", instance.getBlock(adjacent).getProperty("age"))
    }

    @Test
    fun magmaMeltsTheIcicleExtensionAndLeavesItsAnchor() {
        BlockRuleset.applyRulesAsDefault(VanillaBlockBehaviour.RULESET)
        val handler = MinecraftServer.getBlockManager().getHandler("minecraft:icicle") as RandomTickHandler
        val hanging = Block.ICICLE.withProperties(mapOf("vertical_direction" to "down", "thickness" to "tip"))
        val anchor = hanging.withProperties(mapOf("thickness" to "frustum", "attached" to "true"))
        val tip = hanging.withProperty("waterlogged", "true")
        instance.setBlock(above.relative(BlockFace.TOP), Block.PACKED_ICE)
        instance.setBlock(above, anchor)
        instance.setBlock(pos, tip)
        instance.setBlock(pos.relative(BlockFace.BOTTOM), Block.MAGMA_BLOCK)

        val unchanged = handler.onRandomTick(RandomTickHandler.RandomTick(anchor, instance, BlockVec(8, 65, 8)))
        val melted = handler.onRandomTick(RandomTickHandler.RandomTick(tip, instance, pos))
        assertEquals(null, unchanged)
        assertEquals(Block.WATER, melted)
    }

    @Test
    fun hangingIcicleGrowsToFiveBlocksAndRetainsItsAttachedBase() {
        BlockPlacementRuleRegistrations.registerDefault()
        val attached = Block.ICICLE.withProperties(
            mapOf("vertical_direction" to "down", "thickness" to "tip", "attached" to "true"),
        )
        instance.setBlock(above, Block.PACKED_ICE)
        instance.setBlock(pos, attached)

        repeat(5) { growIcicle(instance, pos) }

        val column = (0..4).map { depth -> instance.getBlock(pos.sub(0.0, depth.toDouble(), 0.0)) }
        assertEquals(listOf("base", "middle", "middle", "frustum", "tip"), column.map { it.getProperty("thickness") })
        assertEquals(listOf("true", "false", "false", "false", "false"), column.map { it.getProperty("attached") })
        assertEquals(Block.AIR, instance.getBlock(pos.sub(0.0, 5.0, 0.0)))
    }

    private fun setChest(block: Block): PhysicalInventory {
        ContainerRegistrations.registerDefault()
        BlockPlacementRuleRegistrations.registerDefault()
        val handler = requireNotNull(MinecraftServer.getBlockManager().getHandler(block.key().asString()))
        instance.setBlock(above, block.withHandler(handler))
        val placement = BlockPlacementRule.PlacementState(instance, Block.JUKEBOX, BlockFace.TOP, pos, null, null, null, false)
        val rule = requireNotNull(MinecraftServer.getBlockManager().getBlockPlacementRule(Block.JUKEBOX))
        instance.setBlock(pos, requireNotNull(rule.blockPlace(placement)))
        return (handler as BlockInventoryHolder).getInventory(instance, above)
    }

    private fun tickJukebox() {
        JUKEBOX_TICK_RULE.evaluate(TickActivityContext(instance.getBlock(pos), instance, pos))
    }
}
