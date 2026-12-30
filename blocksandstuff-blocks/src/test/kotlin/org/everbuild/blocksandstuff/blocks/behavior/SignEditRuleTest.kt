package org.everbuild.blocksandstuff.blocks.behavior

import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.Player
import net.minestom.server.entity.PlayerHand
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.server.instance.block.BlockFace
import net.minestom.server.instance.block.BlockHandler
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material
import org.everbuild.twaddle.stacked_behaviour_block.ruleset.BlockRuleset
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

class SignEditRuleTest {
    private lateinit var instance: Instance

    private val position = Pos(0.0, 63.0, 0.0)

    @BeforeEach
    fun setup() {
        MinecraftServer.init()
        BlockRuleset.applyRulesAsDefault(BlockRuleset.build { addSigns() })
        instance = MinecraftServer.getInstanceManager().createInstanceContainer()
    }

    @AfterEach
    fun teardown() {
        MinecraftServer.stopCleanly()
    }

    @Test
    fun hangingSignItemPassesThroughOnBottomOfCeilingHangingSign() {
        val handled = interact(Block.OAK_HANGING_SIGN, BlockFace.BOTTOM, ItemStack.of(Material.OAK_HANGING_SIGN))

        Assertions.assertTrue(handled)
    }

    @Test
    fun hangingSignItemOpensEditorOnSideOfCeilingHangingSign() {
        val handled = interact(Block.OAK_HANGING_SIGN, BlockFace.NORTH, ItemStack.of(Material.OAK_HANGING_SIGN))

        Assertions.assertFalse(handled)
    }

    @Test
    fun hangingSignItemPassesThroughOnSideOfWallHangingSign() {
        val wallSign = Block.OAK_WALL_HANGING_SIGN.withProperty("facing", "north")
        val handled = interact(wallSign, BlockFace.EAST, ItemStack.of(Material.OAK_HANGING_SIGN))

        Assertions.assertTrue(handled)
    }

    @Test
    fun hangingSignItemOpensEditorOnFrontOfWallHangingSign() {
        val wallSign = Block.OAK_WALL_HANGING_SIGN.withProperty("facing", "north")
        val handled = interact(wallSign, BlockFace.NORTH, ItemStack.of(Material.OAK_HANGING_SIGN))

        Assertions.assertFalse(handled)
    }

    @Test
    fun otherItemOpensEditorOnBottomOfCeilingHangingSign() {
        val handled = interact(Block.OAK_HANGING_SIGN, BlockFace.BOTTOM, ItemStack.AIR)

        Assertions.assertFalse(handled)
    }

    private fun interact(
        block: Block,
        face: BlockFace,
        item: ItemStack,
    ): Boolean {
        val handler = requireNotNull(MinecraftServer.getBlockManager().getHandler(block.key().asString()))
        instance.setBlock(position, block.withHandler(handler))
        val player =
            mock<Player> {
                on { isSneaking } doReturn false
                on { position } doReturn Pos(0.0, 64.0, 0.0)
                on { getItemInHand(any()) } doReturn item
            }
        return handler.onInteract(
            BlockHandler.Interaction(
                instance.getBlock(position),
                instance,
                face,
                position,
                Vec.ZERO,
                player,
                PlayerHand.MAIN,
            ),
        )
    }
}
