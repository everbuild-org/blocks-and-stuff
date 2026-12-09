package org.everbuild.blocksandstuff.fluids

import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.BlockVec
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.server.instance.block.BlockFace
import net.minestom.server.instance.block.rule.BlockPlacementRule
import org.everbuild.blocksandstuff.common.event.FluidDestroyedBlockEvent
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class BrittleIceFormationTest {
    private lateinit var instance: Instance
    private val pos = BlockVec(8, 64, 8)
    private val rule = FluidPlacementRule(Block.WATER)

    @BeforeEach
    fun setup() {
        MinecraftServer.init()
        instance = MinecraftServer.getInstanceManager().createInstanceContainer()
        instance.loadChunk(0, 0).join()
    }

    @AfterEach
    fun teardown() {
        MinestomFluids.UPDATES.remove(instance)
        MinecraftServer.stopCleanly()
    }

    @Test
    fun waterFreezesBesideBlueIce() {
        instance.setBlock(pos.relative(BlockFace.NORTH), Block.BLUE_ICE)
        val placement = BlockPlacementRule.PlacementState(instance, Block.WATER, BlockFace.TOP, pos, null, null, null, false)
        assertEquals(Block.BRITTLE_ICE, rule.blockPlace(placement))
        val flowing = Block.WATER.withProperty("level", "3")
        val update = BlockPlacementRule.UpdateState(instance, pos, flowing, BlockFace.NORTH)
        assertEquals(Block.BRITTLE_ICE, rule.blockUpdate(update))
    }

    @Test
    fun blueIceBelowAndPackedIceBesideDoNotFreezeWater() {
        instance.setBlock(pos.relative(BlockFace.BOTTOM), Block.BLUE_ICE)
        instance.setBlock(pos.relative(BlockFace.NORTH), Block.PACKED_ICE)
        val placement = BlockPlacementRule.PlacementState(instance, Block.WATER, BlockFace.TOP, pos, null, null, null, false)
        assertEquals(Block.WATER, rule.blockPlace(placement))
    }

    @Test
    fun flowingWaterAnnouncesTheBlockItActuallyDestroys() {
        MinestomFluids.enableVanillaFluids()
        val target = pos.relative(BlockFace.BOTTOM)
        instance.setBlock(pos, Block.WATER)
        instance.setBlock(target, Block.SHORT_GRASS)
        val destroyed = mutableListOf<Block>()
        MinecraftServer.getGlobalEventHandler().addListener(FluidDestroyedBlockEvent::class.java) {
            if (it.blockPosition.sameBlock(target)) {
                assertTrue(instance.getBlock(target).compare(Block.WATER))
                destroyed += it.block
            }
        }

        MinestomFluids.processFluidTick(instance, pos)

        assertTrue(instance.getBlock(target).compare(Block.WATER))
        assertEquals(listOf(Block.SHORT_GRASS), destroyed)
    }
}
