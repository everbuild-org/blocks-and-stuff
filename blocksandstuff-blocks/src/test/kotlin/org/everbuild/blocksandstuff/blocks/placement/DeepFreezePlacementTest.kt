package org.everbuild.blocksandstuff.blocks.placement

import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.BlockVec
import net.minestom.server.coordinate.Pos
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.server.instance.block.BlockFace
import net.minestom.server.instance.block.rule.BlockPlacementRule
import org.everbuild.blocksandstuff.blocks.BlockPlacementRuleRegistrations
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class DeepFreezePlacementTest {
    private lateinit var instance: Instance
    private val pos = BlockVec(8, 64, 8)

    @BeforeEach
    fun setup() {
        MinecraftServer.init()
        instance = MinecraftServer.getInstanceManager().createInstanceContainer()
        instance.loadChunk(0, 0).join()
        BlockPlacementRuleRegistrations.registerDefault()
    }

    @AfterEach
    fun teardown() {
        MinecraftServer.stopCleanly()
    }

    @Test
    fun calcitePillarUsesClickedAxis() {
        assertEquals("x", place(Block.CALCITE_PILLAR, BlockFace.EAST)?.getProperty("axis"))
    }

    @Test
    fun snowAcceptsPackedIceAndRejectsRegularIce() {
        instance.setBlock(pos.relative(BlockFace.BOTTOM), Block.PACKED_ICE)
        assertEquals(Block.SNOW, place(Block.SNOW))
        instance.setBlock(pos.relative(BlockFace.BOTTOM), Block.ICE)
        assertNull(place(Block.SNOW))
    }

    @Test
    fun iceCrystalFacesItsAnchorAndKeepsSourceWater() {
        instance.setBlock(pos.relative(BlockFace.WEST), Block.STONE)
        instance.setBlock(pos, Block.WATER)
        val crystal = place(Block.ICE_CRYSTAL, BlockFace.EAST)
        assertEquals("east", crystal?.getProperty("facing"))
        assertEquals("true", crystal?.getProperty("waterlogged"))
    }

    @Test
    fun mushroomAcceptsUpperSlabAndRejectsLowerSlab() {
        instance.setBlock(pos.relative(BlockFace.BOTTOM), Block.STONE_SLAB.withProperty("type", "top"))
        assertEquals(Block.RED_MUSHROOM, place(Block.RED_MUSHROOM))
        instance.setBlock(pos.relative(BlockFace.BOTTOM), Block.STONE_SLAB.withProperty("type", "bottom"))
        assertNull(place(Block.RED_MUSHROOM))
    }

    @Test
    fun icicleAttachedOnlyAtTheStartOfItsColumn() {
        instance.setBlock(pos.relative(BlockFace.TOP), Block.PACKED_ICE)
        val base = requireNotNull(place(Block.ICICLE, BlockFace.BOTTOM))
        assertEquals("down", base.getProperty("vertical_direction"))
        assertEquals("true", base.getProperty("attached"))

        instance.setBlock(pos, base)
        val extension = place(Block.ICICLE, BlockFace.BOTTOM, pos.relative(BlockFace.BOTTOM).asBlockVec())
        assertEquals("false", extension?.getProperty("attached"))
        assertEquals("tip", extension?.getProperty("thickness"))
    }

    private fun place(block: Block, face: BlockFace = BlockFace.TOP, target: BlockVec = pos): Block? =
        MinecraftServer.getBlockManager().getBlockPlacementRule(block)?.blockPlace(
            BlockPlacementRule.PlacementState(instance, block, face, target, null, Pos.ZERO, null, false),
        )
}
